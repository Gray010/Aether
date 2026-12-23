package com.gray.player.player

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.media.AudioManager
import android.provider.Settings as SystemSettings
import android.view.SurfaceView
import android.view.TextureView
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gray.player.AetherText
import com.gray.player.Corners
import com.gray.player.Settings
import com.gray.player.TouchSize
import com.gray.player.browse.AppIcons
import com.gray.player.browse.formatDuration
import com.gray.player.videoAccent
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    CompositionLocalProvider(LocalVideoAccent provides videoAccent(controller.uri, player = true)) {
        PlayerContent(controller, engine, onVideoSize, onRotate, onBack, inline, onFullscreen)
    }
}

@Composable
private fun PlayerContent(
    controller: PlaybackController,
    engine: Engine,
    onVideoSize: (Int, Int) -> Unit,
    onRotate: () -> Unit,
    onBack: (() -> Unit)?,
    inline: Boolean,
    onFullscreen: (() -> Unit)?,
) {
    val notice = controller.notice
    val context = LocalContext.current
    val activity = context as Activity
    val haptics = LocalHapticFeedback.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val state by engine.state.collectAsStateWithLifecycle()

    val accessibility = remember { context.getSystemService(AccessibilityManager::class.java) }
    var findSubtitles by remember { mutableStateOf(false) }
    val guide = !inline && !Settings.gesturesSeen.value
    LaunchedEffect(engine, guide) { if (guide) engine.pause() }

    var controls by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(engine.positionMs) }
    var scrubbing by remember { mutableStateOf(false) }
    var overlay by remember { mutableStateOf<String?>(null) }
    var overlayAt by remember { mutableStateOf(Alignment.TopCenter) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var boosted by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    var controlsHeight by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf<String?>(null) }
    BackHandler(menu != null) { menu = null }
    val pickSubtitle = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(controller::addSubtitle) }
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
    LaunchedEffect(controls, state.playing, scrubbing, menu) {
        // With TalkBack, finding a button takes longer than any delay.
        if (controls && state.playing && !scrubbing && menu == null && !accessibility.isTouchExplorationEnabled) {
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
    // 4K files on the phone keep the frames before a drag in memory; see Reel. Over the network a second reader would starve the first.
    var reel by remember(engine) { mutableStateOf<Reel?>(null) }
    val uri = controller.uri
    val reelOn = uri != null && (uri.scheme == "content" || uri.scheme == "file") && isHeavy(state.videoWidth, state.videoHeight) &&
        !remember { context.getSystemService(ActivityManager::class.java).isLowRamDevice }
    // The frames are only a convenience: when the phone needs the memory, they go at once.
    DisposableEffect(context) {
        val callbacks = object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) { reel?.release() }
            override fun onConfigurationChanged(newConfig: Configuration) = Unit
            @Deprecated("Deprecated in Java") override fun onLowMemory() { reel?.release() }
        }
        context.registerComponentCallbacks(callbacks)
        onDispose { context.unregisterComponentCallbacks(callbacks) }
    }
    fun drag(ms: Long) { reel?.drag(ms) ?: engine.seekTo(ms, exact = false) }
    fun drop(ms: Long) { reel?.drop(ms) ?: engine.seekTo(ms) }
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
            if (reelOn) {
                AndroidView(
                    factory = { TextureView(it).apply { isOpaque = false; reel = Reel(it, uri!!, engine, this) } },
                    onRelease = { reel?.release(); reel = null },
                    modifier = Modifier.requiredSize(fitWidth * zoom, fitHeight * zoom),
                )
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .semantics {
                    contentDescription = "Video"
                    onClick("Show the controls") { controls = true; true }
                }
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
                                    drag(target)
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
                            if (dragged) drop(target)
                        }
                        if (mode != Drag.NONE) overlay = null
                    }
                },
        )

        // Subtitles ride just above the controls block (measured) while it shows, else sit low.
        val safeBottom = if (inline) 0.dp else WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
        val controlsDp = with(LocalDensity.current) { controlsHeight.toDp() }
        state.cue?.let { CueText(it, maxHeight, safeBottom, if (controls && !locked && controlsHeight > 0) controlsDp + 8.dp else 0.dp) }
        val topInset = if (inline) Modifier else Modifier.safeDrawingPadding()
        val problem = controller.problem

        AnimatedVisibility((controls || problem != null) && !guide, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                if (!locked) LookScrim()
                Box(Modifier.fillMaxSize().then(if (inline) Modifier else Modifier.safeDrawingPadding())) {
                    if (locked) {
                        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Pill("Hold to unlock")
                            Spacer(Modifier.height(8.dp))
                            Box(
                                Modifier.size(56.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                                    // TalkBack can't hold; its double-tap is deliberate enough.
                                    .semantics { role = Role.Button; onClick("Unlock") { locked = false; true } }
                                    .pointerInput(Unit) { detectTapGestures(onLongPress = { locked = false; haptics.performHapticFeedback(HapticFeedbackType.LongPress) }) },
                                contentAlignment = Alignment.Center,
                            ) { Icon(AppIcons.Lock, "Unlock", tint = Color.White, modifier = Modifier.size(lookIcon(24))) }
                        }
                    } else {
                        LookControls(
                            title = if (inline) null else controller.title,
                            playing = state.playing,
                            position = { position },
                            durationMs = state.durationMs,
                            speed = controller.speed,
                            muted = controller.muted,
                            inline = inline,
                            onBack = onBack,
                            onFullscreen = onFullscreen,
                            onPlayPause = { if (state.playing) engine.pause() else engine.play() },
                            onSkip = { fwd -> engine.seekTo(if (fwd) engine.positionMs + skipMs else (engine.positionMs - skipMs).coerceAtLeast(0)) },
                            onSeek = {
                                scrubbing = true
                                position = (it * state.durationMs).toLong()
                                drag(position)
                            },
                            onSeekEnd = {
                                drop(position)
                                scrubbing = false
                            },
                            onMute = { controller.muted = !controller.muted },
                            onLock = { locked = true; controls = true },
                            onMenu = { menu = it },
                            onBottomHeight = { controlsHeight = it },
                            broken = problem != null,
                        )
                    }
                }
            }
        }
        // Notices share the readouts' place, clear of the controls. The Player tab's small picture has no room for them, so that tab shows them itself.
        Readout(
            { overlay ?: notice.takeUnless { inline } }, { if (overlay != null) overlayAt else Alignment.TopCenter },
            topInset.padding(horizontal = 12.dp).padding(top = if (controls) 64.dp else 12.dp),
        )
        // The one thing allowed in the centre: a small spinner while buffering, also with controls showing.
        if (problem != null) {
            // Clear of the buttons at the top.
            Column(
                Modifier.align(Alignment.Center).then(topInset).padding(top = 56.dp, start = 16.dp, end = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    problem, color = Color.White, fontSize = AetherText.Body, textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                TextButton(onClick = controller::retry, modifier = Modifier.heightIn(min = TouchSize)) { Text("Try again", color = lookAccent) }
            }
        } else if (spinner) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(32.dp), color = Color.White, strokeWidth = 3.dp)
        }
        if (guide) GestureGuide { Settings.gesturesSeen.value = true; engine.play() }
        if (findSubtitles && uri != null) FindSubtitles(uri, controller.key.orEmpty(), controller.title, onDismiss = { findSubtitles = false }) {
            findSubtitles = false
            controller.addSubtitle(it)
        }
        menu?.let { kind ->
            val close = { menu = null }
            // Each menu starts at its top, wherever the one before was scrolled to.
            key(kind) { LookMenu(onDismiss = close) {
                when (kind) {
                    "speed" -> {
                        MenuHeader("Playback speed")
                        MenuChips(speeds.map(::speedLabel), speeds.indexOf(controller.speed)) { controller.speed = speeds[it]; engine.setSpeed(speeds[it]) }
                    }
                    "more" -> {
                        if (Settings.playerExtras.value == "Menu") {
                            MenuHeader("Playback speed")
                            MenuChips(speeds.map(::speedLabel), speeds.indexOf(controller.speed)) { controller.speed = speeds[it]; engine.setSpeed(speeds[it]) }
                            MenuDivider()
                            MenuItem(if (controller.muted) "Unmute" else "Mute", if (controller.muted) AppIcons.VolumeUp else AppIcons.VolumeOff) { controller.muted = !controller.muted; close() }
                            MenuItem("Lock controls", AppIcons.Lock) { locked = true; controls = true; close() }
                        }
                        MenuItem("Subtitles", AppIcons.ClosedCaption, value = state.subtitles.firstOrNull { it.id == state.subtitle }?.label ?: "Off") { menu = "subs" }
                        MenuItem("Sound", AppIcons.SoundLine, value = state.audios.firstOrNull { it.id == state.audio }?.label) { menu = "sound" }
                        MenuItem("Engine", AppIcons.Settings, value = engine.kind.label) { menu = "engine" }
                        MenuItem(if (zoom > 1f) "Fit to screen" else "Fill screen", AppIcons.Fullscreen) { zoom = if (zoom > 1f) 1f else fillZoom; close() }
                        if (!inline) MenuItem("Rotate", AppIcons.ScreenRotation) { onRotate(); close() }
                        MenuItem("Play in the background", AppIcons.HeadphonesLine, value = if (Settings.backgroundPlay.value) "On" else "Off") {
                            Settings.backgroundPlay.value = !Settings.backgroundPlay.value
                        }
                    }
                    "subs" -> {
                        MenuHeader("Subtitles")
                        MenuItem("Off", checked = state.subtitle == null) { controller.selectSubtitle(null); close() }
                        state.subtitles.forEach { track ->
                            MenuItem(track.label, checked = track.id == state.subtitle) { controller.selectSubtitle(track.id); close() }
                        }
                        MenuItem("Load from file", AppIcons.Folder) { close(); pickSubtitle.launch(arrayOf("*/*")) }
                        MenuItem("Find online", AppIcons.SearchLine) { close(); findSubtitles = true }
                        MenuDivider()
                        SyncMenu("Subtitle", controller.subtitleDelayMs, engine, controller::shiftSubtitles)
                    }
                    "sound" -> {
                        MenuHeader("Sound track")
                        if (state.audios.isEmpty()) MenuItem("This video has no sound", checked = false) {}
                        state.audios.forEach { track ->
                            MenuItem(track.label, checked = track.id == state.audio) { controller.selectAudio(track.id); close() }
                        }
                        MenuDivider()
                        MenuHeader("Louder than the file")
                        MenuChips(boosts.map { "${(it * 100).toInt()}%" }, boosts.indexOf(controller.boost)) { controller.raiseVolume(boosts[it]) }
                        MenuDivider()
                        SyncMenu("Sound", controller.audioDelayMs, engine, controller::shiftAudio)
                    }
                    "engine" -> {
                        val choice = controller.choice
                        MenuHeader("Engine")
                        MenuChips(EngineKind.entries.map { it.label }, EngineKind.entries.indexOf(choice)) {
                            close(); controller.onEngineChosen(EngineKind.entries[it], engine.positionMs)
                        }
                        MenuHeader("Decoder")
                        Decoder.entries.forEach { d ->
                            MenuItem(d.label, checked = d == engine.decoder) { close(); controller.onDecoderChosen(engine.kind, d, engine.positionMs) }
                        }
                        MenuHeader("Now: ${if (choice == EngineKind.AUTO) "Auto · " else ""}${engine.kind.label} · ${engine.decoder.label}${if (state.dropped > 0) " · ${state.dropped} frames dropped" else ""}")
                        val refused = (engine as? MpvEngine)?.refused.orEmpty()
                        if (refused.isNotEmpty()) MenuHeader("This mpv ignores: ${refused.joinToString()}")
                    }
                }
            } }
        }
    }
}

private val boosts = listOf(1f, 1.5f, 2f, 3f)

/** Moves the [what] against the picture in steps; "later" is for when it comes too early. */
@Composable
private fun SyncMenu(what: String, delayMs: Long, engine: Engine, onShift: (Long?) -> Unit) {
    MenuHeader(
        "$what sync: " + when {
            delayMs == 0L -> "as in the file"
            else -> "${String.format(Locale.US, "%.1f", abs(delayMs) / 1000f)} s ${if (delayMs > 0) "later" else "earlier"}"
        },
    )
    MenuChips(listOf("0.5 s earlier", "0.1 s earlier", "0.1 s later", "0.5 s later", "Reset"), -1) { onShift(listOf(-500L, -100L, 100L, 500L, null)[it]) }
    if (!engine.canShift) Text(
        "Changing this moves the video to the mpv engine.", color = Color(0xFF9A9AA3), fontSize = AetherText.Caption,
        modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp),
    )
}

/** Media3's subtitles, drawn as set under Settings > Gestures & subtitles; [lift] keeps them clear of the controls. */
@Composable
internal fun BoxScope.CueText(text: String, height: Dp, safeBottom: Dp = 0.dp, lift: Dp = 0.dp) {
    Text(
        text, color = SubtitleStyle.color, textAlign = TextAlign.Center,
        style = TextStyle(
            fontSize = (18 * Settings.subtitleScale.value).sp, fontWeight = FontWeight.Medium, fontFamily = SubtitleStyle.composeFont,
            shadow = Shadow(Color.Black, Offset(0f, 2f), 6f),
        ),
        modifier = Modifier.align(Alignment.BottomCenter).padding(
            start = 24.dp, end = 24.dp, bottom = safeBottom + maxOf(lift, 28.dp.coerceAtMost(height / 8) + height * (Settings.subtitlePosition.value / 100f)),
        ),
    )
}

/** The gesture readout, in its own scope: it changes on every finger movement, and the player must not redraw with it. */
@Composable
private fun BoxScope.Readout(text: () -> String?, at: () -> Alignment, modifier: Modifier) {
    text()?.let { Pill(it, Modifier.align(at()).then(modifier)) }
}

/** Passive, display-only pill (notices, gesture readouts): one quiet dark style. */
@Composable
internal fun Pill(text: String, modifier: Modifier = Modifier, back: Color = Color.Black.copy(alpha = 0.6f)) {
    Text(
        text,
        color = Color.White,
        fontSize = AetherText.Body,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center,
        modifier = modifier
            .clip(Corners.Large)
            .background(back)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
