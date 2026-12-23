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
) {
    val key: String get() = uri.toString()

    /** Short quality label, e.g. "4K", "1080p"; null when the size is unknown. */
    val quality: String?
        get() {
            val p = minOf(width, height)
            return when {
                p <= 0 -> null
                p >= 4000 -> "8K"
                p >= 2000 -> "4K"
                p >= 1400 -> "1440p"
                p >= 1000 -> "1080p"
                p >= 700 -> "720p"
                p >= 460 -> "480p"
                else -> "${p}p"
            }
        }
}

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

    /** The folder this one sits in, e.g. "Movies" for Movies/Trips/; top-level folders sit in storage. */
    val parent: String get() = path.trim('/').split('/').dropLast(1).lastOrNull()?.takeIf { it.isNotBlank() } ?: "Internal storage"
}

private val videoExtensions = setOf(
    "mp4", "m4v", "mkv", "webm", "mov", "avi", "ts", "m2ts", "mts", "wmv", "flv", "3gp", "mpg", "mpeg", "vob", "ogv", "rm", "rmvb",
)

fun isVideoFile(name: String) = name.substringAfterLast('.', "").lowercase() in videoExtensions
