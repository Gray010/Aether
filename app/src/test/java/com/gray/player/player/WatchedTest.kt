package com.gray.player.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchedTest {
    @Test
    fun aGlanceDoesNotCount() {
        assertFalse(countsAsWatched(2_000, 3_600_000))
        assertTrue(countsAsWatched(15_000, 3_600_000))
        assertTrue(countsAsWatched(3_000, 10_000))
    }

    @Test
    fun tracksSayWhatTheyAre() {
        assertTrue(trackLabel("Commentary", "en", 2, 1).startsWith("Commentary"))
        assertTrue(trackLabel(null, "und", 6, 2) == "Track 2 · 5.1")
    }
}
