package com.gray.player.browse

import com.gray.player.data.Folder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FoldersTest {
    private fun folder(id: String, path: String) = Folder(id, path.trim('/').substringAfterLast('/'), path, emptyList())
    private val folders = listOf(folder("cam", "DCIM/Camera/"), folder("trip", "DCIM/Trips/2024/"), folder("mov", "Movies/"), folder("movsub", "Movies/Old/"))

    @Test
    fun everyLevelOfTheAddressOpens() {
        val crumbs = crumbsFor("DCIM/Camera/", folders)
        assertEquals(listOf("Storage", "DCIM", "Camera"), crumbs.map { it.label })
        assertEquals(listOf(null, "path:DCIM", "cam"), crumbs.map { it.folderId })
        assertEquals("mov", crumbsFor("Movies/Old/", folders)[1].folderId)
        assertEquals(listOf("Storage"), crumbsFor("", folders).map { it.label })
    }

    @Test
    fun aFolderOfFoldersShowsThem() {
        val dcim = folderAt("path:DCIM", folders)!!
        assertEquals("DCIM", dcim.name)
        assertEquals(listOf("cam" to "Camera", "path:DCIM/Trips" to "Trips"), foldersIn(dcim.path, folders).map { it.id to it.name })
        assertEquals(listOf("trip"), foldersIn("DCIM/Trips/", folders).map { it.id })
        assertEquals(listOf("path:DCIM", "mov"), foldersIn("", folders).map { it.id })
    }

    @Test
    fun namesThatOnlyStartAlikeStayApart() =
        assertEquals(listOf("b"), foldersIn("DCIM", listOf(folder("a", "DCIM2/X/"), folder("b", "DCIM/X/"))).map { it.id })

    @Test
    fun bothCardsKeepTheirFolder() =
        assertEquals(listOf("a", "b"), foldersIn("DCIM", listOf(folder("a", "DCIM/Camera/"), folder("b", "DCIM/Camera/"))).map { it.id })

    @Test
    fun goneFoldersAreNull() {
        assertNull(folderAt("path:Gone", folders))
        assertNull(folderAt("gone", folders))
        // It got videos of its own meanwhile.
        assertEquals("mov", folderAt("path:Movies", folders)?.id)
    }
}
