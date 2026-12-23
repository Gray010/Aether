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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.gray.player.browse.CollapsingHeader
import com.gray.player.browse.ScreenHeader
import com.gray.player.browse.SearchField
import com.gray.player.browse.SeekBar
import com.gray.player.browse.pageMargin
import com.gray.player.data.Layout
import com.gray.player.data.Store
import com.gray.player.data.Video
import com.gray.player.data.declares
import com.gray.player.data.hasAllFiles
import com.gray.player.iconSize
import kotlin.math.roundToInt

private const val RESET = "Reset all settings"
private const val RESET_HINT = "Back to the defaults"

/** A front page of seven pages and a search over all their rows; a page keeps a live preview above (in landscape: beside) it. */
@Composable
fun SettingsScreen(app: App, videos: List<Video>) {
    val store = app.store
    LaunchedEffect(videos) { previewVideos = videos.sortedByDescending { it.dateAdded }.take(4) }
    val context = LocalContext.current
    val layout by store.layout.collectAsStateWithLifecycle()
    val sort by store.sort.collectAsStateWithLifecycle()
    var confirmReset by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    var unfolded by rememberSaveable { mutableStateOf(arrayListOf<String>()) }

    val actions = remember(app) {
        Actions(
            sort = { sort },
            layout = { layout },
            onSort = store::setSort,
            onLayout = store::setLayout,
            onLook = { Looks.apply(it, store) },
            onForget = {
                store.clearLearned()
                Toast.makeText(context, "Auto memory cleared", Toast.LENGTH_SHORT).show()
            },
            onRebuild = {
                coil3.SingletonImageLoader.get(context).let { it.memoryCache?.clear(); it.diskCache?.clear() }
                Toast.makeText(context, "Thumbnails will reload", Toast.LENGTH_SHORT).show()
            },
            onGuide = {
                Settings.gesturesSeen.value = false
                Toast.makeText(context, "It will show with the next video", Toast.LENGTH_SHORT).show()
            },
            version = app.updater.version,
            subtitleKey = { SubtitleKeyRow(app) },
            about = { aboutRows(app) },
        )
    }
    // Only rebuilt when a setting that adds or removes a row changes.
    val book by remember(actions) { derivedStateOf { pages(actions).map { it to Rows().apply(it.rows).list } } }
    val open = book.firstOrNull { it.first.id == page }

    // The later handler wins: a page closes first, then the query clears.
    BackHandler(enabled = query.isNotEmpty()) { query = "" }
    BackHandler(enabled = open != null) { page = null }

    var preview by remember(page) { mutableStateOf(open?.first?.preview) }
    val pane = @Composable { modifier: Modifier -> preview?.let { PreviewPane(it, modifier) } }
    val window = LocalWindowInfo.current.containerSize
    val wide = window.width > window.height
    val screenHeight = with(LocalDensity.current) { window.height.toDp() }
    val front = rememberLazyListState()
    val results = rememberLazyListState()
    LaunchedEffect(query) { results.scrollToItem(0) }

    CompositionLocalProvider(LocalFilesLayout provides layout, LocalPreviewFocus provides { preview = it }) {
        Row(Modifier.fillMaxSize()) {
            if (wide) pane(Modifier.weight(0.7f).fillMaxHeight().padding(start = pageMargin(), top = 12.dp, bottom = 12.dp + LocalBarSpace.current))
            Box(Modifier.weight(1f)) {
                val title = open?.first?.title ?: "Settings"
                CollapsingHeader(
                    title,
                    key = page,
                    header = { ScreenHeader(title, Icons.Filled.SettingsIcon, onBack = if (open != null) ({ page = null }) else null) },
                    pinned = {
                        if (open == null) Box(Modifier.padding(horizontal = pageMargin())) { SearchField(query, { query = it }, hint = "Search settings") }
                        else if (!wide) pane(Modifier.padding(horizontal = pageMargin()).fillMaxWidth().height((screenHeight * 0.24f).coerceIn(150.dp, 260.dp)))
                        Spacer(Modifier.height(8.dp))
                    },
                ) { top, _ ->
                    val padding = PaddingValues(top = top, bottom = 32.dp + LocalBarSpace.current)
                    if (open != null) key(page) {
                        val id = open.first.id
                        LazyColumn(Modifier.fillMaxSize(), state = rememberLazyListState(), contentPadding = padding) {
                            pageItems(id, open.second, id in unfolded) {
                                unfolded = ArrayList(if (id in unfolded) unfolded - id else unfolded + id)
                            }
                        }
                    }
                    else if (query.isBlank()) LazyColumn(Modifier.fillMaxSize(), state = front, contentPadding = padding) {
                        items(book, key = { it.first.id }) { (p, _) -> PageRow(p) { page = p.id } }
                        item {
                            Spacer(Modifier.height(24.dp))
                            Action(RESET, RESET_HINT, color = Aether.Danger) { confirmReset = true }
                        }
                    }
                    else LazyColumn(Modifier.fillMaxSize(), state = results, contentPadding = padding) {
                        resultItems(book, query.trim(), { page = it }) { confirmReset = true }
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

private fun LazyListScope.knobItems(pageId: String, rows: List<Knob>) =
    items(rows, key = { "$pageId/${it.section}/${it.title}" }) { it.content() }

private fun LazyListScope.pageItems(pageId: String, rows: List<Knob>, unfolded: Boolean, onFold: () -> Unit) {
    val (fine, main) = rows.partition { it.fine }
    main.groupBy { it.section }.forEach { (section, list) ->
        if (section != null) item(key = "head/$section") { Section(section) }
        knobItems(pageId, list)
    }
    if (fine.isEmpty()) return
    item(key = "fine") { FineRow(fine.size, unfolded, onFold) }
    if (!unfolded) return
    val groups = fine.groupBy { it.section }
    groups.forEach { (section, list) ->
        if (section != null && groups.size > 1) item(key = "fine/$section") { Section(section) }
        knobItems(pageId, list)
    }
}

private fun LazyListScope.resultItems(book: List<Pair<Page, List<Knob>>>, query: String, onOpen: (String) -> Unit, onReset: () -> Unit) {
    var found = false
    book.forEach { (page, rows) ->
        val hits = rows.filter { matches("${it.title} ${it.section.orEmpty()} ${page.title} ${it.words}", query) }
        hits.groupBy { it.section }.forEach { (section, list) ->
            found = true
            item(key = "head/${page.id}/$section") { ResultHeading(page.title, section) { onOpen(page.id) } }
            knobItems(page.id, list)
        }
    }
    if (matches("$RESET $RESET_HINT", query)) {
        found = true
        item(key = "reset") { Action(RESET, RESET_HINT, color = Aether.Danger, onClick = onReset) }
    }
    if (!found) item(key = "none") {
        Text("No setting matches \"$query\"", color = Aether.Sub, fontSize = AetherText.Body, modifier = Modifier.padding(pageMargin()))
    }
}

/** A page on the front page: its icon, title and current values. */
@Composable
private fun PageRow(page: Page, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = pageMargin(), vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(Corners.Medium).background(Aether.Card), Alignment.Center) {
            Icon(page.icon, null, tint = Aether.Indigo, modifier = Modifier.size(iconSize(20)))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(page.title, color = Aether.Text, fontSize = AetherText.Title, fontWeight = FontWeight.Medium)
            Text(page.summary(), color = Aether.Dim, fontSize = AetherText.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(AppIcons.DownLine, null, tint = Aether.Dim, modifier = Modifier.size(20.dp).rotate(-90f))
    }
}

/** Unfolds the rarely used rows of a page. */
@Composable
private fun FineRow(count: Int, unfolded: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick)
            .semantics { stateDescription = if (unfolded) "Expanded" else "Collapsed" }.padding(horizontal = pageMargin()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Fine tuning", color = Aether.Text, fontSize = AetherText.Body, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Text("$count more", color = Aether.Sub, fontSize = AetherText.Body)
        Spacer(Modifier.width(8.dp))
        Icon(AppIcons.DownLine, null, tint = Aether.Sub, modifier = Modifier.size(20.dp).rotate(if (unfolded) 180f else 0f))
    }
}

@Composable
private fun ResultHeading(page: String, section: String?, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = TouchSize).clickable(onClickLabel = "Open $page", onClick = onClick)
            .semantics { heading() }.padding(horizontal = pageMargin()),
        Alignment.CenterStart,
    ) {
        Text(if (section == null) page else "$page · $section", color = Aether.Indigo, fontSize = AetherText.Body, fontWeight = FontWeight.Bold)
    }
}

/** The six looks as cards; the active one is marked. */
@Composable
internal fun LookPicker(active: String, onPick: (Look) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = pageMargin()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Looks.all.forEach { look ->
            val on = look.name == active
            val shape = RoundedCornerShape((Settings.cornerRadius.value + 2).dp)
            Column(
                Modifier.width(132.dp).clip(shape).background(Aether.Card).border(1.5.dp, if (on) Aether.Indigo else Color.Transparent, shape)
                    .selectable(on, role = Role.RadioButton) { onPick(look) }.padding(8.dp),
            ) {
                LookMini(look, Modifier.fillMaxWidth().height(116.dp))
                Text(look.name, color = Aether.Text, fontSize = AetherText.Body, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
                Text(look.blurb, color = Aether.Dim, fontSize = AetherText.Caption, minLines = 3, maxLines = 3, overflow = TextOverflow.Ellipsis)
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

@Composable
internal fun Section(title: String) {
    SectionLabel(title, Modifier.padding(start = pageMargin(), end = pageMargin(), top = 22.dp, bottom = 6.dp))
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
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = pageMargin(), vertical = 12.dp)) {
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
