package com.gray.player.browse

import org.junit.Assert.assertEquals
import org.junit.Test

class PullTest {
    @Test
    fun aFlickDecidesElseTheNearerEnd() {
        assertEquals(100f, settlePull(at = 60f, max = 100f, velocity = 0f, minVelocity = 400f))
        assertEquals(0f, settlePull(at = 40f, max = 100f, velocity = 0f, minVelocity = 400f))
        assertEquals(100f, settlePull(at = 10f, max = 100f, velocity = 900f, minVelocity = 400f))
        assertEquals(0f, settlePull(at = 90f, max = 100f, velocity = -900f, minVelocity = 400f))
    }
}
