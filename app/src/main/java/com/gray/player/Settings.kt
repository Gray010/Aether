package com.gray.player

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/**
 * Every user-tunable option. Each value is Compose state, so the UI updates the moment it changes,
 * and each write goes straight to SharedPreferences.
 */
object Settings {
    private lateinit var prefs: SharedPreferences
    private val all = mutableListOf<Setting<*>>()
    /** True while a look or a reset writes many values, so they don't turn the look into "Custom". */
    private var applying = false

    class Setting<T : Any>(val key: String, val default: T) {
        private var state by mutableStateOf(default)
        var value: T
            get() = state
            set(v) {
                if (v == state) return // sliders report every finger movement, mostly without a new value
                state = v
                if (!applying && key in Looks.knobs) look.value = "Custom"
                if (::prefs.isInitialized) prefs.edit { write(key, v) }
            }

        init { all += this }

        @Suppress("UNCHECKED_CAST")
        fun load() {
            state = when (default) {
                is Boolean -> prefs.getBoolean(key, default)
                is Int -> prefs.getInt(key, default).let { stored -> migrate(key, stored).also { if (it != stored) prefs.edit { putInt(key, it) } } }
                is Float -> prefs.getFloat(key, default)
                is String -> {
                    val stored = prefs.getString(key, default) ?: default
                    migrate(key, stored).also { if (it != stored) prefs.edit { putString(key, it) } }
                }
                else -> default
            } as T
        }

        fun reset() { value = default }
    }

    private fun SharedPreferences.Editor.write(key: String, v: Any) {
        when (v) {
            is Boolean -> putBoolean(key, v)
            is Int -> putInt(key, v)
            is Float -> putFloat(key, v)
            is String -> putString(key, v)
        }
    }

    /** Renamed option values: "Crop" became "Fill" for Thumbnail fit. */
    fun migrate(key: String, value: String): String = if (key == "thumb_fit" && value == "Crop") "Fill" else value

    /** Below this the screens' edges can't line up with their headers. */
    const val MIN_SIDE_MARGIN = 12

    /** "Side margin" once went down to 0. */
    fun migrate(key: String, value: Int): Int = if (key == "side_margin") value.coerceAtLeast(MIN_SIDE_MARGIN) else value

    fun init(context: Context) {
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        all.forEach { it.load() }
        // Once: move the saved Home over to resume card, spaces, recents. It stays editable afterwards.
        if (!prefs.getBoolean("spaces_home", false)) {
            bulk {
                homeContinue.value = "Hero"
                homeFolders.value = "Spaces"
                if (homeRecent.value == "Off") homeRecent.value = "Rail"
                if (look.value != "Marquee") look.value = "Custom"
            }
            prefs.edit { putBoolean("spaces_home", true) }
        }
        // Once: the old default tab bar becomes the floating one; a style picked by hand stays, and Pill stays available.
        if (!prefs.getBoolean("split_bar", false)) {
            bulk { if (navStyle.value == "Pill") navStyle.value = "Split" }
            prefs.edit { putBoolean("split_bar", true) }
        }
    }

    fun resetAll() = bulk { all.forEach { it.reset() } }

    fun applyLook(values: Map<String, Any>) = bulk {
        @Suppress("UNCHECKED_CAST")
        all.forEach { s -> values[s.key]?.let { (s as Setting<Any>).value = it } }
    }

    private fun bulk(block: () -> Unit) {
        applying = true
        try { block() } finally { applying = false }
    }

    val defaults: Map<String, Any> get() = all.associate { it.key to it.default }

    // Playback
    val defaultEngine = Setting("default_engine", "AUTO")
    val defaultDecoder = Setting("default_decoder", "HARDWARE_COMPATIBLE")
    val switchOnError = Setting("switch_on_error", true)
    val switchOnStutter = Setting("switch_on_stutter", true)
    val rememberEngine = Setting("remember_engine", true)
    val thermalBackoff = Setting("thermal_backoff", true)
    /** On tapping a part-watched video: "Ask", "Resume" or "Start" over. */
    val resumeMode = Setting("resume_mode", "Ask")

    // Subtitles
    val subtitlesOn = Setting("subtitles_on", true)
    val mutePlayerTab = Setting("mute_player_tab", true)
    val subtitleScale = Setting("subtitle_scale", 1f)
    val subtitleFont = Setting("subtitle_font", "Sans") // see SubtitleStyle for this and the colour
    val subtitleColor = Setting("subtitle_color", "White")
    /** How far above the bottom edge, in percent of the picture's height. */
    val subtitlePosition = Setting("subtitle_position", 0)
    /** What "Find subtitles online" looks for. */
    val subtitleLanguage = Setting("subtitle_language", "en")
    /** The sound goes on, with controls on the lock screen, when Aether is left while playing. */
    val backgroundPlay = Setting("background_play", false)
    val autoRotate = Setting("auto_rotate", true)
    val skipSeconds = Setting("skip_seconds", 10)
    val holdSpeed = Setting("hold_speed", 2f)
    /** After a drag the picture rolls into its frame instead of standing still until that is decoded (Media3). */
    val glideAfterSeek = Setting("glide_after_seek", true)
    val swipeSeekSeconds = Setting("swipe_seek_seconds", 90)
    val controlsHideSeconds = Setting("controls_hide_seconds", 3.5f)
    val gestureBrightness = Setting("gesture_brightness", true)
    val gestureVolume = Setting("gesture_volume", true)
    val gestureSeek = Setting("gesture_seek", true)
    val gestureDoubleTap = Setting("gesture_double_tap", true)
    val gesturePinch = Setting("gesture_pinch", true)
    val gestureHold = Setting("gesture_hold", true)
    val mpvHighQuality = Setting("mpv_high_quality", false)
    val mpvDeband = Setting("mpv_deband", false)

    // Browser
    val startTab = Setting("start_tab", "HOME")
    val showHidden = Setting("show_hidden", false)
    /** The short tour of the player's gestures has been seen. */
    val gesturesSeen = Setting("gestures_seen", false)
    val tileMinWidth = Setting("tile_min_width", 160)

    // Gallery (defaults from Gray's Gallery explorer export, Dec 6)
    val galleryStyle = Setting("gallery_style", "Masonry") // Grid, Cards, Masonry
    val gridColumns = Setting("grid_columns", 2) // 0 = as many as fit
    val gapAcross = Setting("gap_across", 9)
    val gapDown = Setting("gap_down", 18)
    val sideMargin = Setting("side_margin", 16)
    val groupBy = Setting("group_by", "Month") // None, Day, Month, Folder
    val stickySections = Setting("sticky_sections", true)
    val labels = Setting("labels", "Below") // Below, Overlay, Hidden
    val titleLines = Setting("title_lines", 1)
    val lengthBadge = Setting("length_badge", true)
    val folderStyle = Setting("folder_style", "Stack") // Icon, Cover, Stack, Mosaic
    val folderColumns = Setting("folder_columns", 2)
    val folderAspect = Setting("folder_aspect", "16:10")
    val showParent = Setting("show_parent", true)
    val thumbAspect = Setting("thumb_aspect", "16:10")
    val thumbFit = Setting("thumb_fit", "Fill")
    val thumbBackdrop = Setting("thumb_backdrop", "Blur")
    val thumbFrame = Setting("thumb_frame", 0)
    val showResumeBar = Setting("show_resume_bar", true)
    val showLabels = Setting("show_labels", true)
    val dimWatched = Setting("dim_watched", true)
    val newDays = Setting("new_days", 7)
    val previewAutoplay = Setting("preview_autoplay", true)

    // Appearance
    /** Where the one app colour comes from. "Per video": cards, sheet and player each use their own video's colour. */
    val appColor = Setting("app_color", "Last played") // Last played, Wallpaper, Per video, Fixed
    /** The colour of "Fixed", and the last resort of the others. */
    val accent = Setting("accent", "Red")
    /** The last played video's colour (ARGB), kept so the app opens in it; 0 = none yet. */
    val lastVideoColor = Setting("last_video_color", 0)
    val background = Setting("background", "OLED")
    val cornerRadius = Setting("corner_radius", 13)
    val seekThickness = Setting("seek_thickness", 2)
    val controlScale = Setting("control_scale", 1f)
    val textScale = Setting("text_scale", 1f)
    /** Display size: scales everything (like the phone's DPI) inside Aether only. */
    val uiScale = Setting("ui_scale", 1f)
    val treeExpanded = Setting("tree_expanded", true)
    /** Also list videos in hidden (dot) and .nomedia folders; needs "All files access". */
    val scanHidden = Setting("scan_hidden", false)
    val iconScale = Setting("icon_scale", 1f)
    val titleSize = Setting("title_size", 30)
    val showBorders = Setting("show_borders", true)
    val showStoragePill = Setting("show_storage_pill", true)
    /** Height of the tab bar, without the system navigation-bar inset. */
    val navHeight = Setting("nav_height", 80)

    // Player look (designed in prototypes/player-mock.html; presets in player/PlayerLook.kt)
    val playerButtonStyle = Setting("player_button_style", "Bare") // Bare, Solid, Outline, Tint
    val playerButtonShape = Setting("player_button_shape", "Circle") // Circle, Rounded, Square
    val playerPlayStyle = Setting("player_play_style", "Pill") // Pill, Disc, White, Outline, Bare, Match
    val playerPlayPos = Setting("player_play_pos", "Center") // Left, Center, Right, Middle
    val playerSkipButtons = Setting("player_skip_buttons", false)
    val playerTitlePos = Setting("player_title_pos", "Top") // Top, Bottom, None
    val playerTitleAlign = Setting("player_title_align", "Center") // Left, Center
    val playerTitleBold = Setting("player_title_bold", true)
    val playerTitleSize = Setting("player_title_size", 20)
    val playerMeta = Setting("player_meta", "None") // Left, Ends, Both, None
    val playerTime = Setting("player_time", "Combined") // Under, Beside, Combined, None
    val playerThumb = Setting("player_thumb", "None") // Circle, Bar, None
    val playerExtras = Setting("player_extras", "Menu") // Bottom, Top, Menu: speed, subtitles, mute, lock
    val playerScrim = Setting("player_scrim", "Both") // Both, Bottom, Dim, None
    val playerScrimStrength = Setting("player_scrim_strength", 0.8f)
    val playerMenuStyle = Setting("player_menu_style", "Card") // Card, Sheet, Side
    val playerEdge = Setting("player_edge", 8)
    val playerGap = Setting("player_gap", 0)
    val playerPlaySize = Setting("player_play_size", 1.2f)
    val playerTrack = Setting("player_track", 0.3f)
    val playerSeekAccent = Setting("player_seek_accent", true)
    val playerIconScale = Setting("player_icon_scale", 1.4f)

    /** The look currently in use: a preset name from [Looks], or "Custom" once any look knob is changed. */
    val look = Setting("look", "Marquee")
    val titleFont = Setting("title_font", "Slab") // Slab, Roboto, Condensed
    val navStyle = Setting("nav_style", "Split") // Split, Pill, Bar, Icons only
    val homeHeader = Setting("home_header", "Large") // Large, Compact, Chips
    val homeContinue = Setting("home_continue", "Hero") // Hero, Rail, List, Dock, Off
    val homeRecent = Setting("home_recent", "Rail") // Rail, Grid, Wall, Feed, Off
    val homeFolders = Setting("home_folders", "Spaces") // Spaces (above the recents), Covers, Grid, List, Chips, Off
    val homeRailWidth = Setting("home_rail_width", 192)
    val scopeStyle = Setting("scope_style", "Chips") // Chips, Tabs
    val searchStyle = Setting("search_style", "Field") // Icon, Field, Floating
    val tileDetails = Setting("tile_details", "Short") // Full, Short, None
    val newMarker = Setting("new_marker", "Text") // Text, Tag, Off
    /** Masonry tiles: "Thumbnail shape" keeps the chosen shape, "Original" follows each video. */
    val masonryShape = Setting("masonry_shape", "Thumbnail shape")

    // Fine tuning: the sizes the screens used to hard-code
    val resumeBarHeight = Setting("resume_bar_height", 4.5f)
    val dimAlpha = Setting("dim_alpha", 0.3f)
    val thumbBlur = Setting("thumb_blur", 18)
    val cardPadding = Setting("card_padding", 10)
    val listThumbWidth = Setting("list_thumb_width", 96)
    val nameSize = Setting("name_size", 14)
    val metaSize = Setting("meta_size", 12)
    val titleTracking = Setting("title_tracking", -0.4f)
    val sectionSize = Setting("section_size", 17)
    val sectionSpacing = Setting("section_spacing", 8)
    val headerTop = Setting("header_top", 8)
    val headerBottom = Setting("header_bottom", 12)
    val chipHeight = Setting("chip_height", 36)
    val railGap = Setting("rail_gap", 13)
    val heroAspect = Setting("hero_aspect", "16:10")
    val heroRadius = Setting("hero_radius", 20)
    val heroTitleSize = Setting("hero_title_size", 16)
    val folderBadge = Setting("folder_badge", 16)
    val stackPeek = Setting("stack_peek", 10)
    val treeIndent = Setting("tree_indent", 22)
    val previewRadius = Setting("preview_radius", 20)
    val storageStyle = Setting("storage_style", "Bar") // Bar, Text

    /** Tile shape for a video; [masonry] tiles follow the video's own shape when "Masonry tiles" says Original. */
    fun thumbRatio(width: Int, height: Int, masonry: Boolean = false): Float = when {
        (thumbAspect.value == "Original" || masonry && masonryShape.value == "Original") && width > 0 && height > 0 ->
            (width.toFloat() / height).coerceIn(0.5f, 2.4f)
        height > width && thumbRatio > 1f -> 1f / thumbRatio // portrait clip gets a portrait tile of the same proportions
        else -> thumbRatio
    }

    val folderRatio: Float get() = ratioOf(folderAspect.value)
    val thumbRatio: Float get() = ratioOf(thumbAspect.value)

    fun ratioOf(name: String): Float =
        when (name) {
            "3:2" -> 3f / 2f
            "2:3" -> 2f / 3f
            "16:9" -> 16f / 9f
            "4:3" -> 4f / 3f
            "1:1" -> 1f
            else -> 16f / 10f
        }
}
