package com.gray.player.browse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SheetTest {
    private val stops = listOf(0f, 300f, 700f)
    private fun rest(at: Float, velocity: Float = 0f, grown: Float = 1000f) = restingPlace(at, velocity, stops, grown, minVelocity = 100f)

    @Test
    fun smallNudgesSpringBack() {
        assertEquals(0f, rest(100f))
        assertEquals(300f, rest(260f))
        assertEquals(300f, rest(400f))
    }

    @Test
    fun aFlickGoesToTheNextStop() {
        assertEquals(300f, rest(20f, velocity = 500f))
        assertEquals(0f, rest(280f, velocity = -500f))
        assertEquals(700f, rest(301f, velocity = 500f))
    }

    @Test
    fun aFullHeightSheetScrollsFreely() {
        assertNull(rest(650f, grown = 500f))
        assertEquals(500f, rest(450f, grown = 500f))
        assertEquals(300f, rest(350f, grown = 500f))
    }

    @Test
    fun videosMoveOnlyWhereAndroidAllows() {
        assertEquals(
            listOf("DCIM", "Movies", "Movies/Trips"),
            moveTargets(listOf("Movies/Trips/", "Download/", "", "DCIM/Camera/", "WhatsApp/Media/"), current = "DCIM/Camera/"),
        )
    }
}
