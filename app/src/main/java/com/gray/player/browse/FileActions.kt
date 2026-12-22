package com.gray.player.browse

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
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
import com.gray.player.data.Video
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Rename, move, delete and share. Android only lets an app change other apps' media after the user
 * confirms in a system dialog, so each change goes through [launcher] and finishes in [onResult].
 */
class FileActions(private val context: Context, private val onChanged: () -> Unit) {
    lateinit var launcher: ManagedActivityResultLauncher<IntentSenderRequest, ActivityResult>
    private var pending: (() -> Unit)? = null

    fun onResult(ok: Boolean) {
        if (ok) runCatching { pending?.invoke() }.onFailure { toast("Couldn't finish: ${it.message}") }
        pending = null
        onChanged()
    }

    /** Moves to the system trash (restorable for 30 days from the Files app) on Android 11+. */
    fun delete(videos: List<Video>) {
        if (videos.isEmpty() || !inLibrary(videos)) return
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= 30) {
            pending = null
            launch(MediaStore.createTrashRequest(resolver, videos.map { it.uri }, true).intentSender)
            return
        }
        // shortcut: Android 10 can only ask about one file at a time, so multi-delete there removes just the first.
        guarded(videos.first().uri) { resolver.delete(videos.first().uri, null, null) }
    }

    fun rename(video: Video, newBaseName: String) {
        val ext = video.name.substringAfterLast('.', "")
        val name = newBaseName.trim().let { if (ext.isEmpty()) it else "$it.$ext" }
        if (newBaseName.isBlank() || name == video.name) return
        change(video, MediaStore.MediaColumns.DISPLAY_NAME, name)
    }

    /** Moves within the video's own storage; [path] is like "Movies/Trips/" and gets created when missing. */
    fun move(video: Video, path: String) {
        if (path.trim('/') != video.folderPath.trim('/')) change(video, MediaStore.MediaColumns.RELATIVE_PATH, path)
    }

    private fun change(video: Video, column: String, value: String) {
        if (!inLibrary(listOf(video))) return
        val apply = {
            context.contentResolver.update(video.uri, ContentValues().apply { put(column, value) }, null, null)
            Unit
        }
        if (Build.VERSION.SDK_INT >= 30) {
            pending = apply
            launch(MediaStore.createWriteRequest(context.contentResolver, listOf(video.uri)).intentSender)
        } else {
            guarded(video.uri, apply)
        }
    }

    fun share(videos: List<Video>) {
        if (videos.isEmpty() || !inLibrary(videos)) return
        val intent = if (videos.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, videos.first().uri)
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList<Uri>(videos.map { it.uri }))
        }
        context.startActivity(Intent.createChooser(intent.setType("video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
    }

    /** Android's rename, move, delete and share only take media it has indexed; hidden and .nomedia files aren't. */
    private fun inLibrary(videos: List<Video>): Boolean =
        videos.none { it.uri.scheme == "file" }.also { if (!it) toast("Android doesn't allow this for videos in hidden folders") }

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
fun rememberFileActions(onChanged: () -> Unit): FileActions {
    val context = LocalContext.current
    val actions = remember { FileActions(context, onChanged) }
    actions.launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        actions.onResult(it.resultCode == Activity.RESULT_OK)
    }
    return actions
}
