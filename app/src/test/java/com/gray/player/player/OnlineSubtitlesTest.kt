package com.gray.player.player

import com.gray.player.home.isHomeAddress
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.io.RandomAccessFile
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
class OnlineSubtitlesTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun hashMatchesTheirRule() {
        val f = File(tmp.root, "a").apply { writeBytes(ByteArray(200_000) { 1 }) }
        // size + 2 * 8192 words of 0x0101010101010101, modulo 2^64
        val expected = 200_000L + 16_384L * 0x0101010101010101L
        RandomAccessFile(f, "r").use { assertEquals("%016x".format(expected), movieHash(it.channel)) }
        RandomAccessFile(File(tmp.root, "b").apply { writeText("x") }, "r").use { assertNull(movieHash(it.channel)) }
    }

    @Test
    fun namesBecomeSearches() {
        assertEquals("Dune Part Two 2024", OnlineSubtitles.titleOf("Dune.Part.Two.2024.1080p.WEB-DL.x265.mkv"))
        assertEquals("Up", OnlineSubtitles.titleOf("Up.mkv"))
        assertEquals(
            mapOf("episode_number" to "5", "languages" to "en", "query" to "the office", "season_number" to "2"),
            OnlineSubtitles.query(OnlineSubtitles.titleOf("The.Office.S02E05.720p.mkv"), "en", null).toMap(),
        )
    }

    /** Stands in for api.opensubtitles.com, with answers shaped as in its documentation. */
    @Test
    fun searchesDownloadsAndKeeps() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val base = "http://127.0.0.1:${server.address.port}"
        var asked = ""
        var key: String? = null
        fun answer(path: String, body: () -> String) = server.createContext(path) { x ->
            if (path == "/subtitles") { asked = x.requestURI.query; key = x.requestHeaders.getFirst("Api-Key") }
            val bytes = body().toByteArray()
            x.sendResponseHeaders(200, bytes.size.toLong())
            x.responseBody.use { it.write(bytes) }
        }
        answer("/subtitles") {
            """{"data":[
              {"attributes":{"language":"en","download_count":900,"release":"Other","files":[{"file_id":1,"file_name":"o"}]}},
              {"attributes":{"language":"en","download_count":5,"moviehash_match":true,"release":"Up/../1080p","files":[{"file_id":2,"file_name":"u"}]}},
              {"attributes":{"language":"en","files":[]}}]}"""
        }
        answer("/download") { """{"link":"$base/file"}""" }
        answer("/file") { "1\n00:00:01,000 --> 00:00:02,000\nHi" }
        server.start()
        try {
            val context = RuntimeEnvironment.getApplication()
            val online = OnlineSubtitles(context, base)
            val found = online.search("Up", "en", "00ff", key = "k")
            assertEquals(listOf(2L, 1L), found.map { it.fileId })
            assertEquals("languages=en&moviehash=00ff&query=up", asked)
            assertEquals("k", key)
            val uri = online.download(context, found.first(), "Movies/Up.mkv", key = "k")
            assertEquals(listOf(uri), SubtitleFiles.saved(context, "Movies/Up.mkv"))
            assertTrue(File(uri.path!!).readText().endsWith("Hi"))
            assertEquals(SubtitleFiles.dir(context, "Movies/Up.mkv"), File(uri.path!!).parentFile)
        } finally { server.stop(0) }
    }

    @Test
    fun knowsWhatIsAtHome() {
        listOf("http://192.168.1.20/a.mp4", "http://nas:8080/a", "http://nas.local/a", "http://10.0.0.2/a", "http://172.20.1.1/a").forEach { assertTrue(it, isHomeAddress(it)) }
        listOf("http://example.com/a", "http://172.40.1.1/a", "http://example.com@evil.com/a", "http://8.8.8.8/a").forEach { assertFalse(it, isHomeAddress(it)) }
    }
}
