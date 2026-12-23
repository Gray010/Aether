package com.gray.player

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp

/**
 * Aether palette, from Gray's design: OLED black and one app colour ([Indigo], whatever hue it has).
 * The colour's source and the background come from [Settings], so changing them repaints the app live.
 */
object Aether {
    val choices = linkedMapOf(
        "Indigo" to Color(0xFF818CF8),
        "Cyan" to Color(0xFF22D3EE),
        "Emerald" to Color(0xFF34D399),
        "Amber" to Color(0xFFFBBF24),
        "Pink" to Color(0xFFF472B6),
        "Violet" to Color(0xFFA78BFA),
        "Red" to Color(0xFFF87171),
        "White" to Color(0xFFF4F4F6),
    )
    private val dark get() = Settings.background.value == "Dark"

    /** The wallpaper's colour; null below Android 12. */
    var wallpaper by mutableStateOf<Color?>(null)
        internal set

    /** The app colour. */
    val Indigo: Color get() = appColour(
        Settings.appColor.value,
        choices[Settings.accent.value] ?: choices.getValue("Indigo"),
        wallpaper,
        Settings.lastVideoColor.value.takeIf { it != 0 }?.let { Color(it) },
    )
    val Emerald = Color(0xFF34D399)
    val Amber = Color(0xFFFBBF24)
    val Oled: Color get() = if (dark) Color(0xFF17171B) else Color(0xFF09090B)
    val Card: Color get() = if (dark) Color(0xFF202027) else Color(0xFF131318)
    val Pill: Color get() = if (dark) Color(0xFF2A2A33) else Color(0xFF1D1D25)
    val Hover: Color get() = if (dark) Color(0xFF34343E) else Color(0xFF24242E)
    val Text = Color(0xFFE7E7EA) // a touch off pure white: less glare on OLED black
    val Sub = Color(0xFFA1A1AA)
    val Dim = Color(0xFF8B8B94) // 5:1 on black, readable for small meta text
    val Border: Color get() = if (Settings.showBorders.value) Color.White.copy(alpha = 0.09f) else Color.Transparent
    val BorderHi = Color.White.copy(alpha = 0.16f)
    val Danger = Color(0xFFF87171)

    /** Folder colours stay fixed (not tied to the accent), picked by name so a folder keeps its colour. */
    private val folderColors = listOf(Color(0xFFFBBF24), Color(0xFF34D399), Color(0xFF818CF8), Color(0xFF22D3EE))
    fun folderColor(key: String) = folderColors[Math.floorMod(key.hashCode(), folderColors.size)]
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    FollowColourSources()
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Aether.Indigo,
            onPrimary = Aether.Oled,
            primaryContainer = lerp(Aether.Oled, Aether.Indigo, 0.3f),
            onPrimaryContainer = Aether.Text,
            secondary = Aether.Indigo,
            onSecondary = Aether.Oled,
            background = Aether.Oled,
            onBackground = Aether.Text,
            surface = Aether.Oled,
            onSurface = Aether.Text,
            onSurfaceVariant = Aether.Sub,
            surfaceContainerLowest = Aether.Oled,
            surfaceContainerLow = Aether.Card,
            surfaceContainer = Aether.Card,
            surfaceContainerHigh = Aether.Pill,
            surfaceContainerHighest = Aether.Hover,
            outline = Aether.BorderHi,
            outlineVariant = Aether.Border,
        ),
    ) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density * Settings.uiScale.value, density.fontScale * Settings.textScale.value)) {
            Surface(color = Aether.Oled, content = content)
        }
    }
}

@OptIn(ExperimentalTextApi::class)
private fun bold(res: Int) = FontFamily(Font(res, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))))

private val slab by lazy { bold(R.font.roboto_slab) }
val Condensed by lazy { bold(R.font.roboto_condensed) }

/** The font of screen titles and section headings, set by "Title font"; always used at weight 700. */
val titleFont: FontFamily
    get() = when (Settings.titleFont.value) {
        "Slab" -> slab
        "Condensed" -> Condensed
        else -> FontFamily.Default
    }

/** Section heading, e.g. "Recently added". */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Aether.Text,
        fontSize = Settings.sectionSize.value.sp,
        fontFamily = titleFont,
        fontWeight = FontWeight.Bold,
        modifier = modifier.semantics { heading() },
    )
}

/** Quiet secondary text for counts. */
@Composable
fun PillText(text: String, modifier: Modifier = Modifier, color: Color = Aether.Sub) {
    Text(
        text,
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = modifier,
    )
}

/** Icon size scaled by the "Icon size" setting. */
fun iconSize(base: Int): Dp = (base * Settings.iconScale.value).dp

/** The four text sizes of the player screens; nothing smaller than 12sp. */
object AetherText {
    val Title = 18.sp
    val Body = 14.sp
    val Label = 12.sp
    val Caption = 12.sp
}
