package com.gray.player.player

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.util.Log
import kotlin.math.log10
import kotlin.math.roundToInt
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.SurfaceView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.text.CueGroup
import com.gray.player.Settings
import java.util.Locale
import androidx.media3.common.VideoSize
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecDecoderException
import androidx.media3.exoplayer.mediacodec.MediaCodecRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class Media3Engine(
    private val context: Context,
    private val uri: Uri,
    override val decoder: Decoder,
    startMs: Long,
    avoid: Set<String>,
    /** Load and show the first frame, but wait for play(). */
    startPaused: Boolean = false,
) : Engine {
    override val kind = EngineKind.MEDIA3
    private val _state = MutableStateFlow(EngineState())
    override val state: StateFlow<EngineState> = _state.asStateFlow()

    private val meter = StutterMeter().apply { reset(SystemClock.elapsedRealtime()) }
    private var normalSpeed = true
    private var wasReady = false
    private var released = false
    // A slow network also rebuffers, and another decoder can't fix that.
    private val local = uri.scheme != "http" && uri.scheme != "https"
    private val handler = Handler(Looper.getMainLooper())
    private var lastDropped = 0
    @Volatile override var shownMs = startMs
        private set
    private var dragMs = startMs
    private val settleDrag = Runnable { if (!released && player.isScrubbingModeEnabled) dragTo(0) }
    // Media3 reports drops only in batches of 50, too late to notice a stutter, so read its counter every second.
    private val pollDrops = object : Runnable {
        override fun run() {
            val now = player.videoDecoderCounters?.run { ensureUpdated(); droppedBufferCount } ?: 0
            val delta = now - lastDropped // negative when the decoder restarted and counts from zero
            lastDropped = now
            if (delta > 0) _state.update { it.copy(dropped = it.dropped + delta) }
            countStutter(delta)
            handler.postDelayed(this, 1_000)
        }
    }

    private fun countStutter(frames: Int) {
        // Faster than normal speed drops frames by design.
        if (normalSpeed && meter.add(frames, SystemClock.elapsedRealtime())) _state.update { it.copy(stutter = true) }
    }

    /** Frames on the way to where a drag ended, shown as they are decoded; see [glideMs]. Declared before the player, which reads it. */
    @Volatile private var glide = LongRange.EMPTY

    // Declared before init: init builds the media item from it.
    private val external = mutableListOf<MediaItem.SubtitleConfiguration>()
    private val player: ExoPlayer = ExoPlayer.Builder(context, renderers(avoid + AutoPicker.knownBadDecoders))
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            true,
        )
        .setHandleAudioBecomingNoisy(true)
        // Keep the last seconds in memory so dragging backwards doesn't re-read the file. Longer would starve 4K of buffer.
        .setLoadControl(DefaultLoadControl.Builder().setBackBuffer(5_000, true).build())
        .build()
        .apply { audioSessionId = context.getSystemService(AudioManager::class.java).generateAudioSessionId() }

    init {
        player.setVideoFrameMetadataListener { timeUs, _, _, _ -> shownMs = timeUs / 1000 }
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                _state.update {
                    it.copy(
                        // Not isPlaying: that turns false during every seek and makes the controls flicker.
                        playing = !Util.shouldShowPlayButton(player),
                        // A gliding picture needs no spinner over it; over the network it may still be stuck.
                        buffering = player.playbackState == Player.STATE_BUFFERING && !this@Media3Engine.player.isScrubbingModeEnabled && (!local || glide.isEmpty()),
                        ended = player.playbackState == Player.STATE_ENDED,
                        durationMs = player.duration.takeIf { d -> d != C.TIME_UNSET } ?: it.durationMs,
                    )
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_BUFFERING && wasReady && local) countStutter(StutterMeter.FREEZE)
                wasReady = playbackState == Player.STATE_READY
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                // Nothing to show in the background isn't a new size.
                if (videoSize.width > 0) _state.update { it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height) }
            }

            override fun onPlayerError(error: PlaybackException) {
                val codec = (error.cause as? MediaCodecDecoderException)?.codecInfo?.name
                    ?: (error.cause as? MediaCodecRenderer.DecoderInitializationException)?.codecInfo?.name
                _state.update { it.copy(partial = false, error = playError(error.errorCode), unreachable = error.errorCode in unreachable, failedDecoder = codec) }
            }

            // Media3 plays a file even when it has no decoder for one of its tracks (picture or sound
            // just goes missing). Treat that as a failure so Auto can switch engines.
            override fun onCues(cueGroup: CueGroup) {
                _state.update { it.copy(cue = cueGroup.cues.mapNotNull { c -> c.text?.toString() }.joinToString("\n").ifBlank { null }) }
            }

            override fun onTracksChanged(tracks: Tracks) {
                fun list(type: Int): Pair<List<SubTrack>, String?> {
                    val found = tracks.groups.withIndex().filter { it.value.type == type }.flatMap { (g, group) -> (0 until group.length).map { Triple(g, it, group) } }
                    return found.mapIndexed { n, (g, t, group) ->
                        val f = group.getTrackFormat(t)
                        SubTrack("$g:$t", trackLabel(f.label, f.language, f.channelCount.coerceAtLeast(0), n + 1))
                    } to found.firstOrNull { (_, t, group) -> group.isTrackSelected(t) }?.let { (g, t) -> "$g:$t" }
                }
                val (subs, sub) = list(C.TRACK_TYPE_TEXT)
                val (audios, audio) = list(C.TRACK_TYPE_AUDIO)
                _state.update { it.copy(subtitles = subs, subtitle = sub, audios = audios, audio = audio) }
                val missing = listOf(C.TRACK_TYPE_VIDEO to "picture", C.TRACK_TYPE_AUDIO to "sound")
                    .firstOrNull { (type, _) ->
                        tracks.containsType(type) && !tracks.isTypeSupported(type, false)
                    }
                if (missing != null) _state.update { it.copy(error = "Media3 can't decode this video's ${missing.second}.", partial = true) }
            }
        })
        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioUnderrun(eventTime: AnalyticsListener.EventTime, bufferSize: Int, bufferSizeMs: Long, elapsedSinceLastFeedMs: Long) {
                if (local) countStutter(StutterMeter.FREEZE)
            }
        })
        // Show subtitles in the phone's language by default, and untagged ones too.
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setPreferredTextLanguage(Locale.getDefault().language)
            .setSelectUndeterminedTextLanguage(true)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !Settings.subtitlesOn.value)
            .build()
        player.setMediaItem(item(), startMs)
        player.prepare()
        player.playWhenReady = !startPaused
        handler.postDelayed(pollDrops, 1_000)
    }

    override val positionMs: Long get() = player.currentPosition

    override fun attach(view: SurfaceView) = player.setVideoSurfaceView(view)
    override fun play() = player.play()
    override fun pause() = player.pause()

    override fun seekTo(ms: Long, exact: Boolean) {
        if (released) return
        meter.reset(SystemClock.elapsedRealtime())
        handler.removeCallbacks(settleDrag)
        glide = if (exact && player.isScrubbingModeEnabled && Settings.glideAfterSeek.value) glideMs(ms, shownMs) else LongRange.EMPTY
        // Dragging: seeks show their exact frame (or one near it in 4K), and scrubbing mode decodes on from the current one when it can.
        if (!exact) {
            player.setScrubbingModeEnabled(true)
            dragMs = ms
            val slack = _state.value.run { dragSlackMs(ms - shownMs, videoWidth, videoHeight) }
            dragTo(slack)
            if (slack > 0) handler.postDelayed(settleDrag, SETTLE_DRAG_MS)
            return
        }
        // A drag also ends on the frame that is showing; only skips may take the faster nearby keyframe.
        player.setSeekParameters(if (player.isScrubbingModeEnabled) SeekParameters.EXACT else NEAR)
        player.setScrubbingModeEnabled(false)
        player.seekTo(ms)
    }

    private fun dragTo(slackMs: Long) {
        player.setSeekParameters(SeekParameters(slackMs * 1000, slackMs * 1000))
        player.seekTo(dragMs)
    }

    override fun setSpeed(speed: Float) {
        normalSpeed = speed <= 1f
        meter.reset(SystemClock.elapsedRealtime())
        player.setPlaybackSpeed(speed)
    }

    override fun setMuted(muted: Boolean) { player.volume = if (muted) 0f else 1f }

    /** Made only when asked for; it acts on this player's sound alone. */
    private var louder: LoudnessEnhancer? = null

    override fun setBoost(times: Float) {
        // Some phones ship without the effect; the video then just stays as loud as it is.
        runCatching {
            val fx = louder ?: LoudnessEnhancer(player.audioSessionId).also { louder = it }
            fx.setTargetGain((2000 * log10(times)).roundToInt()) // in hundredths of a dB
            fx.enabled = times > 1f
        }.onFailure { Log.w("Media3Engine", "No volume boost on this phone", it) }
    }

    override fun setVideo(on: Boolean) {
        meter.reset(SystemClock.elapsedRealtime())
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !on).build()
    }

    override fun release() {
        released = true
        louder?.release()
        handler.removeCallbacks(pollDrops)
        handler.removeCallbacks(settleDrag)
        player.release()
    }

    private fun item() = MediaItem.Builder().setUri(uri).setSubtitleConfigurations(external).build()

    private fun choice(id: String) = id.split(':').map(String::toInt).let { (g, t) -> TrackSelectionOverride(player.currentTracks.groups[g].mediaTrackGroup, t) }

    override fun selectAudio(id: String) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setOverrideForType(choice(id)).build()
    }

    override fun selectSubtitle(id: String?) {
        val builder = player.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, id == null)
        if (id != null) builder.setOverrideForType(choice(id))
        player.trackSelectionParameters = builder.build()
    }

    override fun addSubtitle(uri: Uri) {
        val name = displayName(context, uri).orEmpty().lowercase()
        val mime = when {
            name.endsWith(".vtt") -> MimeTypes.TEXT_VTT
            name.endsWith(".ass") || name.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            name.endsWith(".ttml") || name.endsWith(".xml") -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.APPLICATION_SUBRIP
        }
        external += MediaItem.SubtitleConfiguration.Builder(uri).setMimeType(mime).setLabel(name.substringBeforeLast('.'))
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
        meter.reset(SystemClock.elapsedRealtime())
        val at = player.currentPosition
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
        player.setMediaItem(item(), at)
        player.prepare()
    }

    private fun renderers(avoid: Set<String>) = object : DefaultRenderersFactory(context) {
        // The same renderer the base class makes, only with the glide.
        override fun buildVideoRenderers(
            context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector, enableDecoderFallback: Boolean,
            eventHandler: Handler, eventListener: VideoRendererEventListener, allowedVideoJoiningTimeMs: Long, out: ArrayList<Renderer>,
        ) {
            out += GlidingRenderer(
                MediaCodecVideoRenderer.Builder(context)
                    .setCodecAdapterFactory(codecAdapterFactory)
                    .setMediaCodecSelector(mediaCodecSelector)
                    .setAllowedJoiningTimeMs(allowedVideoJoiningTimeMs)
                    .setEnableDecoderFallback(enableDecoderFallback)
                    .setEventHandler(eventHandler)
                    .setEventListener(eventListener)
                    .setMaxDroppedFramesToNotify(MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY),
            )
        }
    }
        .setEnableDecoderFallback(true)
        .setMediaCodecSelector { mime, secure, tunneling ->
            val all = MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneling).filter { it.name !in avoid }
            if (!MimeTypes.isVideo(mime)) return@setMediaCodecSelector all
            when (decoder) {
                Decoder.HARDWARE -> all.filter { it.hardwareAccelerated }
                Decoder.SOFTWARE -> all.filter { it.softwareOnly }
                // Hardware first, then the phone's software decoders if hardware fails.
                Decoder.HARDWARE_COMPATIBLE -> all.sortedBy { !it.hardwareAccelerated }
            }
        }

    /** An exact seek decodes every frame from the keyframe before it and skips them all; this shows the ones in [glide]. */
    private inner class GlidingRenderer(builder: Builder) : MediaCodecVideoRenderer(builder) {
        override fun skipOutputBuffer(codec: MediaCodecAdapter, index: Int, presentationTimeUs: Long) {
            if (presentationTimeUs / 1000 !in glide) return super.skipOutputBuffer(codec, index, presentationTimeUs)
            // Due now, so frames that come faster than the screen refreshes are dropped instead of queueing up.
            codec.releaseOutputBuffer(index, System.nanoTime())
        }

        override fun renderOutputBufferV21(codec: MediaCodecAdapter, index: Int, presentationTimeUs: Long, releaseTimeNs: Long) {
            // Arrived. Changing the sound track also decodes from a keyframe, and must not replay the glide.
            if (presentationTimeUs / 1000 > glide.last) glide = LongRange.EMPTY
            super.renderOutputBufferV21(codec, index, presentationTimeUs, releaseTimeNs)
        }
    }

    private companion object {
        /** Use a keyframe if one is within a second (instant); otherwise land exactly. */
        val NEAR = SeekParameters(1_000_000, 1_000_000)
    }
}

private val unreachable = setOf(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND, PlaybackException.ERROR_CODE_IO_NO_PERMISSION)

/** What went wrong, in words that help; the bare code only when there is nothing better to say. */
internal fun playError(code: Int): String = when (code) {
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "The file is gone. It may have been moved or deleted."
    PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> "Aether isn't allowed to open this file."
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Couldn't reach the server. Check the connection."
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "The server refused this video."
    in 3000..3999 -> "The file is damaged or of an unknown type."
    in 4000..4999 -> "The phone can't decode this video."
    else -> "Playing stopped (${PlaybackException.getErrorCodeName(code)})."
}
