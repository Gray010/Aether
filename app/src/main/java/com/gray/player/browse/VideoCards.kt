package com.gray.player.browse

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.gray.player.Aether
import com.gray.player.iconSize
import com.gray.player.Settings
import com.gray.player.data.Folder
import com.gray.player.data.Progress
import com.gray.player.data.Video

val TileShape get() = RoundedCornerShape(Settings.cornerRadius.value.dp)
val CardShape get() = RoundedCornerShape((Settings.cornerRadius.value + 2).dp)

/** Clean 16:10 frame: no text on the picture, only a thin resume line. */
@Composable
fun Thumbnail(
    video: Video,
    progress: Progress?,
    modifier: Modifier = Modifier,
    radius: Dp = Settings.cornerRadius.value.dp,
    selected: Boolean? = null,
    original: Boolean = false,
) {
    val watched = progress?.watched == true
    val shape = RoundedCornerShape(radius)
    val fit = Settings.thumbFit.value == "Fit"
    Box(
        modifier
            .aspectRatio(Settings.thumbRatio(video.width, video.height, original))
            .clip(shape)
            .background(if (fit) Color.Black else Aether.Card)
            .border(if (selected == true) 2.dp else 1.dp, if (selected == true) Aether.Indigo else Aether.Border, shape),
    ) {
        // Fit shows the whole frame; the blurred copy behind fills the bars (blur needs Android 12+, else black).
        if (fit && Settings.thumbBackdrop.value == "Blur") {
            AsyncImage(
                model = Thumb(video.uri),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(18.dp).alpha(0.55f),
            )
        }
        AsyncImage(
            model = Thumb(video.uri),
            contentDescription = null,
            contentScale = if (fit) ContentScale.Fit else ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(if (watched && Settings.dimWatched.value) 0.3f else 1f),
        )
        if (Settings.showResumeBar.value && progress != null && !watched && progress.fraction > 0.01f) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.5.dp).background(Color.White.copy(alpha = 0.2f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress.fraction).background(Aether.Indigo))
            }
        }
        if (Settings.lengthBadge.value && video.durationMs > 0) {
            Text(
                formatDuration(video.durationMs), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
        if (selected != null) {
            Box(
                Modifier.align(Alignment.TopStart).padding(6.dp).size(22.dp).clip(CircleShape)
                    .background(if (selected) Aether.Indigo else Aether.Oled.copy(alpha = 0.5f))
                    .border(1.5.dp, if (selected) Aether.Indigo else Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Icon(Icons.Filled.Check, "Selected", tint = Aether.Oled, modifier = Modifier.size(15.dp))
            }
        }
    }
}

fun videoMeta(video: Video, progress: Progress?, sizeText: String): AnnotatedString = buildAnnotatedString {
    val isNew = progress == null && System.currentTimeMillis() - video.dateAdded < Settings.newDays.value * DateUtils.DAY_IN_MILLIS
    when {
        !Settings.showLabels.value -> Unit
        progress?.watched == true -> append("Watched • ")
        isNew -> withStyle(SpanStyle(color = Aether.Indigo)) { append("New • ") }
    }
    append(
        listOfNotNull(
            formatDuration(video.durationMs).takeIf { video.durationMs > 0 },
            video.quality,
            sizeText,
        ).joinToString(" • "),
    )
}

@Composable
private fun TitleAndMeta(title: String, meta: AnnotatedString, modifier: Modifier, maxLines: Int = 1, label: String? = null) {
    Column(modifier) {
        Text(
            title, color = Aether.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium,
            maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        )
        if (label != null) ParentLabel(label)
        Spacer(Modifier.height(2.dp))
        Text(meta, color = Aether.Sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The folder a folder lives in, shown under its name. */
@Composable
fun ParentLabel(parent: String) {
    Text("in $parent", color = Aether.Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun MoreButton(onClick: () -> Unit, label: String = "More") {
    IconButton(onClick = onClick, modifier = Modifier.size(maxOf(iconSize(30), 48.dp))) {
        Icon(Icons.Filled.MoreVert, label, tint = Aether.Sub, modifier = Modifier.size(iconSize(18)))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoTile(
    video: Video,
    progress: Progress?,
    selected: Boolean?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMore: () -> Unit,
    original: Boolean = false,
    location: String? = null,
) {
    val context = LocalContext.current
    val cards = Settings.galleryStyle.value == "Cards"
    val labels = Settings.labels.value
    val title = video.name.substringBeforeLast('.')
    Column(
        Modifier.clip(TileShape).then(if (cards) Modifier.background(Aether.Card) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box {
            Thumbnail(video, progress, Modifier.fillMaxWidth(), selected = selected, original = original)
            if (labels == "Overlay") {
                Text(
                    title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    maxLines = Settings.titleLines.value, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                        .padding(start = 8.dp, end = 48.dp, top = 14.dp, bottom = 8.dp),
                )
            }
            if (labels != "Below") {
                // No label row to hold ⋮, so it sits on the thumbnail's corner.
                Box(Modifier.align(Alignment.TopEnd).padding(4.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))) {
                    MoreButton(onMore, "More options for $title")
                }
            }
        }
        if (labels == "Below") {
            Row(Modifier.padding(start = if (cards) 10.dp else 2.dp, top = 8.dp, bottom = if (cards) 8.dp else 0.dp), verticalAlignment = Alignment.Top) {
                TitleAndMeta(
                    title,
                    videoMeta(video, progress, Formatter.formatShortFileSize(context, video.size)),
                    Modifier.weight(1f),
                    maxLines = Settings.titleLines.value,
                    label = location,
                )
                MoreButton(onMore, "More options for $title")
            }
        } else if (location != null) {
            Box(Modifier.padding(start = if (cards) 10.dp else 2.dp, top = 6.dp, bottom = if (cards) 8.dp else 0.dp)) { ParentLabel(location) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoRow(
    video: Video,
    progress: Progress?,
    selected: Boolean?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMore: () -> Unit,
    location: String? = null,
) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clip(CardShape).background(if (selected == true) Aether.Hover else Aether.Card)
            .border(1.dp, Aether.Border, CardShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumbnail(video, progress, Modifier.width(96.dp), radius = 10.dp, selected = selected)
        Spacer(Modifier.width(12.dp))
        TitleAndMeta(
            video.name.substringBeforeLast('.'),
            videoMeta(video, progress, Formatter.formatShortFileSize(context, video.size)),
            Modifier.weight(1f),
            maxLines = 2,
            label = location,
        )
        MoreButton(onMore, "More options for ${video.name}")
    }
}

/** Square tile with a coloured folder icon, so folders read as folders at a glance. */
@Composable
fun FolderIconBox(folder: Folder, size: Dp, iconSize: Dp, radius: Dp = 11.dp) {
    val shape = RoundedCornerShape(radius)
    Box(
        Modifier.size(size).clip(shape).background(Aether.Pill).border(1.dp, Aether.Border, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(AppIcons.Folder, null, tint = Aether.folderColor(folder.name), modifier = Modifier.size(iconSize))
    }
}

fun folderMeta(folder: Folder, sizeText: String, unwatched: Int, hidden: Boolean): AnnotatedString = buildAnnotatedString {
    append("${folder.videos.size} ${if (folder.videos.size == 1) "video" else "videos"} • $sizeText")
    if (unwatched > 0) append(" • $unwatched new")
    if (hidden) append(" • hidden")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderTile(folder: Folder, hidden: Boolean, unwatched: Int, onClick: () -> Unit, onMore: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier.clip(TileShape).combinedClickable(onClick = onClick, onLongClick = onMore).alpha(if (hidden) 0.45f else 1f),
    ) {
        FolderArt(folder)
        Row(Modifier.padding(start = 2.dp, top = 8.dp), verticalAlignment = Alignment.Top) {
            TitleAndMeta(
                folder.name,
                folderMeta(folder, Formatter.formatShortFileSize(context, folder.totalSize), unwatched, hidden),
                Modifier.weight(1f),
                label = if (Settings.showParent.value) folder.parent else null,
            )
            MoreButton(onMore, "More options for ${folder.name}")
        }
    }
}

/** A folder's picture, in the style picked in Settings: icon, cover, stack of covers, or a 2×2 mosaic. */
@Composable
private fun FolderArt(folder: Folder) {
    val style = Settings.folderStyle.value
    val tile = Modifier.fillMaxWidth().aspectRatio(Settings.folderRatio).clip(TileShape).background(Aether.Card)
        .border(1.dp, Aether.Border, TileShape)
    val badge = @Composable { m: Modifier ->
        Box(m.padding(6.dp).clip(RoundedCornerShape(7.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(5.dp)) {
            Icon(AppIcons.Folder, null, tint = Aether.folderColor(folder.name), modifier = Modifier.size(iconSize(16)))
        }
    }
    when (style) {
        "Cover", "Stack" -> Box {
            if (style == "Stack") {
                // Two cards peeking out behind the cover, like a stack of clips.
                Box(Modifier.fillMaxWidth().aspectRatio(Settings.folderRatio)) {
                    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth(0.84f).height(12.dp).clip(TileShape).background(Aether.Pill))
                    Box(Modifier.align(Alignment.TopCenter).padding(top = 5.dp).fillMaxWidth(0.92f).height(12.dp).clip(TileShape).background(Aether.Hover))
                }
            }
            Box(Modifier.padding(top = if (style == "Stack") 10.dp else 0.dp).then(tile)) {
                AsyncImage(Thumb(folder.latest.uri), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                badge(Modifier.align(Alignment.BottomStart))
            }
        }
        "Mosaic" -> Box(tile) {
            val four = folder.videos.sortedByDescending { it.dateAdded }.take(4)
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                four.chunked(2).forEach { pair ->
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        pair.forEach { v ->
                            AsyncImage(Thumb(v.uri), null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            badge(Modifier.align(Alignment.BottomStart))
        }
        else -> Box(tile, contentAlignment = Alignment.Center) {
            Icon(AppIcons.Folder, null, tint = Aether.folderColor(folder.name), modifier = Modifier.size(iconSize(38)))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderRow(folder: Folder, hidden: Boolean, unwatched: Int, onClick: () -> Unit, onMore: () -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clip(CardShape).background(Aether.Card).border(1.dp, Aether.Border, CardShape)
            .combinedClickable(onClick = onClick, onLongClick = onMore).alpha(if (hidden) 0.45f else 1f).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FolderIconBox(folder, iconSize(44), iconSize(24))
        Spacer(Modifier.width(12.dp))
        TitleAndMeta(
            folder.name,
            folderMeta(folder, Formatter.formatShortFileSize(context, folder.totalSize), unwatched, hidden),
            Modifier.weight(1f),
            label = if (Settings.showParent.value) folder.parent else null,
        )
        MoreButton(onMore, "More options for ${folder.name}")
    }
}
