package com.gray.player.settings

import android.widget.Toast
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gray.player.Aether
import com.gray.player.SectionLabel
import com.gray.player.Settings
import com.gray.player.browse.ScreenHeader
import com.gray.player.browse.CollapsingHeader
import com.gray.player.browse.SeekBar
import com.gray.player.data.Layout
import com.gray.player.data.SortBy
import com.gray.player.data.Store
import com.gray.player.player.Decoder
import com.gray.player.player.EngineKind
import com.gray.player.player.PlayerLook
import kotlin.math.roundToInt
import coil3.SingletonImageLoader

/** Every option in one place. Changes apply at once and are saved. */
@Composable
fun SettingsScreen(store: Store) {
    val context = LocalContext.current
    val layout by store.layout.collectAsStateWithLifecycle()
    val sort by store.sort.collectAsStateWithLifecycle()
    var confirmReset by remember { mutableStateOf(false) }

    var page by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = page != null) { page = null }
    val current = categories.firstOrNull { it.first == page }

    CollapsingHeader(header = {
        if (current == null) ScreenHeader("Settings", Icons.Filled.SettingsIcon)
        else ScreenHeader(current.second, Icons.Filled.SettingsIcon, onBack = { page = null })
    }) { top, _ ->
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top, bottom = 32.dp)) {
        when (page) {
            "playback" -> playbackItems()
            "controls" -> controlsItems()
            "look" -> lookItems()
            "gestures" -> gestureItems()
            "subtitles" -> subtitleItems()
            "library" -> libraryItems(store, layout, sort)
            "gallery" -> galleryItems(context)
            "appearance" -> appearanceItems()
            "reset" -> resetItems(context, store) { confirmReset = true }
            else -> categories.forEach { (id, title, summary) ->
                item { CategoryRow(title, summary) { page = id } }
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

private val categories = listOf(
    Triple("playback", "Playback", "Engine, decoder, fallbacks, resume, quality"),
    Triple("controls", "Player controls", "Hide delay, skip, hold speed, Player tab sound"),
    Triple("look", "Player look", "Presets, layout, buttons, title, seekbar, menus"),
    Triple("gestures", "Gestures", "Swipes, double-tap, pinch, hold"),
    Triple("subtitles", "Subtitles", "Automatic subtitles and size"),
    Triple("library", "Library", "Start tab, files view, labels, hidden folders"),
    Triple("gallery", "Gallery", "Style, columns, gaps, names, folders, thumbnails"),
    Triple("appearance", "Appearance", "Top bar, colours, sizes"),
    Triple("reset", "Reset", "Forget learned engines, restore defaults"),
)

@Composable
private fun CategoryRow(title: String, summary: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(title, summary, Modifier.weight(1f))
        Text("›", color = Aether.Dim, fontSize = 22.sp)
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
        item { Choice("Open on", null, listOf("HOME" to "Home", "FILES" to "Files", "PLAYER" to "Player", "WEB" to "Web"), Settings.startTab) }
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

private fun LazyListScope.galleryItems(context: android.content.Context) {
        item { Choice("Style", null, listOf("Cards", "Grid", "Masonry").map { it to it }, Settings.galleryStyle) }
        item { IntSlider("Columns", Settings.gridColumns, 0..5) { if (it == 0) "Auto" else "$it" } }
        item { IntSlider("Gap across", Settings.gapAcross, 0..24, step = 2) { "$it dp" } }
        item { IntSlider("Gap down", Settings.gapDown, 0..32, step = 2) { "$it dp" } }
        item { IntSlider("Side margin", Settings.sideMargin, 0..24, step = 2) { "$it dp" } }
        item { Choice("Group by", null, listOf("None", "Day", "Month", "Folder").map { it to it }, Settings.groupBy) }
        item { Toggle("Pin section titles while scrolling", null, Settings.stickySections) }
        item { Choice("Video names", null, listOf("Below", "Overlay", "Hidden").map { it to it }, Settings.labels) }
        item { IntSlider("Name lines", Settings.titleLines, 1..3) { "$it" } }
        item { Toggle("Length on thumbnail", null, Settings.lengthBadge) }

        item { Section("Folders") }
        item { Choice("Folder look", null, listOf("Icon", "Cover", "Stack", "Mosaic").map { it to it }, Settings.folderStyle) }
        item { IntSlider("Folder columns", Settings.folderColumns, 0..4) { if (it == 0) "Auto" else "$it" } }
        item { Choice("Folder shape", null, listOf("3:2", "16:10", "16:9", "4:3", "1:1").map { it to it }, Settings.folderAspect) }
        item { Toggle("Show parent folder", null, Settings.showParent) }

        item { Section("Thumbnails") }
        item { Choice("Show", null, listOf("Fit" to "Whole frame", "Crop" to "Fill tile (crop)"), Settings.thumbFit) }
        item { Choice("Tile shape", null, listOf("16:10", "16:9", "4:3", "1:1", "Original").map { it to it }, Settings.thumbAspect) }
        item {
            Choice(
                "Empty space around the frame", "Blur needs Android 12 or newer",
                listOf("Black" to "Black", "Blur" to "Blurred frame"), Settings.thumbBackdrop,
            )
        }
        item { IntSlider("Frame from", Settings.thumbFrame, 0..90, step = 5) { if (it == 0) "System pick" else "$it% in" } }
        item {
            Action("Rebuild thumbnails", "Clears Aether's thumbnail cache") {
                SingletonImageLoader.get(context).let { it.memoryCache?.clear(); it.diskCache?.clear() }
                Toast.makeText(context, "Thumbnails will reload", Toast.LENGTH_SHORT).show()
            }
        }
}

private fun LazyListScope.appearanceItems() {
        item { IntSlider("Title size", Settings.titleSize, 18..32) { "$it sp" } }
        item { Toggle("Show storage path", null, Settings.showPathBar) }
        item { Toggle("Show free space", null, Settings.showStoragePill) }
        item { Toggle("Card borders", null, Settings.showBorders) }

        item { Swatches("Accent", Settings.accent) }
        item { Swatches("Play button and highlights", Settings.highlight) }
        item { Choice("Background", null, listOf("OLED" to "OLED black", "Dark" to "Dark grey"), Settings.background) }
        item { IntSlider("Corner roundness", Settings.cornerRadius, 0..28, step = 2) { "$it dp" } }
        item { IntSlider("Seekbar thickness", Settings.seekThickness, 2..8) { "$it dp" } }
        item { FloatSlider("Icon size", Settings.iconScale, 0.9f..1.6f, step = 0.05f) { "${(it * 100).roundToInt()}%" } }
        item { FloatSlider("Display size", Settings.uiScale, 0.7f..1.2f, step = 0.05f) { "${(it * 100).roundToInt()}%" } }
        item { FloatSlider("Text size", Settings.textScale, 0.85f..1.25f, step = 0.05f) { "${(it * 100).roundToInt()}%" } }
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

private fun fmt(f: Float) = "%.2f".format(java.util.Locale.US, f).trimEnd('0').trimEnd('.')

@Composable
private fun Section(title: String) {
    SectionLabel(title, Modifier.padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 6.dp))
}

@Composable
private fun Label(title: String, subtitle: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, color = Aether.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        if (subtitle != null) Text(subtitle, color = Aether.Dim, fontSize = 12.sp)
    }
}

@Composable
private fun Toggle(title: String, subtitle: String?, setting: Settings.Setting<Boolean>) {
    Row(
        Modifier.fillMaxWidth().clickable { setting.value = !setting.value }.padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(title, subtitle, Modifier.weight(1f))
        Switch(
            checked = setting.value,
            onCheckedChange = { setting.value = it },
            colors = SwitchDefaults.colors(checkedTrackColor = Aether.Indigo, checkedThumbColor = Aether.Oled),
        )
    }
}

@Composable
private fun Choice(title: String, subtitle: String?, options: List<Pair<String, String>>, setting: Settings.Setting<String>) =
    ChoiceRaw(title, subtitle, options, setting.value) { setting.value = it }

@Composable
private fun <T> ChoiceRaw(title: String, subtitle: String?, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
        Label(title, subtitle)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, label) ->
                val on = value == selected
                Text(
                    label,
                    color = if (on) Aether.Text else Aether.Sub,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) Aether.Hover else Aether.Card)
                        .border(1.dp, if (on) Aether.Indigo else Color.Transparent, RoundedCornerShape(10.dp))
                        .clickable { onSelect(value) }.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun IntSlider(title: String, setting: Settings.Setting<Int>, range: IntRange, step: Int = 1, label: (Int) -> String) {
    SliderRow(title, label(setting.value), (setting.value - range.first).toFloat() / (range.last - range.first)) { f ->
        val raw = range.first + f * (range.last - range.first)
        setting.value = ((raw / step).roundToInt() * step).coerceIn(range.first, range.last)
    }
}

@Composable
private fun FloatSlider(
    title: String,
    setting: Settings.Setting<Float>,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    label: (Float) -> String,
) {
    val span = range.endInclusive - range.start
    SliderRow(title, label(setting.value), (setting.value - range.start) / span) { f ->
        val raw = range.start + f * span
        setting.value = ((raw / step).roundToInt() * step).coerceIn(range.start, range.endInclusive)
    }
}

@Composable
private fun SliderRow(title: String, valueLabel: String, fraction: Float, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(title, null, Modifier.weight(1f))
            Text(valueLabel, color = Aether.Sub, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        SeekBar(fraction = fraction, onSeek = onChange, onSeekEnd = {})
    }
}

@Composable
private fun Swatches(title: String, setting: Settings.Setting<String>) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
        Label(title, setting.value)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Aether.choices.forEach { (name, color) ->
                val on = setting.value == name
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(color)
                        .border(if (on) 3.dp else 1.dp, if (on) Aether.Text else Aether.Border, CircleShape)
                        .clickable { setting.value = name },
                )
            }
        }
    }
}

@Composable
private fun Action(title: String, subtitle: String, color: Color = Aether.Text, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp)) {
        Text(title, color = color, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Text(subtitle, color = Aether.Dim, fontSize = 12.sp)
    }
}

/** Hidden (dot) and .nomedia folders aren't in Android's media index, so they need a file scan and All files access. */
@Composable
private fun HiddenScanToggle() {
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
