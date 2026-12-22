package com.gray.player

import com.gray.player.data.Layout
import com.gray.player.data.Store

/** A named bundle of look settings, keyed by [Settings] key. Personal sizes (display, text, icon) are never part of one. */
class Look(val name: String, val blurb: String, val layout: Layout, val values: Map<String, Any>)

object Looks {
    private val base: Map<String, Any> = mapOf(
        "accent" to "Red", "background" to "OLED", "title_font" to "Slab", "title_size" to 26, "corner_radius" to 12,
        "show_borders" to false, "gallery_style" to "Grid", "nav_style" to "Split",
        "home_header" to "Large", "show_storage_pill" to false, "home_continue" to "Hero", "home_recent" to "Rail",
        "home_folders" to "Covers", "home_rail_width" to 216,
        "scope_style" to "Chips", "search_style" to "Icon", "grid_columns" to 2, "gap_across" to 10, "gap_down" to 18,
        "side_margin" to 16, "group_by" to "Month", "sticky_sections" to true,
        "labels" to "Below", "title_lines" to 1, "thumb_aspect" to "16:10", "thumb_fit" to "Fill", "tile_details" to "Short",
        "new_marker" to "Text", "show_resume_bar" to true, "dim_watched" to true,
        "folder_style" to "Stack", "folder_columns" to 2, "folder_aspect" to "3:2", "show_parent" to false,
        "settings_presets" to "Cards", "settings_style" to "List", "masonry_shape" to "Thumbnail shape",
        "resume_bar_height" to 4.5f, "dim_alpha" to 0.3f, "thumb_blur" to 18, "card_padding" to 10, "list_thumb_width" to 96,
        "name_size" to 14, "meta_size" to 12, "title_tracking" to -0.4f, "section_size" to 17, "section_spacing" to 8,
        "header_top" to 8, "header_bottom" to 12, "chip_height" to 36, "rail_gap" to 13, "hero_aspect" to "16:10",
        "hero_radius" to 20, "hero_title_size" to 16, "folder_badge" to 16, "stack_peek" to 10, "tree_indent" to 22, "preview_radius" to 20,
        "storage_style" to "Bar",
    )

    /** Settings that make up a look; changing any of them by hand turns the look into "Custom". */
    val knobs: Set<String> get() = base.keys

    private fun look(name: String, blurb: String, layout: Layout = Layout.GRID, vararg changes: Pair<String, Any>) =
        Look(name, blurb, layout, base + changes)

    val all = listOf(
        look(
            "Marquee", "Resume card, quick folders, then recents", Layout.GRID,
            "home_folders" to "Spaces",
            "title_size" to 34, "corner_radius" to 13, "show_storage_pill" to true, "home_rail_width" to 192,
            "gallery_style" to "Masonry", "search_style" to "Field", "gap_across" to 9, "folder_aspect" to "16:10",
            "show_parent" to true, "settings_presets" to "Posters",
        ),
        look(
            "Ledger", "Dense rows, sizes and counts", Layout.LIST,
            "title_size" to 22, "corner_radius" to 8, "nav_style" to "Bar", "home_header" to "Compact", "show_storage_pill" to true,
            "home_continue" to "List", "home_recent" to "Grid", "home_folders" to "List", "scope_style" to "Tabs",
            "search_style" to "Field", "tile_details" to "Full", "show_parent" to true, "settings_presets" to "Segmented",
            "settings_style" to "Grouped", "group_by" to "None",
        ),
        look(
            "Wall", "Pictures only, chrome floats", Layout.GRID,
            "corner_radius" to 4, "home_header" to "Chips", "home_continue" to "Dock", "home_recent" to "Wall",
            "home_folders" to "Chips", "gallery_style" to "Masonry", "search_style" to "Floating", "gap_across" to 4,
            "gap_down" to 4, "side_margin" to 4, "labels" to "Hidden", "thumb_aspect" to "Original", "new_marker" to "Tag",
            "folder_style" to "Mosaic", "folder_aspect" to "1:1", "settings_presets" to "Posters", "settings_style" to "Tiles",
        ),
        look(
            "Poster", "Portrait covers, names on the picture", Layout.GRID,
            "title_size" to 30, "corner_radius" to 14, "nav_style" to "Icons only", "home_continue" to "Rail",
            "home_rail_width" to 140, "home_folders" to "Grid", "grid_columns" to 3, "gap_across" to 8, "gap_down" to 8,
            "side_margin" to 12, "labels" to "Overlay", "title_lines" to 2, "thumb_aspect" to "2:3", "new_marker" to "Tag",
            "folder_style" to "Cover", "folder_columns" to 3, "folder_aspect" to "1:1", "settings_presets" to "Posters",
            "settings_style" to "Tiles",
        ),
        look(
            "Feed", "One column, big pictures, full details", Layout.BIG,
            "title_size" to 22, "corner_radius" to 10, "nav_style" to "Bar", "home_header" to "Compact", "home_continue" to "Rail",
            "home_recent" to "Feed", "home_rail_width" to 260, "home_folders" to "List", "grid_columns" to 1,
            "search_style" to "Field", "gap_down" to 22, "side_margin" to 12, "title_lines" to 2, "thumb_aspect" to "16:9",
            "tile_details" to "Full", "thumb_fit" to "Fit", "folder_style" to "Cover", "folder_columns" to 1,
            "folder_aspect" to "16:9", "settings_style" to "Grouped", "settings_presets" to "Segmented",
        ),
        look(
            "Quiet", "Text first, small pictures, no colour noise", Layout.LIST,
            "accent" to "White", "title_font" to "Condensed", "title_size" to 28, "corner_radius" to 2, "show_borders" to true,
            "gallery_style" to "Cards", "nav_style" to "Icons only", "home_continue" to "List", "home_recent" to "Off",
            "home_folders" to "Grid", "scope_style" to "Tabs", "tile_details" to "Full", "folder_style" to "Icon",
            "folder_aspect" to "16:10", "show_parent" to true, "settings_presets" to "Segmented",
        ),
    )

    fun apply(look: Look, store: Store) {
        Settings.applyLook(look.values)
        store.setLayout(look.layout)
        Settings.look.value = look.name
    }
}
