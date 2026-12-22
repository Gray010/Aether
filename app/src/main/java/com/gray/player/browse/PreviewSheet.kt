package com.gray.player.browse

import android.content.Intent
import android.view.TextureView
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import com.gray.player.Aether
import com.gray.player.Settings
import com.gray.player.data.Video
import kotlinx.coroutines.delay

/** Long-press preview: a silent looping clip plus a scrub bar, so you can check a video before opening it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewSheet(
    video: Video,
    favorite: Boolean,
    resumeMs: Long,
    onToggleFavorite: () -> Unit,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onSelect: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val player = remember(video.uri) {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            setSeekParameters(SeekParameters.EXACT)
            setMediaItem(MediaItem.fromUri(video.uri), video.durationMs / 5)
            prepare()
            playWhenReady = Settings.previewAutoplay.value
        }
    }
    // Keep the clip's real shape: MediaStore sizes can miss rotation, so trust the decoder once it reports.
    var ratio by remember(video.uri) {
        mutableFloatStateOf(if (video.width > 0 && video.height > 0) video.width.toFloat() / video.height else 16f / 9f)
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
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

    var fraction by remember { mutableFloatStateOf(0.2f) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(player) {
        while (true) {
            val d = player.duration
            if (!dragging && d > 0) fraction = player.currentPosition.toFloat() / d
            delay(200)
        }
    }

    // Opens at full height, so every action is on screen without scrolling the sheet first.
    ModalBottomSheet(
        onDismissRequest = onDismiss, containerColor = Aether.Card,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 8.dp).navigationBarsPadding()) {
            Row {
                Column(Modifier.weight(1f)) {
                    // Landscape clips get a wide box, portrait ones a square: tall enough to see, short enough to fit.
                    val box = ratio.coerceIn(1f, 16f / 9f)
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(box).clip(RoundedCornerShape(Settings.previewRadius.value.dp)).background(Color.Black),
                        contentAlignment = Alignment.Center,
                    ) {
                        AndroidView(
                            factory = { TextureView(it).also(player::setVideoTextureView) },
                            modifier = Modifier.aspectRatio(ratio, matchHeightConstraintsFirst = ratio < box),
                        )
                    }
                    SeekBar(
                        fraction = fraction,
                        onSeek = {
                            dragging = true
                            fraction = it
                            player.setScrubbingModeEnabled(true)
                            player.seekTo((it * video.durationMs).toLong())
                        },
                        onSeekEnd = { dragging = false; player.setScrubbingModeEnabled(false) },
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Row {
                        Text(formatDuration((fraction * video.durationMs).toLong()), style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.weight(1f))
                        Text(formatDuration(video.durationMs), style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(video.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(
                            video.quality,
                            if (video.width > 0) "${video.width}×${video.height}" else null,
                            video.folderPath.trimEnd('/').ifEmpty { null },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.width(68.dp)) {
                    SheetAction(if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, if (favorite) "Unfavorite" else "Favorite", onClick = onToggleFavorite)
                    SheetAction(Icons.Filled.Share, "Share") {
                        val send = Intent(Intent.ACTION_SEND).setType("video/*")
                            .putExtra(Intent.EXTRA_STREAM, video.uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        context.startActivity(Intent.createChooser(send, null))
                    }
                    SheetAction(Icons.Filled.CheckCircle, "Select", onClick = onSelect)
                    SheetAction(Icons.Filled.Edit, "Rename", onClick = onRename)
                    SheetAction(Icons.Filled.Delete, "Delete", color = Aether.Danger, onClick = onDelete)
                }
            }
            Button(
                onClick = onPlay,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 16.dp, end = 8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Aether.Indigo, contentColor = Aether.Oled),
            ) {
                Icon(Icons.Filled.PlayArrow, null)
                Spacer(Modifier.width(6.dp))
                Text(if (resumeMs > 0) "Resume ${formatDuration(resumeMs)}" else "Play")
            }
        }
    }
}

/** One action in the column beside the preview: icon over its name. */
@Composable
private fun SheetAction(icon: ImageVector, label: String, color: Color = Aether.Text, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
        Text(label, color = color, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
    }
}
