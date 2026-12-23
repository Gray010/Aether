package com.gray.player.settings

import com.gray.player.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class) // for the subtitle fonts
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
        // Bookkeeping, not settings to pick.
        val never = setOf("last_video_color", "gestures_seen")
        // These only get a row when another setting calls for it.
        val without = never + setOf("default_decoder", "nav_height", "accent")
        assertEquals(Settings.defaults.keys - without, keys().toSet())
        assertEquals(keys().size, keys().toSet().size)

        Settings.defaultEngine.value = "MPV"
        Settings.navStyle.value = "Pill"
        Settings.appColor.value = "Fixed"
        try {
            assertEquals(Settings.defaults.keys - never, keys().toSet())
            assertEquals(keys().size, keys().toSet().size)
        } finally {
            Settings.resetAll()
        }
    }
}
