package com.gray.player.player

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import com.gray.player.data.HttpError
import com.gray.player.data.Secrets
import com.gray.player.data.http
import com.gray.player.data.parseEpisode
import com.gray.player.data.text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.security.MessageDigest

/** One subtitle file on offer; [exact] means it was made for this very file. */
data class OnlineSubtitle(val fileId: Long, val release: String, val language: String, val downloads: Int, val exact: Boolean, val forDeaf: Boolean)

/** Finds and downloads subtitles on OpenSubtitles.com, with the owner's own free key for it. */
class OnlineSubtitles(context: Context, private val base: String = "https://api.opensubtitles.com/api/v1") {
    private val prefs = context.getSharedPreferences("network", Context.MODE_PRIVATE)

    var apiKey: String
        get() = prefs.getString("opensubtitles", null)?.let(Secrets::decrypt).orEmpty()
        set(value) = prefs.edit { if (value.isBlank()) remove("opensubtitles") else putString("opensubtitles", Secrets.encrypt(value.trim())) }

    private fun headers(key: String) = mapOf("Api-Key" to key, "Accept" to "application/json")

    /** Best matches first. [hash] is the file's fingerprint; without one it goes by name alone. */
    suspend fun search(title: String, language: String, hash: String?, key: String = apiKey): List<OnlineSubtitle> = withContext(Dispatchers.IO) {
        val url = "$base/subtitles?" + query(title, language, hash).entries.joinToString("&") { (k, v) -> "$k=${Uri.encode(v)}" }
        val data = http(url, headers(key)) { JSONObject(it.text()) }.getJSONArray("data")
        (0 until data.length()).mapNotNull { i ->
            val a = data.getJSONObject(i).getJSONObject("attributes")
            val file = a.optJSONArray("files")?.optJSONObject(0) ?: return@mapNotNull null
            OnlineSubtitle(
                file.getLong("file_id"), a.optString("release").ifBlank { file.optString("file_name") }, a.optString("language"),
                a.optInt("download_count"), a.optBoolean("moviehash_match"), a.optBoolean("hearing_impaired"),
            )
        }.sortedWith(compareBy({ !it.exact }, { -it.downloads }))
    }

    /** The subtitle's text, saved for the video [videoKey] so it is there the next time too. */
    suspend fun download(context: Context, subtitle: OnlineSubtitle, videoKey: String, key: String = apiKey): Uri = withContext(Dispatchers.IO) {
        val link = http("$base/download", headers(key), body = JSONObject().put("file_id", subtitle.fileId).toString()) { JSONObject(it.text()) }.getString("link")
        val text = http(link) { it.inputStream.use { s -> s.readBytes() } }
        val name = subtitle.release.replace(Regex("""[^\w .-]"""), "_").take(80).ifBlank { "subtitle" }
        val file = File(SubtitleFiles.dir(context, videoKey).apply { mkdirs() }, "$name.${subtitle.language}.srt")
        file.writeBytes(text)
        Uri.fromFile(file)
    }

    companion object {
        /** In alphabetical order, as the service asks for, or it answers with a detour first. */
        internal fun query(title: String, language: String, hash: String?): Map<String, String> {
            val e = parseEpisode("$title.x", "")
            return sortedMapOf("languages" to language, "query" to (e?.show ?: title).lowercase()).apply {
                if (e != null) { put("season_number", "${e.season}"); put("episode_number", "${e.number}") }
                if (hash != null) put("moviehash", hash)
            }
        }

        /** "Dune.Part.Two.2024.1080p.WEB-DL.x265.mkv" → "Dune Part Two 2024": what is left without the words about the file. */
        fun titleOf(fileName: String): String {
            val words = fileName.substringBeforeLast('.').split('.', ' ', '_', '[', ']', '(', ')').filter { it.isNotBlank() }
            val end = words.withIndex().firstOrNull { (i, w) -> i > 0 && w.lowercase().let { it in technical || it.matches(Regex("""\d{3,4}p|[xh]26[45].*""")) } }?.index
            return words.take(end ?: words.size).joinToString(" ")
        }

        private val technical = setOf("4k", "uhd", "bluray", "bdrip", "brrip", "web", "web-dl", "webdl", "webrip", "hdrip", "hdtv", "dvdrip", "remux", "hevc", "hdr", "hdr10", "10bit", "proper", "repack")

        fun explain(e: Throwable): String = when ((e as? HttpError)?.code) {
            401, 403 -> "OpenSubtitles didn't accept the key"
            406 -> "Today's free downloads are used up"
            429 -> "Too many searches; wait a moment"
            null -> "Can't reach OpenSubtitles: ${e.message}"
            else -> "OpenSubtitles answered ${e.code}"
        }
    }
}

/** Downloaded subtitles, in a folder per video. */
object SubtitleFiles {
    fun dir(context: Context, videoKey: String): File {
        val name = MessageDigest.getInstance("SHA-1").digest(videoKey.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(context.filesDir, "subtitles/$name")
    }

    /** The video has a new name or place. */
    fun rekey(context: Context, from: String, to: String) { dir(context, from).takeIf { it.isDirectory }?.renameTo(dir(context, to)) }

    fun saved(context: Context, videoKey: String): List<Uri> =
        dir(context, videoKey).listFiles().orEmpty().sortedBy { it.lastModified() }.map { Uri.fromFile(it) }
}

/** The fingerprint OpenSubtitles knows files by: size plus the first and last 64 KB. null for streams and tiny files. */
fun movieHash(context: Context, uri: Uri): String? = runCatching {
    if (uri.scheme != "content" && uri.scheme != "file") return null
    context.contentResolver.openFileDescriptor(uri, "r")!!.use { fd -> FileInputStream(fd.fileDescriptor).use { movieHash(it.channel) } }
}.getOrNull()

internal fun movieHash(file: FileChannel): String? {
    val part = 65_536
    val size = file.size()
    if (size < part * 2) return null
    var sum = size
    for (at in listOf(0L, size - part)) {
        val buffer = ByteBuffer.allocate(part).order(ByteOrder.LITTLE_ENDIAN)
        while (buffer.hasRemaining()) if (file.read(buffer, at + buffer.position()) < 0) return null
        buffer.flip()
        repeat(part / 8) { sum += buffer.long }
    }
    return "%016x".format(sum)
}
