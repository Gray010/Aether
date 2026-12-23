package com.gray.player.settings

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.gray.player.Aether
import com.gray.player.AetherNavBar
import com.gray.player.AetherText
import com.gray.player.Corners
import com.gray.player.Settings
import com.gray.player.Tab
import com.gray.player.browse.AppIcons
import com.gray.player.browse.Chip
import com.gray.player.browse.ChipRow
import com.gray.player.browse.FolderTile
import com.gray.player.browse.ScopeTabs
import com.gray.player.browse.ScreenHeader
import com.gray.player.browse.SearchField
import com.gray.player.browse.SectionHeader
import com.gray.player.browse.StorageMeter
import com.gray.player.browse.Thumbnail
import com.gray.player.browse.VideoRow
import com.gray.player.browse.VideoTile
import com.gray.player.browse.sections
import com.gray.player.data.Folder
import com.gray.player.data.Layout
import com.gray.player.data.Progress
import com.gray.player.data.Video
import com.gray.player.home.HomeData
import com.gray.player.home.continueSection
import com.gray.player.home.folderSection
import com.gray.player.home.recentSection
import com.gray.player.player.LookControls

/** What part of the app a knob changes; the preview pane draws that part live. */
enum class Preview { Tile, TilePart, TileWatched, Grid, Folder, Nav, Header, Chips, Storage, Accent, Scope, Search, Continue, Recent, Folders, Looks, Pages, Sheet, Display, Tree, Group, Sticky, Player }

/** The Files layout, so the grid preview follows the layout the Files tab is using. */
val LocalFilesLayout = compositionLocalOf { Layout.GRID }

/** A setting row: title and value, then the control under it, or beside it when [inline]. */
@Composable
fun SettingRow(title: String, value: String?, control: @Composable () -> Unit, inline: Boolean = false, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Inline rows keep the subtitle beside the switch, so the switch stays centred on both lines.
            Column(Modifier.weight(1f)) {
                Text(title, color = Aether.Text, fontSize = AetherText.Body, fontWeight = FontWeight.Medium)
                if (subtitle != null) Text(subtitle, color = Aether.Dim, fontSize = AetherText.Caption)
            }
            if (value != null) Text(value, color = Aether.Sub, fontSize = AetherText.Body, fontWeight = FontWeight.Medium)
            if (inline) control()
        }
        if (!inline) control()
    }
}

/** The one preview of the Settings screen: only to look at, so it takes no taps and TalkBack skips it. */
@Composable
internal fun PreviewPane(kind: Preview, modifier: Modifier) {
    val shape = Corners.Large
    Box(
        modifier.clip(shape).background(Aether.Oled).border(1.dp, Aether.BorderHi, shape).clearAndSetSemantics {}
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } },
        contentAlignment = Alignment.Center,
    ) { KnobPreview(kind) }
}

@Composable
fun KnobPreview(kind: Preview) {
    when (kind) {
        Preview.Tile -> Mini(170, 113) { Tile(SampleNew, null) }
        Preview.TilePart -> Mini(170, 113) { Tile(SampleOld, SamplePart) }
        Preview.TileWatched -> Mini(170, 113) { Tile(SampleOld, SampleDone) }
        Preview.Grid -> Mini(360, 240) { GridSample() }
        Preview.Folder -> Mini(170, 113) { FolderTile(SampleFolder, false, 2, onClick = {}) }
        Preview.Nav -> Mini(360, 100) { AetherNavBar(Tab.FILES, {}, WindowInsets(0, 0, 0, 0)) }
        Preview.Header -> Mini(360, 96) { ScreenHeader("Aether", AppIcons.Logo) }
        Preview.Chips -> Mini(240, 160) {
            Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("Folders", true, {}); Chip("All", false, {}) }
        }
        Preview.Storage -> Mini(300, 200) { StorageMeter(23, 8, Modifier.padding(top = 8.dp)) }
        Preview.Accent -> Mini(170, 113) { AccentSample() }
        Preview.Scope -> Mini(360, 240) {
            if (Settings.scopeStyle.value == "Tabs") ScopeTabs(listOf("Folders", "All", "Favorites", "Network"), 1) {} else ChipRow(listOf("Folders", "All", "Favorites", "Network"), 1, Modifier.padding(8.dp)) {}
        }
        Preview.Search -> Mini(360, 240) {
            Box(Modifier.padding(12.dp)) {
                if (Settings.searchStyle.value == "Icon") Icon(Icons.Filled.Search, null, tint = Aether.Text, modifier = Modifier.size(32.dp))
                else SearchField("", {})
            }
        }
        Preview.Continue -> Mini(360, 240) { HomeSample { continueSection(it) } }
        Preview.Recent -> Mini(360, 240) { HomeSample { recentSection(it) } }
        Preview.Folders -> Mini(360, 240) { HomeSample { folderSection(it) } }
        Preview.Looks -> Mini(360, 240) { LookPicker(Settings.look.value, onPick = {}) }
        Preview.Pages -> Mini(360, 240) { LazyColumn(Modifier.fillMaxSize(), userScrollEnabled = false) { if (Settings.settingsStyle.value == "Tiles") categoryTiles(categories.take(4)) {} else item { PagesSample() } } }
        Preview.Display -> {
            // The screen is already scaled by Display size, so draw the sample at the unscaled density and
            // give only its content the chosen scale: the window stays put and the content visibly grows or shrinks.
            val density = LocalDensity.current
            val base = density.density / Settings.uiScale.value
            CompositionLocalProvider(LocalDensity provides Density(base, density.fontScale)) {
                Mini(360, 240) {
                    CompositionLocalProvider(LocalDensity provides Density(base * Settings.uiScale.value, density.fontScale)) { GridSample() }
                }
            }
        }
        Preview.Tree -> Mini(240, 160) {
            Column(Modifier.padding(8.dp)) {
                listOf("Movies" to 0, "2024" to 1, "Trips" to 2, "Music videos" to 0).forEach { (name, level) ->
                    Row(Modifier.padding(start = (Settings.treeIndent.value * level).dp).heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Folder, null, tint = Aether.Sub, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(name, color = Aether.Text, fontSize = AetherText.Body)
                    }
                }
            }
        }
        Preview.Group -> Mini(360, 240) {
            val side = Settings.sideMargin.value.dp
            Column(Modifier.padding(horizontal = side)) {
                sections(Samples, Settings.groupBy.value).take(3).forEach { (title, list) ->
                    if (title.isNotEmpty()) SectionHeader(title)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        list.take(3).forEach { Thumbnail(it, null, Modifier.width(100.dp), ratio = 1.6f) }
                    }
                }
            }
        }
        Preview.Sticky -> Mini(360, 240) {
            val side = Settings.sideMargin.value.dp
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.padding(horizontal = side), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Samples.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { Thumbnail(it, null, Modifier.weight(1f), ratio = 1.6f) }
                        }
                    }
                }
                // Pinned: the title stays over the tiles that scroll past it.
                if (Settings.stickySections.value) SectionHeader(
                    "March 2026", Modifier.fillMaxWidth().background(Aether.Oled).padding(start = side),
                )
            }
        }
        Preview.Player -> Mini(480, 270) {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF3B4A6B), Color(0xFF8A5A44))))) {
                LookControls(
                    title = "Dune Part Two", playing = false, position = { 4_300_000 }, durationMs = 9_960_000, speed = 1f, muted = false, inline = false,
                    onBack = {}, onFullscreen = {}, onPlayPause = {}, onSkip = {}, onSeek = {}, onSeekEnd = {}, onMute = {}, onLock = {}, onMenu = {}, onBottomHeight = {},
                )
            }
        }
        Preview.Sheet -> Mini(170, 113) {
            Box(Modifier.padding(16.dp).fillMaxSize().clip(RoundedCornerShape(Settings.previewRadius.value.dp)).background(Aether.Card))
        }
    }
}

/** [content] laid out at [width]x[height] dp, then scaled to fill the pane. */
@Composable
private fun Mini(width: Int, height: Int, content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
        val scale = minOf(maxWidth / width.dp, maxHeight / height.dp, 1.4f)
        Box(Modifier.requiredSize(width.dp, height.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clipToBounds()) { content() }
    }
}

@Composable
private fun Tile(video: Video, progress: Progress?) {
    VideoTile(video, progress, null, onClick = {}, onMore = {}, modifier = Modifier.padding(5.dp), original = Settings.galleryStyle.value == "Masonry")
}

@Composable
private fun PagesSample() = Column {
    if (Settings.settingsStyle.value == "Grouped") {
        Section("Quick")
        Toggle("Hold for faster speed", null, Settings.gestureHold)
    }
    Section("Appearance")
    Swatches("Accent", Settings.accent)
}

@Composable
private fun GridSample() {
    val layout = LocalFilesLayout.current
    val side = Settings.sideMargin.value.dp
    if (layout == Layout.LIST || layout == Layout.TREE) {
        Column(Modifier.padding(horizontal = side), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Samples.take(3).forEach { VideoRow(it, null, null, onClick = {}, onLongClick = {}, onMore = {}) }
        }
        return
    }
    val columns = if (layout == Layout.BIG) 1 else Settings.gridColumns.value.let { if (it == 0) 2 else it }
    val masonry = Settings.galleryStyle.value == "Masonry"
    Column(Modifier.padding(horizontal = side), verticalArrangement = Arrangement.spacedBy(Settings.gapDown.value.dp)) {
        Samples.chunked(columns).take(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Settings.gapAcross.value.dp)) {
                row.forEach { VideoTile(it, null, null, onClick = {}, original = masonry, modifier = Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun AccentSample() {
    Column(Modifier.fillMaxSize().padding(12.dp).clip(RoundedCornerShape(Settings.cornerRadius.value.dp)).background(Aether.Card).padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Aether.Indigo), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Play, null, tint = Aether.Oled, modifier = Modifier.size(24.dp))
        }
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Aether.Hover)) {
            Box(Modifier.fillMaxSize().fillMaxWidth(0.6f).background(Aether.Indigo))
        }
    }
}

@Composable
private fun HomeSample(sections: androidx.compose.foundation.lazy.LazyListScope.(HomeData) -> Unit) {
    val data = HomeData(Samples, listOf(SampleFolder, SampleFolder2), listOf(SampleOld, SampleNew), mapOf(SampleOld.key to SamplePart, SampleNew.key to SamplePart), {}, {}, {}, {}, {})
    LazyColumn(Modifier.fillMaxSize(), userScrollEnabled = false) { sections(data) }
}

private val now = System.currentTimeMillis()

/** The newest videos on the phone, so the previews show real pictures; empty until the library has loaded. */
internal var previewVideos by mutableStateOf<List<Video>>(emptyList())

/** A made-up video with the look of the phone's own video number [id], when there is one. */
private fun sample(id: Long, name: String, width: Int, height: Int, ageDays: Int, folder: String = "Movies"): Video {
    val real = previewVideos.getOrNull(id.toInt() - 1)
    return Video(
        id, real?.uri ?: Uri.parse("content://aether/sample/$id"), real?.name ?: name, folder, folder, "Internal/$folder", 9_960_000L, 18_400_000_000L,
        real?.width ?: width, real?.height ?: height, now - ageDays * 86_400_000L,
    )
}

private val SampleNew get() = sample(1, "Dune Part Two", 3840, 1608, 0)
private val SampleOld get() = sample(2, "Interstellar", 1920, 1080, 30)
private val Samples get() = listOf(SampleNew, sample(3, "Screen recording", 1080, 1920, 0, "Camera"), SampleOld, sample(4, "Perfect Days", 1440, 1080, 20, "Camera"))
private val SampleFolder get() = Folder("movies", "Movies", "Movies", Samples)
private val SampleFolder2 get() = Folder("anime", "Frieren", "Anime/Frieren", Samples.take(2))
private val SamplePart = Progress(4_300_000, 9_960_000)
private val SampleDone = Progress(9_900_000, 9_960_000)
