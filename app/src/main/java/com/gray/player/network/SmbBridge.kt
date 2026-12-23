package com.gray.player.network

import android.net.Uri
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import java.io.BufferedOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.EnumSet
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** One entry in a share folder. */
data class SmbEntry(val name: String, val path: String, val folder: Boolean, val size: Long)

/**
 * Plays files from SMB shares through a tiny HTTP server on 127.0.0.1, so both engines can
 * stream and seek them like any web video. Only this app's random links are served.
 */
object SmbBridge {
    private val client = SMBClient()
    private val shares = ConcurrentHashMap<String, DiskShare>()
    private val links = ConcurrentHashMap<String, Pair<SmbServer, String>>()
    private val pool = Executors.newCachedThreadPool()
    private val socket by lazy {
        ServerSocket(0, 16, InetAddress.getByName("127.0.0.1")).also { s -> pool.execute { while (true) serve(s.accept()) } }
    }

    private fun share(server: SmbServer): DiskShare {
        shares[server.id]?.takeIf { it.isConnected }?.let { return it }
        val auth = if (server.user.isBlank()) AuthenticationContext.guest()
        else AuthenticationContext(server.user, server.password.toCharArray(), server.domain.ifBlank { null })
        val share = client.connect(server.host).authenticate(auth).connectShare(server.share) as DiskShare
        shares[server.id] = share
        return share
    }

    /** Lists a folder (path "" is the share root), folders first. Call off the main thread. */
    fun list(server: SmbServer, path: String): List<SmbEntry> =
        share(server).list(path).filter { it.fileName != "." && it.fileName != ".." && !it.fileName.startsWith(".") }.map {
            val folder = it.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value != 0L
            SmbEntry(it.fileName, if (path.isEmpty()) it.fileName else "$path\\${it.fileName}", folder, it.endOfFile)
        }.sortedWith(compareBy<SmbEntry> { !it.folder }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })

    /** A local http link that streams [path] from [server]. */
    fun link(server: SmbServer, path: String): Uri {
        val token = UUID.randomUUID().toString()
        links[token] = server to path
        return Uri.parse("http://127.0.0.1:${socket.localPort}/$token/${Uri.encode(path.substringAfterLast('\\'))}")
    }

    private fun serve(conn: Socket) = pool.execute {
        conn.use { s ->
            runCatching {
                val reader = s.getInputStream().bufferedReader()
                val request = reader.readLine() ?: return@use
                val headers = generateSequence { reader.readLine()?.takeIf { it.isNotEmpty() } }.toList()
                val (method, target) = request.split(' ').let { it[0] to it.getOrElse(1) { "/" } }
                val out = BufferedOutputStream(s.getOutputStream(), 64 * 1024)
                val (server, path) = links[target.trim('/').substringBefore('/')] ?: run {
                    out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()); out.flush(); return@use
                }
                val file = share(server).openFile(
                    path, EnumSet.of(AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null,
                )
                file.use { f ->
                    val size = f.fileInformation.standardInformation.endOfFile
                    val range = headers.firstOrNull { it.startsWith("Range:", ignoreCase = true) }
                        ?.substringAfter("bytes=")?.trim()?.split('-')
                    val start = range?.getOrNull(0)?.toLongOrNull() ?: 0L
                    val end = range?.getOrNull(1)?.toLongOrNull()?.coerceAtMost(size - 1) ?: (size - 1)
                    val length = (end - start + 1).coerceAtLeast(0)
                    val status = if (range != null) "206 Partial Content" else "200 OK"
                    out.write(
                        ("HTTP/1.1 $status\r\nContent-Type: ${mime(path)}\r\nAccept-Ranges: bytes\r\nContent-Length: $length\r\n" +
                            (if (range != null) "Content-Range: bytes $start-$end/$size\r\n" else "") +
                            "Connection: close\r\n\r\n").toByteArray(),
                    )
                    if (method != "HEAD") {
                        val buffer = ByteArray(256 * 1024)
                        var at = start
                        while (at <= end) {
                            val n = f.read(buffer, at, 0, minOf(buffer.size.toLong(), end - at + 1).toInt())
                            if (n <= 0) break
                            out.write(buffer, 0, n)
                            at += n
                        }
                    }
                    out.flush()
                }
            }
        }
    }

    private fun mime(path: String) = when (path.substringAfterLast('.').lowercase()) {
        "mp4", "m4v", "mov" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "ts", "m2ts" -> "video/mp2t"
        "avi" -> "video/x-msvideo"
        else -> "application/octet-stream"
    }
}
