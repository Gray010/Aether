package com.gray.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoAccentTest {
    @Test
    fun darkTextStaysReadableOnEveryHue() {
        for (hue in 0 until 360 step 15) for (s in listOf(0f, 0.4f, 1f)) for (l in listOf(0.05f, 0.3f, 0.6f)) {
            val c = readableAccent(hue.toFloat(), s, l)
            assertTrue("$hue $s $l", (c.luminance() + 0.05f) / 0.0527f >= 5.9f)
        }
    }

    @Test
    fun brightColoursAreKept() = assertEquals(Color.hsl(50f, 0.9f, 0.6f), readableAccent(50f, 0.9f, 0.6f))
}
