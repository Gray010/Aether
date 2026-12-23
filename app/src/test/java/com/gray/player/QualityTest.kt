package com.gray.player

import com.gray.player.data.qualityOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QualityTest {
    @Test
    fun namesTheResolution() {
        assertEquals("4K", qualityOf(3840, 2160))
        assertEquals("4K", qualityOf(3840, 1608))
        assertEquals("1080p", qualityOf(1920, 800))
        assertEquals("1080p", qualityOf(1080, 2400))
        assertEquals("1080p", qualityOf(2520, 1080))
        assertEquals("1440p", qualityOf(2560, 1440))
        assertEquals("480p", qualityOf(640, 480))
        assertNull(qualityOf(0, 0))
    }
}
