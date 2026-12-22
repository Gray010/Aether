package com.gray.player.home

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gray.player.Aether
import com.gray.player.AetherText
import com.gray.player.browse.VideoTile
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.mutableIntStateOf
import com.gray.player.iconSize
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import com.gray.player.Settings
import com.gray.player.player.PlaybackController
import com.gray.player.player.PlayerScreen
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import com.gray.player.LocalBarSpace
import com.gray.player.SectionLabel
import com.gray.player.browse.AppIcons
import com.gray.player.browse.DetailsSheet
import com.gray.player.browse.ScreenHeader
import com.gray.player.browse.Thumbnail
import com.gray.player.browse.formatDuration
import com.gray.player.data.Store
import com.gray.player.data.Video
import com.gray.player.data.VideoRepository

private val Inset = 16.dp
private const val PAGE = 20

/** Player tab: the current video playing inline, with what comes after it in its folder. */
@Composable
fun NowPlayingScreen(
    repository: VideoRepository,
    store: Store,
    controller: PlaybackController,
    onOpen: (Video) -> Unit,
    onFullscreen: () -> Unit,
    active: Boolean,
    onOpenLink: (String) -> Unit,
) {
    val context = LocalContext.current
    val videos by repository.videos.collectAsStateWithLifecycle()
    val recent by store.recent.collectAsStateWithLifecycle()
    val progress by store.progress.collectAsStateWithLifecycle()
    val all = videos.orEmpty()
    val loaded = controller.uri?.toString()
    val byKey = remember(all) { all.associateBy { it.key } }
    val current = remember(byKey, recent, loaded) {
        if (loaded != null) byKey[loaded] else recent.firstNotNullOfOrNull { byKey[it] } ?: all.maxByOrNull { it.dateAdded }
    }
    // Something is loaded that isn't in the library: a stream or a file shared from another app.
    val external = loaded != null && current == null
    var askLink by remember { mutableStateOf(false) }
    if (askLink) {
        OpenLinkDialog(recent.filter { it.startsWith("http") }, onDismiss = { askLink = false }) { askLink = false; onOpenLink(it) }
    }
    // Nothing loaded yet: queue up the last played video (or the newest) so the tab is never empty.
    LaunchedEffect(current, active) {
        if (active && controller.uri == null && current != null) controller.load(current.uri, current.name)
    }

    Column(Modifier.fillMaxSize()) {
        // Always say where the video comes from.
        ScreenHeader(current?.folderName ?: if (external) "Stream" else "Player", AppIcons.Play) {
            TextButton(onClick = { askLink = true }) {
                Icon(AppIcons.Link, null, tint = Aether.Sub, modifier = Modifier.size(iconSize(20)))
                Spacer(Modifier.width(6.dp))
                Text("Open link", color = Aether.Sub)
            }
        }
        if (current == null && !external) {
            Text("Nothing played yet", color = Aether.Sub, fontSize = AetherText.Body, modifier = Modifier.padding(Inset))
            return@Column
        }
        // One scrolling column (not lazy) so the playing surface survives scrolling off screen; up next is capped at 20.
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            val ratio = if (current != null && current.width > 0 && current.height > 0) current.width.toFloat() / current.height else 16f / 9f
            Box(
                Modifier.align(Alignment.CenterHorizontally).padding(horizontal = Inset).fillMaxWidth().heightIn(max = if (ratio < 1f) 600.dp else 360.dp)
                    .aspectRatio(ratio.coerceAtLeast(0.5f), matchHeightConstraintsFirst = ratio < 1f)
                    .clip(RoundedCornerShape(18.dp)).background(Color.Black),
            ) {
                val engine = controller.engine
                if (engine != null) {
                    PlayerScreen(
                        controller = controller, engine = engine, onVideoSize = { _, _ -> }, onRotate = {}, onBack = null,
                        inline = true, onFullscreen = onFullscreen,
                    )
                } else if (current != null) {
                    Thumbnail(current, progress[current.key], Modifier.fillMaxSize(), radius = 18.dp)
                }
            }
            if (current == null) {
                Text(
                    controller.title, color = Aether.Text, fontSize = AetherText.Title, fontWeight = FontWeight.Medium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = Inset, vertical = 16.dp),
                )
                if (loaded?.startsWith("http://127.0.0.1") == false) Text(loaded, color = Aether.Dim, fontSize = AetherText.Caption, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = Inset))
                return@Column
            }
            val folderVideos = remember(all, current) {
                all.filter { it.folderId == current.folderId }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
                    .let { list -> val i = list.indexOf(current); list.drop(i + 1) + list.take(i) }
            }
            var shownCount by remember(current) { mutableIntStateOf(PAGE) }
            val upNext = folderVideos.take(shownCount)
            var details by remember { mutableStateOf(false) }
            if (details) DetailsSheet(current) { details = false }
            Column(Modifier.padding(horizontal = Inset, vertical = 16.dp)) {
                Row {
                    Text(current.name, color = Aether.Text, fontSize = AetherText.Title, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    // 48 dp to touch, with the icon itself on the right edge.
                    Box(Modifier.size(48.dp).clickable(role = Role.Button) { details = true }, Alignment.TopEnd) {
                        Icon(AppIcons.InfoLine, "Video details", tint = Aether.Sub, modifier = Modifier.size(iconSize(20)))
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    listOfNotNull(
                        if (current.width > 0) "${current.width} × ${current.height}" else null,
                        formatDuration(current.durationMs),
                        Formatter.formatShortFileSize(context, current.size),
                    ).joinToString(" • "),
                    color = Aether.Sub, fontSize = AetherText.Body,
                )
            }
            if (upNext.isNotEmpty()) {
                SectionLabel("Up next · ${upNext.size}/${folderVideos.size}", Modifier.padding(horizontal = Inset, vertical = 8.dp))
                // Two plain columns (no lazy grid inside a scrolling column), each tile goes to the shorter one.
                val heights = FloatArray(2)
                val columns = List(2) { mutableListOf<Video>() }
                upNext.forEach { v ->
                    val c = if (heights[0] <= heights[1]) 0 else 1
                    columns[c] += v
                    heights[c] += if (v.width > 0 && v.height > 0) v.height.toFloat() / v.width else 9f / 16f
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = Inset), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    columns.forEach { col ->
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            col.forEach { video ->
                                VideoTile(
                                    video, progress[video.key], null, onClick = { onOpen(video) }, onLongClick = {}, onMore = {},
                                    original = true,
                                )
                            }
                        }
                    }
                }
                if (shownCount < folderVideos.size) {
                    Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "Load more", color = Color.White, fontSize = AetherText.Body, fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Aether.Pill)
                                .clickable { shownCount += PAGE }
                                .padding(horizontal = 24.dp, vertical = 15.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp + LocalBarSpace.current))
        }
    }
}

/** Paste a stream link (http, HLS .m3u8, DASH .mpd); recent links are one tap away. */
@Composable
private fun OpenLinkDialog(recentLinks: List<String>, onDismiss: () -> Unit, onOpen: (String) -> Unit) {
    var url by remember { mutableStateOf("") }
    val valid = url.trim().let { it.startsWith("http://") || it.startsWith("https://") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open link") },
        text = {
            Column {
                OutlinedTextField(
                    url, { url = it }, singleLine = true, placeholder = { Text("https://…") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                recentLinks.take(5).forEach { link ->
                    Text(
                        link, color = Aether.Sub, fontSize = AetherText.Body, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().clickable { onOpen(link) }.padding(vertical = 15.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onOpen(url.trim()) }) { Text("Play") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
