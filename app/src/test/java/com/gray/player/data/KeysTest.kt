package com.gray.player.data

import org.junit.Assert.assertEquals
import org.junit.Test

class KeysTest {
    @Test
    fun keyIsWhereTheFileIs() {
        assertEquals("Movies/Trips/a.mp4", pathKey(Video.PRIMARY, "Movies/Trips/", "a.mp4"))
        assertEquals("a.mp4", pathKey(Video.PRIMARY, "", "a.mp4"))
        assertEquals("1a2b-3c4d:Movies/a.mp4", pathKey("1a2b-3c4d", "Movies/", "a.mp4"))
    }

    @Test
    fun oldestHistoryGoesFirst() {
        val all = (1..5).associate { "v$it" to Progress(1, 2, at = it.toLong()) }
        assertEquals(setOf("v1", "v2"), oldest(all, keep = 3))
        assertEquals(emptySet<String>(), oldest(all, keep = 5))
    }
}
