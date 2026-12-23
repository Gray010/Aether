package com.gray.player.settings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import com.gray.player.Settings
import com.gray.player.data.Layout
import com.gray.player.data.Store
import kotlin.math.roundToInt

/** A row that only shows with "Show fine-tuning" on: a size or gap most people never touch. */
internal fun LazyListScope.fine(content: @Composable () -> Unit) {
    if (Settings.fineTuning.value) item { content() }
}

private fun opts(vararg names: String) = names.map { it to it }

private fun pct(f: Float) = "${(f * 100).roundToInt()}%"

internal fun LazyListScope.lookKnobs() {
    item { Swatches("Accent", Settings.accent, Preview.Accent) }
    item { Toggle("Accent from video", "The resume card, long-press sheet and player use each video's own colour", Settings.accentFromVideo, Preview.Continue) }
    item { Swatches("Play button and highlights", Settings.highlight, Preview.Accent) }
    item { Choice("Background", null, listOf("OLED" to "OLED black", "Dark" to "Dark grey"), Settings.background, Preview.Accent) }
    item { Choice("Title font", null, opts("Slab", "Roboto", "Condensed"), Settings.titleFont, Preview.Header) }
    item { IntSlider("Title size", Settings.titleSize, 18..40, preview = Preview.Header) { "$it sp" } }
    item { FloatSlider("Display size", Settings.uiScale, 0.7f..1.3f, 0.05f, Preview.Display, ::pct) }
    item { FloatSlider("Text size", Settings.textScale, 0.8f..1.4f, 0.05f, Preview.Tile, ::pct) }
    item { FloatSlider("Icon size", Settings.iconScale, 0.8f..1.6f, 0.05f, Preview.Nav, ::pct) }
    item { IntSlider("Corner roundness", Settings.cornerRadius, 0..28, preview = Preview.Tile) { "$it dp" } }
    item { Toggle("Card borders", null, Settings.showBorders, Preview.Tile) }
}

internal fun LazyListScope.headerKnobs() {
    item { Choice("Header", "Large, Compact (smaller titles) or Chips (Home only)", opts("Large", "Compact", "Chips"), Settings.homeHeader, Preview.Header) }
    fine { FloatSlider("Title letter spacing", Settings.titleTracking, -1f..1f, 0.1f, Preview.Header) { "${fmt(it)} sp" } }
    fine { IntSlider("Space above header", Settings.headerTop, 0..24, preview = Preview.Header) { "$it dp" } }
    fine { IntSlider("Space below header", Settings.headerBottom, 0..32, preview = Preview.Header) { "$it dp" } }
    fine { IntSlider("Section heading size", Settings.sectionSize, 14..24, preview = Preview.Recent) { "$it sp" } }
    fine { IntSlider("Space above sections", Settings.sectionSpacing, 0..32, preview = Preview.Recent) { "$it dp" } }
    fine { IntSlider("Chip height", Settings.chipHeight, 28..48, preview = Preview.Chips) { "$it dp" } }
}

internal fun LazyListScope.tabKnobs() {
    item { Choice("Tab bar", null, opts("Split", "Pill", "Bar", "Icons only"), Settings.navStyle, Preview.Nav) }
    // The floating bar has one height.
    if (Settings.navStyle.value != "Split") fine { IntSlider("Tab bar height", Settings.navHeight, 56..96, step = 4, preview = Preview.Nav) { "$it dp" } }
}

internal fun LazyListScope.homeKnobs() {
    item { Choice("Open on", null, listOf("HOME" to "Home", "FILES" to "Files", "PLAYER" to "Player"), Settings.startTab) }
    item { Toggle("Storage meter", "Videos, folders and used space", Settings.showStoragePill, Preview.Storage) }
    item { Choice("Storage meter style", null, opts("Bar", "Text"), Settings.storageStyle, Preview.Storage) }
    item { Choice("Continue watching", null, opts("Hero", "Rail", "List", "Dock", "Off"), Settings.homeContinue, Preview.Continue) }
    item { Choice("Recently added", null, opts("Rail", "Grid", "Wall", "Feed", "Off"), Settings.homeRecent, Preview.Recent) }
    item { Choice("Folders", "Spaces sit above the recents", opts("Spaces", "Covers", "Grid", "List", "Chips", "Off"), Settings.homeFolders, Preview.Folders) }
    fine { IntSlider("Rail tile width", Settings.homeRailWidth, 120..300, step = 4, preview = Preview.Recent) { "$it dp" } }
    fine { IntSlider("Gap between rail tiles", Settings.railGap, 0..24, preview = Preview.Recent) { "$it dp" } }
    item { Choice("Resume card shape", null, opts("16:10", "16:9", "3:2", "4:3"), Settings.heroAspect, Preview.Continue) }
    fine { IntSlider("Resume card title size", Settings.heroTitleSize, 12..24, preview = Preview.Continue) { "$it sp" } }
    fine { IntSlider("Resume card corners", Settings.heroRadius, 0..32, preview = Preview.Continue) { "$it dp" } }
}

internal fun LazyListScope.filesKnobs(store: Store, layout: Layout) {
    item {
        val shown = when (layout) {
            Layout.GRID -> Settings.galleryStyle.value
            Layout.LIST -> "List"
            Layout.BIG -> "Big"
            Layout.TREE -> "Tree"
        }
        ChoiceRaw(
            "Layout", null, opts("Grid", "Cards", "Masonry", "List", "Big", "Tree"), shown,
            onSelect = { name ->
                Settings.look.value = "Custom"
                when (name) {
                    "List" -> store.setLayout(Layout.LIST)
                    "Big" -> store.setLayout(Layout.BIG)
                    "Tree" -> store.setLayout(Layout.TREE)
                    else -> { store.setLayout(Layout.GRID); Settings.galleryStyle.value = name }
                }
            },
            preview = Preview.Grid,
        )
    }
    item {
        Choice(
            "Masonry tile shape", "Thumbnail shape keeps the shape picked below; Original follows each video",
            listOf("Thumbnail shape" to "Thumbnail shape", "Original" to "Original"), Settings.masonryShape, Preview.Grid,
        )
    }
    item { Choice("Scope switch", null, opts("Chips", "Tabs"), Settings.scopeStyle, Preview.Scope) }
    item { Choice("Search", null, opts("Icon", "Field", "Floating"), Settings.searchStyle, Preview.Search) }
    item { IntSlider("Columns", Settings.gridColumns, 0..5, preview = Preview.Grid) { if (it == 0) "Auto" else "$it" } }
    fine { IntSlider("Gap across", Settings.gapAcross, 0..24, preview = Preview.Grid) { "$it dp" } }
    fine { IntSlider("Gap down", Settings.gapDown, 0..32, preview = Preview.Grid) { "$it dp" } }
    item { IntSlider("Side margin", Settings.sideMargin, 0..24, preview = Preview.Grid) { "$it dp" } }
    item { Choice("Group by", null, opts("None", "Day", "Month", "Folder"), Settings.groupBy, Preview.Group) }
    item { Toggle("Pin section titles while scrolling", null, Settings.stickySections, Preview.Sticky) }
    fine { IntSlider("Tree indent", Settings.treeIndent, 8..40, preview = Preview.Tree) { "$it dp" } }
}

internal fun LazyListScope.tileKnobs() {
    item { Choice("Video names", null, opts("Below", "Overlay", "Hidden"), Settings.labels, Preview.Tile) }
    item { IntSlider("Name lines", Settings.titleLines, 1..3, preview = Preview.Tile) { "$it" } }
    item { Choice("Thumbnail shape", null, opts("Original", "16:10", "16:9", "3:2", "4:3", "1:1", "2:3"), Settings.thumbAspect, Preview.Tile) }
    item { Choice("Thumbnail fit", null, listOf("Fit" to "Whole frame", "Fill" to "Fill tile"), Settings.thumbFit, Preview.Tile) }
    item { Choice("Empty space around the frame", "Blur needs Android 12 or newer", listOf("Black" to "Black", "Blur" to "Blurred frame"), Settings.thumbBackdrop, Preview.Tile) }
    fine { IntSlider("Blur strength", Settings.thumbBlur, 0..30, preview = Preview.Tile) { "$it dp" } }
    item { Choice("Details", null, opts("Full", "Short", "None"), Settings.tileDetails, Preview.Tile) }
    item { Choice("New marker", null, opts("Text", "Tag", "Off"), Settings.newMarker, Preview.Tile) }
    item { IntSlider("\"New\" for", Settings.newDays, 1..30, preview = Preview.Tile) { "$it days" } }
    item { Toggle("Show New / Watched labels", null, Settings.showLabels, Preview.Tile) }
    item { Toggle("Length on thumbnail", null, Settings.lengthBadge, Preview.Tile) }
    item { Toggle("Show resume bars", null, Settings.showResumeBar, Preview.TilePart) }
    fine { FloatSlider("Resume bar height", Settings.resumeBarHeight, 2f..10f, 0.5f, Preview.TilePart) { "${fmt(it)} dp" } }
    item { Toggle("Dim watched videos", null, Settings.dimWatched, Preview.TileWatched) }
    fine { FloatSlider("Dim strength", Settings.dimAlpha, 0.1f..0.8f, 0.05f, Preview.TileWatched) { pct(it) } }
    fine { IntSlider("Name size", Settings.nameSize, 12..20, preview = Preview.Tile) { "$it sp" } }
    fine { IntSlider("Details size", Settings.metaSize, 12..16, preview = Preview.Tile) { "$it sp" } }
    fine { IntSlider("Card padding", Settings.cardPadding, 0..20, preview = Preview.Grid) { "$it dp" } }
    fine { IntSlider("List thumbnail width", Settings.listThumbWidth, 64..160, step = 4, preview = Preview.Grid) { "$it dp" } }
}

internal fun LazyListScope.folderKnobs() {
    item { Choice("Folder look", null, opts("Icon", "Cover", "Stack", "Mosaic"), Settings.folderStyle, Preview.Folder) }
    item { IntSlider("Folder columns", Settings.folderColumns, 0..4, preview = Preview.Folder) { if (it == 0) "Auto" else "$it" } }
    item { Choice("Folder shape", null, opts("3:2", "16:10", "16:9", "4:3", "1:1"), Settings.folderAspect, Preview.Folder) }
    item { Toggle("Show parent folder", null, Settings.showParent, Preview.Folder) }
    fine { IntSlider("Folder badge size", Settings.folderBadge, 12..28, preview = Preview.Folder) { "$it dp" } }
    fine { IntSlider("Stack peek", Settings.stackPeek, 0..24, preview = Preview.Folder) { "$it dp" } }
    fine { IntSlider("Preview sheet corners", Settings.previewRadius, 0..32, preview = Preview.Sheet) { "$it dp" } }
}

internal fun LazyListScope.settingsScreenKnobs() {
    item { FineTuning() }
    item { Choice("Looks shown as", null, opts("Cards", "Segmented", "Posters"), Settings.settingsPresets, Preview.Looks) }
    item { Choice("Pages shown as", "Tiles open one group at a time; Grouped adds Quick settings on top", opts("List", "Tiles", "Grouped"), Settings.settingsStyle, Preview.Pages) }
}

@Composable
internal fun FineTuning() = Toggle("Show fine-tuning", "Also list the exact sizes, gaps and strengths", Settings.fineTuning)
