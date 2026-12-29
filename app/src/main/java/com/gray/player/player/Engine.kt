package com.gray.player.player

import android.net.Uri
import android.view.SurfaceView
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

enum class EngineKind(val label: String) { AUTO("Auto"), MEDIA3("Media3"), MPV("mpv") }

enum class Decoder(val label: String) {
    HARDWARE("Hardware"),

    /** mpv: decode on the hardware decoder, then copy frames back so filters and subtitles work. */
    HARDWARE_COMPATIBLE("Hardware compatible"),
    SOFTWARE("Software"),
}

data class EngineState(
    val playing: Boolean = false,
    val buffering: Boolean = true,
    val ended: Boolean = false,
    val durationMs: Long = 0,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    /** Set when this engine cannot play the file; Auto then hands over to the other engine. */
    val error: String? = null,
    /** The file itself is out of reach, so another engine won't do better. */
    val unreachable: Boolean = false,
    /** Only the sound or only the picture is missing; the rest plays on. */
    val partial: Boolean = false,
    /** Name of the decoder that failed, so it can be skipped next time. */
    val failedDecoder: String? = null,
    /** Set when frames keep dropping; Auto then moves to a lighter path. */
    val stutter: Boolean = false,
    /** Frames dropped so far, shown in the gear menu. */
    val dropped: Int = 0,
    /** Subtitle tracks in the file plus any loaded by hand, and the one showing (null = off). */
    val subtitles: List<SubTrack> = emptyList(),
    val subtitle: String? = null,
    /** Sound tracks in the file, and the one playing. */
    val audios: List<SubTrack> = emptyList(),
    val audio: String? = null,
    /** Media3 only: the subtitle text to draw now (mpv draws its own with libass). */
    val cue: String? = null,
)

data class SubTrack(val id: String, val label: String)

/** "Commentary · English · 5.1": what a file says about a track, or its number when it says nothing. */
fun trackLabel(title: String?, language: String?, channels: Int, number: Int): String {
    val lang = language?.takeUnless { it.isBlank() || it == "und" }?.let { java.util.Locale.forLanguageTag(it).displayLanguage }
    val sound = when (channels) { 0 -> null; 1 -> "Mono"; 2 -> "Stereo"; 6 -> "5.1"; 8 -> "7.1"; else -> "$channels channels" }
    return listOfNotNull(title?.ifBlank { null } ?: if (lang == null) "Track $number" else null, lang, sound).joinToString(" · ")
}

/**
 * Lets one seek finish before the next starts, keeping only the newest position. Without it every finger
 * movement cancels the seek before it, and no frame ever reaches the screen.
 */
class SeekQueue(private val send: (Long) -> Unit) {
    private var busy = false
    private var next: Long? = null

    fun offer(ms: Long) {
        if (busy) next = ms else { busy = true; send(ms) }
    }

    /** The last seek is on screen. */
    fun done() {
        busy = false
        next?.let { next = null; offer(it) }
    }

    fun clear() { busy = false; next = null }
}

/** A slow drag moves the video this much per dp: half a frame at 30 fps, so frames roll by one after another. */
private const val FINE_MS_PER_DP = 16f

/** Drag speed (dp per ms) from which a swipe covers its full distance. */
private const val FAST_DP_PER_MS = 0.6f

/** How far the video moves for a finger movement: frame by frame when slow, up to [fullMsPerDp] when fast. */
fun dragSeekMs(dxDp: Float, tookMs: Long, fullMsPerDp: Float): Float {
    val speed = (abs(dxDp) / tookMs.coerceAtLeast(1) / FAST_DP_PER_MS).coerceAtMost(1f)
    return dxDp * (FINE_MS_PER_DP + (fullMsPerDp - FINE_MS_PER_DP).coerceAtLeast(0f) * speed * speed)
}

/** Above about 1440p a phone can't decode every frame up to an exact one as fast as a finger moves. */
private const val HEAVY_PIXELS = 4_000_000

/** Whether [Reel] and nearby frames are needed to keep up with a drag. */
fun isHeavy(width: Int, height: Int) = width.toLong() * height > HEAVY_PIXELS

/** A drag resting this long on a nearby frame gets the exact one. */
const val SETTLE_DRAG_MS = 120L

/**
 * How far from the finger a drag may land, so 4K can use a keyframe, which shows at once. It is half of how far the
 * picture is behind ([gapMs]): slow drags stay exact, fast ones keep moving, and the picture never steps backwards.
 */
fun dragSlackMs(gapMs: Long, width: Int, height: Int): Long =
    if (isHeavy(width, height)) abs(gapMs) / 2 else 0

/**
 * The frames to show on the way to [ms] when a drag ends there before its picture is ready. It reaches no further back
 * than the picture still has to go, so a short drag never replays seconds; empty when the picture is there.
 */
fun glideMs(ms: Long, shownMs: Long): LongRange {
    val gap = abs(ms - shownMs)
    return if (gap > 100) ms - gap until ms else LongRange.EMPTY
}

/** One playback backend. Created per file; [release] it before making another. */
interface Engine {
    val kind: EngineKind
    val decoder: Decoder
    val state: StateFlow<EngineState>
    val positionMs: Long
    /** Media time of the frame on screen, exact once a seek is done. */
    val shownMs: Long

    fun attach(view: SurfaceView)
    fun play()
    fun pause()
    /** [exact] false is a finger still dragging: playback holds and shows the exact frame under it until an exact seek ends it. */
    fun seekTo(ms: Long, exact: Boolean = true)
    fun setSpeed(speed: Float)
    fun setMuted(muted: Boolean)
    fun release()

    fun selectSubtitle(id: String?)
    fun addSubtitle(uri: Uri)
    fun selectAudio(id: String)

    /** How much louder than the file, 1 to 3 times. Loud parts may crackle, more so in mpv, which has no limiter in this build. */
    fun setBoost(times: Float)

    /** Off while only the sound is wanted, with the app in the background: nothing gets decoded for a screen nobody sees. */
    fun setVideo(on: Boolean)

    /** Takes over the subtitle font, colour, size and place from Settings. */
    fun styleSubtitles() {}

    /** Only mpv can shift sound and subtitles against the picture. */
    val canShift: Boolean get() = false
    fun setSubtitleDelay(ms: Long) {}
    fun setAudioDelay(ms: Long) {}
}

/** The file name behind a content:// or file:// address, for titles and type guesses. */
fun displayName(context: android.content.Context, uri: Uri): String? =
    runCatching {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
