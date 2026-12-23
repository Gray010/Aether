package com.gray.player.data

import android.net.Uri
import android.os.Build
import android.os.Environment
import com.gray.player.Settings
import java.io.File

import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Reads videos straight from MediaStore: the system already indexes them, so there is
 * no rescan of our own and a library of thousands loads in well under a second.
 * [onRead] runs before a new list is shown.
 */
class VideoRepository(private val context: Context, private val onRead: (List<Video>) -> Unit) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _library = MutableStateFlow<Library?>(null)
    val library: StateFlow<Library?> = _library.asStateFlow()
    private var observing = false

    // Conflated: however many changes come in, at most one more read is waiting.
    private val reads = Channel<Unit>(Channel.CONFLATED)
    private val walks = Channel<Unit>(Channel.CONFLATED)
    private var indexed: List<Video>? = null
    /** null until the hidden videos of the last run have been read. */
    @Volatile private var unindexed: List<Video>? = null

    init {
        scope.launch {
            for (r in reads) {
                val now = runCatching { query() }.getOrElse { emptyList() }
                val before = if (unindexed == null) knownHidden() else null
                show { indexed = now; if (unindexed == null) unindexed = before }
                delay(1_000) // a download reports a change many times a second
            }
        }
        // The walk can take many seconds, so it runs beside the reads and nothing but [refresh] starts it again.
        scope.launch {
            for (w in walks) {
                val found = if (!scansHidden()) emptyList() else runCatching { hiddenVideoFiles(Environment.getExternalStorageDirectory()) }.getOrElse { continue }
                show { unindexed = found.map(::hiddenVideo) }
                runCatching { if (found.isEmpty()) known.delete() else known.writeText(found.joinToString("\n") { it.path }) }
            }
        }
    }

    @Synchronized
    private fun show(change: () -> Unit) {
        change()
        val all = (indexed ?: return) + unindexed.orEmpty()
        if (all == _library.value?.videos) return
        onRead(all)
        _library.value = Library(all)
    }

    fun start() {
        refresh()
        if (observing) return
        observing = true
        context.contentResolver.registerContentObserver(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true,
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) { reads.trySend(Unit) }
            },
        )
    }

    fun refresh() {
        reads.trySend(Unit)
        walks.trySend(Unit)
    }

    /** Paths of the hidden videos found by the last full walk, one per line; gone once the scan is turned off. */
    private val known get() = File(context.cacheDir, "hidden_videos")

    private fun knownHidden(): List<Video> = if (!scansHidden()) emptyList() else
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
            MediaStore.Video.Media.VOLUME_NAME,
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
            val volume = c.getColumnIndexOrThrow(MediaStore.Video.Media.VOLUME_NAME)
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
                    volume = c.getString(volume) ?: Video.PRIMARY,
                )
            }
        }
        return out
    }
}

/** Android 11 and newer let an app read every file, once the owner allows it; before that the hidden scan can't work. */
fun canScanHidden() = Build.VERSION.SDK_INT >= 30

fun hasAllFiles() = canScanHidden() && Environment.isExternalStorageManager()

private fun scansHidden() = Settings.scanHidden.value && hasAllFiles()

/** What progress for a video from another app is saved under: the same as in the library when it is in there. */
fun keyOf(context: Context, uri: Uri): String = runCatching {
    if (uri.authority != MediaStore.AUTHORITY) return@runCatching null
    val columns = arrayOf(MediaStore.MediaColumns.VOLUME_NAME, MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DISPLAY_NAME)
    context.contentResolver.query(uri, columns, null, null, null)?.use { if (it.moveToFirst()) pathKey(it.getString(0), it.getString(1), it.getString(2)) else null }
}.getOrNull() ?: uri.toString()

/** Videos in dot folders and folders with .nomedia, which MediaStore never indexes. */
internal fun hiddenVideoFiles(root: File): List<File> {
    val out = ArrayList<File>()
    fun walk(dir: File, hidden: Boolean, depth: Int) {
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

/** Whether this build asks for [permission] at all; the one for the Play Store leaves some out. */
fun Context.declares(permission: String) =
    packageManager.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().contains(permission)
