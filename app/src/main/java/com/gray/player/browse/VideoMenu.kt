package com.gray.player.browse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gray.player.Aether
import com.gray.player.AetherText
import com.gray.player.TouchSize
import com.gray.player.data.Folder
import com.gray.player.data.Store
import com.gray.player.data.Video

/** Opens the menu of a video, the same one on every tab; [VideoMenuHost] draws it. */
class VideoMenu {
    internal var video by mutableStateOf<Video?>(null)
    internal var onSelect: (() -> Unit)? = null
    internal var deleting by mutableStateOf<List<Video>?>(null)
    internal var sharing: (List<Video>) -> Unit = {}

    /** [onSelect] starts choosing several, where the screen can do that. */
    fun open(video: Video, onSelect: (() -> Unit)? = null) {
        this.onSelect = onSelect
        this.video = video
    }

    fun share(videos: List<Video>) = sharing(videos)

    /** Asks first. */
    fun delete(videos: List<Video>) { if (videos.isNotEmpty()) deleting = videos }
}

val LocalVideoMenu = staticCompositionLocalOf { VideoMenu() }

/** The long-press sheet with everything a video can do, and the questions that follow from it. */
@Composable
fun VideoMenuHost(menu: VideoMenu, folders: List<Folder>, store: Store, actions: FileActions, onOpen: (Video) -> Unit, onStartOver: (Video) -> Unit) {
    val favorites by store.favorites.collectAsStateWithLifecycle()
    val progress by store.progress.collectAsStateWithLifecycle()
    var moving by remember { mutableStateOf<Video?>(null) }
    var renaming by remember { mutableStateOf<Video?>(null) }
    menu.sharing = actions::share

    menu.video?.let { video ->
        val close = { menu.video = null }
        val p = progress[video.key]
        PreviewSheet(
            video = video,
            favorite = video.key in favorites,
            watched = p?.watched == true,
            resumeMs = p?.takeUnless { it.watched }?.positionMs ?: 0L,
            actions = SheetActions(
                onPlay = { close(); onOpen(video) },
                onStartOver = { close(); onStartOver(video) },
                onToggleFavorite = { store.toggleFavorite(video.key) },
                onToggleWatched = { store.setWatched(video.key, p?.watched != true, video.durationMs) },
                onShare = { actions.share(listOf(video)) },
                onRename = { close(); renaming = video },
                onMove = { close(); moving = video },
                onSelect = menu.onSelect?.let { select -> { close(); select() } },
                onDelete = { close(); menu.delete(listOf(video)) },
            ),
            onDismiss = close,
        )
    }
    renaming?.let { video ->
        RenameDialog(video, onDismiss = { renaming = null }) { name ->
            renaming = null
            actions.rename(video, name)
        }
    }
    moving?.let { video ->
        MoveDialog(
            remember(folders, video) { moveTargets(folders.filter { !it.id.startsWith("file:") }.map { it.path }, video.folderPath) },
            onDismiss = { moving = null },
        ) { path ->
            moving = null
            actions.move(video, path)
        }
    }
    menu.deleting?.let { list ->
        val close = { menu.deleting = null }
        AlertDialog(
            onDismissRequest = close,
            title = { Text(if (list.size == 1) "Delete this video?" else "Delete ${list.size} videos?") },
            text = {
                Text(
                    when {
                        !deletesForGood(list) -> "Android asks once more. Then it goes to the phone's trash, where you can restore it for 30 days."
                        list.any { it.file != null } -> "Videos in hidden folders are deleted for good, without a trash to restore them from."
                        else -> "This phone has no trash: it can't be undone."
                    },
                )
            },
            confirmButton = { TextButton(onClick = { close(); actions.delete(list) }) { Text("Delete", color = Aether.Danger) } },
            dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
            containerColor = Aether.Card,
        )
    }
}

@Composable
private fun RenameDialog(video: Video, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    var name by remember { mutableStateOf(video.name.substringBeforeLast('.')) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename") },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onRename(name) }, enabled = name.isNotBlank()) { Text("Rename") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = Aether.Card,
    )
}

/** Picks a folder by tapping it, or names a new one inside Movies. */
@Composable
private fun MoveDialog(folders: List<String>, onDismiss: () -> Unit, onMove: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    // Slashes would make nested folders, and names of only dots mean "up one level".
    val clean = name.replace('/', ' ').trim().trim('.')
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move to folder") },
        text = {
            Column {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    folders.forEach { path ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = TouchSize).clickable { onMove("$path/") },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(AppIcons.Folder, null, tint = Aether.Sub, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(path, color = Aether.Text, fontSize = AetherText.Body)
                        }
                    }
                }
                OutlinedTextField(name, { name = it }, label = { Text("Or a new folder in Movies") }, singleLine = true, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onMove("Movies/$clean/") }, enabled = clean.isNotBlank()) { Text("Move") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = Aether.Card,
    )
}
