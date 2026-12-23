package com.gray.player

import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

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
    val Card: Color get() = if (dark) Color(0xFF26262E) else Color(0xFF1B1B22)
    val Pill: Color get() = if (dark) Color(0xFF31313B) else Color(0xFF26262F)
    val Hover: Color get() = if (dark) Color(0xFF3B3B47) else Color(0xFF30303B)
    val Text = Color(0xFFE7E7EA) // a touch off pure white: less glare on OLED black
    val Sub = Color(0xFFA1A1AA)
    val Dim = Color(0xFF9494A0) // 5:1 even on a card, readable for small meta text
    val Border: Color get() = if (Settings.showBorders.value) Color.White.copy(alpha = 0.12f) else Color.Transparent
    val BorderHi = Color.White.copy(alpha = 0.16f)
    /** Delete and the like: red, unless red is what every other button already looks like. */
    val Danger: Color get() = if (Indigo.run { red > 0.6f && green < 0.6f && blue < 0.6f }) Color(0xFFFF9F43) else Color(0xFFF87171)

    /** A folder in the accent colour has something new in it. */
    fun folderTint(new: Boolean): Color = if (new) Indigo else Sub
}

/** The only corner sizes besides the ones set in Settings; fully round is CircleShape. */
object Corners {
    val Small = RoundedCornerShape(8.dp)
    val Medium = RoundedCornerShape(12.dp)
    val Large = RoundedCornerShape(20.dp)
}

/** The least a finger needs: 48 dp on the real screen, also when "Display size" makes everything smaller. */
val TouchSize: Dp get() = (48 / Settings.uiScale.value.coerceAtMost(1f)).dp

/** The app's window in its own dp, so also right in split screen. */
@Composable
fun windowWidth(): Dp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }

/** Landscape phones, unfolded ones and tablets: tabs at the side, and things next to each other instead of below. */
@Composable
fun isWide(): Boolean = windowWidth() >= 600.dp

/** [base] columns on a phone held upright, and as many more as a wider window has room for. */
@Composable
fun columnsFor(base: Int): Int = base * (windowWidth() / 420.dp).roundToInt().coerceAtLeast(1)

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
        fontSize = AetherText.Caption,
        fontWeight = FontWeight.Medium,
        modifier = modifier,
    )
}

/** Icon size scaled by the "Icon size" setting. */
fun iconSize(base: Int): Dp = (base * Settings.iconScale.value).dp

/** The text sizes of everything that has no size of its own in Settings; nothing smaller than 12sp. */
object AetherText {
    val Headline = 20.sp
    val Title = 16.sp
    val Body = 14.sp
    val Caption = 12.sp
}
