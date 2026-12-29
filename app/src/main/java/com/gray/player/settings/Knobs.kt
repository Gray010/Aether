package com.gray.player.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.gray.player.Aether
import com.gray.player.AetherText
import com.gray.player.Corners
import com.gray.player.Look
import com.gray.player.Looks
import com.gray.player.Settings
import com.gray.player.browse.AppIcons
import com.gray.player.browse.pageMargin
import com.gray.player.data.Layout
import com.gray.player.data.SortBy
import com.gray.player.data.canScanHidden
import com.gray.player.player.CueText
import com.gray.player.player.Decoder
import com.gray.player.player.EngineKind
import com.gray.player.player.PlayerLook
import com.gray.player.player.SubtitleStyle
import java.util.Locale
import kotlin.math.roundToInt

/** One setting row. [words] (subtitle, option labels) are what search finds besides the titles; [fine] rows are folded away. */
internal class Knob(
    val title: String,
    val section: String?,
    val words: String,
    val fine: Boolean,
    val keys: List<String>,
    /** The values its setting can take, for rows that offer a choice. */
    val values: List<String>,
    val content: @Composable () -> Unit,
)

/** Collects the rows of one page. Read setting values inside [Knob.content], so a slider redraws only its own row. */
internal class Rows {
    val list = mutableListOf<Knob>()
    private var section: String? = null
    private var folded = false

    fun section(name: String?) { section = name }

    fun fine(block: Rows.() -> Unit) {
        folded = true
        block()
        folded = false
    }

    fun custom(title: String, words: String = "", keys: List<String> = emptyList(), values: List<String> = emptyList(), content: @Composable () -> Unit) {
        list += Knob(title, section, words, folded, keys, values, content)
    }

    fun toggle(title: String, subtitle: String?, setting: Settings.Setting<Boolean>, preview: Preview? = null) =
        custom(title, subtitle.orEmpty(), listOf(setting.key)) { Toggle(title, subtitle, setting, preview) }

    fun choice(title: String, subtitle: String?, options: List<Pair<String, String>>, setting: Settings.Setting<String>, preview: Preview? = null) =
        custom(title, words(subtitle, options), listOf(setting.key), options.map { it.first }) { Choice(title, subtitle, options, setting, preview) }

    fun int(title: String, setting: Settings.Setting<Int>, range: IntRange, preview: Preview? = null, step: Int = 1, label: (Int) -> String) =
        custom(title, keys = listOf(setting.key)) { IntSlider(title, setting, range, step, preview, label) }

    fun float(
        title: String,
        setting: Settings.Setting<Float>,
        range: ClosedFloatingPointRange<Float>,
        step: Float,
        preview: Preview? = null,
        label: (Float) -> String,
    ) = custom(title, keys = listOf(setting.key)) { FloatSlider(title, setting, range, step, preview, label) }

    fun swatches(title: String, setting: Settings.Setting<String>, preview: Preview? = null) =
        custom(title, Aether.choices.keys.joinToString(" "), listOf(setting.key)) { Swatches(title, setting, preview) }

    fun action(title: String, subtitle: String, onClick: () -> Unit) =
        custom(title, subtitle) { Action(title, subtitle, onClick = onClick) }

    private fun words(subtitle: String?, options: List<Pair<*, String>>) = (listOfNotNull(subtitle) + options.map { it.second }).joinToString(" ")
}

/** What the pages need from the app; the defaults do nothing, so tests can build the pages without it. */
internal class Actions(
    val sort: () -> SortBy = { SortBy.DATE },
    val layout: () -> Layout = { Layout.GRID },
    val onSort: (SortBy) -> Unit = {},
    val onLayout: (Layout) -> Unit = {},
    val onLook: (Look) -> Unit = {},
    val onForget: () -> Unit = {},
    val onRebuild: () -> Unit = {},
    val onGuide: () -> Unit = {},
    val version: String = "",
    val subtitleKey: @Composable () -> Unit = {},
    val about: Rows.() -> Unit = {},
)

internal class Page(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val preview: Preview?,
    val summary: () -> String,
    val rows: Rows.() -> Unit,
)

/** Every word of [query] occurs somewhere in [text], ignoring case. */
internal fun matches(text: String, query: String): Boolean =
    query.split(Regex("\\s+")).all { text.contains(it, ignoreCase = true) }

private fun opts(vararg names: String) = names.map { it to it }

private fun pct(f: Float) = "${(f * 100).roundToInt()}%"

private fun List<Pair<String, String>>.labelOf(value: String) = firstOrNull { it.first == value }?.second ?: value

private val appColours = listOf("Last played" to "Last played video", "Wallpaper" to "Wallpaper", "Per video" to "Each video's own", "Fixed" to "Fixed colour")
private val startTabs = listOf("HOME" to "Home", "FILES" to "Files", "PLAYER" to "Player")
private val resumeModes = listOf("Ask" to "Ask", "Resume" to "Resume", "Start" to "Start over")
private val playStyles = listOf("Pill" to "Coloured pill", "Disc" to "Coloured disc", "White" to "White disc", "Outline" to "Outlined", "Bare" to "Bare icon", "Match" to "Like the others")
private val sorts = listOf(SortBy.DATE to "Recent", SortBy.NAME to "Name", SortBy.SIZE to "Size", SortBy.LENGTH to "Length")

/** The codes OpenSubtitles goes by. shortcut: the common ones; a longer list needs a search field. */
private val subtitleLanguages = listOf("en", "hi", "es", "fr", "de", "it", "pt-br", "ru", "ar", "tr", "ko", "ja", "zh-cn", "ta", "te", "ml", "bn", "mr")
    .map { it to Locale.forLanguageTag(it).getDisplayName(Locale.ENGLISH) }

private fun shownLayout(layout: Layout) = when (layout) {
    Layout.GRID -> Settings.galleryStyle.value
    Layout.LIST -> "List"
    Layout.BIG -> "Big"
    Layout.TREE -> "Tree"
}

internal fun pages(actions: Actions): List<Page> = listOf(
    Page("look", "Look & colour", AppIcons.Palette, Preview.Grid, { "${Settings.look.value} · ${appColours.labelOf(Settings.appColor.value)}" }) { lookRows(actions) },
    Page("home", "Home", AppIcons.Home, Preview.Continue, { "Opens on ${startTabs.labelOf(Settings.startTab.value)} · Continue: ${Settings.homeContinue.value}" }) { homeRows() },
    Page("files", "Files", AppIcons.GridView, Preview.Grid, { "${shownLayout(actions.layout())} · sorted by ${sorts.first { it.first == actions.sort() }.second}" }) { filesRows(actions) },
    Page("player", "Player look", AppIcons.Fullscreen, Preview.Player, {
        "${Settings.playerButtonStyle.value} ${Settings.playerButtonShape.value.lowercase()} buttons · ${playStyles.labelOf(Settings.playerPlayStyle.value)}"
    }) { playerRows() },
    Page("playback", "Playback", AppIcons.Speed, null, {
        val engine = EngineKind.entries.firstOrNull { it.name == Settings.defaultEngine.value }?.label ?: Settings.defaultEngine.value
        "Engine: $engine · part-watched: ${resumeModes.labelOf(Settings.resumeMode.value)}"
    }) { playbackRows(actions) },
    Page("gestures", "Gestures & subtitles", AppIcons.Touch, null, {
        val gestures = with(Settings) { listOf(gestureBrightness, gestureVolume, gestureSeek, gestureDoubleTap, gesturePinch, gestureHold) }
        "${gestures.count { it.value }} of ${gestures.size} gestures on · subtitles ${if (Settings.subtitlesOn.value) "on" else "off"}"
    }) { gestureRows(actions) },
    Page("about", "About & backup", AppIcons.InfoLine, null, { "Aether ${actions.version} · updates, backup, licences" }, actions.about),
)

private fun Rows.lookRows(actions: Actions) {
    section("Look")
    custom("Look", Looks.all.joinToString(" ") { "${it.name} ${it.blurb}" }, listOf(Settings.look.key)) {
        Column {
            val active = Settings.look.value
            LookPicker(active, actions.onLook)
            if (active == "Custom") Text(
                "Custom: your own mix. Pick a look to start over.",
                color = Aether.Dim, fontSize = AetherText.Caption, modifier = Modifier.padding(horizontal = pageMargin(), vertical = 6.dp),
            )
        }
    }
    section("Colour")
    choice("App colour", "Wallpaper needs Android 12 or newer", appColours, Settings.appColor, Preview.Accent)
    if (Settings.appColor.value == "Fixed") swatches("Fixed colour", Settings.accent, Preview.Accent)
    choice("Background", null, listOf("OLED" to "OLED black", "Dark" to "Dark grey"), Settings.background, Preview.Accent)

    section("Type and shape")
    choice("Title font", null, opts("Slab", "Roboto", "Condensed"), Settings.titleFont, Preview.Header)
    float("Display size", Settings.uiScale, 0.7f..1.3f, 0.05f, Preview.Display, ::pct)
    float("Text size", Settings.textScale, 0.8f..1.4f, 0.05f, Preview.Tile, ::pct)
    int("Corner roundness", Settings.cornerRadius, 0..28, Preview.Tile) { "$it dp" }
    fine {
        int("Title size", Settings.titleSize, 18..40, Preview.Header) { "$it sp" }
        float("Icon size", Settings.iconScale, 0.8f..1.6f, 0.05f, Preview.Nav, ::pct)
        toggle("Card borders", null, Settings.showBorders, Preview.Tile)

        section("Headers and spacing")
        choice("Header", "Large, Compact (smaller titles) or Chips (Home only)", opts("Large", "Compact", "Chips"), Settings.homeHeader, Preview.Header)
        float("Title letter spacing", Settings.titleTracking, -1f..1f, 0.1f, Preview.Header) { "${fmt(it)} sp" }
        int("Space above header", Settings.headerTop, 0..24, Preview.Header) { "$it dp" }
        int("Space below header", Settings.headerBottom, 0..32, Preview.Header) { "$it dp" }
        int("Section heading size", Settings.sectionSize, 14..24, Preview.Recent) { "$it sp" }
        int("Space above sections", Settings.sectionSpacing, 0..32, Preview.Recent) { "$it dp" }
        int("Chip height", Settings.chipHeight, 28..48, Preview.Chips) { "$it dp" }
    }

    section("Tab bar")
    choice("Tab bar", null, opts("Split", "Pill", "Bar", "Icons only"), Settings.navStyle, Preview.Nav)
    // The floating bar has one height.
    if (Settings.navStyle.value != "Split") fine { int("Tab bar height", Settings.navHeight, 56..96, Preview.Nav, step = 4) { "$it dp" } }
}

private fun Rows.homeRows() {
    choice("Open on", null, startTabs, Settings.startTab)
    choice("Continue watching", null, opts("Hero", "Rail", "List", "Dock", "Off"), Settings.homeContinue, Preview.Continue)
    choice("Recently added", null, opts("Rail", "Grid", "Wall", "Feed", "Off"), Settings.homeRecent, Preview.Recent)
    choice("Folders", "Spaces sit above the recents", opts("Spaces", "Covers", "Grid", "List", "Chips", "Off"), Settings.homeFolders, Preview.Folders)
    toggle("Storage meter", "Videos, folders and used space", Settings.showStoragePill, Preview.Storage)
    fine {
        choice("Storage meter style", null, opts("Bar", "Text"), Settings.storageStyle, Preview.Storage)
        int("Rail tile width", Settings.homeRailWidth, 120..300, Preview.Recent, step = 4) { "$it dp" }
        int("Gap between rail tiles", Settings.railGap, 0..24, Preview.Recent) { "$it dp" }
        choice("Resume card shape", null, opts("16:10", "16:9", "3:2", "4:3"), Settings.heroAspect, Preview.Continue)
        int("Resume card title size", Settings.heroTitleSize, 12..24, Preview.Continue) { "$it sp" }
        int("Resume card corners", Settings.heroRadius, 0..32, Preview.Continue) { "$it dp" }
    }
}

private fun Rows.filesRows(actions: Actions) {
    section("Layout")
    val layouts = opts("Grid", "Cards", "Masonry", "List", "Big", "Tree")
    custom("Layout", layouts.joinToString(" ") { it.second }, listOf(Settings.galleryStyle.key)) {
        ChoiceRaw(
            "Layout", null, layouts, shownLayout(actions.layout()),
            onSelect = { name ->
                Settings.look.value = "Custom"
                when (name) {
                    "List" -> actions.onLayout(Layout.LIST)
                    "Big" -> actions.onLayout(Layout.BIG)
                    "Tree" -> actions.onLayout(Layout.TREE)
                    else -> {
                        actions.onLayout(Layout.GRID)
                        Settings.galleryStyle.value = name
                    }
                }
            },
            preview = Preview.Grid,
        )
    }
    int("Columns", Settings.gridColumns, 0..5, Preview.Grid) { if (it == 0) "Auto" else "$it" }
    choice("Group by", null, opts("None", "Day", "Month", "Folder"), Settings.groupBy, Preview.Group)
    custom("Sort by", "Tap again to flip the order " + sorts.joinToString(" ") { it.second }) {
        ChoiceRaw("Sort by", "Tap again to flip the order", sorts, actions.sort(), actions.onSort)
    }
    choice("Search", null, opts("Icon", "Field", "Floating"), Settings.searchStyle, Preview.Search)
    choice("Scope switch", null, opts("Chips", "Tabs"), Settings.scopeStyle, Preview.Scope)
    fine {
        choice(
            "Masonry tile shape", "Thumbnail shape keeps the shape picked below; Original follows each video",
            opts("Thumbnail shape", "Original"), Settings.masonryShape, Preview.Grid,
        )
        int("Thumbnail size", Settings.tileMinWidth, 110..280, Preview.Grid, step = 10) { "$it dp" }
        int("Gap across", Settings.gapAcross, 0..24, Preview.Grid) { "$it dp" }
        int("Gap down", Settings.gapDown, 0..32, Preview.Grid) { "$it dp" }
        int("Side margin", Settings.sideMargin, Settings.MIN_SIDE_MARGIN..24, Preview.Grid) { "$it dp" }
        toggle("Pin section titles while scrolling", null, Settings.stickySections, Preview.Sticky)
        int("Tree indent", Settings.treeIndent, 8..40, Preview.Tree) { "$it dp" }
        toggle("Tree opens fully expanded", null, Settings.treeExpanded, Preview.Tree)
    }

    section("Videos")
    choice("Video names", null, opts("Below", "Overlay", "Hidden"), Settings.labels, Preview.Tile)
    choice("Details", null, opts("Full", "Short", "None"), Settings.tileDetails, Preview.Tile)
    choice("Thumbnail shape", null, opts("Original", "16:10", "16:9", "3:2", "4:3", "1:1", "2:3"), Settings.thumbAspect, Preview.Tile)
    choice("Thumbnail fit", null, listOf("Fit" to "Whole frame", "Fill" to "Fill tile"), Settings.thumbFit, Preview.Tile)
    choice("New marker", null, opts("Text", "Tag", "Off"), Settings.newMarker, Preview.Tile)
    toggle("Show resume bars", null, Settings.showResumeBar, Preview.TilePart)
    toggle("Dim watched videos", null, Settings.dimWatched, Preview.TileWatched)
    fine {
        int("Name lines", Settings.titleLines, 1..3, Preview.Tile) { "$it" }
        choice("Empty space around the frame", "Blur needs Android 12 or newer", listOf("Black" to "Black", "Blur" to "Blurred frame"), Settings.thumbBackdrop, Preview.Tile)
        int("Blur strength", Settings.thumbBlur, 0..30, Preview.Tile) { "$it dp" }
        int("\"New\" for", Settings.newDays, 1..30, Preview.Tile) { "$it days" }
        toggle("Show New / Watched labels", null, Settings.showLabels, Preview.Tile)
        toggle("Length on thumbnail", null, Settings.lengthBadge, Preview.Tile)
        float("Resume bar height", Settings.resumeBarHeight, 2f..10f, 0.5f, Preview.TilePart) { "${fmt(it)} dp" }
        float("Dim strength", Settings.dimAlpha, 0.1f..0.8f, 0.05f, Preview.TileWatched, ::pct)
        int("Name size", Settings.nameSize, 12..20, Preview.Tile) { "$it sp" }
        int("Details size", Settings.metaSize, 12..16, Preview.Tile) { "$it sp" }
        int("Card padding", Settings.cardPadding, 0..20, Preview.Grid) { "$it dp" }
        int("List thumbnail width", Settings.listThumbWidth, 64..160, Preview.Grid, step = 4) { "$it dp" }
        int("Frame from", Settings.thumbFrame, 0..90, Preview.Tile, step = 5) { if (it == 0) "System pick" else "$it% in" }
    }

    section("Folders")
    choice("Folder look", null, opts("Icon", "Cover", "Stack", "Mosaic"), Settings.folderStyle, Preview.Folder)
    int("Folder columns", Settings.folderColumns, 0..4, Preview.Folder) { if (it == 0) "Auto" else "$it" }
    choice("Folder shape", null, opts("3:2", "16:10", "16:9", "4:3", "1:1"), Settings.folderAspect, Preview.Folder)
    fine {
        toggle("Show parent folder", null, Settings.showParent, Preview.Folder)
        int("Folder badge size", Settings.folderBadge, 12..28, Preview.Folder) { "$it dp" }
        int("Stack peek", Settings.stackPeek, 0..24, Preview.Folder) { "$it dp" }
        int("Preview sheet corners", Settings.previewRadius, 0..32, Preview.Sheet) { "$it dp" }
    }

    section("Library")
    toggle("Show folders I hid", null, Settings.showHidden)
    if (canScanHidden()) custom("Include hidden and .nomedia folders", "Needs All files access; scans the phone's storage", listOf(Settings.scanHidden.key)) { HiddenScanToggle() }
    toggle("Play preview automatically", "In the long-press sheet, muted", Settings.previewAutoplay)
    action("Rebuild thumbnails", "Clears Aether's thumbnail cache", actions.onRebuild)
}

private fun Rows.playerRows() {
    val preview = Preview.Player
    custom("Start from", "Sets everything below; then change anything preset " + PlayerLook.presets.joinToString(" ")) {
        ChoiceRaw("Start from", "Sets everything below; then change anything", PlayerLook.presets.map { it to it }, "", PlayerLook::apply, preview)
    }

    section("Layout")
    choice("Play button", null, listOf("Left", "Center", "Right", "Middle").map { it to if (it == "Middle") "Centre of picture" else it }, Settings.playerPlayPos, preview)
    choice("Title", null, listOf("Top" to "Top", "Bottom" to "Above the line", "None" to "Hidden"), Settings.playerTitlePos, preview)
    choice("Speed, subtitles, mute, lock", null, listOf("Bottom" to "Bottom", "Top" to "Top", "Menu" to "In the ⋮ menu"), Settings.playerExtras, preview)
    choice("Time", null, listOf("Under" to "Under the line", "Beside" to "Beside it", "Combined" to "1:13 / 2:10", "None" to "Hidden"), Settings.playerTime, preview)
    choice("Menus", null, listOf("Card" to "Floating card", "Sheet" to "Bottom sheet", "Side" to "Side panel"), Settings.playerMenuStyle, preview)
    toggle("Skip buttons", "Double-tap the sides still skips", Settings.playerSkipButtons, preview)
    fine {
        int("Edge margin", Settings.playerEdge, 4..40, preview) { "$it dp" }
        int("Button spacing", Settings.playerGap, 0..32, preview, step = 2) { "$it dp" }
    }

    section("Buttons")
    choice("Style", null, opts("Bare", "Solid", "Outline", "Tint"), Settings.playerButtonStyle, preview)
    choice("Shape", null, opts("Circle", "Rounded", "Square"), Settings.playerButtonShape, preview)
    choice("Play button style", null, playStyles, Settings.playerPlayStyle, preview)
    fine {
        float("Play button size", Settings.playerPlaySize, 0.7f..1.6f, 0.05f, preview, ::pct)
        float("Button size", Settings.controlScale, 0.5f..1.6f, 0.05f, preview, ::pct)
        float("Icon size", Settings.playerIconScale, 0.8f..2.4f, 0.05f, preview, ::pct)
    }

    section("Title")
    choice("Under the title", null, listOf("Left" to "Time left", "Ends" to "Ends at", "Both" to "Both", "None" to "Nothing"), Settings.playerMeta, preview)
    fine {
        choice("Alignment", null, opts("Left", "Center"), Settings.playerTitleAlign, preview)
        toggle("Bold", null, Settings.playerTitleBold, preview)
        int("Size", Settings.playerTitleSize, 12..32, preview) { "$it sp" }
    }

    section("Seekbar and shading")
    toggle("Coloured seekbar", "Off: white", Settings.playerSeekAccent, preview)
    choice("Thumb", null, opts("Circle", "Bar", "None"), Settings.playerThumb, preview)
    choice("Shading", null, listOf("Both" to "Top and bottom", "Bottom" to "Bottom", "Dim" to "Dim all", "None" to "None"), Settings.playerScrim, preview)
    fine {
        int("Thickness", Settings.seekThickness, 1..8, preview) { "$it dp" }
        float("Track opacity", Settings.playerTrack, 0f..0.6f, 0.05f, preview, ::pct)
        float("Shading darkness", Settings.playerScrimStrength, 0f..1.6f, 0.05f, preview, ::pct)
    }
}

private fun Rows.playbackRows(actions: Actions) {
    choice("Part-watched videos", null, resumeModes, Settings.resumeMode)
    choice("Engine", "Auto picks per file; the others always use that engine", EngineKind.entries.map { it.name to it.label }, Settings.defaultEngine)
    if (Settings.defaultEngine.value != EngineKind.AUTO.name) {
        choice("Decoder", null, Decoder.entries.map { it.name to it.label }, Settings.defaultDecoder)
    }
    int("Double-tap skip", Settings.skipSeconds, 5..60, step = 5) { "$it s" }
    float("Hold speed", Settings.holdSpeed, 1.25f..4f, 0.25f) { "${fmt(it)}×" }
    float("Hide controls after", Settings.controlsHideSeconds, 1.5f..10f, 0.5f) { "${fmt(it)} s" }
    toggle("Glide after seeking", "When you let go, the picture rolls into place instead of freezing. Media3 only", Settings.glideAfterSeek)
    toggle("Rotate to fit the video", null, Settings.autoRotate)
    toggle("Mute in the Player tab", "Full screen always starts with sound", Settings.mutePlayerTab)
    toggle("Play in the background", "The sound goes on when you leave Aether or turn the screen off, with controls on the lock screen", Settings.backgroundPlay)
    fine {
        toggle("Switch engine when a file fails", "Moves to mpv at the same spot", Settings.switchOnError)
        toggle("Switch when playback stutters", "Steps to a lighter decoder if frames keep dropping", Settings.switchOnStutter)
        toggle("Remember what works", "Per file and per file type", Settings.rememberEngine)
        toggle("Cool down when warm", "Uses the lightest decoder if the phone heats up", Settings.thermalBackoff)
    }

    section("Quality extras (use more battery)")
    toggle("High-quality scaling (mpv)", "Sharper upscaling; warmer phone", Settings.mpvHighQuality)
    toggle("Deband (mpv)", "Smooths colour banding in dark scenes", Settings.mpvDeband)

    section("Auto memory")
    action("Forget what Auto learned", "Engine picks per file and type, and failed decoders", actions.onForget)
}

private fun Rows.gestureRows(actions: Actions) {
    section("Gestures")
    toggle("Brightness (swipe left side)", null, Settings.gestureBrightness)
    toggle("Volume (swipe right side)", null, Settings.gestureVolume)
    toggle("Seek (swipe sideways)", null, Settings.gestureSeek)
    toggle("Double-tap sides to skip", null, Settings.gestureDoubleTap)
    toggle("Pinch to zoom", null, Settings.gesturePinch)
    toggle("Hold for faster speed", null, Settings.gestureHold)
    int("Fast swipe seeks", Settings.swipeSeekSeconds, 30..600, step = 30) { "$it s" }
    action("Show the gesture guide again", "The next time a video opens in full screen", actions.onGuide)

    section("Subtitles")
    toggle("Show subtitles automatically", "In your phone's language, or untagged ones", Settings.subtitlesOn)
    float("Subtitle size", Settings.subtitleScale, 0.6f..2f, 0.1f, label = ::pct)
    choice("Font", "Styled (ASS) subtitles keep their own", SubtitleStyle.fonts.keys.map { it to it }, Settings.subtitleFont)
    choice("Colour", null, SubtitleStyle.colors.keys.map { it to it }, Settings.subtitleColor)
    int("Height above the bottom", Settings.subtitlePosition, 0..40, step = 2) { "$it%" }
    custom("Sample") {
        Box(Modifier.padding(horizontal = pageMargin(), vertical = 8.dp).fillMaxWidth().clip(Corners.Medium).background(Color(0xFF2B3446)).height(120.dp)) {
            CueText("This is how subtitles look", 120.dp)
        }
    }

    section("Online subtitles")
    choice("Language to look for", null, subtitleLanguages, Settings.subtitleLanguage)
    custom("OpenSubtitles key", "Needed to find subtitles online", content = actions.subtitleKey)
}
