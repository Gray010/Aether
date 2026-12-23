package com.gray.player.player

import android.app.ActivityManager
import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import android.view.TextureView
import com.gray.player.data.Video
import kotlin.math.abs

/** Drags faster than this many video ms per real ms stay with the engine, which jumps between keyframes. */
private const val SLOW_DRAG = 4

/** The decoder and its frames are let go this long after a drag. */
private const val IDLE_MS = 5_000L

/** Frames closer together than this are thinned out: 60 fps is kept as 30, which doubles the reach. */
private const val MIN_FRAME_GAP_US = 25_000L

/** Long side of a kept frame; the sharp frame replaces it as soon as the finger rests. */
private const val REEL_SIDE = 1280

/** A new stretch ends this far after the finger, so the frame under it is included. */
private const val REEL_LEAD_US = 100_000L

/**
 * The end of the next stretch to decode, or null when enough is ready. [lo, hi) is what is in memory (empty when equal)
 * and [want] is under the finger, all in µs. Stretches are added in front of [lo], early enough to be ready in time.
 */
internal fun nextReelEnd(want: Long, lo: Long, hi: Long, segmentUs: Long, atStart: Boolean): Long? = when {
    // A keyframe just after the finger starts the stretch late: add before it, or the same one would be decoded forever.
    lo < hi && want in lo - REEL_LEAD_US until lo -> if (atStart) null else lo
    want !in lo until hi -> want + REEL_LEAD_US
    !atStart && want - lo < segmentUs -> lo
    else -> null
}

/**
 * Smooth backward dragging in 4K. Video only decodes forwards, so every step back costs the engine a fresh run from the
 * last keyframe. This decodes the stretch before the finger once, with a second decoder, keeps small copies of its frames
 * on the GPU and plays them in reverse over the picture. Whenever it has no frame (or can't run on this phone), the engine
 * seeks as usual. Main thread only.
 */
class Reel(private val context: Context, private val uri: Uri, private val engine: Engine, private val view: TextureView) {
    private val handler = Handler(Looper.getMainLooper())
    private var worker: ReelWorker? = null
    private var dragging = false
    private var lastMs = 0L
    private var lastAt = 0L

    // Frames of this reel cover the picture until the engine has caught up.
    private var showing = false
    private var staleMs = 0L
    private var strict = false
    private var giveUpAt = 0L
    private val hide = Runnable { worker?.hide(); showing = false }
    private val reveal = object : Runnable {
        override fun run() {
            val shown = engine.shownMs
            val there = abs(shown - lastMs) <= 100 || (!strict && shown != staleMs)
            // The engine reports a frame just before it reaches the screen.
            if (there || SystemClock.uptimeMillis() > giveUpAt) handler.postDelayed(hide, 32) else handler.postDelayed(this, 8)
        }
    }
    /** The finger rests: have the engine bring the sharp frame. */
    private val rest = Runnable { engine.seekTo(lastMs, exact = false); handOver(exact = true) }
    private val idle = Runnable { stop() }

    /** Moves the picture to [ms] for a dragging finger. */
    fun drag(ms: Long) {
        val now = SystemClock.uptimeMillis()
        val first = !dragging
        val slow = abs(ms - lastMs) <= SLOW_DRAG * (now - lastAt).coerceAtLeast(1)
        val back = ms < lastMs
        dragging = true
        lastMs = ms
        lastAt = now
        handler.removeCallbacks(rest)
        handler.removeCallbacks(idle)
        // The first move always goes to the engine: that is what pauses it.
        // Forwards the engine keeps up by itself, so only frames already here are used.
        if (!first && slow && (back || worker?.cover?.contains(ms * 1000) == true)) (worker ?: ReelWorker(context, uri, view).also { worker = it }).want(ms)
        val w = worker
        if (!first && w != null && ms * 1000 in w.cover) {
            handler.removeCallbacks(reveal)
            handler.removeCallbacks(hide)
            showing = true
            w.show(ms * 1000)
            handler.postDelayed(rest, SETTLE_DRAG_MS)
            return
        }
        engine.seekTo(ms, exact = false)
        if (showing) handOver(exact = false)
    }

    /** The finger is up at [ms]. */
    fun drop(ms: Long) {
        dragging = false
        lastMs = ms
        handler.removeCallbacks(rest)
        engine.seekTo(ms)
        if (showing) handOver(exact = true)
        handler.removeCallbacks(idle)
        handler.postDelayed(idle, IDLE_MS)
    }

    fun release() {
        handler.removeCallbacksAndMessages(null)
        stop()
    }

    private fun handOver(exact: Boolean) {
        strict = exact
        staleMs = engine.shownMs
        giveUpAt = SystemClock.uptimeMillis() + 2_000
        handler.removeCallbacks(reveal)
        handler.removeCallbacks(hide)
        handler.post(reveal)
    }

    private fun stop() {
        handler.removeCallbacks(reveal)
        handler.removeCallbacks(hide)
        showing = false
        val w = worker ?: return
        w.release()
        // One that failed stays, so the next drag doesn't try again; it holds nothing and covers nothing.
        if (!w.failed) worker = null
    }
}

/** Decodes and draws on its own thread; one short step at a time, so a frame to show never waits for more than one. */
private class ReelWorker(context: Context, private val uri: Uri, private val view: TextureView) {
    private val context = context.applicationContext
    private val thread = HandlerThread("reel").apply { start() }
    private val handler = Handler(thread.looper)

    /** What can be shown right now, in µs. */
    @Volatile var cover: LongRange = LongRange.EMPTY
        private set
    @Volatile var failed = false
        private set
    @Volatile private var wantUs = 0L
    @Volatile private var showUs = 0L

    private class Segment(val start: Long, val end: Long) {
        val frames = java.util.TreeMap<Long, Int>()
        var inputDone = false
        var ended = false
    }

    // Everything below belongs to the thread.
    private var opened = false
    private var closed = false
    private var extractor: MediaExtractor? = null
    private var codec: MediaCodec? = null
    private var texture: SurfaceTexture? = null
    private var surface: Surface? = null
    private var gl: ReelGl? = null
    private val frames = java.util.TreeMap<Long, Int>()
    private val free = ArrayDeque<Int>()
    private var made = 0
    private var pool = 0
    private var segmentUs = 0L
    private var segment: Segment? = null
    private var hi = 0L
    private var atStart = false
    private var waitingFor: Long? = null
    private val info = MediaCodec.BufferInfo()

    private fun safely(block: () -> Unit) = Runnable {
        if (!closed) try { block() } catch (e: Exception) {
            Log.w("Reel", "Backward frames are off for this video", e)
            failed = true
            close()
        }
    }

    private val step = safely(::decodeStep)
    private val present = safely { (frames.floorEntry(showUs) ?: frames.firstEntry())?.let { gl?.present(it.value) } }
    private val lost = safely { error("The decoder's frame never arrived") }

    /** The finger is slowly dragging at [ms]: keep the frames before it ready. */
    fun want(ms: Long) {
        if (failed) return
        wantUs = ms * 1000
        handler.removeCallbacks(wake)
        handler.post(wake)
    }

    private val wake = safely { if (segment == null) decodeStep() }

    fun show(us: Long) {
        showUs = us
        handler.removeCallbacks(present)
        handler.postAtFrontOfQueue(present)
    }

    fun hide() {
        handler.removeCallbacks(present)
        handler.post(safely { gl?.clear() })
    }

    fun release() {
        cover = LongRange.EMPTY
        handler.removeCallbacksAndMessages(null)
        handler.post { if (!closed) close(); thread.quitSafely() }
    }

    private fun open() {
        val ex = MediaExtractor().also { extractor = it }
        ex.setDataSource(context, uri, null)
        val track = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") }
        ex.selectTrack(track)
        val format = ex.getTrackFormat(track)

        val fps = runCatching { format.getInteger(MediaFormat.KEY_FRAME_RATE) }.getOrDefault(30).coerceIn(1, 240)
        val frameUs = 1_000_000L / fps
        val keptUs = frameUs * ((MIN_FRAME_GAP_US + frameUs - 1) / frameUs)
        val memory = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        // About 3.7 MB each: some 330 MB on phones with 8 GB or more, 180 MB on the others.
        pool = if (memory.totalMem > 7_000_000_000L) 90 else 48
        segmentUs = pool / 3 * keptUs

        // Its colours only come out right in the player itself.
        check(format.getString(MediaFormat.KEY_MIME) != MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION) { "Dolby Vision" }
        val transfer = format.getInteger(MediaFormat.KEY_COLOR_TRANSFER, 0)
        val hdr = transfer == MediaFormat.COLOR_TRANSFER_ST2084 || transfer == MediaFormat.COLOR_TRANSFER_HLG
        // HDR frames drawn as they are look washed out, so the decoder has to convert them.
        check(!hdr || Build.VERSION.SDK_INT >= 31) { "HDR needs Android 12" }
        val name = checkNotNull(MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(MediaFormat(format).apply { setString(MediaFormat.KEY_FRAME_RATE, null) })) { "No decoder" }
        format.setInteger(MediaFormat.KEY_PRIORITY, 1)
        format.setInteger(MediaFormat.KEY_OPERATING_RATE, Short.MAX_VALUE.toInt())
        if (Build.VERSION.SDK_INT >= 31) {
            format.setInteger(MediaFormat.KEY_ALLOW_FRAME_DROP, 0)
            if (hdr) format.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
        }

        val turned = format.getInteger(MediaFormat.KEY_ROTATION, 0) % 180 != 0
        val w = format.getInteger(if (turned) MediaFormat.KEY_HEIGHT else MediaFormat.KEY_WIDTH)
        val h = format.getInteger(if (turned) MediaFormat.KEY_WIDTH else MediaFormat.KEY_HEIGHT)
        val scale = minOf(1f, REEL_SIDE.toFloat() / maxOf(w, h))
        val screen = checkNotNull(view.surfaceTexture) { "Nowhere to draw" }
        // The view stretches it, so a zoomed-in picture needs no bigger buffers.
        screen.setDefaultBufferSize((w * scale).toInt(), (h * scale).toInt())
        val g = ReelGl(Surface(screen), (w * scale).toInt(), (h * scale).toInt()).also { gl = it }
        val st = SurfaceTexture(g.input).also { texture = it }
        st.setOnFrameAvailableListener({ safely(::frameArrived).run() }, handler)
        val out = Surface(st).also { surface = it }

        val c = MediaCodec.createByCodecName(name).also { codec = it }
        c.configure(format, out, null, 0)
        if (hdr && Build.VERSION.SDK_INT >= 31) {
            check(c.inputFormat.getInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, 0) == MediaFormat.COLOR_TRANSFER_SDR_VIDEO) { "The decoder can't convert HDR" }
        }
        c.start()
    }

    private fun decodeStep() {
        handler.removeCallbacks(step)
        if (waitingFor != null) return // frameArrived goes on
        if (!opened) { opened = true; open() }
        val ex = extractor!!
        val c = codec!!
        val lo = if (cover.isEmpty()) 0L else cover.first
        val top = if (cover.isEmpty()) 0L else hi
        // The finger went past this stretch; start over where it is now.
        segment?.let { if (wantUs < it.start - REEL_LEAD_US) { recycle(it); segment = null; c.flush() } }
        val s = segment ?: plan(ex, lo, top)?.also { segment = it } ?: return

        while (!s.inputDone) {
            val i = c.dequeueInputBuffer(0)
            if (i < 0) break
            val size = ex.readSampleData(c.getInputBuffer(i)!!, 0)
            if (size < 0) {
                c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                s.inputDone = true
            } else {
                c.queueInputBuffer(i, 0, size, ex.sampleTime, 0)
                ex.advance()
            }
        }
        val o = c.dequeueOutputBuffer(info, 4_000)
        if (o >= 0) {
            val at = info.presentationTimeUs
            s.ended = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            when {
                info.size == 0 && s.ended || at >= s.end -> { c.releaseOutputBuffer(o, false); return finish(s) }
                at < s.start || s.frames.isNotEmpty() && at - s.frames.lastKey() < MIN_FRAME_GAP_US -> {
                    c.releaseOutputBuffer(o, false)
                    if (s.ended) return finish(s)
                }
                else -> {
                    waitingFor = at
                    c.releaseOutputBuffer(o, true)
                    handler.postDelayed(lost, 1_000)
                    return
                }
            }
        }
        handler.post(step)
    }

    private fun plan(ex: MediaExtractor, lo: Long, top: Long): Segment? {
        val end = nextReelEnd(wantUs, lo, top, segmentUs, atStart) ?: return null
        if (end != lo || cover.isEmpty()) {
            cover = LongRange.EMPTY
            free += frames.values
            frames.clear()
            atStart = false
            hi = end
        }
        ex.seekTo(end - 1, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val sync = ex.sampleTime
        if (sync < 0 || sync >= end) { atStart = true; return null }
        return Segment(maxOf(sync, end - segmentUs), end)
    }

    /** The decoder's frame is on the texture: keep a small copy. */
    private fun frameArrived() {
        val at = waitingFor ?: return
        waitingFor = null
        handler.removeCallbacks(lost)
        val st = texture!!
        val g = gl!!
        st.updateTexImage()
        val s = segment!!
        slot(g)?.let { g.keep(st, it); s.frames[at] = it }
        if (s.ended) finish(s) else handler.post(step)
    }

    private fun slot(g: ReelGl): Int? = free.removeFirstOrNull() ?: if (made < pool) { made++; g.newFrame() } else null

    private fun finish(s: Segment) {
        codec!!.flush()
        segment = null
        if (s.frames.isEmpty()) atStart = true else {
            frames += s.frames
            // The far end goes first, so the next stretch has room.
            while (frames.size > pool - pool / 3) { val last = frames.pollLastEntry()!!; free += last.value; hi = last.key }
            cover = s.start until hi
            handler.post(step)
        }
    }

    private fun recycle(s: Segment) { free += s.frames.values }

    private fun close() {
        closed = true
        cover = LongRange.EMPTY
        handler.removeCallbacksAndMessages(null)
        runCatching { gl?.clear() }
        runCatching { codec?.release() }
        runCatching { extractor?.release() }
        runCatching { surface?.release() }
        runCatching { texture?.release() }
        runCatching { gl?.release() }
    }
}
