package com.gray.player.browse

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.gray.player.AetherText
import com.gray.player.Condensed
import com.gray.player.Corners
import com.gray.player.Settings
import com.gray.player.TouchSize
import com.gray.player.data.Folder
import com.gray.player.data.Progress
import com.gray.player.data.Video
import com.gray.player.data.title
import com.gray.player.iconSize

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
    ratio: Float? = null,
    detailsShown: Boolean = false,
) {
    val watched = progress?.watched == true
    val shape = RoundedCornerShape(radius)
    val fit = Settings.thumbFit.value == "Fit"
    Box(
        modifier
            .aspectRatio(ratio ?: Settings.thumbRatio(video.width, video.height, original))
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
                modifier = Modifier.fillMaxSize().blur(Settings.thumbBlur.value.dp).alpha(0.55f),
            )
        }
        AsyncImage(
            model = Thumb(video.uri),
            contentDescription = null,
            contentScale = if (fit) ContentScale.Fit else ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(if (watched && Settings.dimWatched.value) Settings.dimAlpha.value else 1f),
        )
        if (Settings.showResumeBar.value && progress != null && !watched && progress.fraction > 0.01f) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(Settings.resumeBarHeight.value.dp).background(Color.White.copy(alpha = 0.2f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress.fraction).background(Aether.Indigo))
            }
        }
        if (showLengthBadge(Settings.lengthBadge.value, video.durationMs, detailsShown)) {
            Text(
                formatDuration(video.durationMs), color = Color.White, fontSize = AetherText.Caption, fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(Corners.Small)
                    .background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
        if (selected == null && Settings.newMarker.value == "Tag" && isNew(video, progress)) {
            Text(
                "NEW", color = Aether.Oled, fontSize = AetherText.Caption, fontFamily = Condensed, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(Corners.Small)
                    .background(Aether.Indigo).padding(horizontal = 6.dp, vertical = 3.dp),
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

/** The length goes on the thumbnail only when no details line (which already holds it) is drawn next to it. */
fun showLengthBadge(badgeOn: Boolean, durationMs: Long, detailsShown: Boolean) = badgeOn && durationMs > 0 && !detailsShown

/** Whether a tile's details line is drawn: "Hidden" names have none, and "None" details are empty. */
fun detailsLineShown(labels: String, details: String) = labels != "Hidden" && details != "None"

fun isNew(video: Video, progress: Progress?) =
    progress == null && System.currentTimeMillis() - video.dateAdded < Settings.newDays.value * DateUtils.DAY_IN_MILLIS

/** "New · 12:04 · 1.2 GB": what is shown after the marker follows the "Details" setting; [MetaLine] adds the resolution. */
fun videoMeta(video: Video, progress: Progress?, sizeText: String): AnnotatedString = buildAnnotatedString {
    val details = when (Settings.tileDetails.value) {
        "Full" -> listOfNotNull(formatDuration(video.durationMs).takeIf { video.durationMs > 0 }, sizeText)
        "Short" -> listOfNotNull(formatDuration(video.durationMs).takeIf { video.durationMs > 0 })
        else -> emptyList()
    }
    val showNew = Settings.newMarker.value == "Text" && isNew(video, progress)
    if (Settings.showLabels.value) when {
        progress?.watched == true -> append("Watched")
        showNew -> withStyle(SpanStyle(color = Aether.Indigo)) { append("New") }
    }
    if (length > 0 && details.isNotEmpty()) append(" \u00B7 ")
    append(details.joinToString(" \u00B7 "))
}

/** The details line with the resolution in a small outlined tag after it: 0:12 [4K]. */
@Composable
private fun MetaLine(meta: AnnotatedString, quality: String?, color: Color) {
    val size = Settings.metaSize.value.sp
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (meta.isNotEmpty()) Text(meta, color = color, fontSize = size, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (quality != null) Text(
            quality, color = color, fontSize = size, lineHeight = size, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false,
            modifier = Modifier.border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}

/** The resolution to show in the tag; "Details: None" hides it with the rest of the line. */
private fun tagOf(video: Video) = video.quality.takeIf { Settings.tileDetails.value != "None" }

@Composable
private fun TitleAndMeta(title: String, meta: AnnotatedString, modifier: Modifier, maxLines: Int = 1, label: String? = null, quality: String? = null) {
    Column(modifier) {
        Text(
            title, color = Aether.Text, fontSize = Settings.nameSize.value.sp, fontWeight = FontWeight.Medium,
            maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        )
        if (label != null) ParentLabel(label)
        if (meta.isNotEmpty() || quality != null) {
            Spacer(Modifier.height(2.dp))
            MetaLine(meta, quality, Aether.Sub)
        }
    }
}

/** The folder a folder lives in, shown under its name. */
@Composable
fun ParentLabel(parent: String) {
    Text("in $parent", color = Aether.Dim, fontSize = Settings.metaSize.value.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun MoreButton(onClick: () -> Unit, label: String = "More") {
    IconButton(onClick = onClick, modifier = Modifier.size(maxOf(iconSize(30), TouchSize))) {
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
    onLongClick: () -> Unit = {},
    onMore: (() -> Unit)? = null,
    original: Boolean = false,
    location: String? = null,
    ratio: Float? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cards = Settings.galleryStyle.value == "Cards"
    val labels = Settings.labels.value
    val title = video.title
    val inset = if (cards) Settings.cardPadding.value.dp else 2.dp
    Column(
        modifier.clip(TileShape).then(if (cards) Modifier.background(Aether.Card) else Modifier)
            .then(if (labels == "Hidden") Modifier.semantics { contentDescription = title } else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box {
            Thumbnail(video, progress, Modifier.fillMaxWidth(), selected = selected, original = original, ratio = ratio, detailsShown = detailsLineShown(labels, Settings.tileDetails.value))
            if (labels == "Overlay") {
                Column(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                        .padding(start = 8.dp, end = TouchSize, top = 14.dp, bottom = 8.dp),
                ) {
                    Text(
                        title, color = Color.White, fontSize = AetherText.Body, fontWeight = FontWeight.Medium,
                        maxLines = Settings.titleLines.value, overflow = TextOverflow.Ellipsis,
                    )
                    val meta = videoMeta(video, progress, Formatter.formatShortFileSize(context, video.size))
                    MetaLine(meta, tagOf(video), Color.White.copy(alpha = 0.85f))
                }
            }
            if (labels != "Below" && onMore != null) {
                // No label row to hold ⋮, so it sits on the thumbnail's corner.
                Box(Modifier.align(Alignment.TopEnd).padding(4.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))) {
                    MoreButton(onMore, "More options for $title")
                }
            }
        }
        if (labels == "Below") {
            Row(Modifier.padding(start = inset, top = 8.dp, bottom = if (cards) 8.dp else 0.dp), verticalAlignment = Alignment.Top) {
                TitleAndMeta(
                    title,
                    videoMeta(video, progress, Formatter.formatShortFileSize(context, video.size)),
                    Modifier.weight(1f),
                    maxLines = Settings.titleLines.value,
                    label = location,
                    quality = tagOf(video),
                )
                if (onMore != null) MoreButton(onMore, "More options for $title")
            }
        } else if (location != null) {
            Box(Modifier.padding(start = inset, top = 6.dp, bottom = if (cards) 8.dp else 0.dp)) { ParentLabel(location) }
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
            .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(Settings.cardPadding.value.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumbnail(video, progress, Modifier.width(Settings.listThumbWidth.value.dp), radius = minOf(Settings.cornerRadius.value, 10).dp, selected = selected, detailsShown = Settings.tileDetails.value != "None")
        Spacer(Modifier.width(12.dp))
        TitleAndMeta(
            video.title,
            videoMeta(video, progress, Formatter.formatShortFileSize(context, video.size)),
            Modifier.weight(1f),
            maxLines = Settings.titleLines.value,
            label = location,
            quality = tagOf(video),
        )
        MoreButton(onMore, "More options for ${video.name}")
    }
}

/** Square tile with a folder icon, in the accent colour when the folder has something [new]. */
@Composable
fun FolderIconBox(new: Boolean, size: Dp, iconSize: Dp, radius: Dp = 12.dp) {
    val shape = RoundedCornerShape(radius)
    Box(
        Modifier.size(size).clip(shape).background(Aether.Pill).border(1.dp, Aether.Border, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(AppIcons.Folder, null, tint = Aether.folderTint(new), modifier = Modifier.size(iconSize))
    }
}

fun folderMeta(folder: Folder, sizeText: String, unwatched: Int, hidden: Boolean): AnnotatedString = buildAnnotatedString {
    append("${folder.videos.size} ${if (folder.videos.size == 1) "video" else "videos"}")
    if (Settings.tileDetails.value == "Full") append(" \u00B7 $sizeText")
    if (unwatched > 0) append(" \u00B7 $unwatched new")
    if (hidden) append(" \u00B7 hidden")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderTile(
    folder: Folder,
    hidden: Boolean,
    unwatched: Int,
    onClick: () -> Unit,
    onMore: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(
        modifier.clip(TileShape).combinedClickable(onClick = onClick, onLongClick = onMore).alpha(if (hidden) 0.45f else 1f),
    ) {
        FolderArt(folder, new = unwatched > 0)
        Row(Modifier.padding(start = 2.dp, top = 8.dp), verticalAlignment = Alignment.Top) {
            TitleAndMeta(
                folder.name,
                folderMeta(folder, Formatter.formatShortFileSize(context, folder.totalSize), unwatched, hidden),
                Modifier.weight(1f),
                label = if (Settings.showParent.value) folder.parent else null,
            )
            if (onMore != null) MoreButton(onMore, "More options for ${folder.name}")
        }
    }
}

/** A folder's picture, in the style picked in Settings: icon, cover, stack of covers, or a 2×2 mosaic. */
@Composable
fun FolderArt(folder: Folder, new: Boolean) {
    val style = Settings.folderStyle.value
    val tile = Modifier.fillMaxWidth().aspectRatio(Settings.folderRatio).clip(TileShape).background(Aether.Card)
        .border(1.dp, Aether.Border, TileShape)
    val badge = @Composable { m: Modifier ->
        Box(m.padding(6.dp).clip(Corners.Small).background(Color.Black.copy(alpha = 0.55f)).padding(5.dp)) {
            Icon(AppIcons.Folder, null, tint = Aether.folderTint(new), modifier = Modifier.size(iconSize(Settings.folderBadge.value)))
        }
    }
    when (style) {
        "Cover", "Stack" -> Box {
            if (style == "Stack") {
                // Two cards peeking out behind the cover, like a stack of clips.
                Box(Modifier.fillMaxWidth().aspectRatio(Settings.folderRatio)) {
                    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth(0.84f).height(12.dp).clip(TileShape).background(Aether.Pill))
                    Box(Modifier.align(Alignment.TopCenter).padding(top = (Settings.stackPeek.value / 2).dp).fillMaxWidth(0.92f).height(12.dp).clip(TileShape).background(Aether.Hover))
                }
            }
            Box(Modifier.padding(top = if (style == "Stack") Settings.stackPeek.value.dp else 0.dp).then(tile)) {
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
            Icon(AppIcons.Folder, null, tint = Aether.folderTint(new), modifier = Modifier.size(iconSize(38)))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderRow(folder: Folder, hidden: Boolean, unwatched: Int, onClick: () -> Unit, onMore: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Row(
        modifier.fillMaxWidth().clip(CardShape).background(Aether.Card).border(1.dp, Aether.Border, CardShape)
            .combinedClickable(onClick = onClick, onLongClick = onMore).alpha(if (hidden) 0.45f else 1f).padding(Settings.cardPadding.value.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FolderIconBox(unwatched > 0, iconSize(44), iconSize(24))
        Spacer(Modifier.width(12.dp))
        TitleAndMeta(
            folder.name,
            folderMeta(folder, Formatter.formatShortFileSize(context, folder.totalSize), unwatched, hidden),
            Modifier.weight(1f),
            label = if (Settings.showParent.value) folder.parent else null,
        )
        if (onMore != null) MoreButton(onMore, "More options for ${folder.name}")
    }
}
