package com.gray.player.player

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.provider.Settings as SystemSettings
import android.view.SurfaceView
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import java.util.Locale
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gray.player.Aether
import com.gray.player.AetherText
import com.gray.player.Settings
import com.gray.player.browse.AppIcons
import com.gray.player.browse.SeekBar
import com.gray.player.browse.formatDuration
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private val skipMs get() = Settings.skipSeconds.value * 1000L
private val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
private fun speedLabel(s: Float) = "${s.toString().removeSuffix(".0")}×"

/** Brightness chosen by swiping in the player, 0..1; null until then. Lives as long as the app process. */
private var sessionBrightness: Float? = null

private fun Activity.setBrightness(value: Float) {
    window.attributes = window.attributes.apply { screenBrightness = value }
}

/** Where the first swipe starts from, so the screen doesn't jump. */
private fun systemBrightness(context: Context): Float =
    (SystemSettings.System.getInt(context.contentResolver, SystemSettings.System.SCREEN_BRIGHTNESS, 128) / 255f).coerceIn(0.01f, 1f)

private enum class Drag { NONE, SEEK, BRIGHTNESS, VOLUME, ZOOM }

/**
 * The video with all its controls and gestures. [inline] is the Player tab's embedded view;
 * otherwise it fills the screen.
 */
@Composable
fun PlayerScreen(
    controller: PlaybackController,
    engine: Engine,
    onVideoSize: (Int, Int) -> Unit,
    onRotate: () -> Unit,
    onBack: (() -> Unit)?,
    inline: Boolean = false,
    onFullscreen: (() -> Unit)? = null,
) {
    val notice = controller.notice
    val context = LocalContext.current
    val activity = context as Activity
    val haptics = LocalHapticFeedback.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val state by engine.state.collectAsStateWithLifecycle()

    var controls by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(engine.positionMs) }
    var scrubbing by remember { mutableStateOf(false) }
    var overlay by remember { mutableStateOf<String?>(null) }
    var overlayAt by remember { mutableStateOf(Alignment.TopCenter) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var boosted by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    var controlsHeight by remember { mutableIntStateOf(0) }
    // Gesture readouts sit at the top, on the side where the gesture happens.
    fun show(text: String, at: Alignment = Alignment.TopCenter) { overlay = text; overlayAt = at }

    LaunchedEffect(state.videoWidth, state.videoHeight) {
        if (Settings.autoRotate.value && state.videoWidth > 0 && state.videoHeight > 0) onVideoSize(state.videoWidth, state.videoHeight)
    }
    // Poll the clock only while something on screen shows it, to keep the CPU idle during playback.
    LaunchedEffect(engine, controls, scrubbing) {
        while (controls && !scrubbing) {
            position = engine.positionMs
            delay(250)
        }
    }
    LaunchedEffect(controls, state.playing, scrubbing) {
        if (controls && state.playing && !scrubbing) {
            delay((Settings.controlsHideSeconds.value * 1000).toLong())
            controls = false
        }
    }
    // The Player tab starts a new video muted (setting), full screen with sound; applied once per loaded video.
    LaunchedEffect(engine) {
        if (controller.mutePending) {
            controller.mutePending = false
            controller.muted = inline && Settings.mutePlayerTab.value
        }
    }
    // Leaving mid-drag must end the drag, or the video stays held.
    DisposableEffect(engine) { onDispose { if (scrubbing) { scrubbing = false; engine.seekTo(position) } } }
    // Short waits after a seek are normal; a spinner flashing each time looks like a stutter.
    var spinner by remember { mutableStateOf(false) }
    LaunchedEffect(state.buffering) {
        if (state.buffering) delay(400)
        spinner = state.buffering
    }
    // The brightness set by swiping beats the system's for every video until the app closes; menus use the system's.
    DisposableEffect(activity) {
        sessionBrightness?.let(activity::setBrightness)
        onDispose { activity.setBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) }
    }
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(4000)
            controller.notice = null
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black).clipToBounds().then(if (state.playing) Modifier.keepScreenOn() else Modifier),
        contentAlignment = Alignment.Center) {
        val ratio = if (state.videoWidth > 0 && state.videoHeight > 0) {
            state.videoWidth.toFloat() / state.videoHeight
        } else {
            maxWidth / maxHeight
        }
        val fitWidth = if (maxWidth / maxHeight > ratio) maxHeight * ratio else maxWidth
        val fitHeight = fitWidth / ratio
        val fillZoom = (maxWidth / fitWidth).coerceAtLeast(maxHeight / fitHeight).coerceIn(1f, 4f)
        // SurfaceView ignores graphicsLayer scaling, so zoom by laying the surface out bigger than the screen.
        key(engine) {
            AndroidView(
                factory = { SurfaceView(it).also(engine::attach) },
                modifier = Modifier.requiredSize(fitWidth * zoom, fitHeight * zoom),
            )
        }

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(engine) {
                    detectTapGestures(
                        onTap = { controls = !controls },
                        onDoubleTap = { at ->
                            if (locked) return@detectTapGestures
                            val skipOn = Settings.gestureDoubleTap.value
                            when {
                                skipOn && at.x < size.width / 3f -> {
                                    engine.seekTo((engine.positionMs - skipMs).coerceAtLeast(0))
                                    show("−${Settings.skipSeconds.value} s", Alignment.TopStart)
                                }
                                skipOn && at.x > size.width * 2 / 3f -> {
                                    engine.seekTo(engine.positionMs + skipMs)
                                    show("+${Settings.skipSeconds.value} s", Alignment.TopEnd)
                                }
                                else -> if (engine.state.value.playing) engine.pause() else engine.play()
                            }
                        },
                        onLongPress = {
                            if (locked || !Settings.gestureHold.value) return@detectTapGestures
                            boosted = true
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            engine.setSpeed(Settings.holdSpeed.value)
                            show("${speedLabel(Settings.holdSpeed.value)} speed")
                        },
                        onPress = {
                            tryAwaitRelease()
                            if (boosted) {
                                boosted = false
                                engine.setSpeed(controller.speed)
                                overlay = null
                            }
                        },
                    )
                }
                .pointerInput(engine, inline) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (locked) return@awaitEachGesture
                        var mode = Drag.NONE
                        var total = Offset.Zero
                        val startPos = engine.positionMs
                        val maxVolume = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        val startVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                        val startBrightness = sessionBrightness ?: systemBrightness(context)
                        var target = startPos
                        var seekAt = startPos.toDouble()
                        var dragged = false
                        try { do {
                            val event = awaitPointerEvent()
                            if (Settings.gesturePinch.value && event.changes.count { it.pressed } >= 2 && !boosted) {
                                mode = Drag.ZOOM
                                zoom = (zoom * event.calculateZoom()).coerceIn(1f, 4f)
                                show("${(zoom * 100).roundToInt()}%")
                                event.changes.forEach { it.consume() }
                                continue
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (mode == Drag.ZOOM || boosted) continue
                            total += change.positionChange()
                            if (mode == Drag.NONE && total.getDistance() > viewConfiguration.touchSlop) {
                                mode = when {
                                    abs(total.x) > abs(total.y) -> if (Settings.gestureSeek.value) Drag.SEEK else Drag.NONE
                                    // Inline, vertical drags are left alone so the page can scroll.
                                    inline -> Drag.NONE
                                    down.position.x < size.width / 2f -> if (Settings.gestureBrightness.value) Drag.BRIGHTNESS else Drag.NONE
                                    else -> if (Settings.gestureVolume.value) Drag.VOLUME else Drag.NONE
                                }
                            }
                            when (mode) {
                                Drag.SEEK -> {
                                    val d = engine.state.value.durationMs
                                    val full = Settings.swipeSeekSeconds.value * 1000f / size.width.toDp().value
                                    val moved = dragSeekMs(change.positionChange().x.toDp().value, change.uptimeMillis - change.previousUptimeMillis, full)
                                    seekAt = (seekAt + moved).coerceIn(0.0, if (d > 0) d.toDouble() else Double.MAX_VALUE)
                                    target = seekAt.toLong()
                                    dragged = true
                                    engine.seekTo(target, exact = false)
                                    val delta = (target - startPos) / 1000f
                                    show("${if (delta >= 0) "+" else "−"}${String.format(Locale.US, "%.1f", abs(delta))} s  ·  ${formatDuration(target)}")
                                }
                                Drag.BRIGHTNESS -> {
                                    val b = (startBrightness - total.y / (size.height * 0.7f)).coerceIn(0.01f, 1f)
                                    sessionBrightness = b
                                    activity.setBrightness(b)
                                    show("Brightness ${(b * 100).roundToInt()}%", Alignment.TopStart)
                                }
                                Drag.VOLUME -> {
                                    val v = (startVolume - total.y / (size.height * 0.7f) * maxVolume).roundToInt()
                                        .coerceIn(0, maxVolume)
                                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                                    if (v > 0 && controller.muted) controller.muted = false
                                    show("Volume ${v * 100 / maxVolume.coerceAtLeast(1)}%", Alignment.TopEnd)
                                }
                                else -> Unit
                            }
                            if (mode != Drag.NONE) change.consume()
                        } while (event.changes.any { it.pressed }) } finally {
                            // Also when a second finger or a closing screen cuts the drag short, or the video stays held.
                            if (dragged) engine.seekTo(target)
                        }
                        if (mode != Drag.NONE) overlay = null
                    }
                },
        )

        // Subtitles ride just above the controls block (measured) while it shows, else sit low.
        val safeBottom = if (inline) 0.dp else WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
        val controlsDp = with(LocalDensity.current) { controlsHeight.toDp() }
        state.cue?.let { text ->
            Text(
                text, color = Color.White, textAlign = TextAlign.Center,
                style = TextStyle(
                    fontSize = (18 * Settings.subtitleScale.value).sp, fontWeight = FontWeight.Medium,
                    shadow = Shadow(Color.Black, Offset(0f, 2f), 6f),
                ),
                modifier = Modifier.align(Alignment.BottomCenter).padding(
                    start = 24.dp, end = 24.dp,
                    bottom = safeBottom + if (controls && !locked && controlsHeight > 0) controlsDp + 8.dp else 28.dp,
                ),
            )
        }
        val topInset = if (inline) Modifier else Modifier.safeDrawingPadding()
        overlay?.let { Pill(it, Modifier.align(overlayAt).then(topInset).padding(horizontal = 12.dp).padding(top = if (controls) 64.dp else 12.dp)) }
        notice?.let { Pill(it, Modifier.align(Alignment.TopCenter).then(topInset).padding(top = 112.dp)) }

        AnimatedVisibility(controls, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                // Soft scrims top and bottom keep the picture visible instead of dimming all of it; none while locked.
                if (!locked) {
                    Box(
                        Modifier.align(Alignment.TopCenter).fillMaxWidth().fillMaxHeight(0.3f)
                            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent))),
                    )
                    Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.6f)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)))),
                    )
                }
                Box(Modifier.fillMaxSize().then(if (inline) Modifier else Modifier.safeDrawingPadding())) {
                    if (locked) {
                        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Pill("Hold to unlock")
                            Spacer(Modifier.height(8.dp))
                            GlassButton(size = 56, onClick = {}, onLongClick = { locked = false; haptics.performHapticFeedback(HapticFeedbackType.LongPress) }) {
                                Icon(AppIcons.Lock, "Unlock", tint = Color.White, modifier = Modifier.size(ctlIcon(24)))
                            }
                        }
                    } else {
                        Row(
                            Modifier.align(Alignment.TopStart).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (onBack != null) {
                                GlassButton(size = 48, onClick = onBack) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(ctlIcon(24)))
                                }
                                Spacer(Modifier.width(8.dp))
                            }
                            // The Player tab prints the title under the video, so the small view keeps only the buttons.
                            if (inline) Spacer(Modifier.weight(1f)) else Text(
                                controller.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                fontSize = AetherText.Title, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f),
                            )
                            SpeedMenu(controller.speed) { controller.speed = it; engine.setSpeed(it) }
                            Spacer(Modifier.width(4.dp))
                            MoreMenu(engine, controller, filled = zoom > 1f, onToggleFit = { zoom = if (zoom > 1f) 1f else fillZoom }, onRotate = if (inline) null else onRotate)
                            Spacer(Modifier.width(4.dp))
                            EngineMenu(engine, controller)
                        }

                        Column(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { controlsHeight = it.height }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
                                // Own scope: the 4 Hz clock redraws only the time and the line, not every control.
                                SeekRow(
                                    position = { position },
                                    durationMs = state.durationMs,
                                    onSeek = {
                                        scrubbing = true
                                        position = (it * state.durationMs).toLong()
                                        engine.seekTo(position, exact = false)
                                    },
                                    onSeekEnd = {
                                        engine.seekTo(position)
                                        scrubbing = false
                                    },
                                )
                                Text(formatDuration(state.durationMs), color = Aether.Text, fontSize = AetherText.Label, fontWeight = FontWeight.Medium)
                                if (onFullscreen != null) {
                                    Spacer(Modifier.width(8.dp))
                                    GlassButton(size = 48, onClick = onFullscreen) {
                                        Icon(
                                            if (inline) AppIcons.Fullscreen else AppIcons.FullscreenExit,
                                            if (inline) "Full screen" else "Exit full screen",
                                            tint = Color.White, modifier = Modifier.size(ctlIcon(24)),
                                        )
                                    }
                                }
                            }
                            // One row under the seekbar; the skip/play group sits where the "Play button position" setting puts it.
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val mute = @Composable {
                                    GlassButton(size = 48, onClick = { controller.muted = !controller.muted }) {
                                        Icon(
                                            if (controller.muted) AppIcons.VolumeOff else AppIcons.VolumeUp,
                                            if (controller.muted) "Unmute" else "Mute",
                                            tint = Color.White, modifier = Modifier.size(ctlIcon(24)),
                                        )
                                    }
                                }
                                val lock = @Composable {
                                    GlassButton(size = 48, onClick = { locked = true; controls = true }) {
                                        Icon(AppIcons.LockOpen, "Lock controls", tint = Color.White, modifier = Modifier.size(ctlIcon(24)))
                                    }
                                }
                                val transport = @Composable { Transport(engine, state.playing, inline) }
                                val rest = @Composable { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { mute(); lock() } }
                                when (Settings.playPosition.value) {
                                    "Left" -> { transport(); rest() }
                                    "Right" -> { rest(); transport() }
                                    else -> { mute(); transport(); lock() }
                                }
                            }
                        }
                    }
                }
            }
        }
        // The one thing allowed in the centre: a small spinner while buffering, also with controls showing.
        if (spinner) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(32.dp), color = Color.White, strokeWidth = 3.dp)
        }
    }
}

/** Skip back, play/pause, skip forward. */
@Composable
private fun Transport(engine: Engine, playing: Boolean, inline: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (inline) 8.dp else 24.dp)) {
        GlassButton(size = 48, onClick = { engine.seekTo((engine.positionMs - skipMs).coerceAtLeast(0)) }) {
            Icon(AppIcons.Replay10, "Back ${Settings.skipSeconds.value} seconds", tint = Color.White, modifier = Modifier.size(ctlIcon(24)))
        }
        GlassButton(size = 64, primary = true, onClick = { if (playing) engine.pause() else engine.play() }) {
            Icon(
                if (playing) AppIcons.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play",
                tint = Color.White, modifier = Modifier.size(ctlIcon(32)),
            )
        }
        GlassButton(size = 48, onClick = { engine.seekTo(engine.positionMs + skipMs) }) {
            Icon(
                AppIcons.Replay10, "Forward ${Settings.skipSeconds.value} seconds", tint = Color.White,
                modifier = Modifier.size(ctlIcon(24)).graphicsLayer(scaleX = -1f),
            )
        }
    }
}

/**
 * Interactive pill/button look: smoked glass with an inner glow. A dark tint keeps white icons readable on any
 * frame, a soft glow just inside the rim and a brighter top edge make it read as glass. No accent colour.
 * Drawn once per size via drawWithCache; no drop shadow.
 */
@Composable
private fun RowScope.SeekRow(position: () -> Long, durationMs: Long, onSeek: (Float) -> Unit, onSeekEnd: () -> Unit) {
    val now = position()
    Text(formatDuration(now), color = Aether.Text, fontSize = AetherText.Label, fontWeight = FontWeight.Medium)
    SeekBar(
        fraction = if (durationMs > 0) now.toFloat() / durationMs else 0f,
        onSeek = onSeek,
        onSeekEnd = onSeekEnd,
        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        color = Color.White,
        height = 48.dp,
        label = { formatDuration((it * durationMs).toLong()) },
    )
}

private fun Modifier.glass(strength: Float, shape: Shape, primary: Boolean = false): Modifier {
    val k = strength / 0.18f // 0.18 is the default strength, which gives the reference look
    val glow = if (primary) 0.16f else 0.10f
    return this
        .clip(shape)
        .background(Aether.Glass.copy(alpha = (0.40f * k).coerceIn(0.15f, 0.9f)))
        .drawWithCache {
            // Both glass shapes are fully rounded (circle, 50% pill), so a round rect with r = h/2 traces them.
            val corner = CornerRadius(size.minDimension / 2)
            val glowColor = Color.White.copy(alpha = glow / 3)
            // Inner glow: edge-centred strokes, half clipped away, stack brightest at the rim and fade inwards.
            val glowWidths = listOf(5.dp.toPx(), 10.dp.toPx(), 16.dp.toPx())
            val rimWidth = 1.dp.toPx()
            val rim = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.12f)))
            onDrawBehind {
                glowWidths.forEach { drawRoundRect(glowColor, cornerRadius = corner, style = Stroke(it)) }
                val h = rimWidth / 2
                drawRoundRect(
                    rim, topLeft = Offset(h, h), size = Size(size.width - rimWidth, size.height - rimWidth),
                    cornerRadius = CornerRadius(corner.x - h), style = Stroke(rimWidth),
                )
            }
        }
}

/** Press feedback shared by every glass control: shrink a little, no ripple. */
private fun Modifier.pressScale(pressed: Boolean): Modifier =
    graphicsLayer { scaleX = if (pressed) 0.94f else 1f; scaleY = if (pressed) 0.94f else 1f }

/** Control icon: ~70% of the base size, times the user's "Player button size" and icon size settings. */
private fun ctlIcon(base: Int): Dp = (base * 0.7f * Settings.controlScale.value * Settings.iconScale.value).dp

/** A round glass control drawn at ~70% of [size] inside a tap box of at least 48 dp. [onLongClick] replaces the tap (used by unlock). */
@Composable
private fun GlassButton(
    size: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    primary: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val g = Settings.glassStrength.value
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    var held by remember { mutableStateOf(false) }
    val visual = (size * 0.7f * Settings.controlScale.value).dp
    Box(
        modifier
            .size(maxOf(48.dp, visual))
            .then(
                if (onLongClick == null) Modifier.clickable(interactionSource = source, indication = null, onClick = onClick)
                else Modifier.pointerInput(onLongClick) {
                    detectTapGestures(onPress = { held = true; tryAwaitRelease(); held = false }, onLongPress = { onLongClick() })
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(visual).pressScale(pressed || held).glass(g, CircleShape, primary), contentAlignment = Alignment.Center) { content() }
    }
}

/** The glass pill (speed), drawn at ~70% inside a tap box of at least 48 dp. */
@Composable
private fun GlassPill(label: String, onClick: () -> Unit) {
    val g = Settings.glassStrength.value
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = Settings.controlScale.value
    Box(
        Modifier
            .size(width = maxOf(48f, 64f * 0.7f * scale).dp, height = 48.dp)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(width = (64f * 0.7f * scale).dp, height = (48f * 0.7f * scale).dp)
                .pressScale(pressed).glass(g, RoundedCornerShape(50)),
            contentAlignment = Alignment.Center,
        ) { Text(label, color = Color.White, fontSize = AetherText.Body, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false) }
    }
}

/** Speed: tap the pill for the list of speeds, the current one ticked. */
@Composable
private fun SpeedMenu(speed: Float, onPick: (Float) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        GlassPill(speedLabel(speed)) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            speeds.forEach { s ->
                DropdownMenuItem(
                    text = { Text(speedLabel(s)) },
                    leadingIcon = { if (s == speed) Icon(Icons.Filled.Check, null) },
                    onClick = { open = false; onPick(s) },
                )
            }
        }
    }
}

/** Three dots: fit/fill, rotate (full screen only) and subtitles (pick a track, load a file, and with mpv shift timing). */
@Composable
private fun MoreMenu(
    engine: Engine,
    controller: PlaybackController,
    filled: Boolean,
    onToggleFit: () -> Unit,
    onRotate: (() -> Unit)?,
) {
    val state by engine.state.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var subtitles by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(controller::addSubtitle)
    }
    Box {
        GlassButton(size = 48, onClick = { open = true }) {
            Icon(AppIcons.MoreVert, "More", tint = Color.White, modifier = Modifier.size(ctlIcon(24)))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(if (filled) "Fit to screen" else "Fill screen") }, onClick = { open = false; onToggleFit() })
            if (onRotate != null) DropdownMenuItem(text = { Text("Rotate") }, onClick = { open = false; onRotate() })
            DropdownMenuItem(text = { Text("Subtitles") }, onClick = { open = false; subtitles = true })
        }
        DropdownMenu(expanded = subtitles, onDismissRequest = { subtitles = false }) {
            DropdownMenuItem(
                text = { Text("Off") },
                leadingIcon = { if (state.subtitle == null) Icon(Icons.Filled.Check, null) },
                onClick = { subtitles = false; engine.selectSubtitle(null) },
            )
            state.subtitles.forEach { track ->
                DropdownMenuItem(
                    text = { Text(track.label) },
                    leadingIcon = { if (track.id == state.subtitle) Icon(Icons.Filled.Check, null) },
                    onClick = { subtitles = false; engine.selectSubtitle(track.id) },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text("Load from file") }, onClick = { subtitles = false; pick.launch(arrayOf("*/*")) })
            if (engine.canDelaySubtitles) {
                val delay = controller.subtitleDelayMs
                DropdownMenuItem(
                    text = { Text("Sync: ${if (delay > 0) "+" else ""}${String.format(Locale.US, "%.1f", delay / 1000f)} s") },
                    onClick = {},
                    trailingIcon = {
                        Row {
                            TextButton(onClick = { controller.shiftSubtitles(-100) }) { Text("−0.1") }
                            TextButton(onClick = { controller.shiftSubtitles(100) }) { Text("+0.1") }
                        }
                    },
                )
            }
        }
    }
}

/** Gear: opens the engine and decoder menu. */
@Composable
private fun EngineMenu(engine: Engine, controller: PlaybackController) {
    val choice = controller.choice
    val state by engine.state.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    Box {
        GlassButton(size = 48, onClick = { open = true }) {
            Icon(AppIcons.Settings, "Engine settings", tint = Color.White, modifier = Modifier.size(ctlIcon(24)))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(
                (if (choice == EngineKind.AUTO) "Auto · " else "") + "${engine.kind.label} · ${engine.decoder.label}" +
                    if (state.dropped > 0) " · ${state.dropped} frames dropped" else "",
                style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            HorizontalDivider()
            Text("Engine", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            EngineKind.entries.forEach { kind ->
                DropdownMenuItem(
                    text = { Text(kind.label) },
                    leadingIcon = { if (kind == choice) Icon(Icons.Filled.Check, null) },
                    onClick = { open = false; controller.onEngineChosen(kind, engine.positionMs) },
                )
            }
            HorizontalDivider()
            Text("Decoder", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            Decoder.entries.forEach { d ->
                DropdownMenuItem(
                    text = { Text(d.label) },
                    leadingIcon = { if (d == engine.decoder) Icon(Icons.Filled.Check, null) },
                    onClick = { open = false; controller.onDecoderChosen(engine.kind, d, engine.positionMs) },
                )
            }
        }
    }
}

/** Passive, display-only pill (notices, gesture readouts): one quiet dark style. */
@Composable
private fun Pill(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Color.White,
        fontSize = AetherText.Body,
        fontWeight = FontWeight.Medium,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.6f))
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
