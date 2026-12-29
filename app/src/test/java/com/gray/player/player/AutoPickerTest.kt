package com.gray.player.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoPickerTest {
    @Test
    fun stutterNeedsEnoughDropsInsideTheWindow() {
        val meter = StutterMeter(windowMs = 10_000, threshold = 24)
        assertFalse(meter.add(10, 0))
        assertFalse(meter.add(10, 5_000))
        assertTrue(meter.add(5, 9_000))
    }

    @Test
    fun oldDropsExpire() {
        val meter = StutterMeter(windowMs = 10_000, threshold = 24)
        assertFalse(meter.add(20, 0))
        assertFalse(meter.add(10, 20_000))
    }

    @Test
    fun typeKeyGroupsByContainerAndCodecs() {
        assertEquals("mkv|video/hevc|audio/vnd.dts", Probe("video/hevc", "audio/vnd.dts", 1920, 1080, "mkv").typeKey)
        assertEquals("wmv|-|-", Probe(null, null, 0, 0, "wmv").typeKey)
    }

    @Test
    fun dropsRightAfterASeekDontCount() {
        val meter = StutterMeter()
        meter.reset(1_000)
        assertFalse(meter.add(50, 2_500))
        assertTrue(meter.add(50, 3_500))
    }

    @Test
    fun twoFreezesInTenSecondsAreAStutter() {
        val meter = StutterMeter()
        assertFalse(meter.add(StutterMeter.FREEZE, 0))
        assertTrue(meter.add(StutterMeter.FREEZE, 9_000))
    }

    @Test
    fun stutterWalksThroughEveryDecoder() {
        val tried = mutableSetOf(EngineKind.MEDIA3 to Decoder.HARDWARE_COMPATIBLE)
        val steps = generateSequence { AutoPicker.afterStutter(tried, hardware = true)?.also { tried += it } }.toList()
        assertEquals(listOf(Decoder.HARDWARE, Decoder.HARDWARE_COMPATIBLE, Decoder.SOFTWARE).map { EngineKind.MPV to it }, steps)
    }

    @Test
    fun stutterSkipsHardwareTheFileCantUse() {
        assertEquals(null, AutoPicker.afterStutter(setOf(EngineKind.MPV to Decoder.SOFTWARE), hardware = false))
    }

    @Test
    fun draggingSeeksOneAtATimeToTheNewestSpot() {
        val sent = mutableListOf<Long>()
        val queue = SeekQueue { sent += it }
        queue.offer(1); queue.offer(2); queue.offer(3)
        assertEquals(listOf(1L), sent)
        queue.done(); queue.done()
        assertEquals(listOf(1L, 3L), sent)
        queue.offer(4)
        assertEquals(listOf(1L, 3L, 4L), sent)
    }

    @Test
    fun slowDragsRollFramesAndFastOnesCoverGround() {
        val slow = dragSeekMs(dxDp = 0.4f, tookMs = 8, fullMsPerDp = 100f) // 50 dp per second
        assertTrue("$slow", slow in 1f..33f) // under one 30 fps frame per touch event, so none is skipped
        assertEquals(800f, dragSeekMs(8f, 8, 100f), 0.1f)
        assertEquals(-800f, dragSeekMs(-8f, 8, 100f), 0.1f)
    }

    @Test
    fun `only 4K drags may land near the finger, and never behind the picture`() {
        assertEquals(0, dragSlackMs(5_000, 1920, 1080))
        assertEquals(20, dragSlackMs(40, 3840, 2160))
        assertEquals(2_500, dragSlackMs(-5_000, 2160, 3840))
    }

    @Test
    fun `a drag let go early glides no further back than it has to go`() {
        assertEquals("forwards: on from the picture shown", 4_000L until 10_000, glideMs(10_000, 4_000))
        assertEquals("backwards: a run-up of the same length", 8_000L until 10_000, glideMs(10_000, 12_000))
        assertTrue("the picture is there", glideMs(10_000, 9_960).isEmpty())
    }

    @Test
    fun `backward frames are decoded ahead of the finger`() {
        val seg = 1_000L
        assertEquals("nothing yet", 105_000L, nextReelEnd(5_000, 0, 0, seg, false))
        assertEquals("close to the front: add before it", 4_500L, nextReelEnd(5_000, 4_500, 6_000, seg, false))
        assertNull("enough ready", nextReelEnd(5_900, 4_500, 6_000, seg, false))
        assertNull("start of the video", nextReelEnd(100, 0, 6_000, seg, true))
        assertEquals("a keyframe just after the finger: add before it", 4_500L, nextReelEnd(2_000, 4_500, 6_000, seg, false))
        assertNull("before the first frame", nextReelEnd(0, 4_500, 6_000, seg, true))
        assertEquals("outran it: start over", 300_000L, nextReelEnd(200_000, 450_000, 600_000, seg, false))
    }
}
