package com.gray.player.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gray.player.Aether
import com.gray.player.AetherText
import com.gray.player.App
import com.gray.player.Corners
import com.gray.player.LocalAllFiles
import com.gray.player.LocalBarSpace
import com.gray.player.Look
import com.gray.player.Looks
import com.gray.player.SectionLabel
import com.gray.player.Settings
import com.gray.player.TouchSize
import com.gray.player.browse.AppIcons
import com.gray.player.browse.ChipRow
import com.gray.player.browse.CollapsingHeader
import com.gray.player.browse.ScreenHeader
import com.gray.player.browse.SeekBar
import com.gray.player.data.Layout
import com.gray.player.data.SortBy
import com.gray.player.data.Store
import com.gray.player.data.Video
import com.gray.player.data.canScanHidden
import com.gray.player.data.declares
import com.gray.player.data.hasAllFiles
import com.gray.player.iconSize
import com.gray.player.player.CueText
import com.gray.player.player.Decoder
import com.gray.player.player.EngineKind
import com.gray.player.player.PlayerLook
import com.gray.player.player.SubtitleStyle
import com.gray.player.titleFont
import kotlin.math.roundToInt

/** Every option in four sections, under (in landscape: beside) one preview that follows the row you last touched. */
@Composable
fun SettingsScreen(app: App, videos: List<Video>) {
    val store = app.store
    LaunchedEffect(videos) { previewVideos = videos.sortedByDescending { it.dateAdded }.take(4) }
    val context = LocalContext.current
    val layout by store.layout.collectAsStateWithLifecycle()
    val sort by store.sort.collectAsStateWithLifecycle()
    var confirmReset by remember { mutableStateOf(false) }

    var section by rememberSaveable { mutableIntStateOf(0) }
    // With "Tiles", a section is a set of tiles and [page] is the one that is open.
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = page != null) { page = null }
    val inSection = categories.filter { it.section == section }
    val open = inSection.firstOrNull { it.id == page }
    val tiles = Settings.settingsStyle.value == "Tiles" && open == null

    val start = if (open != null) open.preview else inSection.firstNotNullOfOrNull { it.preview }
    var preview by remember(section, page) { mutableStateOf(start) }
    val pane = @Composable { modifier: Modifier -> preview?.let { PreviewPane(it, modifier) } }
    val window = LocalWindowInfo.current.containerSize
    val wide = window.width > window.height
    val screenHeight = with(LocalDensity.current) { window.height.toDp() }

    fun LazyListScope.itemsOf(id: String) = when (id) {
        "playback" -> playbackItems()
        "about" -> aboutItems(app)
        "controls" -> controlsItems()
        "look" -> lookItems()
        "gestures" -> gestureItems(context)
        "subtitles" -> subtitleItems(app)
        "library" -> libraryItems(sort, store)
        "home" -> homeKnobs()
        "gallery" -> galleryItems(context, store, layout)
        "appearance" -> appearanceItems()
        "advanced" -> settingsScreenKnobs()
        else -> resetItems(context, store) { confirmReset = true }
    }

    CompositionLocalProvider(LocalFilesLayout provides layout, LocalPreviewFocus provides { preview = it }) {
        Row(Modifier.fillMaxSize()) {
            if (wide) pane(Modifier.weight(0.7f).fillMaxHeight().padding(start = 16.dp, top = 12.dp, bottom = 12.dp + LocalBarSpace.current))
            Box(Modifier.weight(1f)) {
                CollapsingHeader(
                    open?.title ?: "Settings",
                    key = section to page,
                    header = {
                        ScreenHeader(open?.title ?: "Settings", Icons.Filled.SettingsIcon, onBack = if (open != null) ({ page = null }) else null)
                    },
                    pinned = {
                        ChipRow(sectionNames, section, Modifier.padding(horizontal = 16.dp)) { section = it; page = null }
                        if (!wide) pane(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp).fillMaxWidth().height((screenHeight * 0.24f).coerceIn(150.dp, 260.dp)))
                        Spacer(Modifier.height(8.dp))
                    },
                ) { top, _ ->
                    val list = key(section, page) { rememberLazyListState() }
                    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(top = top, bottom = 32.dp + LocalBarSpace.current)) {
                        if (open != null) {
                            itemsOf(open.id)
                            return@LazyColumn
                        }
                        if (section == 0) lookSectionTop(store)
                        if (tiles) categoryTiles(inSection) { page = it }
                        else inSection.forEach { c ->
                            item { Section(c.title) }
                            itemsOf(c.id)
                        }
                    }
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset all settings?") },
            text = { Text("Favorites, hidden folders and watch progress are kept.") },
            confirmButton = { TextButton(onClick = { confirmReset = false; Settings.resetAll() }) { Text("Reset") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
            containerColor = Aether.Card,
        )
    }
}

private val sectionNames = listOf("Look", "Home", "Files", "Player")

/** One group of settings; [preview] is what the pane shows until a row is touched, null when there is nothing to draw. */
internal class Category(val id: String, val section: Int, val title: String, val summary: String, val icon: ImageVector, val preview: Preview? = null)

internal val categories = listOf(
    Category("appearance", 0, "Appearance", "Colours, fonts, sizes, headers, tab bar", AppIcons.Palette, Preview.Grid),
    Category("advanced", 0, "Settings screen", "How this screen is laid out", AppIcons.Tune, Preview.Pages),
    Category("reset", 0, "Reset", "Forget learned engines, restore defaults", AppIcons.Reset),
    Category("about", 0, "About and backup", "Version, updates, backup, source code", AppIcons.InfoLine),
    Category("home", 1, "Home", "Continue watching, recent, folders, rails", AppIcons.Home, Preview.Continue),
    Category("gallery", 2, "Gallery", "Layout, columns, gaps, names, folders, thumbnails", AppIcons.GridView, Preview.Grid),
    Category("library", 2, "Library", "Sorting, hidden folders, preview", AppIcons.Library, Preview.Grid),
    Category("look", 3, "Player look", "Presets, layout, buttons, title, seekbar, menus", AppIcons.Fullscreen, Preview.Player),
    Category("controls", 3, "Player controls", "Hide delay, skip, hold speed, Player tab sound", AppIcons.PlayCircle),
    Category("gestures", 3, "Gestures", "Swipes, double-tap, pinch, hold", AppIcons.Touch),
    Category("subtitles", 3, "Subtitles", "Automatic subtitles and size", AppIcons.Captions),
    Category("playback", 3, "Playback", "Engine, decoder, fallbacks, resume, quality", AppIcons.Speed),
)

private fun LazyListScope.lookSectionTop(store: Store) {
    item { Section("Look") }
    item { LookPicker(Settings.look.value) { Looks.apply(it, store) } }
    item {
        Text(
            if (Settings.look.value == "Custom") "Custom: your own mix. Pick a look to start over." else Looks.all.first { it.name == Settings.look.value }.blurb,
            color = Aether.Dim, fontSize = AetherText.Caption, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
    item { FineTuning() }
    if (Settings.settingsStyle.value == "Grouped") {
        item { Section("Quick") }
        item { ResumeChoice() }
        item { Toggle("Hold for faster speed", null, Settings.gestureHold) }
    }
}

@Composable
private fun ResumeChoice() = Choice("Part-watched videos", null, listOf("Ask" to "Ask", "Resume" to "Resume", "Start" to "Start over"), Settings.resumeMode)

internal fun LazyListScope.categoryTiles(list: List<Category>, onOpen: (String) -> Unit) = items(list.chunked(2)) { pair ->
    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        pair.forEach { c -> CategoryTile(c, Modifier.weight(1f)) { onOpen(c.id) } }
        if (pair.size == 1) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun CategoryTile(category: Category, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape((Settings.cornerRadius.value + 2).dp)
    Column(
        modifier.heightIn(min = 104.dp).clip(shape).background(Aether.Card).border(1.dp, Aether.Border, shape)
            .clickable(onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(category.icon, null, tint = Aether.Indigo, modifier = Modifier.size(iconSize(24)))
        Spacer(Modifier.height(12.dp))
        Label(category.title, category.summary)
    }
}

/** The six looks as Cards, Segmented buttons or Posters, as set in "Looks shown as"; the active one is marked. */
@Composable
internal fun LookPicker(active: String, onPick: (Look) -> Unit) {
    when (Settings.settingsPresets.value) {
        "Segmented" -> Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Looks.all.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().clip(CircleShape).border(1.dp, Aether.BorderHi, CircleShape)) {
                    row.forEach { look ->
                        val on = look.name == active
                        Box(
                            Modifier.weight(1f).heightIn(min = TouchSize).background(if (on) Aether.Pill else Color.Transparent)
                                .selectable(on, role = Role.RadioButton) { onPick(look) },
                            Alignment.Center,
                        ) { Text(look.name, color = if (on) Aether.Text else Aether.Sub, fontSize = AetherText.Body, fontWeight = FontWeight.Medium) }
                    }
                }
            }
        }
        "Posters" -> Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Looks.all.forEach { look ->
                val on = look.name == active
                val shape = RoundedCornerShape((Settings.cornerRadius.value + 2).dp)
                Box(
                    Modifier.width(200.dp).aspectRatio(3f / 4f).clip(shape).border(2.dp, if (on) Aether.Indigo else Color.Transparent, shape)
                        .selectable(on, role = Role.RadioButton) { onPick(look) },
                ) {
                    LookMini(look, Modifier.fillMaxSize())
                    Column(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f))))
                            .padding(start = 12.dp, end = 12.dp, top = 30.dp, bottom = 12.dp),
                    ) {
                        Text(look.name, color = Color.White, fontSize = AetherText.Title, fontFamily = titleFont, fontWeight = FontWeight.Bold)
                        Text(look.blurb, color = Color.White.copy(alpha = 0.85f), fontSize = AetherText.Caption)
                    }
                }
            }
        }
        else -> Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Looks.all.forEach { look ->
                val on = look.name == active
                val shape = RoundedCornerShape((Settings.cornerRadius.value + 2).dp)
                Column(
                    Modifier.width(132.dp).clip(shape).background(Aether.Card).border(1.5.dp, if (on) Aether.Indigo else Color.Transparent, shape)
                        .selectable(on, role = Role.RadioButton) { onPick(look) }.padding(8.dp),
                ) {
                    LookMini(look, Modifier.fillMaxWidth().height(116.dp))
                    Text(look.name, color = Aether.Text, fontSize = AetherText.Body, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
                    Text(look.blurb, color = Aether.Dim, fontSize = AetherText.Caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** A few grey blocks drawn the way the look lays out the Files tab. */
@Composable
private fun LookMini(look: Look, modifier: Modifier) {
    @Composable fun Block(m: Modifier) = Box(m.clip(Corners.Small).background(Color(0xFF2A2A33)))
    val masonry = look.layout == Layout.GRID && look.values["gallery_style"] == "Masonry"
    Column(modifier.clip(Corners.Small).background(Color(0xFF050506)).padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when {
            look.layout == Layout.LIST -> repeat(8) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Block(Modifier.width(24.dp).height(13.dp)); Block(Modifier.weight(1f).height(5.dp))
                }
            }
            masonry -> Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf(listOf(30, 18, 26, 34), listOf(20, 24, 28)).forEach { col ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) { col.forEach { Block(Modifier.fillMaxWidth().height(it.dp)) } }
                }
            }
            look.values["thumb_aspect"] == "2:3" -> repeat(2) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(3) { Block(Modifier.weight(1f).height(40.dp)) } }
            }
            look.layout == Layout.BIG -> {
                Block(Modifier.fillMaxWidth().height(44.dp)); Block(Modifier.fillMaxWidth(0.7f).height(5.dp))
                Block(Modifier.fillMaxWidth().height(44.dp)); Block(Modifier.fillMaxWidth(0.6f).height(5.dp))
            }
            else -> {
                Block(Modifier.fillMaxWidth().height(44.dp)); Block(Modifier.fillMaxWidth(0.6f).height(5.dp))
                repeat(2) { Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(2) { Block(Modifier.weight(1f).height(24.dp)) } } }
            }
        }
    }
}

private fun LazyListScope.playbackItems() {
        item {
            Choice(
                "Engine", "Auto picks per file; the others always use that engine",
                EngineKind.entries.map { it.name to it.label }, Settings.defaultEngine,
            )
        }
        if (Settings.defaultEngine.value != EngineKind.AUTO.name) {
            item { Choice("Decoder", null, Decoder.entries.map { it.name to it.label }, Settings.defaultDecoder) }
        }
        item { Toggle("Switch engine when a file fails", "Moves to mpv at the same spot", Settings.switchOnError) }
        item { Toggle("Switch when playback stutters", "Steps to a lighter decoder if frames keep dropping", Settings.switchOnStutter) }
        item { Toggle("Remember what works", "Per file and per file type", Settings.rememberEngine) }
        item { Toggle("Cool down when warm", "Uses the lightest decoder if the phone heats up", Settings.thermalBackoff) }
        item { ResumeChoice() }
        item { Toggle("Rotate to fit the video", null, Settings.autoRotate) }
        item { Toggle("Play in the background", "The sound goes on when you leave Aether or turn the screen off, with controls on the lock screen", Settings.backgroundPlay) }

        item { Section("Quality extras (use more battery)") }
        item { Toggle("High-quality scaling (mpv)", "Sharper upscaling; warmer phone", Settings.mpvHighQuality) }
        item { Toggle("Deband (mpv)", "Smooths colour banding in dark scenes", Settings.mpvDeband) }
}

private fun LazyListScope.controlsItems() {
        item { Toggle("Mute in the Player tab", "Full screen always starts with sound", Settings.mutePlayerTab) }
        item { IntSlider("Double-tap skip", Settings.skipSeconds, 5..60, step = 5) { "$it s" } }
        item { FloatSlider("Hold speed", Settings.holdSpeed, 1.25f..4f, step = 0.25f) { "${fmt(it)}×" } }
        item { FloatSlider("Hide controls after", Settings.controlsHideSeconds, 1.5f..10f, step = 0.5f) { "${fmt(it)} s" } }
}

private fun LazyListScope.lookItems() {
        item { ChoiceRaw("Start from", "Sets everything below; then change anything", PlayerLook.presets.map { it to it }, "", PlayerLook::apply, Preview.Player) }

        item { Section("Layout") }
        item { Choice("Play button", null, listOf("Left", "Center", "Right", "Middle").map { it to if (it == "Middle") "Centre of picture" else it }, Settings.playerPlayPos, Preview.Player) }
        item { Choice("Title", null, listOf("Top" to "Top", "Bottom" to "Above the line", "None" to "Hidden"), Settings.playerTitlePos, Preview.Player) }
        item { Choice("Speed, subtitles, mute, lock", null, listOf("Bottom" to "Bottom", "Top" to "Top", "Menu" to "In the ⋮ menu"), Settings.playerExtras, Preview.Player) }
        item { Choice("Time", null, listOf("Under" to "Under the line", "Beside" to "Beside it", "Combined" to "1:13 / 2:10", "None" to "Hidden"), Settings.playerTime, Preview.Player) }
        item { Choice("Menus", null, listOf("Card" to "Floating card", "Sheet" to "Bottom sheet", "Side" to "Side panel"), Settings.playerMenuStyle, Preview.Player) }
        item { Toggle("Skip buttons", "Double-tap the sides still skips", Settings.playerSkipButtons, Preview.Player) }
        fine { IntSlider("Edge margin", Settings.playerEdge, 4..40, preview = Preview.Player) { "$it dp" } }
        fine { IntSlider("Button spacing", Settings.playerGap, 0..32, step = 2, preview = Preview.Player) { "$it dp" } }

        item { Section("Buttons") }
        item { Choice("Style", null, listOf("Bare", "Solid", "Outline", "Tint").map { it to it }, Settings.playerButtonStyle, Preview.Player) }
        item { Choice("Shape", null, listOf("Circle", "Rounded", "Square").map { it to it }, Settings.playerButtonShape, Preview.Player) }
        item { Choice("Play button style", null, listOf("Pill" to "Accent pill", "Disc" to "Accent disc", "White" to "White disc", "Outline" to "Outlined", "Bare" to "Bare icon", "Match" to "Like the others"), Settings.playerPlayStyle, Preview.Player) }
        item { FloatSlider("Play button size", Settings.playerPlaySize, 0.7f..1.6f, step = 0.05f, preview = Preview.Player) { "${(it * 100).roundToInt()}%" } }
        item { FloatSlider("Button size", Settings.controlScale, 0.5f..1.6f, step = 0.05f, preview = Preview.Player) { "${(it * 100).roundToInt()}%" } }
        fine { FloatSlider("Icon size", Settings.playerIconScale, 0.8f..2.4f, step = 0.05f, preview = Preview.Player) { "${(it * 100).roundToInt()}%" } }

        item { Section("Title") }
        item { Choice("Alignment", null, listOf("Left", "Center").map { it to it }, Settings.playerTitleAlign, Preview.Player) }
        item { Toggle("Bold", null, Settings.playerTitleBold, Preview.Player) }
        item { IntSlider("Size", Settings.playerTitleSize, 12..32, preview = Preview.Player) { "$it sp" } }
        item { Choice("Under the title", null, listOf("Left" to "Time left", "Ends" to "Ends at", "Both" to "Both", "None" to "Nothing"), Settings.playerMeta, Preview.Player) }

        item { Section("Seekbar and colour") }
        item { Swatches("Player accent", Settings.playerAccent, Preview.Player) }
        item { Toggle("Accent seekbar", "Off: white", Settings.playerSeekAccent, Preview.Player) }
        item { Choice("Thumb", null, listOf("Circle", "Bar", "None").map { it to it }, Settings.playerThumb, Preview.Player) }
        fine { IntSlider("Thickness", Settings.seekThickness, 1..8, preview = Preview.Player) { "$it dp" } }
        fine { FloatSlider("Track opacity", Settings.playerTrack, 0f..0.6f, step = 0.05f, preview = Preview.Player) { "${(it * 100).roundToInt()}%" } }
        item { Choice("Shading", null, listOf("Both" to "Top and bottom", "Bottom" to "Bottom", "Dim" to "Dim all", "None" to "None"), Settings.playerScrim, Preview.Player) }
        fine { FloatSlider("Shading darkness", Settings.playerScrimStrength, 0f..1.6f, step = 0.05f, preview = Preview.Player) { "${(it * 100).roundToInt()}%" } }
}

private fun LazyListScope.gestureItems(context: android.content.Context) {
        item { Toggle("Brightness (swipe left side)", null, Settings.gestureBrightness) }
        item { Toggle("Volume (swipe right side)", null, Settings.gestureVolume) }
        item { Toggle("Seek (swipe sideways)", null, Settings.gestureSeek) }
        item { Toggle("Double-tap sides to skip", null, Settings.gestureDoubleTap) }
        item { Toggle("Pinch to zoom", null, Settings.gesturePinch) }
        item { Toggle("Hold for faster speed", null, Settings.gestureHold) }

        item { IntSlider("Fast swipe seeks", Settings.swipeSeekSeconds, 30..600, step = 30) { "$it s" } }
        item {
            Action("Show the gesture guide again", "The next time a video opens in full screen") {
                Settings.gesturesSeen.value = false
                Toast.makeText(context, "It will show with the next video", Toast.LENGTH_SHORT).show()
            }
        }
}

private fun LazyListScope.subtitleItems(app: App) {
        item { Toggle("Show subtitles automatically", "In your phone's language, or untagged ones", Settings.subtitlesOn) }
        item { FloatSlider("Subtitle size", Settings.subtitleScale, 0.6f..2f, step = 0.1f) { "${(it * 100).roundToInt()}%" } }
        item { Choice("Font", "Styled (ASS) subtitles keep their own", SubtitleStyle.fonts.keys.map { it to it }, Settings.subtitleFont) }
        item { Choice("Colour", null, SubtitleStyle.colors.keys.map { it to it }, Settings.subtitleColor) }
        item { IntSlider("Height above the bottom", Settings.subtitlePosition, 0..40, step = 2) { "$it%" } }
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(Corners.Medium).background(Color(0xFF2B3446)).height(120.dp)) { SubtitleSample() }
        }
        item { Section("Online") }
        item { Choice("Language to look for", null, subtitleLanguages, Settings.subtitleLanguage) }
        item { SubtitleKeyRow(app) }
}

/** The codes OpenSubtitles goes by. shortcut: the common ones; a longer list needs a search field. */
private val subtitleLanguages = listOf("en", "hi", "es", "fr", "de", "it", "pt-br", "ru", "ar", "tr", "ko", "ja", "zh-cn", "ta", "te", "ml", "bn", "mr")
    .map { it to java.util.Locale.forLanguageTag(it).getDisplayName(java.util.Locale.ENGLISH) }

@Composable
private fun SubtitleSample() = Box(Modifier.fillMaxSize()) { CueText("This is how subtitles look", 120.dp) }

private fun LazyListScope.libraryItems(sort: SortBy, store: Store) {
        item {
            ChoiceRaw(
                "Sort by", "Tap again to flip the order",
                listOf(SortBy.DATE to "Recent", SortBy.NAME to "Name", SortBy.SIZE to "Size", SortBy.LENGTH to "Length"),
                sort, store::setSort,
            )
        }
        item { Toggle("Show folders I hid", null, Settings.showHidden) }
        if (canScanHidden()) item { HiddenScanToggle() }
        item { Toggle("Show storage path", null, Settings.showPathBar) }
        item { Toggle("Tree opens fully expanded", null, Settings.treeExpanded, Preview.Tree) }
        item { Toggle("Play preview automatically", "In the long-press sheet, muted", Settings.previewAutoplay) }
}

private fun LazyListScope.resetItems(context: android.content.Context, store: Store, onResetAll: () -> Unit) {
        item {
            Action("Forget what Auto learned", "Engine picks per file and type, and failed decoders") {
                store.clearLearned()
                Toast.makeText(context, "Auto memory cleared", Toast.LENGTH_SHORT).show()
            }
        }
        item { Action("Reset all settings", "Back to the defaults", color = Aether.Danger) { onResetAll() } }
}

private fun LazyListScope.galleryItems(context: android.content.Context, store: Store, layout: Layout) {
    filesKnobs(store, layout)
    fine { IntSlider("Thumbnail size", Settings.tileMinWidth, 110..280, step = 10, preview = Preview.Grid) { "$it dp" } }
    item { Section("Video tiles") }
    tileKnobs()
    item { Section("Folders") }
    folderKnobs()
    item { Section("Thumbnails") }
    item { IntSlider("Frame from", Settings.thumbFrame, 0..90, step = 5, preview = Preview.Tile) { if (it == 0) "System pick" else "$it% in" } }
    item {
        Action("Rebuild thumbnails", "Clears Aether's thumbnail cache") {
            coil3.SingletonImageLoader.get(context).let { it.memoryCache?.clear(); it.diskCache?.clear() }
            Toast.makeText(context, "Thumbnails will reload", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun LazyListScope.appearanceItems() {
    lookKnobs()
    item { Section("Headers and spacing") }
    headerKnobs()
    item { Section("Tab bar") }
    tabKnobs()
}

@Composable
internal fun Section(title: String) {
    SectionLabel(title, Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 6.dp))
}

@Composable
internal fun Label(title: String, subtitle: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, color = Aether.Text, fontSize = AetherText.Body, fontWeight = FontWeight.Medium)
        if (subtitle != null) Text(subtitle, color = Aether.Dim, fontSize = AetherText.Caption)
    }
}

/** Tells the pane to show what a row changes. Call with a row's [Preview]; rows without one leave the pane alone. */
internal val LocalPreviewFocus = staticCompositionLocalOf<(Preview) -> Unit> { {} }

@Composable
private fun <T> showing(preview: Preview?, change: (T) -> Unit): (T) -> Unit {
    val focus = LocalPreviewFocus.current
    return { value -> preview?.let(focus); change(value) }
}

@Composable
internal fun Toggle(title: String, subtitle: String?, setting: Settings.Setting<Boolean>, preview: Preview? = null) {
    val set = showing<Boolean>(preview) { setting.value = it }
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { set(!setting.value) }, Alignment.CenterStart) {
        SettingRow(
            title, null, subtitle = subtitle, inline = true,
            control = {
                Switch(
                    checked = setting.value,
                    onCheckedChange = set,
                    colors = SwitchDefaults.colors(checkedTrackColor = Aether.Indigo, checkedThumbColor = Aether.Oled),
                )
            },
        )
    }
}

@Composable
internal fun Choice(title: String, subtitle: String?, options: List<Pair<String, String>>, setting: Settings.Setting<String>, preview: Preview? = null) =
    ChoiceRaw(title, subtitle, options, setting.value, { setting.value = it }, preview)

@Composable
internal fun <T> ChoiceRaw(title: String, subtitle: String?, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, preview: Preview? = null) {
    val pick = showing(preview, onSelect)
    SettingRow(title, null, subtitle = subtitle, control = {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, label) ->
                val on = value == selected
                Box(Modifier.heightIn(min = TouchSize).selectable(on, role = Role.RadioButton) { pick(value) }, Alignment.Center) {
                    Text(
                        label,
                        color = if (on) Aether.Text else Aether.Sub,
                        fontSize = AetherText.Body,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(Corners.Medium).background(if (on) Aether.Hover else Aether.Card)
                            .border(1.dp, if (on) Aether.Indigo else Color.Transparent, Corners.Medium)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
    })
}

@Composable
internal fun IntSlider(title: String, setting: Settings.Setting<Int>, range: IntRange, step: Int = 1, preview: Preview? = null, label: (Int) -> String) {
    SliderRow(title, label(setting.value), (setting.value - range.first).toFloat() / (range.last - range.first), preview) { f ->
        val raw = range.first + f * (range.last - range.first)
        setting.value = ((raw / step).roundToInt() * step).coerceIn(range.first, range.last)
    }
}

@Composable
internal fun FloatSlider(
    title: String,
    setting: Settings.Setting<Float>,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    preview: Preview? = null,
    label: (Float) -> String,
) {
    val span = range.endInclusive - range.start
    SliderRow(title, label(setting.value), (setting.value - range.start) / span, preview) { f ->
        val raw = range.start + f * span
        setting.value = ((raw / step).roundToInt() * step).coerceIn(range.start, range.endInclusive)
    }
}

@Composable
private fun SliderRow(title: String, valueLabel: String, fraction: Float, preview: Preview?, onChange: (Float) -> Unit) {
    val change = showing(preview, onChange)
    SettingRow(title, valueLabel, control = { SeekBar(fraction = fraction, onSeek = change, onSeekEnd = {}, name = title, valueText = valueLabel) })
}

@Composable
internal fun Swatches(title: String, setting: Settings.Setting<String>, preview: Preview? = null) {
    val pick = showing<String>(preview) { setting.value = it }
    SettingRow(title, setting.value, control = {
        // The 48 dp tap areas reach 8 dp past the circles; pull the row back so the first circle sits on the edge.
        Row(Modifier.offset(x = (-8).dp).horizontalScroll(rememberScrollState())) {
            Aether.choices.forEach { (name, color) ->
                val on = setting.value == name
                Box(Modifier.size(TouchSize).selectable(on, role = Role.RadioButton) { pick(name) }, Alignment.Center) {
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(color)
                            .border(if (on) 3.dp else 1.dp, if (on) Aether.Text else Aether.Border, CircleShape),
                    )
                }
            }
        }
    })
}

internal fun fmt(f: Float) = "%.2f".format(java.util.Locale.US, f).trimEnd('0').trimEnd('.')


@Composable
internal fun Action(title: String, subtitle: String, color: Color = Aether.Text, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, color = color, fontSize = AetherText.Body, fontWeight = FontWeight.Medium)
        Text(subtitle, color = Aether.Dim, fontSize = AetherText.Caption)
    }
}


/** Hidden (dot) and .nomedia folders aren't in Android's media index, so they need a file scan and All files access. */
@Composable
internal fun HiddenScanToggle() {
    val context = LocalContext.current
    if (!remember { context.declares(android.Manifest.permission.MANAGE_EXTERNAL_STORAGE) }) return // not in the Play Store build
    // Asked again each time Aether comes back, because the switch for it is in Android's settings.
    val allowed = LocalAllFiles.current
    Toggle(
        "Include hidden and .nomedia folders",
        if (Settings.scanHidden.value && !allowed) "Waiting for All files access: tap twice to open it again" else "Needs All files access; scans the phone's storage",
        Settings.scanHidden,
    )
    var before by remember { mutableStateOf(Settings.scanHidden.value) }
    LaunchedEffect(Settings.scanHidden.value) {
        val on = Settings.scanHidden.value
        if (on == before) return@LaunchedEffect
        before = on
        val app = context.applicationContext as App
        when {
            !on -> app.forgetHidden()
            hasAllFiles() -> app.repository.refresh()
            // Some phones have no page per app, only the list. Aether looks again on return.
            else -> runCatching { context.startActivity(allFiles(Uri.parse("package:${context.packageName}"))) }
                .recoverCatching { context.startActivity(allFiles(null)) }
                .onFailure { Toast.makeText(context, "This phone has no setting for All files access", Toast.LENGTH_LONG).show() }
        }
    }
}

private fun allFiles(app: Uri?) =
    if (app != null) Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, app)
    else Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
