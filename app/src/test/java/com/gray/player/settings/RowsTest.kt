package com.gray.player.settings

import com.gray.player.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RowsTest {
    @Test fun searchNeedsEveryWordInAnyOrderIgnoringCase() {
        val text = "Gap across Layout Files"
        assertTrue(matches(text, "gap"))
        assertTrue(matches(text, "FILES  across"))
        assertFalse(matches(text, "gap down"))
        assertTrue(matches(text, ""))
        assertTrue(matches(text, "  "))
    }

    private fun keys() = pages(Actions()).flatMap { page -> Rows().apply(page.rows).list.flatMap { it.keys } }

    @Test fun noSettingIsLeftWithoutARow() {
        Settings.resetAll()
        // last_video_color is bookkeeping; the others only get a row when another setting calls for it.
        val without = setOf("last_video_color", "default_decoder", "nav_height", "accent")
        assertEquals(Settings.defaults.keys - without, keys().toSet())
        assertEquals(keys().size, keys().toSet().size)

        Settings.defaultEngine.value = "MPV"
        Settings.navStyle.value = "Pill"
        Settings.appColor.value = "Fixed"
        try {
            assertEquals(Settings.defaults.keys - "last_video_color", keys().toSet())
            assertEquals(keys().size, keys().toSet().size)
        } finally {
            Settings.resetAll()
        }
    }
}
