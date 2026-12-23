package com.gray.player.data

import android.net.Uri
import android.os.Build
import android.os.Environment
import com.gray.player.Settings
import java.io.File

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Reads videos straight from MediaStore: the system already indexes them, so there is
 * no rescan of our own and a library of thousands loads in well under a second.
 */
class VideoRepository(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _videos = MutableStateFlow<List<Video>?>(null)
    val videos: StateFlow<List<Video>?> = _videos.asStateFlow()
    private var observing = false
    private var pending: Job? = null

    fun start() {
        refresh()
        if (observing) return
        observing = true
        context.contentResolver.registerContentObserver(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true,
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) = refresh(debounceMs = 500)
            },
        )
    }

    fun refresh(debounceMs: Long = 0) {
        pending?.cancel()
        pending = scope.launch {
            delay(debounceMs)
            val indexed = runCatching { query() }.getOrElse { emptyList() }
            ensureActive()
            // isExternalStorageManager needs Android 11.
            if (!Settings.scanHidden.value || Build.VERSION.SDK_INT < 30 || !Environment.isExternalStorageManager()) {
                _videos.value = indexed
                return@launch
            }
            // The walk can take many seconds, so show the library with the hidden videos found last time, then correct it.
            _videos.value = indexed + knownHidden()
            val root = Environment.getExternalStorageDirectory()
            val found = runCatching { hiddenVideoFiles(root) { ensureActive() } }.getOrElse { emptyList() }
            ensureActive() // a newer refresh took over
            _videos.value = indexed + found.map(::hiddenVideo)
            runCatching { known.writeText(found.joinToString("\n") { it.path }) }
        }
    }

    /** Paths of the hidden videos found by the last full walk, one per line. */
    private val known = File(context.cacheDir, "hidden_videos")

    private fun knownHidden(): List<Video> =
        runCatching { known.readLines().map(::File).filter { it.isFile }.map(::hiddenVideo) }.getOrElse { emptyList() }

    private fun hiddenVideo(f: File): Video {
        val root = Environment.getExternalStorageDirectory()
        val parent = f.parentFile ?: root
        val rel = parent.path.removePrefix(root.path).trim('/')
        return Video(
            id = -(f.path.hashCode().toLong() and 0x7fffffff) - 1,
            uri = Uri.fromFile(f),
            name = f.name,
            folderId = "file:${parent.path}",
            folderName = parent.name.ifEmpty { "Internal storage" },
            folderPath = if (rel.isEmpty()) "" else "$rel/",
            durationMs = 0,
            size = f.length(),
            width = 0,
            height = 0,
            dateAdded = f.lastModified(),
        )
    }

    private fun query(): List<Video> {
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.BUCKET_ID,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.RELATIVE_PATH,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DATE_ADDED,
        )
        val out = ArrayList<Video>()
        context.contentResolver.query(collection, projection, null, null, null)?.use { c ->
            val id = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val name = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val bucket = c.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
            val bucketName = c.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val path = c.getColumnIndexOrThrow(MediaStore.Video.Media.RELATIVE_PATH)
            val duration = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val size = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val width = c.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
            val height = c.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
            val date = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
            while (c.moveToNext()) {
                val videoId = c.getLong(id)
                out += Video(
                    id = videoId,
                    uri = ContentUris.withAppendedId(collection, videoId),
                    name = c.getString(name) ?: "video",
                    folderId = c.getString(bucket) ?: "",
                    folderName = c.getString(bucketName) ?: "Internal storage",
                    folderPath = c.getString(path) ?: "",
                    durationMs = c.getLong(duration),
                    size = c.getLong(size),
                    width = c.getInt(width),
                    height = c.getInt(height),
                    dateAdded = c.getLong(date) * 1000,
                )
            }
        }
        return out
    }
}

/** Videos in dot folders and folders with .nomedia, which MediaStore never indexes. [check] runs once per folder and may throw to stop. */
internal fun hiddenVideoFiles(root: File, check: () -> Unit = {}): List<File> {
    val out = ArrayList<File>()
    fun walk(dir: File, hidden: Boolean, depth: Int) {
        check()
        val files = dir.listFiles() ?: return
        val here = hidden || dir.name.startsWith(".") || files.any { it.name == ".nomedia" }
        for (f in files) {
            when {
                f.isDirectory -> if (depth < 12 && !(dir == root && f.name == "Android")) walk(f, here, depth + 1)
                here && isVideoFile(f.name) -> out += f
            }
        }
    }
    walk(root, false, 0)
    return out
}
