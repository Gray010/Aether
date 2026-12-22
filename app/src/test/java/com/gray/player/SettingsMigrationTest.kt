package com.gray.player

import com.gray.player.browse.crumbsFor
import com.gray.player.browse.detailsLineShown
import com.gray.player.browse.showLengthBadge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    fun breadcrumbsLinkOnlyRealFolders() {
        val crumbs = crumbsFor("Movies/2024/") { if (it == "Movies/2024") "id" else null }
        assertEquals(listOf("Storage", "Movies", "2024"), crumbs.map { it.label })
        assertTrue(crumbs[0].isRoot)
        assertNull(crumbs[1].folderId)
        assertEquals("id", crumbs[2].folderId)
        assertEquals(listOf("Storage"), crumbsFor("") { null }.map { it.label })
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
