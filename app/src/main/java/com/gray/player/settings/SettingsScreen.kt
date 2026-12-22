package com.gray.player.settings

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import com.gray.player.Aether
import com.gray.player.Settings
import com.gray.player.browse.CollapsingHeader
import com.gray.player.browse.ScreenHeader
import com.gray.player.browse.SeekBar
import com.gray.player.data.Layout
import com.gray.player.data.SortBy
import com.gray.player.data.Store
import com.gray.player.player.Decoder
import com.gray.player.player.EngineKind
import kotlin.math.roundToInt

/**
 * Settings: four topics, then one line per option (name left, value right). Tapping a value opens its choices or
 * slider in place; rarely used options wait in folded groups at the end of each page. Changes apply at once and are saved.
 */
@Composable
fun SettingsScreen(store: Store) {
    var confirmReset by remember { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf<Page?>(null) }
    BackHandler(enabled = page != null) { page = null }

    CollapsingHeader(key = page, header = {
        ScreenHeader(page?.title ?: "Settings", Icons.Filled.SettingsIcon, onBack = if (page != null) ({ page = null }) else null)
    }) { top, _ ->
        key(page) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = top, bottom = 32.dp)) {
                when (page) {
                    null -> RootPage(store, onPage = { page = it }, onResetAll = { confirmReset = true })
                    Page.PLAYBACK -> PlaybackPage()
                    Page.PLAYER -> PlayerPage()
                    Page.LIBRARY -> LibraryPage(store)
                    Page.APPEARANCE -> AppearancePage()
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset all settings?") },
            text = { Text("Favorites, hidden folders and watch progress are kept.") },
            confirmButton = { TextButton(onClick = { confirmReset = false; Settings.resetAll() }) { Text("Reset", color = Aether.Danger) } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
            containerColor = Aether.Card,
        )
    }
}

private enum class Page(val title: String, val summary: String) {
    PLAYBACK("Playback", "Decoder, resume, subtitles"),
    PLAYER("Player", "Buttons and gestures"),
    LIBRARY("Library", "Sorting, gallery, folders"),
    APPEARANCE("Appearance", "Colours and sizes"),
}

@Composable
private fun RootPage(store: Store, onPage: (Page) -> Unit, onResetAll: () -> Unit) {
    val context = LocalContext.current
    Page.entries.forEach { p ->
        SettingRow(p.title, p.summary, Modifier.clickable(role = Role.Button) { onPage(p) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Aether.Dim)
        }
    }
    Spacer(Modifier.height(16.dp))
    SettingRow("Forget learned decoders", "Auto decides again for every video", Modifier.clickable(role = Role.Button) {
        store.clearLearned()
        Toast.makeText(context, "Learned decoders cleared", Toast.LENGTH_SHORT).show()
    })
    SettingRow("Reset all settings", null, Modifier.clickable(role = Role.Button, onClick = onResetAll), color = Aether.Danger)
}

@Composable
private fun PlaybackPage() {
    Choice("Engine", EngineKind.entries.map { it.name to it.label }, Settings.defaultEngine)
    if (Settings.defaultEngine.value != EngineKind.AUTO.name) {
        Choice("Decoder", Decoder.entries.map { it.name to it.label }, Settings.defaultDecoder)
    }
    Choice("Part-watched videos", listOf("Ask" to "Ask", "Resume" to "Resume", "Start" to "Start over"), Settings.resumeMode)
    Toggle("Rotate to fit the video", Settings.autoRotate)
    Toggle("Show subtitles", Settings.subtitlesOn)
    FloatSlider("Subtitle size", Settings.subtitleScale, 0.6f..2f, step = 0.1f, ::percent)
    Group("How Auto behaves") {
        Toggle("Switch when a file fails", Settings.switchOnError)
        Toggle("Switch when playback stutters", Settings.switchOnStutter)
        Toggle("Remember the decoder", Settings.rememberEngine, "For each video and file type")
        Toggle("Cool down when warm", Settings.thermalBackoff, "Uses the lightest decoder")
    }
    Group("Picture quality (mpv)") {
        Toggle("High-quality scaling", Settings.mpvHighQuality, "Sharper, but uses more battery")
        Toggle("Smooth colour bands", Settings.mpvDeband, "Helps dark scenes; uses more battery")
    }
}

@Composable
private fun PlayerPage() {
    Choice("Play button position", listOf("Left", "Centre", "Right").map { it to it }, Settings.playPosition)
    FloatSlider("Hide controls after", Settings.controlsHideSeconds, 1.5f..10f, step = 0.5f) { "${fmt(it)} s" }
    IntSlider("Skip length", Settings.skipSeconds, 5..60, step = 5) { "$it s" }
    Toggle("Mute in the Player tab", Settings.mutePlayerTab)
    Group("Gestures") {
        Toggle("Swipe left side for brightness", Settings.gestureBrightness)
        Toggle("Swipe right side for volume", Settings.gestureVolume)
        Toggle("Swipe sideways to seek", Settings.gestureSeek)
        if (Settings.gestureSeek.value) IntSlider("Fast swipe seeks", Settings.swipeSeekSeconds, 30..600, step = 30) { "$it s" }
        Toggle("Double-tap sides to skip", Settings.gestureDoubleTap)
        Toggle("Pinch to zoom", Settings.gesturePinch)
        Toggle("Hold to speed up", Settings.gestureHold)
        if (Settings.gestureHold.value) FloatSlider("Hold speed", Settings.holdSpeed, 1.25f..4f, step = 0.25f) { "${fmt(it)}×" }
    }
    Group("Button look") {
        FloatSlider("Button size", Settings.controlScale, 0.5f..1.4f, step = 0.1f, ::percent)
        FloatSlider("Glass strength", Settings.glassStrength, 0.05f..0.4f, step = 0.01f, ::percent)
        IntSlider("Seekbar thickness", Settings.seekThickness, 2..8) { "$it dp" }
    }
}

@Composable
private fun LibraryPage(store: Store) {
    val context = LocalContext.current
    val app = context.applicationContext as com.gray.player.App
    val layout by store.layout.collectAsStateWithLifecycle()
    val sort by store.sort.collectAsStateWithLifecycle()
    val descending by store.descending.collectAsStateWithLifecycle()
    Choice("Open on", listOf("HOME" to "Home", "FILES" to "Files", "PLAYER" to "Player", "WEB" to "Web"), Settings.startTab)
    ChoiceRow("View", listOf(Layout.GRID to "Grid", Layout.LIST to "List", Layout.BIG to "Big", Layout.TREE to "Tree"), layout, onSelect = store::setLayout)
    ChoiceRow(
        "Sort by", listOf(SortBy.DATE to "Recent", SortBy.NAME to "Name", SortBy.SIZE to "Size", SortBy.LENGTH to "Length"), sort,
        subtitle = "${if (descending) "Descending" else "Ascending"}; pick it again to flip", onSelect = store::setSort,
    )
    Choice("Group by", listOf("None", "Day", "Month", "Folder").map { it to it }, Settings.groupBy)
    Group("Gallery") {
        Choice("Style", listOf("Cards", "Grid", "Masonry").map { it to it }, Settings.galleryStyle)
        IntSlider("Columns", Settings.gridColumns, 0..5) { if (it == 0) "Auto" else "$it" }
        Choice("Video names", listOf("Below", "Overlay", "Hidden").map { it to it }, Settings.labels)
        if (Settings.labels.value != "Hidden") IntSlider("Name lines", Settings.titleLines, 1..3) { "$it" }
        Toggle("Pin section titles", Settings.stickySections)
        IntSlider("Gap across", Settings.gapAcross, 0..24, step = 2) { "$it dp" }
        IntSlider("Gap down", Settings.gapDown, 0..32, step = 2) { "$it dp" }
        IntSlider("Side margin", Settings.sideMargin, 0..24, step = 2) { "$it dp" }
    }
    Group("Thumbnails") {
        IntSlider("Size", Settings.tileMinWidth, 110..280, step = 10) { "$it dp" }
        Choice("Shape", listOf("16:10", "16:9", "4:3", "1:1", "Original").map { it to it }, Settings.thumbAspect)
        Choice("Picture", listOf("Fit" to "Whole frame", "Crop" to "Fill tile"), Settings.thumbFit)
        if (Settings.thumbFit.value == "Fit") {
            Choice("Empty space", listOf("Black" to "Black", "Blur" to "Blurred frame"), Settings.thumbBackdrop, "Blur needs Android 12 or newer")
        }
        IntSlider("Frame from", Settings.thumbFrame, 0..90, step = 5) { if (it == 0) "System pick" else "$it% in" }
        SettingRow("Rebuild thumbnails", null, Modifier.clickable(role = Role.Button) {
            SingletonImageLoader.get(context).let { it.memoryCache?.clear(); it.diskCache?.clear() }
            Toast.makeText(context, "Thumbnails will reload", Toast.LENGTH_SHORT).show()
        })
    }
    Group("Video labels") {
        Toggle("Length", Settings.lengthBadge)
        Toggle("New and Watched", Settings.showLabels)
        if (Settings.showLabels.value) IntSlider("Counts as new for", Settings.newDays, 1..30) { "$it days" }
        Toggle("Resume bar", Settings.showResumeBar)
        Toggle("Dim watched videos", Settings.dimWatched)
        Toggle("Play previews automatically", Settings.previewAutoplay)
    }
    Group("Folders") {
        Choice("Look", listOf("Icon", "Cover", "Stack", "Mosaic").map { it to it }, Settings.folderStyle)
        IntSlider("Columns", Settings.folderColumns, 0..4) { if (it == 0) "Auto" else "$it" }
        Choice("Shape", listOf("3:2", "16:10", "16:9", "4:3", "1:1").map { it to it }, Settings.folderAspect)
        Toggle("Show parent folder", Settings.showParent)
        Toggle("Tree opens expanded", Settings.treeExpanded)
        Toggle("Show folders I hid", Settings.showHidden)
        // Hidden (dot) and .nomedia folders aren't in Android's media index, so they need a file scan and All files access.
        ToggleRow("Scan hidden folders", Settings.scanHidden.value, "Includes .nomedia; needs All files access") { toggleHiddenScan(context, app) }
    }
}

@Composable
private fun AppearancePage() {
    Swatches("Accent", Settings.accent)
    Swatches("Highlights", Settings.highlight)
    Choice("Background", listOf("OLED" to "OLED black", "Dark" to "Dark grey"), Settings.background)
    FloatSlider("Display size", Settings.uiScale, 0.7f..1.2f, step = 0.05f, ::percent)
    FloatSlider("Text size", Settings.textScale, 0.85f..1.25f, step = 0.05f, ::percent)
    Group("Details") {
        FloatSlider("Icon size", Settings.iconScale, 0.9f..1.6f, step = 0.05f, ::percent)
        IntSlider("Title size", Settings.titleSize, 18..32) { "$it sp" }
        IntSlider("Corner roundness", Settings.cornerRadius, 0..28, step = 2) { "$it dp" }
        Toggle("Card borders", Settings.showBorders)
        Toggle("Show storage path", Settings.showPathBar)
        Toggle("Show free space", Settings.showStoragePill)
    }
}

private fun fmt(f: Float) = "%.2f".format(java.util.Locale.US, f).trimEnd('0').trimEnd('.')
private fun percent(f: Float) = "${(f * 100).roundToInt()}%"

/** The one row every setting uses: name (and at most one short note) left, its control or value right. */
@Composable
private fun SettingRow(title: String, subtitle: String?, modifier: Modifier = Modifier, color: Color = Aether.Text, trailing: @Composable () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = color, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, color = Aether.Dim, style = MaterialTheme.typography.bodySmall)
        }
        trailing()
    }
}

/** Rarely used options, folded away until tapped. */
@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    SettingRow(
        title, null, color = Aether.Sub,
        modifier = Modifier.padding(top = 8.dp).clickable(role = Role.Button) { open = !open }
            .semantics { stateDescription = if (open) "Expanded" else "Collapsed"; heading() },
    ) { Icon(Icons.Filled.KeyboardArrowDown, null, tint = Aether.Dim, modifier = Modifier.rotate(turn)) }
    AnimatedVisibility(open) { Column { content() } }
}

@Composable
private fun Toggle(title: String, setting: Settings.Setting<Boolean>, subtitle: String? = null) =
    ToggleRow(title, setting.value, subtitle) { setting.value = it }

@Composable
private fun ToggleRow(title: String, on: Boolean, subtitle: String?, onChange: (Boolean) -> Unit) {
    SettingRow(title, subtitle, Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange)) {
        Switch(on, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = Aether.Indigo, checkedThumbColor = Aether.Oled))
    }
}

@Composable
private fun Value(text: String) = Text(text, color = Aether.Sub, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun Choice(title: String, options: List<Pair<String, String>>, setting: Settings.Setting<String>, subtitle: String? = null) =
    ChoiceRow(title, options, setting.value, subtitle) { setting.value = it }

@Composable
private fun <T> ChoiceRow(title: String, options: List<Pair<T, String>>, selected: T, subtitle: String? = null, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingRow(title, subtitle, Modifier.clickable(role = Role.DropdownList) { open = true }) {
        Box {
            Value(options.firstOrNull { it.first == selected }?.second.orEmpty())
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (value, label) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        trailingIcon = { if (value == selected) Icon(Icons.Filled.Check, "Selected") },
                        onClick = { open = false; onSelect(value) },
                    )
                }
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

/** Shows only the value; tapping the row opens the slider under it. */
@Composable
private fun SliderRow(title: String, valueLabel: String, fraction: Float, onChange: (Float) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    SettingRow(title, null, Modifier.clickable(role = Role.Button) { open = !open }) { Value(valueLabel) }
    AnimatedVisibility(open) {
        SeekBar(fraction, onChange, onSeekEnd = {}, Modifier.padding(horizontal = 16.dp), height = 48.dp, name = title, valueText = valueLabel)
    }
}

@Composable
private fun Swatches(title: String, setting: Settings.Setting<String>) {
    var open by rememberSaveable { mutableStateOf(false) }
    SettingRow(title, null, Modifier.clickable(role = Role.Button) { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Value(setting.value)
            Box(Modifier.size(20.dp).clip(CircleShape).background(Aether.choices[setting.value] ?: Color.Transparent))
        }
    }
    AnimatedVisibility(open) { Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
        Aether.choices.forEach { (name, color) ->
            val on = setting.value == name
            Box(
                Modifier.size(48.dp).selectable(on, role = Role.RadioButton) { setting.value = name }.semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(32.dp).clip(CircleShape).background(color).border(if (on) 3.dp else 0.dp, if (on) Aether.Text else Color.Transparent, CircleShape)) }
        }
    } }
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
