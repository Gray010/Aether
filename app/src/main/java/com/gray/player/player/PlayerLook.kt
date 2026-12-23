package com.gray.player.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gray.player.Aether
import com.gray.player.AetherText
import com.gray.player.Corners
import com.gray.player.Settings
import com.gray.player.TouchSize
import com.gray.player.browse.AppIcons
import com.gray.player.browse.SeekBar
import com.gray.player.browse.formatDuration
import com.gray.player.titleFont
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/** The named starting points from the design mock. Each one sets every player-look setting; all stay editable. */
object PlayerLook {
    val presets = listOf("Yours", "Stage", "Thumb", "Light", "Chips")

    fun apply(name: String) = with(Settings) {
        playerButtonStyle.value = "Bare"; playerButtonShape.value = "Circle"; playerPlayStyle.value = "Pill"
        playerPlayPos.value = "Center"; playerSkipButtons.value = false; playerTitlePos.value = "Top"
        playerTitleAlign.value = "Center"; playerTitleBold.value = true
        playerTitleSize.value = 20; playerMeta.value = "None"; playerTime.value = "Combined"; playerThumb.value = "None"
        playerExtras.value = "Menu"; playerScrim.value = "Bottom"; playerScrimStrength.value = 0.8f
        playerMenuStyle.value = "Card"; playerEdge.value = 8; playerGap.value = 0; playerPlaySize.value = 1.2f
        playerTrack.value = 0.15f; playerSeekAccent.value = true; playerIconScale.value = 1.8f
        controlScale.value = 0.9f; seekThickness.value = 2; subtitleScale.value = 0.8f
        when (name) {
            "Stage" -> { playerPlayPos.value = "Middle"; playerPlaySize.value = 1.3f; playerScrim.value = "Dim"; playerMenuStyle.value = "Sheet" }
            "Thumb" -> {
                playerPlayPos.value = "Right"; playerTitlePos.value = "Bottom"; playerTitleAlign.value = "Left"
                playerMeta.value = "Ends"; playerMenuStyle.value = "Side"
            }
            "Light" -> {
                playerPlayStyle.value = "Outline"; playerTitleBold.value = false
                playerScrim.value = "None"; playerTrack.value = 0.1f
            }
            "Chips" -> {
                playerExtras.value = "Top"; playerButtonStyle.value = "Tint"; playerButtonShape.value = "Rounded"
                playerGap.value = 6; playerMenuStyle.value = "Sheet"
            }
            else -> Unit
        }
    }
}

/** The accent of the video on screen, set by [PlayerScreen]; null outside it. */
internal val LocalVideoAccent = compositionLocalOf<Color?> { null }
internal val lookAccent: Color @Composable get() = LocalVideoAccent.current ?: Aether.Indigo
private val Ink = Color(0xFF0B0B10)
private val MenuBg = Color(0xF00E0E12)
private val MetaColor = Color(0xFFC4C4CC)

/** Icon size for player controls: base × 0.7 × button size × player icon size. */
internal fun lookIcon(base: Int): Dp = (base * 0.7f * Settings.controlScale.value * Settings.playerIconScale.value).dp

private fun lookShape(pill: Boolean = false): Shape = when (Settings.playerButtonShape.value) {
    "Rounded" -> if (pill) Corners.Medium else Corners.Medium
    "Square" -> Corners.Small
    else -> CircleShape
}

/** The button background for the chosen style; "Bare" draws nothing behind the icon. */
@Composable
private fun Modifier.skin(pill: Boolean = false): Modifier {
    val shape = lookShape(pill)
    return when (Settings.playerButtonStyle.value) {
        "Solid" -> clip(shape).background(Color(0xD1121216))
        "Outline" -> clip(shape).border(1.5.dp, Color.White.copy(alpha = 0.75f), shape)
        "Tint" -> clip(shape).background(lerp(Color.Black.copy(alpha = 0.6f), lookAccent, 0.3f))
        else -> this
    }
}

/** Press feedback: shrink a little, no ripple. */
internal fun Modifier.pressScale(pressed: Boolean): Modifier =
    graphicsLayer { scaleX = if (pressed) 0.94f else 1f; scaleY = if (pressed) 0.94f else 1f }

/** A control in the chosen button style, drawn at ~70% of 48 dp × button size inside a tap box of at least 48 dp. */
@Composable
internal fun LookButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, flipX: Boolean = false, number: Int? = null, onClick: () -> Unit) {
    val visual = (48 * 0.7f * Settings.controlScale.value).dp
    val source = androidx.compose.runtime.remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier.size(maxOf(TouchSize, visual)).clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(visual).pressScale(pressed).skin(), contentAlignment = Alignment.Center) {
            Icon(
                icon, label, tint = Color.White,
                modifier = Modifier.size(lookIcon(24)).then(if (flipX) Modifier.graphicsLayer(scaleX = -1f) else Modifier),
            )
            if (number != null) {
                // Part of the drawing: it grows with the icon, not with the text size.
                val inside = with(LocalDensity.current) { (lookIcon(24) * 0.3f).toSp() }
                Text(
                    "$number", color = Color.White, fontSize = inside, lineHeight = inside, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                    modifier = Modifier.offset(y = lookIcon(24) * 0.04f).clearAndSetSemantics {},
                )
            }
        }
    }
}

@Composable
private fun LookTextButton(text: String, onClick: () -> Unit) {
    val h = (48 * 0.7f * Settings.controlScale.value).dp
    Box(Modifier.height(TouchSize).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.height(h).skin(pill = true).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text(text, color = Color.White, fontSize = AetherText.Body, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun PlayButton(playing: Boolean, onClick: () -> Unit) {
    val cs = Settings.controlScale.value
    val ps = Settings.playerPlaySize.value
    val icon = if (playing) AppIcons.Pause else Icons.Filled.PlayArrow
    val label = if (playing) "Pause" else "Play"
    val iconSize = lookIcon(28) * ps
    val source = androidx.compose.runtime.remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        Modifier.defaultMinSize(TouchSize, TouchSize).clickable(interactionSource = source, indication = null, onClick = onClick).pressScale(pressed),
        contentAlignment = Alignment.Center,
    ) {
        when (val style = Settings.playerPlayStyle.value) {
            "Pill", "Outline" -> {
                val pillShape = CircleShape
                val filled = style == "Pill"
                Row(
                    Modifier.height((44 * ps * cs).dp).clip(pillShape)
                        .then(if (filled) Modifier.background(lookAccent) else Modifier.border(1.5.dp, Color.White.copy(alpha = 0.8f), pillShape))
                        .padding(start = (12 * ps).dp, end = (18 * ps).dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val c = if (filled) Ink else Color.White
                    Icon(icon, null, tint = c, modifier = Modifier.size(lookIcon(26) * ps))
                    Text(label, color = c, fontSize = (15 * ps).sp, fontWeight = FontWeight.Bold)
                }
            }
            "Disc", "White" -> Box(
                Modifier.size((56 * ps * cs).dp).clip(CircleShape).background(if (style == "Disc") lookAccent else Color.White),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, label, tint = Ink, modifier = Modifier.size(iconSize)) }
            "Bare" -> Icon(icon, label, tint = Color.White, modifier = Modifier.size(iconSize * 1.3f))
            else -> Box(Modifier.size((56 * ps * cs).dp).skin(), contentAlignment = Alignment.Center) {
                Icon(icon, label, tint = Color.White, modifier = Modifier.size(iconSize))
            }
        }
    }
}

/** Shading behind the controls, in the chosen style. */
@Composable
internal fun BoxScope.LookScrim() {
    val s = Settings.playerScrimStrength.value
    val black = { a: Float -> Color.Black.copy(alpha = (a * s).coerceIn(0f, 1f)) }
    when (Settings.playerScrim.value) {
        "Both" -> {
            Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().fillMaxHeight(0.4f).background(Brush.verticalGradient(listOf(black(0.75f), Color.Transparent))))
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.45f).background(Brush.verticalGradient(listOf(Color.Transparent, black(0.8f)))))
        }
        "Bottom" -> Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.55f).background(Brush.verticalGradient(listOf(Color.Transparent, black(0.85f)))))
        "Dim" -> Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = (0.45f * s).coerceIn(0f, 0.9f))))
    }
}

private fun metaText(positionMs: Long, durationMs: Long, speed: Float): String {
    val leftMs = ((durationMs - positionMs).coerceAtLeast(0) / speed).toLong()
    val min = (leftMs / 60000f).roundToInt()
    val left = (if (min >= 60) "${min / 60} h ${min % 60} min left" else "$min min left") +
        if (speed != 1f) " at ${speed.toString().removeSuffix(".0")}×" else ""
    val ends = "ends " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(System.currentTimeMillis() + leftMs))
    return when (Settings.playerMeta.value) {
        "Left" -> left
        "Ends" -> ends
        "Both" -> "$left  ·  $ends"
        else -> ""
    }
}

/** Shading alone doesn't save white text from a white frame. */
private val textShadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 1f), 6f)

@Composable
private fun TitleBlock(title: String, position: () -> Long, durationMs: Long, speed: Float, modifier: Modifier = Modifier) {
    val center = Settings.playerTitleAlign.value == "Center"
    val weight = if (Settings.playerTitleBold.value) 700 else 500
    val shadow = textShadow
    Column(modifier, horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start) {
        Text(
            title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = if (center) TextAlign.Center else TextAlign.Start,
            style = TextStyle(
                fontFamily = titleFont, fontWeight = FontWeight(weight),
                fontSize = Settings.playerTitleSize.value.sp, shadow = shadow,
            ),
        )
        if (Settings.playerMeta.value != "None") {
            Text(metaText(position(), durationMs, speed), color = MetaColor, fontSize = AetherText.Body, style = TextStyle(shadow = shadow))
        }
    }
}

@Composable
private fun TimeText(text: String, dim: Boolean = false) =
    Text(text, color = if (dim) Aether.Text.copy(alpha = 0.65f) else Aether.Text, fontSize = AetherText.Caption, fontWeight = FontWeight.Medium, style = TextStyle(shadow = textShadow))

/** "1:13:06 / 2:10:43" in its own scope, so the 4 Hz clock redraws only this. */
@Composable
private fun CombinedTime(position: () -> Long, durationMs: Long) {
    Row {
        TimeText(formatDuration(position()))
        TimeText(" / ${formatDuration(durationMs)}", dim = true)
    }
}

@Composable
private fun SeekArea(position: () -> Long, durationMs: Long, onSeek: (Float) -> Unit, onSeekEnd: () -> Unit) {
    val now = position()
    val bar = @Composable { m: Modifier, h: Dp ->
        SeekBar(
            fraction = if (durationMs > 0) now.toFloat() / durationMs else 0f,
            onSeek = onSeek, onSeekEnd = onSeekEnd, modifier = m,
            color = if (Settings.playerSeekAccent.value) lookAccent else Color.White,
            height = h, label = { formatDuration((it * durationMs).toLong()) },
            trackAlpha = Settings.playerTrack.value, thumb = Settings.playerThumb.value,
        )
    }
    when (Settings.playerTime.value) {
        "Under" -> Column {
            bar(Modifier, 32.dp)
            Row(Modifier.fillMaxWidth().offset(y = (-6).dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TimeText(formatDuration(now)); TimeText(formatDuration(durationMs))
            }
        }
        "Beside" -> Row(verticalAlignment = Alignment.CenterVertically) {
            TimeText(formatDuration(now))
            bar(Modifier.weight(1f).padding(horizontal = 12.dp), 40.dp)
            TimeText(formatDuration(durationMs))
        }
        else -> bar(Modifier, 32.dp)
    }
}

/**
 * Every control of the unlocked player, laid out and styled by the Player look settings.
 * [title] is null in the Player tab, which prints the title under the video. [broken] leaves only the top row: there is nothing to play.
 */
@Composable
internal fun BoxScope.LookControls(
    title: String?,
    playing: Boolean,
    position: () -> Long,
    durationMs: Long,
    speed: Float,
    muted: Boolean,
    inline: Boolean,
    onBack: (() -> Unit)?,
    onFullscreen: (() -> Unit)?,
    onPlayPause: () -> Unit,
    onSkip: (forward: Boolean) -> Unit,
    onSeek: (Float) -> Unit,
    onSeekEnd: () -> Unit,
    onMute: () -> Unit,
    onLock: () -> Unit,
    onMenu: (String) -> Unit,
    onBottomHeight: (Int) -> Unit,
    broken: Boolean = false,
) {
    val edge = Settings.playerEdge.value.dp
    val gap = Settings.playerGap.value.dp
    val playPos = Settings.playerPlayPos.value
    val extrasAt = Settings.playerExtras.value
    val combined = Settings.playerTime.value == "Combined"

    val transport = @Composable {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (playPos == "Left" || playPos == "Right") gap else gap * 2 + 8.dp),
        ) {
            if (Settings.playerSkipButtons.value) LookButton(AppIcons.Replay, "Back ${Settings.skipSeconds.value} seconds", number = Settings.skipSeconds.value) { onSkip(false) }
            PlayButton(playing, onPlayPause)
            if (Settings.playerSkipButtons.value) LookButton(AppIcons.Replay, "Forward ${Settings.skipSeconds.value} seconds", flipX = true, number = Settings.skipSeconds.value) { onSkip(true) }
        }
    }
    val extras = @Composable {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
            LookTextButton("${speed.toString().removeSuffix(".0")}×") { onMenu("speed") }
            LookButton(AppIcons.ClosedCaption, "Subtitles") { onMenu("subs") }
            LookButton(if (muted) AppIcons.VolumeOff else AppIcons.VolumeUp, if (muted) "Unmute" else "Mute", onClick = onMute)
            LookButton(AppIcons.LockOpen, "Lock controls", onClick = onLock)
        }
    }
    val time = @Composable { if (combined) CombinedTime(position, durationMs) }

    // Top: back, title, then extras (if on top), full screen, the menu and the engine.
    Row(
        Modifier.align(Alignment.TopStart).fillMaxWidth().padding(horizontal = edge, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        if (onBack != null) LookButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onClick = onBack)
        Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            if (title != null && Settings.playerTitlePos.value == "Top") TitleBlock(title, position, durationMs, speed, Modifier.fillMaxWidth())
        }
        if (extrasAt == "Top") extras()
        if (onFullscreen != null) {
            LookButton(if (inline) AppIcons.Fullscreen else AppIcons.FullscreenExit, if (inline) "Full screen" else "Exit full screen", onClick = onFullscreen)
        }
        LookButton(AppIcons.MoreVert, "More") { onMenu("more") }
        LookButton(AppIcons.Settings, "Engine settings") { onMenu("engine") }
    }

    if (broken) return
    if (playPos == "Middle") Box(Modifier.align(Alignment.Center)) { transport() }

    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { onBottomHeight(it.height) }
            .padding(start = edge, end = edge, bottom = 8.dp),
    ) {
        if (title != null && Settings.playerTitlePos.value == "Bottom") {
            TitleBlock(title, position, durationMs, speed, Modifier.fillMaxWidth().padding(bottom = 4.dp))
        }
        SeekArea(position, durationMs, onSeek, onSeekEnd)
        val extrasHere = extrasAt == "Bottom"
        when (playPos) {
            "Left" -> Row(verticalAlignment = Alignment.CenterVertically) {
                transport(); Spacer(Modifier.width(8.dp)); time(); Spacer(Modifier.weight(1f)); if (extrasHere) extras()
            }
            "Right" -> Row(verticalAlignment = Alignment.CenterVertically) {
                time(); Spacer(Modifier.weight(1f)); if (extrasHere) extras(); Spacer(Modifier.width(8.dp)); transport()
            }
            "Middle" -> if (combined || extrasHere) Row(Modifier.heightIn(min = TouchSize), verticalAlignment = Alignment.CenterVertically) {
                time(); Spacer(Modifier.weight(1f)); if (extrasHere) extras()
            }
            else -> BoxWithConstraints(Modifier.fillMaxWidth()) {
                // Narrow screens stack the extras under the play button instead of crowding it.
                if (extrasHere && maxWidth < 560.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        transport()
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { time(); Spacer(Modifier.weight(1f)); extras() }
                    }
                } else {
                    Box(Modifier.fillMaxWidth().heightIn(min = TouchSize), contentAlignment = Alignment.Center) {
                        Box(Modifier.align(Alignment.CenterStart)) { time() }
                        transport()
                        if (extrasHere) Box(Modifier.align(Alignment.CenterEnd)) { extras() }
                    }
                }
            }
        }
    }
}

/** A player menu in the chosen menu style: a floating card, a bottom sheet or a side panel. Tapping outside closes it. */
@Composable
internal fun BoxScope.LookMenu(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val style = Settings.playerMenuStyle.value
    Box(
        Modifier.fillMaxSize().background(if (style == "Card") Color.Transparent else Color.Black.copy(alpha = 0.35f))
            .clickable(interactionSource = null, indication = null, onClick = onDismiss),
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val panel = when (style) {
            "Sheet" -> Modifier.align(Alignment.BottomCenter).widthIn(max = 520.dp).fillMaxWidth()
                .heightIn(max = maxHeight * 0.75f).clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            "Side" -> Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(300.dp)
                .clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp))
            else -> {
                val r = when (Settings.playerButtonShape.value) { "Rounded" -> 14.dp; "Square" -> 6.dp; else -> 18.dp }
                Modifier.align(Alignment.TopEnd).padding(top = 56.dp, end = 12.dp).widthIn(min = 220.dp, max = 340.dp)
                    .heightIn(max = maxHeight - 70.dp).clip(RoundedCornerShape(r))
            }
        }
        Column(
            panel.background(MenuBg)
                .clickable(interactionSource = null, indication = null, onClick = {}) // taps inside don't close it
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (style == "Card") 8.dp else 12.dp, vertical = if (style == "Side") 18.dp else 8.dp),
        ) {
            if (style == "Sheet") {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 2.dp, bottom = 10.dp).size(36.dp, 4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)))
            }
            content()
        }
    }
}

@Composable
internal fun MenuHeader(text: String) {
    val font = titleFont
    Text(text, color = Color(0xFF9A9AA3), fontSize = AetherText.Body, fontWeight = FontWeight.Bold, fontFamily = font, modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp))
}

@Composable
internal fun MenuDivider() = Box(Modifier.padding(vertical = 6.dp, horizontal = 4.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))

/** A row: [checked] null shows [icon] (if any), otherwise a tick column; [value] sits on the right. */
@Composable
internal fun MenuItem(text: String, icon: ImageVector? = null, checked: Boolean? = null, value: String? = null, onClick: () -> Unit) {
    val on = checked == true
    Row(
        Modifier.fillMaxWidth().heightIn(min = TouchSize).clip(Corners.Medium).clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when {
            checked != null -> Box(Modifier.size(22.dp)) { if (on) Icon(Icons.Filled.Check, null, tint = lookAccent, modifier = Modifier.size(20.dp)) }
            icon != null -> Icon(icon, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
        }
        Text(text, color = if (on) lookAccent else Color(0xFFECECEF), fontSize = AetherText.Body, modifier = Modifier.weight(1f))
        if (value != null) Text(value, color = Color(0xFF9A9AA3), fontSize = AetherText.Body)
    }
}

/** A wrapping row of pill choices; the selected one is filled with the accent. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MenuChips(labels: List<String>, selected: Int, onPick: (Int) -> Unit) {
    FlowRow(
        Modifier.padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.heightIn(min = 40.dp).widthIn(min = TouchSize).clip(CircleShape)
                    .background(if (on) lookAccent else Color.White.copy(alpha = 0.08f))
                    .clickable { onPick(i) }.padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = if (on) Ink else Color(0xFFECECEF), fontSize = AetherText.Body, fontWeight = FontWeight.Medium) }
        }
    }
}
