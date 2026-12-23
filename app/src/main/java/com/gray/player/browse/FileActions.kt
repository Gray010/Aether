package com.gray.player.browse

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.gray.player.data.Video
import com.gray.player.data.keyOf
import com.gray.player.data.pathKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Rename, move, delete and share. Android only lets an app change other apps' media after the user
 * confirms in a system dialog, so each change goes through [launcher] and finishes in [onResult].
 * Videos in hidden folders aren't in Android's index; with "All files access" those are changed directly.
 * [onMoved] gets the old and the new key of a video, see [Video.key].
 */
class FileActions(private val context: Context, private val onMoved: (String, String) -> Unit, private val onChanged: () -> Unit) {
    lateinit var launcher: ManagedActivityResultLauncher<IntentSenderRequest, ActivityResult>
    private var pending: (() -> Unit)? = null

    fun onResult(ok: Boolean) {
        val action = pending
        pending = null // before running it: deleting several on Android 10 sets the next one
        if (ok) runCatching { action?.invoke() }.onFailure { toast("Couldn't finish: ${it.message}") }
        onChanged()
    }

    /** Moves to the system trash where [deletesForGood] is false. */
    fun delete(videos: List<Video>) {
        val (hidden, indexed) = videos.partition { it.file != null }
        val stuck = hidden.count { !it.file!!.delete() }
        if (stuck > 0) toast("Couldn't delete $stuck of ${hidden.size}")
        if (hidden.isNotEmpty()) onChanged()
        if (indexed.isEmpty()) return
        if (Build.VERSION.SDK_INT >= 30) {
            pending = null
            launch(MediaStore.createTrashRequest(context.contentResolver, indexed.map { it.uri }, true).intentSender)
        } else deleteEach(indexed)
    }

    /** Android 10 asks about one file at a time. */
    private fun deleteEach(videos: List<Video>) {
        val first = videos.firstOrNull() ?: return
        guarded(first.uri) {
            context.contentResolver.delete(first.uri, null, null)
            deleteEach(videos.drop(1))
        }
    }

    fun rename(video: Video, newBaseName: String) {
        val ext = video.name.substringAfterLast('.', "")
        val base = newBaseName.replace('/', '_').trim()
        val name = if (ext.isEmpty()) base else "$base.$ext"
        if (base.isBlank() || name == video.name) return
        val file = video.file ?: return change(video, MediaStore.MediaColumns.DISPLAY_NAME, name)
        val to = File(file.parentFile, name)
        if (relocate(file, to)) onMoved(video.key, Uri.fromFile(to).toString())
        onChanged()
    }

    /** Moves within the video's own storage; [path] is like "Movies/Trips/" and gets created when missing. */
    fun move(video: Video, path: String) {
        if (path.trim('/') == video.folderPath.trim('/')) return
        val file = video.file ?: return change(video, MediaStore.MediaColumns.RELATIVE_PATH, path)
        val to = File(File(Environment.getExternalStorageDirectory(), path).apply { mkdirs() }, file.name)
        if (relocate(file, to)) {
            // The folders on offer aren't hidden, so Android indexes it from here on.
            onMoved(video.key, pathKey(Video.PRIMARY, path, file.name))
            MediaScannerConnection.scanFile(context, arrayOf(to.path), null, null)
        }
        onChanged()
    }

    private fun relocate(from: File, to: File): Boolean = when {
        to.exists() -> { toast("There is already a ${to.name} there"); false }
        from.renameTo(to) -> true
        else -> { toast("Couldn't change ${from.name}"); false }
    }

    private fun change(video: Video, column: String, value: String) {
        val apply = {
            context.contentResolver.update(video.uri, ContentValues().apply { put(column, value) }, null, null)
            // Asked for, not worked out: Android may have picked "name (1)" instead.
            onMoved(video.key, keyOf(context, video.uri))
        }
        if (Build.VERSION.SDK_INT >= 30) {
            pending = apply
            launch(MediaStore.createWriteRequest(context.contentResolver, listOf(video.uri)).intentSender)
        } else {
            guarded(video.uri, apply)
        }
    }

    fun share(videos: List<Video>) {
        if (videos.isEmpty()) return
        val uris = videos.map { v -> v.file?.let { FileProvider.getUriForFile(context, "${context.packageName}.files", it) } ?: v.uri }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList<Uri>(uris))
        }
        // The chooser hands its own permission on only for what is in the clip.
        intent.clipData = ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        context.startActivity(Intent.createChooser(intent.setType("video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
    }

    private fun guarded(uri: Uri, action: () -> Unit) {
        try {
            action()
            onChanged()
        } catch (e: RecoverableSecurityException) {
            pending = action
            launch(e.userAction.actionIntent.intentSender)
        } catch (e: Exception) {
            toast("Couldn't change ${uri.lastPathSegment}: ${e.message}")
        }
    }

    private fun launch(sender: android.content.IntentSender) = launcher.launch(IntentSenderRequest.Builder(sender).build())

    private fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
}

/** The file behind a video that isn't in Android's index. */
internal val Video.file: File? get() = if (uri.scheme == "file") uri.path?.let(::File) else null

/** Android 10 has no trash, and it takes only what is in the index. */
internal fun deletesForGood(videos: List<Video>) = Build.VERSION.SDK_INT < 30 || videos.any { it.file != null }

/** Folders Android lets an app move videos into, from those that already hold videos, plus the two standard ones. */
internal fun moveTargets(folderPaths: List<String>, current: String): List<String> =
    (folderPaths + listOf("Movies", "DCIM")).map { it.trim('/') }.distinct()
        .filter { it.substringBefore('/') in listOf("DCIM", "Movies", "Pictures") && it != current.trim('/') }
        .sortedBy { it.lowercase() }

/** Saves the picture at [positionMs] in full size to Pictures/Aether; false when the frame can't be read. */
suspend fun saveFrame(context: Context, video: Video, positionMs: Long): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val frame = MediaMetadataRetriever().use { r ->
            r.setDataSource(context, video.uri)
            r.getFrameAtTime(positionMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST) ?: error("no frame")
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${video.name.substringBeforeLast('.')} ${formatDuration(positionMs).replace(':', '.')}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Aether")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val target = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("no file")
        try {
            resolver.openOutputStream(target).use { out -> check(frame.compress(Bitmap.CompressFormat.JPEG, 95, out!!)) }
            resolver.update(target, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(target, null, null) // don't leave an empty picture behind
            throw e
        }
    }.isSuccess
}

@Composable
fun rememberFileActions(onMoved: (String, String) -> Unit, onChanged: () -> Unit): FileActions {
    val context = LocalContext.current
    val actions = remember { FileActions(context, onMoved, onChanged) }
    actions.launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        actions.onResult(it.resultCode == Activity.RESULT_OK)
    }
    return actions
}
