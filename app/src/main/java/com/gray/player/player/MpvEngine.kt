package com.gray.player.player

import com.gray.player.Settings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.util.Log
import androidx.core.content.ContextCompat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.SurfaceHolder
import android.view.SurfaceView
import dev.jdtech.mpv.MPVLib
import java.util.Locale
import kotlin.math.log10
import dev.jdtech.mpv.MPVLib.MpvFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** libmpv (mpv + FFmpeg + libass): plays almost anything, including formats Media3 cannot. */
class MpvEngine(
    private val context: Context,
    private val uri: Uri,
    override val decoder: Decoder,
    startMs: Long,
    /** Load and show the first frame, but wait for play(). */
    startPaused: Boolean = false,
) : Engine, MPVLib.EventObserver {
    override val kind = EngineKind.MPV
    private val _state = MutableStateFlow(EngineState())
    override val state: StateFlow<EngineState> = _state.asStateFlow()

    @Volatile private var position = startMs
    private val meter = StutterMeter().apply { reset(SystemClock.elapsedRealtime()) }
    @Volatile private var normalSpeed = true
    private val lastDrops = mutableMapOf<String, Long>()
    private var loaded = false
    private var released = false
    private val handler = Handler(Looper.getMainLooper())
    private val previews = SeekQueue(::preview)
    override var shownMs = startMs
        private set
    /** Target of the keyframe seek on its way, if it is one. */
    private var keyframeFor: Long? = null
    /** The furthest a keyframe has been from its target in this file; mpv can't tell beforehand. */
    private var keyframeMissMs = 1_000L
    private var settling = false
    private val settleDrag = Runnable { if (!released && scrubbing) { settling = true; previews.offer(position) } }
    @Volatile private var scrubbing = false
    private var resumeAfterScrub = false

    // Direct-to-surface decoding is the most battery-friendly path; the other modes render with GL.
    private val vo = if (decoder == Decoder.HARDWARE) "mediacodec_embed" else "gpu"

    /** Options this libmpv refused: an update of the library changes such things without any other sign. */
    var refused: List<String> = emptyList()
        private set

    private fun MPVLib.option(name: String, value: String) {
        if (setOptionString(name, value) < 0) { refused += name; Log.w("mpv", "Refused option $name=$value") }
    }

    private val mpv = (MPVLib.create(context) ?: error("libmpv failed to start")).apply {
        // Quality extras are opt-in: they cost battery and heat.
        option("profile", if (Settings.mpvHighQuality.value) "high-quality" else "fast")
        if (Settings.mpvDeband.value) option("deband", "yes")
        option("vo", vo)
        option("gpu-context", "android")
        option("opengl-es", "yes")
        option(
            "hwdec",
            when (decoder) {
                Decoder.HARDWARE -> "mediacodec"
                Decoder.HARDWARE_COMPATIBLE -> "mediacodec-copy"
                Decoder.SOFTWARE -> "no"
            },
        )
        option("hwdec-codecs", "all")
        option("ao", "audiotrack,opensles")
        option("keep-open", "yes")
        option("idle", "yes")
        option("force-window", "no")
        option("input-default-bindings", "no")
        option("demuxer-max-bytes", "${64 * 1024 * 1024}")
        if (startMs > 0) option("start", seconds(startMs))
        option("sid", if (Settings.subtitlesOn.value) "auto" else "no")
        option("slang", Locale.getDefault().language)
        option("sub-scale", String.format(Locale.US, "%.2f", Settings.subtitleScale.value))
        if (startPaused) option("pause", "yes")
        init()
    }

    private val audio = context.getSystemService(AudioManager::class.java)
    private var muted = false
    /** Paused for a call or another app's sound, so it goes on by itself afterwards. */
    private var interrupted = false
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
        .setOnAudioFocusChangeListener(::onFocus, handler)
        .build()
    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = pause()
    }

    private fun onFocus(change: Int) {
        if (released) return
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> pause()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (_state.value.playing) { interrupted = true; hold(true) }
            AudioManager.AUDIOFOCUS_GAIN -> if (interrupted) { interrupted = false; hold(false) }
        }
    }

    /** Silent playback leaves music from other apps alone. */
    private fun mayPlay() = muted || audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_FAILED

    override val positionMs: Long get() = position

    private var current: SurfaceHolder? = null

    override fun attach(view: SurfaceView) {
        view.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                if (released) return
                current = holder
                mpv.attachSurface(holder.surface)
                mpv.setOptionString("force-window", "yes")
                mpv.setPropertyString("vo", vo)
                if (videoOff) { videoOff = false; mpv.setPropertyString("vid", "auto") }
                if (!loaded) {
                    loaded = true
                    if (mpv.getPropertyBoolean("pause") != true && !mayPlay()) hold(true)
                    mpv.command(arrayOf("loadfile", source()))
                }
            }

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                if (!released) mpv.setPropertyString("android-surface-size", "${width}x$height")
            }

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                // Moving between the Player tab and full screen swaps views; only the live one detaches.
                if (released || holder !== current) return
                current = null
                mpv.setPropertyString("vo", "null")
                mpv.setOptionString("force-window", "no")
                mpv.detachSurface()
            }
        })
    }

    // mpv cannot read content:// URIs, so hand it an open file descriptor instead.
    private fun source(): String = when (uri.scheme) {
        "content" -> context.contentResolver.openFileDescriptor(uri, "r")?.let { "fd://${it.detachFd()}" } ?: uri.toString()
        "file" -> uri.path ?: uri.toString()
        else -> uri.toString()
    }

    // Observe only once every field exists: mpv calls back on its own thread straight away.
    init {
        mpv.addObserver(this)
        mpv.observeProperty("time-pos", MpvFormat.MPV_FORMAT_DOUBLE)
        mpv.observeProperty("duration", MpvFormat.MPV_FORMAT_DOUBLE)
        mpv.observeProperty("pause", MpvFormat.MPV_FORMAT_FLAG)
        mpv.observeProperty("paused-for-cache", MpvFormat.MPV_FORMAT_FLAG)
        mpv.observeProperty("eof-reached", MpvFormat.MPV_FORMAT_FLAG)
        mpv.observeProperty("video-params/w", MpvFormat.MPV_FORMAT_INT64)
        mpv.observeProperty("video-params/h", MpvFormat.MPV_FORMAT_INT64)
        mpv.observeProperty("frame-drop-count", MpvFormat.MPV_FORMAT_INT64)
        mpv.observeProperty("decoder-frame-drop-count", MpvFormat.MPV_FORMAT_INT64)
        mpv.observeProperty("track-list", MpvFormat.MPV_FORMAT_NONE)
        mpv.observeProperty("sid", MpvFormat.MPV_FORMAT_STRING)
        mpv.observeProperty("aid", MpvFormat.MPV_FORMAT_STRING)
        ContextCompat.registerReceiver(context, unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun hold(on: Boolean) = mpv.setPropertyBoolean("pause", on)

    override fun play() {
        interrupted = false
        if (!mayPlay()) return
        // At the end mpv has nothing left to play; Media3 also starts over here.
        if (_state.value.ended) seekTo(0)
        hold(false)
    }

    override fun pause() {
        interrupted = false
        hold(true)
    }

    private var videoOff = false

    override fun setVideo(on: Boolean) {
        if (!on) { videoOff = true; mpv.setPropertyString("vid", "no") }
        // The picture needs its surface first; without one, surfaceCreated turns it on.
        else if (videoOff && current != null) { videoOff = false; mpv.setPropertyString("vid", "auto") }
    }

    override fun seekTo(ms: Long, exact: Boolean) {
        if (released) return
        handler.removeCallbacks(settleDrag)
        settling = false
        val before = position
        position = ms
        meter.reset(SystemClock.elapsedRealtime())
        if (!exact) {
            if (!scrubbing) {
                scrubbing = true
                shownMs = before
                resumeAfterScrub = _state.value.playing
                hold(true)
            }
            previews.offer(ms)
            return
        }
        previews.clear()
        mpv.command(arrayOf("seek", seconds(ms), "absolute+exact"))
        if (scrubbing) {
            scrubbing = false
            if (resumeAfterScrub) hold(false)
        }
    }

    /** One seek of a drag: to a keyframe when the picture is far behind the finger in 4K, else exact. */
    private fun preview(ms: Long) {
        val slack = if (settling) 0 else _state.value.run { dragSlackMs(ms - shownMs, videoWidth, videoHeight) }
        keyframeFor = ms.takeIf { slack > keyframeMissMs }
        mpv.command(arrayOf("seek", seconds(ms), if (keyframeFor != null) "absolute+keyframes" else "absolute+exact"))
    }

    private fun shownNow() = mpv.getPropertyDouble("time-pos")?.let { (it * 1000).toLong() } ?: position

    private fun previewShown() {
        shownMs = shownNow()
        val near = keyframeFor
        if (near != null) {
            keyframeMissMs = maxOf(keyframeMissMs, near - shownMs)
            handler.removeCallbacks(settleDrag)
            handler.postDelayed(settleDrag, SETTLE_DRAG_MS)
        }
        previews.done()
    }

    override fun setSpeed(speed: Float) {
        normalSpeed = speed <= 1f // faster than normal drops frames by design
        meter.reset(SystemClock.elapsedRealtime())
        mpv.setPropertyDouble("speed", speed.toDouble())
    }

    override fun setMuted(muted: Boolean) {
        this.muted = muted
        mpv.setPropertyBoolean("mute", muted)
        if (!muted && _state.value.playing && !mayPlay()) hold(true)
    }

    override fun release() {
        if (released) return
        released = true
        handler.removeCallbacks(settleDrag)
        context.unregisterReceiver(unplugged)
        audio.abandonAudioFocusRequest(focus)
        mpv.removeObserver(this)
        mpv.destroy()
    }

    override val canShift get() = true

    override fun selectAudio(id: String) = mpv.setPropertyString("aid", id)

    override fun setAudioDelay(ms: Long) = mpv.setPropertyDouble("audio-delay", ms / 1000.0)

    override fun setBoost(times: Float) = mpv.setPropertyDouble("volume-gain", 20 * log10(times.toDouble()))

    override fun styleSubtitles() {
        mpv.setPropertyString("sub-font", SubtitleStyle.fontFamily)
        mpv.setPropertyString("sub-color", SubtitleStyle.hex)
        mpv.setPropertyString("sub-pos", "${100 - Settings.subtitlePosition.value}")
        mpv.setPropertyString("sub-scale", String.format(Locale.US, "%.2f", Settings.subtitleScale.value))
    }

    override fun selectSubtitle(id: String?) = mpv.setPropertyString("sid", id ?: "no")

    override fun addSubtitle(uri: Uri) {
        val path = when (uri.scheme) {
            "content" -> context.contentResolver.openFileDescriptor(uri, "r")?.let { "fd://${it.detachFd()}" } ?: return
            else -> uri.path ?: return
        }
        mpv.command(arrayOf("sub-add", path, "select", displayName(context, uri).orEmpty().substringBeforeLast('.')))
    }

    override fun setSubtitleDelay(ms: Long) = mpv.setPropertyDouble("sub-delay", ms / 1000.0)

    override fun eventProperty(property: String) {
        if (property != "track-list" || released) return
        val count = mpv.getPropertyInt("track-list/count") ?: 0
        fun tracks(type: String) = (0 until count).filter { mpv.getPropertyString("track-list/$it/type") == type }.map { i ->
            val id = mpv.getPropertyInt("track-list/$i/id") ?: i
            fun of(name: String) = mpv.getPropertyString("track-list/$i/$name")
            SubTrack("$id", trackLabel(of("title"), of("lang"), if (type == "audio") mpv.getPropertyInt("track-list/$i/demux-channel-count") ?: 0 else 0, id))
        }
        _state.update { it.copy(subtitles = tracks("sub"), audios = tracks("audio")) }
    }

    override fun eventProperty(property: String, value: String) {
        val id = value.takeUnless { it == "no" || it.isBlank() }
        if (property == "sid") _state.update { it.copy(subtitle = id) }
        if (property == "aid") _state.update { it.copy(audio = id) }
    }

    override fun eventProperty(property: String, value: Double) {
        when (property) {
            "time-pos" -> if (!scrubbing) position = (value * 1000).toLong()
            "duration" -> _state.update { it.copy(durationMs = (value * 1000).toLong()) }
        }
    }

    override fun eventProperty(property: String, value: Long) {
        when (property) {
            // Nothing to show in the background isn't a new size.
            "video-params/w" -> if (value > 0) _state.update { it.copy(videoWidth = value.toInt()) }
            "video-params/h" -> if (value > 0) _state.update { it.copy(videoHeight = value.toInt()) }
            "frame-drop-count", "decoder-frame-drop-count" -> {
                val delta = value - (lastDrops.put(property, value) ?: value)
                if (delta > 0) _state.update { it.copy(dropped = it.dropped + delta.toInt()) }
                if (normalSpeed && meter.add(delta.toInt(), SystemClock.elapsedRealtime())) _state.update { it.copy(stutter = true) }
            }
        }
    }

    override fun eventProperty(property: String, value: Boolean) {
        when (property) {
            // The pause while dragging is ours, not the user's.
            "pause" -> if (!scrubbing) _state.update { it.copy(playing = !value) }
            "paused-for-cache" -> _state.update { it.copy(buffering = value) }
            "eof-reached" -> _state.update { it.copy(ended = value) }
        }
    }

    override fun event(eventId: Int) {
        if (eventId != MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART) return
        _state.update { it.copy(buffering = false) }
        handler.post { if (!released) { if (scrubbing) previewShown() else shownMs = shownNow() } }
    }

    override fun eventEndFile(reason: Int, error: Int) {
        if (reason == END_FILE_REASON_ERROR) _state.update { it.copy(error = "mpv could not open the file ($error)") }
    }

    private companion object {
        const val END_FILE_REASON_ERROR = 4 // MPV_END_FILE_REASON_ERROR in mpv's client.h

        // Locale.US: mpv needs a dot, and many phone locales format decimals with a comma.
        fun seconds(ms: Long) = String.format(Locale.US, "%.3f", ms / 1000.0)
    }
}
