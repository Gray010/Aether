package com.gray.player.home

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gray.player.Aether
import com.gray.player.AetherText
import com.gray.player.Corners
import com.gray.player.LocalBarSpace
import com.gray.player.SectionLabel
import com.gray.player.TouchSize
import com.gray.player.browse.AppIcons
import com.gray.player.browse.DetailsSheet
import com.gray.player.browse.EmptyState
import com.gray.player.browse.LocalVideoMenu
import com.gray.player.browse.ScreenHeader
import com.gray.player.browse.Thumbnail
import com.gray.player.browse.VideoTile
import com.gray.player.browse.formatDuration
import com.gray.player.browse.pageMargin
import com.gray.player.columnsFor
import com.gray.player.data.Store
import com.gray.player.data.Video
import com.gray.player.data.VideoRepository
import com.gray.player.data.upNext
import com.gray.player.iconSize
import com.gray.player.isWide
import com.gray.player.player.Pill
import com.gray.player.player.PlaybackController
import com.gray.player.player.PlayerScreen

/** Player tab: the current video playing inline, with what comes after it below, or beside it in a wide window. */
@Composable
fun NowPlayingScreen(
    repository: VideoRepository,
    store: Store,
    controller: PlaybackController,
    onOpen: (Video) -> Unit,
    onFullscreen: () -> Unit,
    active: Boolean,
    onOpenLink: (String) -> Unit,
    onBrowse: () -> Unit,
) {
    val library by repository.library.collectAsStateWithLifecycle()
    val recent by store.recent.collectAsStateWithLifecycle()
    val progress by store.progress.collectAsStateWithLifecycle()
    val loaded = controller.key
    val current = remember(library, recent, loaded) {
        val byKey = library?.byKey.orEmpty()
        if (loaded != null) byKey[loaded] else recent.firstNotNullOfOrNull { byKey[it] } ?: library?.videos?.maxByOrNull { it.dateAdded }
    }
    // Something is loaded that isn't in the library: a stream or a file shared from another app.
    val external = loaded != null && current == null
    var askLink by remember { mutableStateOf(false) }
    if (askLink) {
        OpenLinkDialog(recent.filter { it.startsWith("http") }, onDismiss = { askLink = false }) { askLink = false; onOpenLink(it) }
    }
    // Nothing loaded yet: get the last played video (or the newest) ready, so the tab is never empty. It waits for a tap to play.
    LaunchedEffect(current, active) {
        if (active && controller.uri == null && current != null) controller.load(current.uri, current.name, key = current.key, play = false)
    }

    val side = pageMargin()
    Box(Modifier.fillMaxSize()) {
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
                if (library != null) EmptyState(AppIcons.PlayLine, "Nothing to play yet", "Videos on this phone show up here by themselves.", "Look in Files", onBrowse)
                return@Column
            }
            val ratio = if (current != null && current.width > 0 && current.height > 0) current.width.toFloat() / current.height else 16f / 9f
            val picture = @Composable { modifier: Modifier ->
                Box(modifier, Alignment.TopCenter) {
                    Box(
                        Modifier.aspectRatio(ratio.coerceAtLeast(0.5f), matchHeightConstraintsFirst = ratio < 1f).clip(Corners.Large).background(Color.Black),
                    ) {
                        val engine = controller.engine
                        if (engine != null) {
                            PlayerScreen(
                                controller = controller, engine = engine, onVideoSize = { _, _ -> }, onRotate = {}, onBack = null,
                                inline = true, onFullscreen = onFullscreen,
                            )
                        } else if (current != null) {
                            Thumbnail(current, progress[current.key], Modifier.fillMaxSize(), radius = 20.dp)
                        }
                    }
                }
            }
            val grid = rememberLazyStaggeredGridState()
            // The video just picked from the list would otherwise start out of sight.
            LaunchedEffect(loaded) { grid.animateScrollToItem(0) }
            val rest = @Composable { modifier: Modifier, columns: Int, top: (@Composable () -> Unit)? ->
                val upNext = remember(library, current) { if (current == null) emptyList() else library?.upNext(current).orEmpty() }
                val menu = LocalVideoMenu.current
                LazyVerticalStaggeredGrid(
                    StaggeredGridCells.Fixed(columns), modifier.fillMaxWidth(), grid,
                    contentPadding = PaddingValues(start = side, end = side, bottom = 24.dp + LocalBarSpace.current),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalItemSpacing = 10.dp,
                ) {
                    if (top != null) item(span = StaggeredGridItemSpan.FullLine) {
                        // Kept when it scrolls out of sight, or the video would lose its surface.
                        val container = LocalPinnableContainer.current
                        DisposableEffect(container) {
                            val pin = container?.pin()
                            onDispose { pin?.release() }
                        }
                        top()
                    }
                    item(span = StaggeredGridItemSpan.FullLine) { if (current != null) About(current) else AboutLink(controller) }
                    if (upNext.isNotEmpty()) item(span = StaggeredGridItemSpan.FullLine) {
                        val show = library?.series?.firstOrNull { current in it.videos && it.videos.size > 1 }?.name
                        SectionLabel(if (show != null) "Up next in $show · ${upNext.size}" else "Up next · ${upNext.size}")
                    }
                    items(upNext, key = { it.id }, contentType = { "video" }) { video ->
                        VideoTile(
                            video, progress[video.key], null, onClick = { onOpen(video) }, onLongClick = { menu.open(video) }, onMore = { menu.open(video) },
                            original = true,
                        )
                    }
                }
            }
            if (isWide()) Row(Modifier.fillMaxSize()) {
                picture(Modifier.weight(1.4f).fillMaxHeight().padding(start = side, end = side, bottom = 12.dp + LocalBarSpace.current))
                rest(Modifier.weight(1f), columnsFor(1), null)
            } else {
                // Upright videos would leave no room for the rest.
                val screen = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
                rest(Modifier.weight(1f), 2) { picture(Modifier.fillMaxWidth().heightIn(max = screen * 0.5f)) }
            }
        }
        // Down here, over the list, it covers none of the controls, however small the picture and wherever they are set to be.
        controller.notice?.let {
            Box(
                Modifier.align(Alignment.BottomEnd).fillMaxWidth(if (isWide()) 0.4f else 1f).padding(start = side, end = side, bottom = 12.dp + LocalBarSpace.current),
                Alignment.Center,
            ) { Pill(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Aether.Hover) }
        }
    }
}

/** Name, size and length of the video in the library that is playing. */
@Composable
private fun About(video: Video) {
    val context = LocalContext.current
    var details by remember { mutableStateOf(false) }
    if (details) DetailsSheet(video) { details = false }
    Row(Modifier.padding(top = 16.dp, bottom = 8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(video.name, color = Aether.Text, fontSize = AetherText.Title, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    if (video.width > 0) "${video.width} × ${video.height}" else null,
                    formatDuration(video.durationMs).takeIf { video.durationMs > 0 },
                    Formatter.formatShortFileSize(context, video.size),
                ).joinToString(" • "),
                color = Aether.Sub, fontSize = AetherText.Body,
            )
        }
        // Easy to touch, with the icon itself on the right edge.
        Box(Modifier.size(TouchSize).clickable(role = Role.Button) { details = true }, Alignment.TopEnd) {
            Icon(AppIcons.InfoLine, "Video details", tint = Aether.Sub, modifier = Modifier.size(iconSize(20)))
        }
    }
}

/** A stream or a file from elsewhere: all there is to say is its name and address. */
@Composable
private fun AboutLink(controller: PlaybackController) {
    Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(controller.title, color = Aether.Text, fontSize = AetherText.Title, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val address = controller.key
        if (address?.startsWith("http") == true) Text(address, color = Aether.Dim, fontSize = AetherText.Caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
                if (url.trim().startsWith("http://") && !isHomeAddress(url)) Text(
                    "This link is not encrypted: others on the network can see what you watch. Try https:// if the site has it.",
                    color = Aether.Danger, fontSize = AetherText.Caption, modifier = Modifier.padding(top = 8.dp),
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

/** Whether [url] stays in the house (192.168.1.20, nas, nas.local), where plain http is normal. */
internal fun isHomeAddress(url: String): Boolean {
    val host = url.trim().substringAfter("://").substringBefore('/').substringAfterLast('@').substringBefore(':').lowercase()
    return '.' !in host || host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home") ||
        Regex("""10\.\d+\.\d+\.\d+|192\.168\.\d+\.\d+|172\.(1[6-9]|2\d|3[01])\.\d+\.\d+|127\.\d+\.\d+\.\d+|169\.254\.\d+\.\d+""").matches(host)
}
