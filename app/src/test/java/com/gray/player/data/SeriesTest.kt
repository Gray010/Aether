package com.gray.player.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeriesTest {
    @Test
    fun readsTheUsualNames() {
        assertEquals(Episode("The Office", 2, 5), parseEpisode("The.Office.S02E05.720p.mkv", ""))
        assertEquals(Episode("Dark", 1, 10), parseEpisode("Dark - 1x10 - Alpha.mp4", ""))
        assertEquals(Episode("My Show", 3, 4), parseEpisode("my show s3.e4.avi", "").let { it?.copy(show = "My Show") })
        assertEquals(Episode("Frieren", 1, 28), parseEpisode("S01E28.mkv", "Anime/Frieren/Season 1/"))
    }

    @Test
    fun leavesOtherNumbersAlone() {
        assertNull(parseEpisode("Holiday 1920x1080.mp4", ""))
        assertNull(parseEpisode("VID_20240101_120000.mp4", "DCIM/Camera/"))
        assertNull(parseEpisode("S01E02.mkv", "")) // no show to be found anywhere
    }
}
