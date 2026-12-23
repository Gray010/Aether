package com.gray.player.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import com.gray.player.Settings

/** The subtitle look from Settings, in the form each engine wants: Compose draws Media3's, mpv draws its own. */
object SubtitleStyle {
    /** By name in Settings: what mpv calls the font among the phone's own, and the same one for Compose. */
    val fonts = linkedMapOf(
        "Sans" to ("Roboto" to FontFamily.SansSerif),
        "Serif" to ("Noto Serif" to FontFamily.Serif),
        "Mono" to ("Droid Sans Mono" to FontFamily.Monospace),
        "Casual" to ("Coming Soon" to FontFamily(android.graphics.Typeface.create("casual", android.graphics.Typeface.NORMAL))),
    )
    val colors = linkedMapOf(
        "White" to Color.White, "Grey" to Color(0xFFC8C8CE), "Yellow" to Color(0xFFFFE066), "Cyan" to Color(0xFF7DE3F4), "Green" to Color(0xFF9BE8A8),
    )
    private val font get() = fonts[Settings.subtitleFont.value] ?: fonts.getValue("Sans")
    val fontFamily: String get() = font.first
    val composeFont: FontFamily get() = font.second
    val color: Color get() = colors[Settings.subtitleColor.value] ?: Color.White
    val hex: String get() = "#%06X".format(color.toArgb() and 0xFFFFFF)
}
