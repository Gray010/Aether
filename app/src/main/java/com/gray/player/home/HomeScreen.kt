package com.gray.player.home

import androidx.activity.compose.ReportDrawn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.gray.player.Aether
import com.gray.player.LocalBarSpace
import com.gray.player.SectionLabel
import com.gray.player.Settings
import com.gray.player.iconSize
import android.text.format.Formatter
import androidx.compose.ui.platform.LocalContext
import com.gray.player.browse.AppIcons
import com.gray.player.browse.folderMeta
import com.gray.player.browse.CardShape
import com.gray.player.browse.Chip
import com.gray.player.browse.CollapsingHeader
import com.gray.player.browse.FolderRow
import com.gray.player.browse.FolderTile
import com.gray.player.browse.ScreenHeader
import com.gray.player.browse.fadesWhenPulled
import com.gray.player.browse.unpulled
import com.gray.player.browse.StorageMeter
import com.gray.player.browse.Thumb
import com.gray.player.browse.Thumbnail
import com.gray.player.browse.VideoTile
import com.gray.player.browse.toFolders
import com.gray.player.data.Folder
import com.gray.player.data.Progress
import com.gray.player.data.Store
import com.gray.player.data.Video
import com.gray.player.data.VideoRepository
import com.gray.player.titleFont
import com.gray.player.videoAccent

/** Landing tab: what you were watching, what's new, and the main folders; every part can be reshaped in Settings. */
@Composable
fun HomeScreen(
    repository: VideoRepository,
    store: Store,
    onOpen: (Video) -> Unit,
    onStartOver: (Video) -> Unit,
    onFolder: (String) -> Unit,
    onAllFolders: () -> Unit,
    onSeeAll: () -> Unit,
    onSearch: () -> Unit,
) {
    val videos by repository.videos.collectAsStateWithLifecycle()
    val progress by store.progress.collectAsStateWithLifecycle()
    val recent by store.recent.collectAsStateWithLifecycle()
    val hidden by store.hiddenFolders.collectAsStateWithLifecycle()

    val all = videos ?: run {
        Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = Aether.Indigo) }
        return
    }
    ReportDrawn() // logcat then shows "Fully drawn" with the time the library took to appear
    val visible = remember(all, hidden) { all.filter { it.folderId !in hidden } }
    val added = remember(visible) { visible.sortedByDescending { it.dateAdded }.take(12) }
    val spaces = remember(visible) { visible.toFolders().sortedByDescending { it.latest.dateAdded } }
    val lastPlayed = remember(all, recent, progress) {
        val byKey = all.associateBy { it.key }
        recent.mapNotNull { byKey[it] }.filter { progress[it.key]?.watched == false }.take(5)
    }

    val side = Settings.sideMargin.value.dp
    val continueMode = Settings.homeContinue.value
    val foldersMode = Settings.homeFolders.value
    val chipsHeader = Settings.homeHeader.value == "Chips"
    val dock = continueMode == "Dock" && lastPlayed.isNotEmpty()

    CollapsingHeader("Aether", header = {
        if (chipsHeader) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = side, vertical = Settings.headerTop.value.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Aether", Modifier.fadesWhenPulled(), color = Aether.Text, fontSize = 20.sp, fontFamily = titleFont, fontWeight = FontWeight.Bold)
                Chip("Latest", true, onClick = {})
                spaces.forEach { Chip(it.name, false, onClick = { onFolder(it.id) }) }
                SearchButton(onSearch)
            }
        } else ScreenHeader("Aether", AppIcons.Logo) { SearchButton(onSearch) }
    }) { top, _ ->
        val data = remember(added, spaces, lastPlayed, progress, onOpen, onStartOver, onFolder, onAllFolders, onSeeAll) {
            HomeData(added, spaces, lastPlayed, progress, onOpen, onStartOver, onFolder, onAllFolders, onSeeAll)
        }
        Box(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top, bottom = (if (dock) 104.dp else 26.dp) + LocalBarSpace.current)) {
                if (all.isEmpty()) {
                    item { Text("No videos on this phone yet", color = Aether.Sub, modifier = Modifier.padding(18.dp)) }
                }
                if (Settings.showStoragePill.value) item { StorageMeter(visible.size, spaces.size, Modifier.padding(bottom = 6.dp)) }
                if (foldersMode == "Chips" && !chipsHeader && spaces.isNotEmpty()) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = side),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) { spaces.forEach { Chip(it.name, false, onClick = { onFolder(it.id) }) } }
                    }
                }

                continueSection(data)
                if (foldersMode == "Spaces") folderSection(data)
                recentSection(data)
                if (foldersMode != "Spaces") folderSection(data)
            }
            val playing = lastPlayed.firstOrNull()
            if (dock && playing != null) Dock(playing, progress.getValue(playing.key), onResume = { onOpen(playing) }, Modifier.align(Alignment.BottomCenter).unpulled().padding(bottom = LocalBarSpace.current))
        }
    }
}

class HomeData(
    val added: List<Video>,
    val spaces: List<Folder>,
    val lastPlayed: List<Video>,
    val progress: Map<String, Progress>,
    val onOpen: (Video) -> Unit,
    val onStartOver: (Video) -> Unit,
    val onFolder: (String) -> Unit,
    val onAllFolders: () -> Unit,
    val onSeeAll: () -> Unit,
    /** New videos per folder id, counted once instead of each time a folder scrolls into view. */
    val unwatched: Map<String, Int> = spaces.associate { f -> f.id to f.videos.count { it.key !in progress } },
)

internal fun LazyListScope.continueSection(d: HomeData) = with(d) {
    val first = lastPlayed.firstOrNull()
    when (Settings.homeContinue.value) {
        "Hero" -> if (first != null) {
            item { Hero(first, progress.getValue(first.key), onResume = { onOpen(first) }, onStart = { onStartOver(first) }) }
            if (lastPlayed.size > 1) {
                item { Section("Also watching") }
                item { VideoRail(lastPlayed.drop(1), progress, onOpen, withFolder = true) }
            }
        }
        "Rail" -> if (first != null) {
            item { Section("Continue watching") }
            item { VideoRail(lastPlayed, progress, onOpen, withFolder = true) }
        }
        "List" -> if (first != null) {
            item { Section("Continue watching", "Resume last", onHint = { onOpen(first) }) }
            items(lastPlayed, key = { "last-${it.id}" }) { video -> ResumeRow(video, progress[video.key], onOpen) }
        }
    }
}

internal fun LazyListScope.recentSection(d: HomeData) = with(d) {
    val side = Settings.sideMargin.value.dp
    val recentMode = Settings.homeRecent.value
    if (added.isNotEmpty() && recentMode != "Off") {
        item { Section("Recently added", "See all", onHint = onSeeAll) }
        when (recentMode) {
            "Rail" -> item { VideoRail(added, progress, onOpen, withFolder = true) }
            "Grid" -> items(added.take(6).chunked(3)) { row -> SquareRow(row, progress, onOpen) }
            "Wall" -> item { Wall(added, progress, onOpen) }
            "Feed" -> items(added.take(5), key = { "feed-${it.id}" }) { video ->
                val shape = Settings.thumbAspect.value.takeIf { it != "Original" } ?: "16:9"
                VideoTile(
                    video, progress[video.key], null, onClick = { onOpen(video) }, location = video.folderName,
                    ratio = Settings.ratioOf(shape),
                    modifier = Modifier.padding(horizontal = side).padding(bottom = Settings.gapDown.value.dp),
                )
            }
        }
    }
}

internal fun LazyListScope.folderSection(d: HomeData) = with(d) {
    val side = Settings.sideMargin.value.dp
    val foldersMode = Settings.homeFolders.value
    if (spaces.isNotEmpty() && foldersMode in listOf("Spaces", "Covers", "Grid", "List")) {
        item { Section(if (foldersMode == "Spaces") "Spaces" else "Folders", "All ${spaces.size}", onHint = onAllFolders) }
        when (foldersMode) {
            "Spaces" -> items(spaces.take(6).chunked(2), key = { "spaces-${it.first().id}" }) { pair ->
                Row(Modifier.padding(horizontal = side).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { SpaceTile(it, unwatched[it.id] ?: 0, Modifier.weight(1f)) { onFolder(it.id) } }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            "Covers" -> item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = side),
                    horizontalArrangement = Arrangement.spacedBy(Settings.railGap.value.dp),
                ) {
                    items(spaces, key = { it.id }) { folder ->
                        FolderTile(folder, false, unwatched[folder.id] ?: 0, onClick = { onFolder(folder.id) }, modifier = Modifier.width((Settings.homeRailWidth.value * 0.7f).dp))
                    }
                }
            }
            "Grid" -> {
                val columns = Settings.folderColumns.value.coerceAtLeast(1)
                items(spaces.take(columns * 2).chunked(columns)) { row ->
                    Row(
                        Modifier.padding(horizontal = side).padding(bottom = Settings.gapDown.value.dp),
                        horizontalArrangement = Arrangement.spacedBy(Settings.gapAcross.value.dp),
                    ) {
                        row.forEach { folder ->
                            FolderTile(folder, false, unwatched[folder.id] ?: 0, onClick = { onFolder(folder.id) }, modifier = Modifier.weight(1f))
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            else -> items(spaces.take(5), key = { "space-${it.id}" }) { folder ->
                FolderRow(folder, false, unwatched[folder.id] ?: 0, onClick = { onFolder(folder.id) }, modifier = Modifier.padding(horizontal = side, vertical = 4.dp))
            }
        }
    }
}

/** A quick folder: coloured glyph, name and counts, small enough for six to fit above the recents. */
@Composable
private fun SpaceTile(folder: Folder, unwatched: Int, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 56.dp).clip(CardShape).background(Aether.Card).border(1.dp, Aether.Border, CardShape)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Folder, null, tint = Aether.folderColor(folder.name), modifier = Modifier.size(iconSize(22)))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(folder.name, color = Aether.Text, fontSize = Settings.nameSize.value.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(folderMeta(folder, Formatter.formatShortFileSize(LocalContext.current, folder.totalSize), unwatched, hidden = false), color = Aether.Dim, fontSize = Settings.metaSize.value.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SearchButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(maxOf(iconSize(32), 48.dp))) {
        Icon(Icons.Filled.Search, "Search videos", tint = Aether.Text, modifier = Modifier.size(iconSize(24)))
    }
}

private fun leftText(p: Progress): String {
    val minutes = ((p.durationMs - p.positionMs) / 60_000).toInt().coerceAtLeast(0)
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min left" else "$minutes min left"
}

@Composable
internal fun VideoRail(list: List<Video>, progress: Map<String, Progress>, onOpen: (Video) -> Unit, withFolder: Boolean) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = Settings.sideMargin.value.dp),
        horizontalArrangement = Arrangement.spacedBy(Settings.railGap.value.dp),
    ) {
        items(list, key = { it.id }) { video ->
            VideoTile(
                video, progress[video.key], null, onClick = { onOpen(video) }, location = if (withFolder) video.folderName else null,
                ratio = Settings.thumbRatio, modifier = Modifier.width(Settings.homeRailWidth.value.dp),
            )
        }
    }
}

@Composable
internal fun SquareRow(row: List<Video>, progress: Map<String, Progress>, onOpen: (Video) -> Unit) {
    Row(
        Modifier.padding(horizontal = Settings.sideMargin.value.dp).padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        row.forEach { video ->
            Thumbnail(
                video, progress[video.key],
                Modifier.weight(1f).clickable { onOpen(video) }.semantics { contentDescription = video.name },
                radius = minOf(Settings.cornerRadius.value, 8).dp, ratio = 1f,
            )
        }
        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** Two columns; each video goes under whichever column is shorter so far. */
@Composable
internal fun Wall(list: List<Video>, progress: Map<String, Progress>, onOpen: (Video) -> Unit) {
    val columns = remember(list) {
        val heights = FloatArray(2)
        List(2) { mutableListOf<Video>() }.also { cols ->
            list.forEach { v ->
                val c = if (heights[0] <= heights[1]) 0 else 1
                cols[c] += v
                heights[c] += 1f / Settings.thumbRatio(v.width, v.height, masonry = true)
            }
        }
    }
    val gap = Settings.gapAcross.value.dp
    Row(Modifier.padding(horizontal = Settings.sideMargin.value.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
        columns.forEach { col ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                col.forEach { video -> VideoTile(video, progress[video.key], null, onClick = { onOpen(video) }, original = true) }
            }
        }
    }
}

@Composable
internal fun Hero(video: Video, p: Progress, onResume: () -> Unit, onStart: () -> Unit) {
    val side = Settings.sideMargin.value.dp
    val shape = RoundedCornerShape(Settings.heroRadius.value.dp)
    val accent = videoAccent(video.uri)
    Box(
        Modifier.padding(horizontal = side).padding(top = 4.dp).fillMaxWidth().aspectRatio(Settings.ratioOf(Settings.heroAspect.value))
            .clip(shape).background(Aether.Card),
    ) {
        AsyncImage(Thumb(video.uri), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.2f to Color.Transparent, 0.65f to Color.Black.copy(alpha = 0.7f), 1f to Color.Black.copy(alpha = 0.94f))))
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text("Continue \u00B7 ${video.folderName}", color = Color.White.copy(alpha = 0.8f), fontSize = Settings.metaSize.value.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                video.name.substringBeforeLast('.'), color = Color.White, fontSize = Settings.heroTitleSize.value.sp, fontFamily = titleFont, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 4.dp),
            )
            Text(listOfNotNull(leftText(p), video.quality).joinToString(" \u00B7 "), color = Color.White.copy(alpha = 0.85f), fontSize = Settings.metaSize.value.sp)
            Box(Modifier.padding(top = 10.dp, bottom = 12.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.25f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(p.fraction).background(accent))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroButton("Resume", primary = true, Modifier.weight(1f), accent, onResume)
                HeroButton("Start over", primary = false, Modifier.weight(1f), accent, onStart)
            }
        }
    }
}

@Composable
internal fun HeroButton(label: String, primary: Boolean, modifier: Modifier = Modifier, accent: Color = Aether.Indigo, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(50))
            .background(if (primary) accent else Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (primary) {
            Icon(AppIcons.Play, null, tint = Aether.Oled, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = if (primary) Aether.Oled else Color.White, fontSize = 14.sp, fontWeight = if (primary) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
internal fun Dock(video: Video, p: Progress, onResume: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    val accent = videoAccent(video.uri)
    Row(
        modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp).shadow(12.dp, shape).clip(shape).background(Aether.Pill).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumbnail(video, null, Modifier.width(64.dp), radius = 8.dp, ratio = 1.6f)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Continue \u00B7 ${leftText(p)}", color = Aether.Sub, fontSize = Settings.metaSize.value.sp, maxLines = 1)
            Text(video.name.substringBeforeLast('.'), color = Aether.Text, fontSize = Settings.nameSize.value.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Aether.Hover)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(p.fraction).background(accent))
            }
        }
        Box(Modifier.size(48.dp).clip(CircleShape).background(accent).clickable(onClick = onResume), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Play, "Resume ${video.name}", tint = Aether.Oled, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
internal fun ResumeRow(video: Video, p: Progress?, onOpen: (Video) -> Unit) {
    val side = Settings.sideMargin.value.dp
    Row(
        Modifier.padding(horizontal = side).padding(bottom = 10.dp).fillMaxWidth().clip(CardShape)
            .background(Aether.Card).border(1.dp, Aether.Border, CardShape).clickable { onOpen(video) }.padding(Settings.cardPadding.value.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumbnail(video, null, Modifier.width(Settings.listThumbWidth.value.dp), radius = minOf(Settings.cornerRadius.value, 10).dp, ratio = 1.6f)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(video.name.substringBeforeLast('.'), color = Aether.Text, fontSize = Settings.nameSize.value.sp, fontWeight = FontWeight.Medium, maxLines = Settings.titleLines.value, overflow = TextOverflow.Ellipsis)
            if (p != null) {
                Text("${leftText(p)} \u00B7 ${video.folderName}", color = Aether.Dim, fontSize = Settings.metaSize.value.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.padding(top = 7.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Aether.Hover)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(p.fraction).background(Aether.Indigo))
                }
            }
        }
    }
}

@Composable
internal fun Section(label: String, hint: String? = null, onHint: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Settings.sideMargin.value.dp).padding(top = Settings.sectionSpacing.value.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionLabel(label, Modifier.weight(1f).padding(vertical = 10.dp))
        if (hint != null) Text(
            hint,
            color = if (onHint != null) Aether.Indigo else Aether.Dim,
            fontSize = Settings.metaSize.value.sp,
            modifier = if (onHint != null) Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onHint).padding(start = 8.dp).wrapContentHeight() else Modifier,
        )
    }
}
