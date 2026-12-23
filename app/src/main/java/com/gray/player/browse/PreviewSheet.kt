package com.gray.player.browse

import android.view.TextureView
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import coil3.compose.AsyncImage
import com.gray.player.Aether
import com.gray.player.AetherText
import com.gray.player.Corners
import com.gray.player.Settings
import com.gray.player.TouchSize
import com.gray.player.data.Video
import com.gray.player.videoAccent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What the long-press sheet can do with its video. */
class SheetActions(
    val onPlay: () -> Unit,
    val onStartOver: () -> Unit,
    val onToggleFavorite: () -> Unit,
    val onToggleWatched: () -> Unit,
    val onShare: () -> Unit,
    val onRename: () -> Unit,
    val onMove: () -> Unit,
    /** null where several can't be chosen at once. */
    val onSelect: (() -> Unit)?,
    val onDelete: () -> Unit,
)

/** Long-press preview: a silent looping clip you can scrub, its name and a play button. Swiping up shows everything else. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewSheet(video: Video, favorite: Boolean, watched: Boolean, resumeMs: Long, actions: SheetActions, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val player = remember(video.uri) {
        // The next decoder when the best one is taken, by the player for example.
        ExoPlayer.Builder(context, DefaultRenderersFactory(context).setEnableDecoderFallback(true)).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            setSeekParameters(SeekParameters.EXACT)
            setMediaItem(MediaItem.fromUri(video.uri), video.durationMs / 5)
            prepare()
            playWhenReady = Settings.previewAutoplay.value
        }
    }
    var moving by remember(video.uri) { mutableStateOf(false) }
    // Keep the clip's real shape: MediaStore sizes can miss rotation, so trust the decoder once it reports.
    var ratio by remember(video.uri) {
        mutableFloatStateOf(if (video.width > 0 && video.height > 0) video.width.toFloat() / video.height else 16f / 9f)
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() { moving = true }
            override fun onPlayerError(error: PlaybackException) { moving = false } // the still picture stays
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    ratio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    val accent = videoAccent(video.uri)
    var fraction by remember { mutableFloatStateOf(0.2f) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(player) {
        while (true) {
            val d = player.duration
            if (!dragging && d > 0) fraction = player.currentPosition.toFloat() / d
            delay(200)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss, containerColor = Aether.Card, dragHandle = null,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        SheetBody(
            video, favorite, watched, resumeMs, accent, actions, positionMs = { player.currentPosition },
            picture = {
                // Landscape clips get a wide box, portrait ones a square: tall enough to see, short enough to keep the buttons on screen.
                val box = ratio.coerceIn(1f, 16f / 9f)
                val screen = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
                Box(
                    Modifier.widthIn(max = screen * 0.55f * box).fillMaxWidth().aspectRatio(box)
                        .clip(RoundedCornerShape(Settings.previewRadius.value.dp)).background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    AndroidView(
                        factory = { TextureView(it).also(player::setVideoTextureView) },
                        modifier = Modifier.aspectRatio(ratio, matchHeightConstraintsFirst = ratio < box),
                    )
                    if (!moving) AsyncImage(Thumb(video.uri), null, contentScale = ContentScale.Fit, modifier = Modifier.matchParentSize())
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(56.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)))))
                    SeekBar(
                        fraction = fraction,
                        onSeek = {
                            dragging = true
                            fraction = it
                            player.setScrubbingModeEnabled(true)
                            // The length comes from the file when MediaStore doesn't know it.
                            player.seekTo((it * player.duration.coerceAtLeast(video.durationMs)).toLong())
                        },
                        onSeekEnd = { dragging = false; player.setScrubbingModeEnabled(false) },
                        color = accent, height = TouchSize,
                        label = { formatDuration((it * player.duration.coerceAtLeast(video.durationMs)).toLong()) },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp),
                    )
                }
            },
        )
    }
}

/** Everything in the sheet around the [picture]; separate from the player so it can be drawn without one. */
@Composable
internal fun SheetBody(
    video: Video,
    favorite: Boolean,
    watched: Boolean,
    resumeMs: Long,
    accent: Color,
    actions: SheetActions,
    positionMs: () -> Long,
    state: StickyState = remember(video.uri) { StickyState() },
    picture: @Composable () -> Unit,
) {
    var details by remember(video.uri) { mutableStateOf(false) }
    // Details stay in place until the sheet has closed over them.
    LaunchedEffect(state.rest) {
        if (state.rest == Rest.Closed) {
            snapshotFlow { state.shown }.first { it <= 0f }
            details = false
        }
    }
    StickySheet(
        state,
        head = {
            Column(Modifier.padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val open = state.rest != Rest.Closed
                Box(
                    Modifier.fillMaxWidth().height(32.dp).clickable(
                        onClickLabel = if (open) "Show less" else "Show all actions", role = Role.Button,
                        interactionSource = null, indication = null,
                    ) { state.rest = if (open) Rest.Closed else Rest.Open },
                    Alignment.Center,
                ) { Box(Modifier.size(36.dp, 4.dp).clip(CircleShape).background(Aether.BorderHi)) }
                picture()
                Text(
                    video.name, color = Aether.Text, fontSize = AetherText.Title, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 14.dp, bottom = 10.dp),
                )
                // Equal ends keep Play exactly in the middle.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val expanded = details && open
                    val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
                    Row(
                        Modifier.width(76.dp).heightIn(min = TouchSize).clip(Corners.Medium)
                            .clickable(role = Role.Button) {
                                if (expanded) state.rest = Rest.Closed else { details = true; state.rest = Rest.Details }
                            }
                            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Details", color = Aether.Sub, fontSize = AetherText.Body, fontWeight = FontWeight.Medium, maxLines = 1)
                        Icon(AppIcons.DownLine, null, tint = Aether.Sub, modifier = Modifier.padding(start = 2.dp).size(18.dp).rotate(turn))
                    }
                    Row(
                        Modifier.weight(1f).heightIn(min = TouchSize).clip(CircleShape).background(accent)
                            .clickable(role = Role.Button, onClick = actions.onPlay).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AppIcons.Play, null, tint = Aether.Oled, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (resumeMs > 0) "Resume ${formatDuration(resumeMs)}" else "Play",
                            color = Aether.Oled, fontSize = AetherText.Body, fontWeight = FontWeight.Bold, maxLines = 1,
                        )
                    }
                    Box(Modifier.width(76.dp), Alignment.CenterEnd) {
                        // The icon itself, not its 48 dp tap area, ends on the 16 dp edge.
                        Box(Modifier.size(TouchSize).clip(Corners.Medium).clickable(role = Role.Button, onClick = actions.onDelete), Alignment.CenterEnd) {
                            Icon(AppIcons.TrashLine, "Delete", tint = Aether.Danger, modifier = Modifier.size(22.dp))
                        }
                    }
                }
                Spacer(Modifier.navigationBarsPadding().height(16.dp))
            }
        },
        below = {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Box(Modifier.onSizeChanged { state.details = it.height }) {
                    if (details) DetailsBlock(video, Modifier.padding(bottom = 16.dp))
                }
                ActionList(video, favorite, watched, accent, actions, positionMs)
                Spacer(Modifier.navigationBarsPadding().height(8.dp))
            }
        },
    )
}

@Composable
private fun ActionList(video: Video, favorite: Boolean, watched: Boolean, accent: Color, actions: SheetActions, positionMs: () -> Long) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QuickButton(AppIcons.AgainLine, "Start over", null, accent, Modifier.weight(1f), actions.onStartOver)
        QuickButton(AppIcons.HeartLine, "Favorite", favorite, accent, Modifier.weight(1f), actions.onToggleFavorite)
        QuickButton(AppIcons.CheckLine, "Watched", watched, accent, Modifier.weight(1f), actions.onToggleWatched)
    }
    Spacer(Modifier.height(4.dp))
    ActionRow(AppIcons.ShareLine, "Share", actions.onShare)
    ActionRow(AppIcons.FrameLine, "Save this frame as a photo") {
        val at = positionMs()
        scope.launch {
            val saved = saveFrame(context, video, at)
            Toast.makeText(context, if (saved) "Saved to Pictures/Aether" else "Couldn't read this frame", Toast.LENGTH_SHORT).show()
        }
    }
    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = Aether.BorderHi)
    ActionRow(AppIcons.PenLine, "Rename", actions.onRename)
    ActionRow(AppIcons.MoveLine, "Move to folder", actions.onMove)
    if (actions.onSelect != null) ActionRow(AppIcons.SelectLine, "Select", actions.onSelect)
}

/** A slim outlined button, 32 dp to look at and 48 dp to touch; [on] is null for a plain action, else it is a switch. */
@Composable
private fun QuickButton(icon: ImageVector, label: String, on: Boolean?, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    val shape = CircleShape
    val tint = if (on == true) accent else Aether.Text
    Box(
        modifier.heightIn(min = TouchSize)
            .then(if (on == null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.toggleable(on, role = Role.Switch) { onClick() }),
        Alignment.Center,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 32.dp).clip(shape).background(if (on == true) accent.copy(alpha = 0.17f) else Color.Transparent)
                .border(1.dp, if (on == true) accent.copy(alpha = 0.5f) else Aether.BorderHi, shape).padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, color = tint, fontSize = AetherText.Caption, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
private fun ActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = TouchSize).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Aether.Sub, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(16.dp))
        Text(label, color = Aether.Text, fontSize = AetherText.Body)
    }
}
