package com.gray.player.settings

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gray.player.Aether
import com.gray.player.Look
import com.gray.player.Looks
import com.gray.player.SectionLabel
import com.gray.player.Settings
import com.gray.player.browse.AppIcons
import com.gray.player.browse.CollapsingHeader
import com.gray.player.browse.ScreenHeader
import com.gray.player.browse.SeekBar
import com.gray.player.data.Layout
import com.gray.player.data.SortBy
import com.gray.player.data.Store
import com.gray.player.iconSize
import com.gray.player.player.Decoder
import com.gray.player.player.EngineKind
import com.gray.player.player.PlayerLook
import com.gray.player.titleFont
import kotlin.math.roundToInt

/** Every option in one place. Changes apply at once and are saved. */
@Composable
fun SettingsScreen(store: Store) {
    val context = LocalContext.current
    val layout by store.layout.collectAsStateWithLifecycle()
    val sort by store.sort.collectAsStateWithLifecycle()
    var confirmReset by remember { mutableStateOf(false) }

    var page by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = page != null) { page = null }
    val current = categories.firstOrNull { it.id == page }

    CollapsingHeader(header = {
        if (current == null) ScreenHeader("Settings", Icons.Filled.SettingsIcon)
        else ScreenHeader(current.title, Icons.Filled.SettingsIcon, onBack = { page = null })
    }) { top, _ ->
    CompositionLocalProvider(LocalFilesLayout provides layout) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top, bottom = 32.dp)) {
        when (page) {
            "playback" -> playbackItems()
            "controls" -> controlsItems()
            "look" -> lookItems()
            "gestures" -> gestureItems()
            "subtitles" -> subtitleItems()
            "library" -> libraryItems(store, layout, sort)
            "home" -> homeKnobs()
            "gallery" -> galleryItems(context, store, layout)
            "appearance" -> appearanceItems()
            "advanced" -> advancedItems(store, layout)
            "reset" -> resetItems(context, store) { confirmReset = true }
            else -> {
                item { Section("Look") }
                item { LookPicker(Settings.look.value) { Looks.apply(it, store) } }
                item {
                    Text(
                        if (Settings.look.value == "Custom") "Custom: your own mix. Pick a look to start over." else Looks.all.first { it.name == Settings.look.value }.blurb,
                        color = Aether.Dim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                    )
                }
                if (Settings.settingsStyle.value == "Grouped") {
                    item { Section("Quick") }
                    item { Choice("Part-watched videos", null, listOf("Ask" to "Ask", "Resume" to "Resume", "Start" to "Start over"), Settings.resumeMode) }
                    item { Toggle("Hold for faster speed", null, Settings.gestureHold) }
                    item { Section("All settings") }
                }
                pageItems(categories) { page = it }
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

internal class Category(val id: String, val title: String, val summary: String, val icon: ImageVector)

internal val categories = listOf(
    Category("playback", "Playback", "Engine, decoder, fallbacks, resume, quality", AppIcons.Speed),
    Category("controls", "Player controls", "Hide delay, skip, hold speed, Player tab sound", AppIcons.PlayCircle),
    Category("look", "Player look", "Presets, layout, buttons, title, seekbar, menus", AppIcons.Fullscreen),
    Category("gestures", "Gestures", "Swipes, double-tap, pinch, hold", AppIcons.Touch),
    Category("subtitles", "Subtitles", "Automatic subtitles and size", AppIcons.Captions),
    Category("library", "Library", "Start tab, files view, labels, hidden folders", AppIcons.Library),
    Category("home", "Home", "Continue watching, recent, folders, rails", AppIcons.Home),
    Category("gallery", "Gallery", "Layout, columns, gaps, names, folders, thumbnails", AppIcons.GridView),
    Category("appearance", "Appearance", "Colours, fonts, headers, tab bar, sizes", AppIcons.Palette),
    Category("advanced", "Advanced", "Every knob, with a preview", AppIcons.Tune),
    Category("reset", "Reset", "Forget learned engines, restore defaults", AppIcons.Reset),
)

/** The settings pages as a list, 2-column tiles, or the same list under a "Quick" group, as set in "Pages shown as". */
internal fun LazyListScope.pageItems(list: List<Category>, onOpen: (String) -> Unit) {
    if (Settings.settingsStyle.value == "Tiles") {
        items(list.chunked(2)) { pair ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { c -> CategoryTile(c, Modifier.weight(1f)) { onOpen(c.id) } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    } else items(list) { c -> CategoryRow(c) { onOpen(c.id) } }
}

@Composable
private fun CategoryRow(category: Category, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(Settings.cornerRadius.value.coerceAtMost(12).dp)).background(Aether.Pill), Alignment.Center) {
            Icon(category.icon, null, tint = Aether.Sub, modifier = Modifier.size(iconSize(22)))
        }
        Spacer(Modifier.width(16.dp))
        Label(category.title, category.summary, Modifier.weight(1f))
        Icon(AppIcons.ChevronRight, null, tint = Aether.Dim, modifier = Modifier.size(iconSize(20)))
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
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).border(1.dp, Aether.BorderHi, RoundedCornerShape(24.dp))) {
                    row.forEach { look ->
                        val on = look.name == active
                        Box(
                            Modifier.weight(1f).heightIn(min = 48.dp).background(if (on) Aether.Pill else Color.Transparent)
                                .selectable(on, role = Role.RadioButton) { onPick(look) },
                            Alignment.Center,
                        ) { Text(look.name, color = if (on) Aether.Text else Aether.Sub, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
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
                        Text(look.name, color = Color.White, fontSize = 17.sp, fontFamily = titleFont, fontWeight = FontWeight.Bold)
                        Text(look.blurb, color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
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
                    LookMini(look, Modifier.fillMaxWidth().height(118.dp))
                    Text(look.name, color = Aether.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
                    Text(look.blurb, color = Aether.Dim, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** A few grey blocks drawn the way the look lays out the Files tab. */
@Composable
private fun LookMini(look: Look, modifier: Modifier) {
    @Composable fun Block(m: Modifier) = Box(m.clip(RoundedCornerShape(3.dp)).background(Color(0xFF2A2A33)))
    val masonry = look.layout == Layout.GRID && look.values["gallery_style"] == "Masonry"
    Column(modifier.clip(RoundedCornerShape(9.dp)).background(Color(0xFF050506)).padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
        item { Choice("Part-watched videos", null, listOf("Ask" to "Ask", "Resume" to "Resume", "Start" to "Start over"), Settings.resumeMode) }
        item { Toggle("Rotate to fit the video", null, Settings.autoRotate) }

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
        item { ChoiceRaw("Start from", "Sets everything below; then change anything", PlayerLook.presets.map { it to it }, "", PlayerLook::apply) }

        item { Section("Layout") }
        item { Choice("Play button", null, listOf("Left", "Center", "Right", "Middle").map { it to if (it == "Middle") "Centre of picture" else it }, Settings.playerPlayPos) }
        item { Choice("Title", null, listOf("Top" to "Top", "Bottom" to "Above the line", "None" to "Hidden"), Settings.playerTitlePos) }
        item { Choice("Speed, subtitles, mute, lock", null, listOf("Bottom" to "Bottom", "Top" to "Top", "Menu" to "In the ⋮ menu"), Settings.playerExtras) }
        item { Choice("Time", null, listOf("Under" to "Under the line", "Beside" to "Beside it", "Combined" to "1:13 / 2:10", "None" to "Hidden"), Settings.playerTime) }
        item { Choice("Menus", null, listOf("Card" to "Floating card", "Sheet" to "Bottom sheet", "Side" to "Side panel"), Settings.playerMenuStyle) }
        item { Toggle("Skip buttons", "Double-tap the sides still skips", Settings.playerSkipButtons) }
        item { IntSlider("Edge margin", Settings.playerEdge, 4..40) { "$it dp" } }
        item { IntSlider("Button spacing", Settings.playerGap, 0..32, step = 2) { "$it dp" } }

        item { Section("Buttons") }
        item { Choice("Style", null, listOf("Bare", "Solid", "Outline", "Tint").map { it to it }, Settings.playerButtonStyle) }
        item { Choice("Shape", null, listOf("Circle", "Rounded", "Square").map { it to it }, Settings.playerButtonShape) }
        item { Choice("Play button style", null, listOf("Pill" to "Accent pill", "Disc" to "Accent disc", "White" to "White disc", "Outline" to "Outlined", "Bare" to "Bare icon", "Match" to "Like the others"), Settings.playerPlayStyle) }
        item { FloatSlider("Play button size", Settings.playerPlaySize, 0.7f..1.6f, step = 0.05f) { "${(it * 100).roundToInt()}%" } }
        item { FloatSlider("Button size", Settings.controlScale, 0.5f..1.6f, step = 0.05f) { "${(it * 100).roundToInt()}%" } }
        item { FloatSlider("Icon size", Settings.playerIconScale, 0.8f..2.4f, step = 0.05f) { "${(it * 100).roundToInt()}%" } }

        item { Section("Title") }
        item { Choice("Alignment", null, listOf("Left", "Center").map { it to it }, Settings.playerTitleAlign) }
        item { Choice("Font", null, listOf("Roboto", "Condensed", "Slab").map { it to it }, Settings.playerTitleFont) }
        item { Toggle("Bold", null, Settings.playerTitleBold) }
        item { IntSlider("Size", Settings.playerTitleSize, 12..32) { "$it sp" } }
        item { Choice("Under the title", null, listOf("Left" to "Time left", "Ends" to "Ends at", "Both" to "Both", "None" to "Nothing"), Settings.playerMeta) }

        item { Section("Seekbar and colour") }
        item { Swatches("Player accent", Settings.playerAccent) }
        item { Toggle("Accent seekbar", "Off: white", Settings.playerSeekAccent) }
        item { Choice("Thumb", null, listOf("Circle", "Bar", "None").map { it to it }, Settings.playerThumb) }
        item { IntSlider("Thickness", Settings.seekThickness, 1..8) { "$it dp" } }
        item { FloatSlider("Track opacity", Settings.playerTrack, 0f..0.6f, step = 0.05f) { "${(it * 100).roundToInt()}%" } }
        item { Choice("Shading", null, listOf("Both" to "Top and bottom", "Bottom" to "Bottom", "Dim" to "Dim all", "None" to "None"), Settings.playerScrim) }
        item { FloatSlider("Shading darkness", Settings.playerScrimStrength, 0f..1.6f, step = 0.05f) { "${(it * 100).roundToInt()}%" } }
}

private fun LazyListScope.gestureItems() {
        item { Toggle("Brightness (swipe left side)", null, Settings.gestureBrightness) }
        item { Toggle("Volume (swipe right side)", null, Settings.gestureVolume) }
        item { Toggle("Seek (swipe sideways)", null, Settings.gestureSeek) }
        item { Toggle("Double-tap sides to skip", null, Settings.gestureDoubleTap) }
        item { Toggle("Pinch to zoom", null, Settings.gesturePinch) }
        item { Toggle("Hold for faster speed", null, Settings.gestureHold) }

        item { IntSlider("Full swipe seeks", Settings.swipeSeekSeconds, 30..600, step = 30) { "$it s" } }
}

private fun LazyListScope.subtitleItems() {
        item { Toggle("Show subtitles automatically", "In your phone's language, or untagged ones", Settings.subtitlesOn) }
        item { FloatSlider("Subtitle size", Settings.subtitleScale, 0.6f..2f, step = 0.1f) { "${(it * 100).roundToInt()}%" } }
}

private fun LazyListScope.libraryItems(store: Store, layout: Layout, sort: SortBy) {
        item { Choice("Open on", null, listOf("HOME" to "Home", "FILES" to "Files", "PLAYER" to "Player"), Settings.startTab) }
        item {
            ChoiceRaw(
                "Files view", null,
                listOf(Layout.GRID to "Grid", Layout.LIST to "List", Layout.BIG to "Big", Layout.TREE to "Tree"),
                layout, store::setLayout,
            )
        }
        item {
            ChoiceRaw(
                "Sort by", "Tap again to flip the order",
                listOf(SortBy.DATE to "Recent", SortBy.NAME to "Name", SortBy.SIZE to "Size", SortBy.LENGTH to "Length"),
                sort, store::setSort,
            )
        }
        item { IntSlider("Thumbnail size", Settings.tileMinWidth, 110..280, step = 10) { "$it dp" } }

        item { Toggle("Show New / Watched labels", null, Settings.showLabels) }
        item { IntSlider("\"New\" for", Settings.newDays, 1..30) { "$it days" } }
        item { Toggle("Show resume bars", null, Settings.showResumeBar) }
        item { Toggle("Dim watched videos", null, Settings.dimWatched) }
        item { Toggle("Show folders I hid", null, Settings.showHidden) }
        item { HiddenScanToggle() }
        item { Toggle("Tree opens fully expanded", null, Settings.treeExpanded) }
        item { Toggle("Play preview automatically", "In the ⋮ preview sheet, muted", Settings.previewAutoplay) }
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
    tileKnobs()
    folderKnobs()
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
    item { Swatches("Play button and highlights", Settings.highlight, Preview.Accent) }
    item { IntSlider("Seekbar thickness", Settings.seekThickness, 2..8) { "$it dp" } }
    item { Toggle("Show storage path", null, Settings.showPathBar) }
    headerKnobs()
    tabKnobs()
}

private fun LazyListScope.advancedItems(store: Store, layout: Layout) {
    item {
        Text(
            "Every knob that shapes the screens, with a small live preview. Changing one makes the look Custom (now: ${Settings.look.value}).",
            color = Aether.Dim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
        )
    }
    item { Section("Look") }
    lookKnobs()
    item { Section("Headers and spacing") }
    headerKnobs()
    item { Section("Tab bar") }
    tabKnobs()
    item { Section("Home") }
    homeKnobs()
    item { Section("Files") }
    filesKnobs(store, layout)
    item { Section("Video tiles") }
    tileKnobs()
    item { Section("Folders") }
    folderKnobs()
    item { Section("Settings screen") }
    settingsScreenKnobs()
}


@Composable
internal fun Section(title: String) {
    SectionLabel(title, Modifier.padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 6.dp))
}

@Composable
internal fun Label(title: String, subtitle: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, color = Aether.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        if (subtitle != null) Text(subtitle, color = Aether.Dim, fontSize = 12.sp)
    }
}

private fun Preview?.draw(): (@Composable () -> Unit)? = this?.let { kind -> { KnobPreview(kind) } }

@Composable
internal fun Toggle(title: String, subtitle: String?, setting: Settings.Setting<Boolean>, preview: Preview? = null) {
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { setting.value = !setting.value }, Alignment.CenterStart) {
        PreviewRow(
            title, null, subtitle = subtitle, inline = true, preview = preview.draw(),
            control = {
                Switch(
                    checked = setting.value,
                    onCheckedChange = { setting.value = it },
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
    PreviewRow(title, null, subtitle = subtitle, preview = preview.draw(), control = {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, label) ->
                val on = value == selected
                Box(Modifier.heightIn(min = 48.dp).selectable(on, role = Role.RadioButton) { onSelect(value) }, Alignment.Center) {
                    Text(
                        label,
                        color = if (on) Aether.Text else Aether.Sub,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) Aether.Hover else Aether.Card)
                            .border(1.dp, if (on) Aether.Indigo else Color.Transparent, RoundedCornerShape(10.dp))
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
    PreviewRow(title, valueLabel, preview = preview.draw(), control = { SeekBar(fraction = fraction, onSeek = onChange, onSeekEnd = {}) })
}

@Composable
internal fun Swatches(title: String, setting: Settings.Setting<String>, preview: Preview? = null) {
    PreviewRow(title, setting.value, preview = preview.draw(), control = {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            Aether.choices.forEach { (name, color) ->
                val on = setting.value == name
                Box(Modifier.size(48.dp).selectable(on, role = Role.RadioButton) { setting.value = name }, Alignment.Center) {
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
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp)) {
        Text(title, color = color, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Text(subtitle, color = Aether.Dim, fontSize = 12.sp)
    }
}


/** Hidden (dot) and .nomedia folders aren't in Android's media index, so they need a file scan and All files access. */
@Composable
internal fun HiddenScanToggle() {
    val context = LocalContext.current
    val app = context.applicationContext as com.gray.player.App
    Row(
        Modifier.fillMaxWidth().clickable { toggleHiddenScan(context, app) }.padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label("Include hidden and .nomedia folders", "Needs All files access; scans the phone's storage", Modifier.weight(1f))
        Switch(
            checked = Settings.scanHidden.value,
            onCheckedChange = { toggleHiddenScan(context, app) },
            colors = SwitchDefaults.colors(checkedTrackColor = Aether.Indigo, checkedThumbColor = Aether.Oled),
        )
    }
}

private fun toggleHiddenScan(context: android.content.Context, app: com.gray.player.App) {
    Settings.scanHidden.value = !Settings.scanHidden.value
    if (Settings.scanHidden.value && !android.os.Environment.isExternalStorageManager()) {
        context.startActivity(
            android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                .setData(android.net.Uri.parse("package:${context.packageName}")),
        )
    }
    app.repository.refresh()
}
