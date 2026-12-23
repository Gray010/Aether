package com.gray.player.player

import android.content.Context
import android.net.Uri
import android.os.PowerManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.gray.player.Settings
import com.gray.player.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Owns playback of one video at a time: picks the engine (Smart Auto), switches on errors,
 * stutter and heat, and saves progress. Used by the Player tab and by the full-screen player.
 */
class PlaybackController(
    private val context: Context,
    private val store: Store,
    private val scope: CoroutineScope,
) {
    var engine by mutableStateOf<Engine?>(null)
        private set
    /** Sound off; the Player tab starts muted (setting), full screen starts with sound. */
    private var mutedState by mutableStateOf(false)
    var muted: Boolean
        get() = mutedState
        set(value) { mutedState = value; engine?.setMuted(value) }
    /** Playback speed for the whole video; back to 1x whenever a new video loads. */
    var speed by mutableFloatStateOf(1f)
    /** True until the first screen showing a freshly loaded video has applied the default mute. */
    var mutePending = false
    var choice by mutableStateOf(EngineKind.AUTO)
        private set
    var notice by mutableStateOf<String?>(null)
    /** Why the video can't be played, once nothing is left to try. */
    var problem by mutableStateOf<String?>(null)
        private set
    /** What the first engine said; the ones after it only know that they failed too. */
    private var firstError: String? = null
    var title by mutableStateOf("")
        private set
    var uri by mutableStateOf<Uri?>(null)
        private set
    /** What this video's progress is saved under; see [com.gray.player.data.Video.key]. */
    var key by mutableStateOf<String?>(null)
        private set
    /** Subtitle files loaded by hand, the sync shifts and the volume boost; all survive engine switches. */
    private val externalSubs = mutableListOf<Uri>()
    var subtitleDelayMs by mutableStateOf(0L)
        private set
    var audioDelayMs by mutableStateOf(0L)
        private set
    var boost by mutableFloatStateOf(1f)
        private set
    /** Tracks picked by hand, by their place in the list, because each engine numbers them its own way; -1 is no subtitles. */
    private var audioPick: Int? = null
    private var subtitlePick: Int? = null
    /** Not started yet, or paused: another engine for this video shouldn't start by itself either. */
    private var waiting = false
    /** How long this video has really played since it was loaded. */
    private var playedMs = 0L
    private val session = PlaybackSession(context, this)
    private var watchJob: Job? = null
    private var loadJob: Job? = null
    private var probe: Probe? = null
    private val tried = mutableSetOf<Pair<EngineKind, Decoder>>()
    private val failed = mutableSetOf<Pair<EngineKind, Decoder>>()
    /** Auto has been through every decoder on this file; stop reacting to stutter. */
    private var settled = false
    private var thermalStatus = PowerManager.THERMAL_STATUS_NONE
    private val thermalListener = PowerManager.OnThermalStatusChangedListener { onThermal(it) }
    private val power = context.getSystemService(PowerManager::class.java)

    init {
        // Throws where the system has no heat reports; playing goes on without them.
        runCatching { power.addThermalStatusListener(context.mainExecutor, thermalListener) }
    }

    /** [play] false shows the first frame and waits. */
    fun load(data: Uri, name: String, fromStart: Boolean = false, key: String = data.toString(), play: Boolean = true) {
        if (uri != null) savePosition()
        uri = data
        title = name
        this.key = key
        waiting = !play
        playedMs = 0
        val start = if (fromStart || Settings.resumeMode.value == "Start") 0L else store.resumePosition(key)
        loadJob?.cancel()
        watchJob?.cancel()
        engine?.release()
        engine = null
        tried.clear()
        failed.clear()
        firstError = null
        problem = null
        settled = store.enginePick("settled:${pickKey()}") == "1"
        externalSubs.clear()
        externalSubs += SubtitleFiles.saved(context, key)
        subtitleDelayMs = 0
        audioDelayMs = 0
        boost = 1f
        audioPick = null
        subtitlePick = null
        speed = 1f
        mutePending = true
        loadJob = scope.launch {
            // Probing a stream would download part of it twice; streams start on Media3 and fall back to mpv.
            val network = data.scheme == "http" || data.scheme == "https"
            val p = if (network) Probe(null, null, 0, 0, title.substringAfterLast('.', "").lowercase())
            else withContext(Dispatchers.IO) { AutoPicker.probe(context, data, title) }
            probe = p
            val manual = parsePick(store.enginePick("file:${pickKey()}")) ?: defaultPick()
            choice = manual?.kind ?: EngineKind.AUTO
            val pick = manual ?: autoPick(p, network)
            if (manual == null) rememberPick(pick.kind to pick.decoder, forType = false)
            pick.warning?.let { notice = it }
            open(pick.kind, pick.decoder, start)
        }
    }

    /** Auto: what worked for this file before, else for this file type, else the codec probe. */
    private fun autoPick(p: Probe, network: Boolean): Pick {
        if (Settings.rememberEngine.value) {
            (parsePick(store.enginePick("auto:${pickKey()}")) ?: parsePick(store.enginePick("type:${p.typeKey}")).takeUnless { network })
                ?.let { return it }
        }
        if (network) return Pick(EngineKind.MEDIA3, Decoder.HARDWARE_COMPATIBLE)
        return AutoPicker.pick(p, store.badDecoders)
    }

    /** The engine chosen in Settings, when it isn't Auto. */
    private fun defaultPick(): Pick? = parsePick("${Settings.defaultEngine.value}:${Settings.defaultDecoder.value}")
        ?.takeIf { it.kind != EngineKind.AUTO }

    private fun parsePick(value: String?): Pick? = value?.split(':')?.takeIf { it.size == 2 }?.let {
        runCatching { Pick(EngineKind.valueOf(it[0]), Decoder.valueOf(it[1])) }.getOrNull()
    }

    fun onEngineChosen(kind: EngineKind, positionMs: Long) {
        // The decoder stays as it was; only the engine changes.
        if (kind != EngineKind.AUTO) return onDecoderChosen(kind, engine?.decoder ?: Decoder.HARDWARE_COMPATIBLE, positionMs)
        if (uri == null) return
        choice = kind
        // Picking Auto by hand asks for a fresh decision, so drop what was saved for this video and its type.
        listOf("file:${pickKey()}", "auto:${pickKey()}", "settled:${pickKey()}", "type:${probe?.typeKey}").forEach { store.saveEnginePick(it, "") }
        tried.clear()
        failed.clear()
        firstError = null
        settled = false
        val pick = probe?.let { AutoPicker.pick(it, store.badDecoders) } ?: Pick(EngineKind.MEDIA3, Decoder.HARDWARE_COMPATIBLE)
        rememberPick(pick.kind to pick.decoder, forType = false)
        open(pick.kind, pick.decoder, positionMs)
    }

    /** A pick by hand sticks to this video, and Auto starts other videos of the same type with it. */
    fun onDecoderChosen(kind: EngineKind, decoder: Decoder, positionMs: Long) {
        if (uri == null) return
        choice = kind
        firstError = null
        store.saveEnginePick("file:${pickKey()}", "${kind.name}:${decoder.name}")
        rememberPick(kind to decoder, forType = uri?.scheme != "http" && uri?.scheme != "https")
        open(kind, decoder, positionMs)
    }

    private fun open(kind: EngineKind, decoder: Decoder, startMs: Long) {
        val target = uri ?: return
        problem = null
        watchJob?.cancel()
        engine?.release()
        tried += kind to decoder
        val next = when (kind) {
            EngineKind.MPV -> MpvEngine(context, target, decoder, startMs, waiting)
            else -> Media3Engine(context, target, decoder, startMs, store.badDecoders, waiting)
        }
        engine = next
        if (away) next.setVideo(false)
        next.setMuted(muted)
        if (speed != 1f) next.setSpeed(speed)
        externalSubs.forEach(next::addSubtitle)
        if (subtitleDelayMs != 0L) next.setSubtitleDelay(subtitleDelayMs)
        if (audioDelayMs != 0L) next.setAudioDelay(audioDelayMs)
        if (boost != 1f) next.setBoost(boost)
        watchJob = scope.launch {
            launch { follow(next) }
            launch {
                snapshotFlow { listOf(SubtitleStyle.fontFamily, SubtitleStyle.hex, Settings.subtitlePosition.value, Settings.subtitleScale.value) }
                    .collect { next.styleSubtitles() }
            }
            launch {
                audioPick?.let { i -> next.selectAudio(next.state.first { it.audios.size > i }.audios[i].id) }
                subtitlePick?.let { i -> next.selectSubtitle(if (i < 0) null else next.state.first { it.subtitles.size > i }.subtitles[i].id) }
            }
            val s = next.state.first { it.error != null || (it.stutter && Settings.switchOnStutter.value && !settled) }
            if (s.error != null) onError(next, s)
            else if (!onStutter(next)) onError(next, next.state.first { it.error != null })
        }
    }

    /** Counts what is really watched, and saves the place every few seconds, so a crash costs next to nothing. */
    private suspend fun follow(e: Engine) {
        var began = false
        e.state.map { it.playing }.distinctUntilChanged().collectLatest { playing ->
            session.update()
            began = began || playing
            waiting = staysPaused(waiting, began, e.state.value)
            while (playing) {
                delay(1_000)
                playedMs += 1_000
                if (playedMs % 5_000 == 0L) savePosition()
            }
        }
    }

    fun retry() { load(uri ?: return, title, key = key ?: return) }

    private fun onError(from: Engine, s: EngineState) {
        s.failedDecoder?.let(store::addBadDecoder)
        failed += from.kind to from.decoder
        val fallback = listOf(EngineKind.MPV to Decoder.HARDWARE_COMPATIBLE, EngineKind.MPV to Decoder.SOFTWARE)
            .firstOrNull { it !in failed }
        val why = firstError ?: s.error.also { firstError = it }
        if (choice != EngineKind.AUTO || !Settings.switchOnError.value || fallback == null || s.unreachable) {
            notice = why.takeIf { s.partial }
            problem = why.takeUnless { s.partial }
            return
        }
        notice = "$why Trying mpv instead."
        rememberPick(fallback, forType = from.kind == EngineKind.MEDIA3)
        open(fallback.first, fallback.second, from.positionMs)
    }

    /** Steps to the next decoder; false when it stays on this one. */
    private fun onStutter(from: Engine): Boolean {
        if (choice != EngineKind.AUTO) {
            notice = "Stuttering. Pick Auto under ⋮ > Engine to let Aether find a better decoder"
            return false
        }
        val p = probe
        val hardware = p?.videoMime?.let { AutoPicker.hasDecoder(it, p.width, p.height, hardware = true, store.badDecoders) } ?: true
        val lightest = EngineKind.MPV to Decoder.HARDWARE
        val next = AutoPicker.afterStutter(tried + failed, hardware)
        if (next == null) {
            // Everything stutters: stay on the lightest path, and don't cycle through them all again next time.
            settled = true
            if (Settings.rememberEngine.value) store.saveEnginePick("settled:${pickKey()}", "1")
            notice = "Every decoder stutters on this file"
            if (!hardware || lightest in failed || from.kind to from.decoder == lightest) return false
        } else {
            notice = "Stutter detected: switched to mpv (${next.second.label})"
        }
        val pick = next ?: lightest
        rememberPick(pick, forType = false)
        open(pick.first, pick.second, from.positionMs)
        return true
    }

    /** Where picks for this video are saved. */
    private fun pickKey() = key.orEmpty()

    private fun rememberPick(pick: Pair<EngineKind, Decoder>, forType: Boolean) {
        if (!Settings.rememberEngine.value) return
        val value = "${pick.first.name}:${pick.second.name}"
        store.saveEnginePick("auto:${pickKey()}", value)
        if (forType) probe?.let { store.saveEnginePick("type:${it.typeKey}", value) }
    }

    /** Warm phone: Auto drops to direct hardware decoding, the coolest path; hot: tell the user. */
    private fun onThermal(status: Int) {
        if (status <= thermalStatus) {
            thermalStatus = status
            return
        }
        thermalStatus = status
        if (!Settings.thermalBackoff.value) return
        val current = engine ?: return
        when {
            status >= PowerManager.THERMAL_STATUS_SEVERE ->
                notice = "Phone is getting hot. Consider pausing for a while."
            status >= PowerManager.THERMAL_STATUS_MODERATE ->
                if (choice == EngineKind.AUTO && current.kind == EngineKind.MPV && current.decoder != Decoder.HARDWARE) {
                    notice = "Phone is warm: switched to the lightest decoder"
                    open(EngineKind.MPV, Decoder.HARDWARE, current.positionMs)
                } else {
                    notice = "Phone is warm"
                }
        }
    }

    fun savePosition() {
        val e = engine ?: return
        val key = key ?: return
        val duration = e.state.value.durationMs
        if (playedMs == 0L) return
        val played = countsAsWatched(playedMs, duration)
        // A look at a new video leaves no trace; one that was already begun keeps its place up to date.
        if (played || store.progress.value[key] != null) store.savePosition(key, if (e.state.value.ended) duration else e.positionMs, duration, played)
    }

    fun addSubtitle(file: Uri) {
        externalSubs += file
        engine?.addSubtitle(file)
    }

    /** Null puts the subtitles back in time. */
    fun shiftSubtitles(byMs: Long?) {
        subtitleDelayMs = if (byMs == null) 0 else subtitleDelayMs + byMs
        if (canShift()) engine?.setSubtitleDelay(subtitleDelayMs)
    }

    /** Later sound for more, earlier for less; null puts it back in time. */
    fun shiftAudio(byMs: Long?) {
        audioDelayMs = if (byMs == null) 0 else audioDelayMs + byMs
        if (canShift()) engine?.setAudioDelay(audioDelayMs)
    }

    /** Media3 can't shift anything, so the first shift moves the video to mpv, which then starts with it. */
    private fun canShift(): Boolean {
        val e = engine ?: return false
        if (e.canShift) return true
        notice = "Switched to mpv, which can shift sound and subtitles"
        open(EngineKind.MPV, Decoder.HARDWARE_COMPATIBLE, e.positionMs)
        return false
    }

    fun raiseVolume(times: Float) {
        boost = times
        engine?.setBoost(times)
        if (times > 1f) muted = false
    }

    fun selectAudio(id: String) {
        val e = engine ?: return
        audioPick = e.state.value.audios.indexOfFirst { it.id == id }
        e.selectAudio(id)
    }

    fun selectSubtitle(id: String?) {
        val e = engine ?: return
        subtitlePick = e.state.value.subtitles.indexOfFirst { it.id == id }
        e.selectSubtitle(id)
    }

    fun pause() {
        savePosition()
        engine?.pause()
    }

    /** The app is out of sight and only the sound goes on. */
    private var away = false

    /** While the app can still be seen: a service may only start from there. */
    fun onPause(finishing: Boolean) {
        if (!finishing && Settings.backgroundPlay.value && engine?.state?.value?.playing == true) PlaybackService.start(context, this)
    }

    fun onStop() {
        if (PlaybackService.playing !== this) return pause()
        savePosition()
        away = true
        engine?.setVideo(false)
    }

    fun onResume() {
        PlaybackService.stop(context, this)
        if (away) engine?.setVideo(true)
        away = false
    }

    internal val sessionToken get() = session.token

    fun release() {
        savePosition()
        PlaybackService.stop(context, this)
        session.release()
        loadJob?.cancel()
        watchJob?.cancel()
        runCatching { power.removeThermalStatusListener(thermalListener) }
        engine?.release()
        engine = null
    }
}

/** Whether so much was watched that the video belongs under "Continue watching": 15 seconds, or a quarter of a short clip. */
internal fun countsAsWatched(playedMs: Long, durationMs: Long) = playedMs >= minOf(15_000, durationMs / 4)

/** Whether the next engine should start paused: yes after a pause, not after an engine that [began] stopped on an error. */
internal fun staysPaused(before: Boolean, began: Boolean, now: EngineState): Boolean = when {
    now.playing -> false
    began && now.error == null -> true
    else -> before
}
