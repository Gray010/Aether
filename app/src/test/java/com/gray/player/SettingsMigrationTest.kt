package com.gray.player

import com.gray.player.browse.detailsLineShown
import com.gray.player.browse.showLengthBadge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsMigrationTest {
    @Test
    fun cropBecomesFill() {
        assertEquals("Fill", Settings.migrate("thumb_fit", "Crop"))
        assertEquals("Fit", Settings.migrate("thumb_fit", "Fit"))
        assertEquals("Crop", Settings.migrate("other", "Crop"))
    }

    @Test
    fun oldNarrowMarginsWiden() {
        assertEquals(12, Settings.migrate("side_margin", 4))
        assertEquals(20, Settings.migrate("side_margin", 20))
        assertEquals(4, Settings.migrate("gap_down", 4))
    }

    @Test
    fun lengthShownOnce() {
        assertFalse(showLengthBadge(true, 1000, detailsShown = true))
        assertTrue(showLengthBadge(true, 1000, detailsShown = false))
        assertFalse(showLengthBadge(false, 1000, detailsShown = false))
        assertTrue(detailsLineShown("Below", "Short"))
        assertFalse(detailsLineShown("Hidden", "Short"))
        assertFalse(detailsLineShown("Overlay", "None"))
    }
}
