package com.gray.player.data

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable // Uri never changes, but Compose cannot tell
data class Video(
    val id: Long,
    val uri: Uri,
    val name: String,
    val folderId: String,
    val folderName: String,
    val folderPath: String,
    val durationMs: Long,
    val size: Long,
    val width: Int,
    val height: Int,
    val dateAdded: Long,
    val volume: String = PRIMARY,
) {
    /** What progress and favorites are saved under: where the file is, because Android hands out new ids when it indexes again. */
    val key: String = if (uri.scheme == "file") uri.toString() else pathKey(volume, folderPath, name)

    /** Short quality label, e.g. "4K", "1080p"; null when the size is unknown. */
    val quality: String? get() = qualityOf(width, height)

    companion object { const val PRIMARY = "external_primary" }
}

/** Widescreen films have their black bars cut off (3840 × 1608 is still 4K), so a landscape video also counts by its width. */
internal fun qualityOf(width: Int, height: Int): String? {
    val p = if (width > height) maxOf(height, width * 9 / 16) else width
    return when {
        p <= 0 -> null
        p >= 4000 -> "8K"
        p >= 2000 -> "4K"
        p >= 1430 -> "1440p" // just above a 21:9 phone recording (2520 × 1080)
        p >= 1000 -> "1080p"
        p >= 700 -> "720p"
        p >= 460 -> "480p"
        else -> "${p}p"
    }
}

/** "Movies/Trips/a.mp4", with the card's name in front for files on an SD card. */
fun pathKey(volume: String, folderPath: String, name: String) =
    (if (volume == Video.PRIMARY) "" else "$volume:") + folderPath.trim('/').let { if (it.isEmpty()) "" else "$it/" } + name

data class Folder(
    val id: String,
    val name: String,
    val path: String,
    val videos: List<Video>,
) {
    // Computed once: sorting and every tile read these, and a folder can hold thousands of videos.
    val totalSize: Long = videos.sumOf { it.size }
    // Lazy: the tree view makes video-less parent folders, which have no latest video.
    val latest: Video by lazy { videos.maxBy { it.dateAdded } }

    /** A show put together from file names, not a real folder. */
    val isSeries get() = id.startsWith(SERIES)

    /** The folder this one sits in, e.g. "Movies" for Movies/Trips/; top-level folders sit in storage. */
    val parent: String? get() = if (isSeries) null else path.trim('/').split('/').dropLast(1).lastOrNull()?.takeIf { it.isNotBlank() } ?: "Internal storage"
}

/** Everything on the phone, grouped off the main thread so screens only have to draw it. */
@Immutable
class Library(val videos: List<Video>) {
    val folders: List<Folder> = videos.toFolders()
    val series: List<Folder> = videos.toSeries()
    val byKey: Map<String, Video> = videos.associateBy { it.key }
}

fun List<Video>.toFolders(): List<Folder> =
    groupBy { it.folderId }.map { (id, list) -> Folder(id, list.first().folderName, list.first().folderPath, list) }

private val videoExtensions = setOf(
    "mp4", "m4v", "mkv", "webm", "mov", "avi", "ts", "m2ts", "mts", "wmv", "flv", "3gp", "mpg", "mpeg", "vob", "ogv", "rm", "rmvb",
)

fun isVideoFile(name: String) = name.substringAfterLast('.', "").lowercase() in videoExtensions
