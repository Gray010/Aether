package com.gray.player.browse

import android.net.Uri
import com.gray.player.data.Video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/** Videos in hidden folders aren't in Android's index, so Aether changes the files itself. */
@RunWith(RobolectricTestRunner::class)
class HiddenFileActionsTest {
    @get:Rule val tmp = TemporaryFolder()
    private val moved = mutableListOf<Pair<String, String>>()
    private var changes = 0
    private val actions = FileActions(RuntimeEnvironment.getApplication(), { a, b -> moved += a to b }) { changes++ }

    private fun video(f: File) = Video(-1, Uri.fromFile(f), f.name, "file:x", ".x", ".x/", 0, 1, 0, 0, 0)

    @Test
    fun renameKeepsTheEndingAndTellsTheNewKey() {
        val f = tmp.newFile("a.mkv").apply { writeText("film") }
        val v = video(f)
        actions.rename(v, " new/name ")
        val to = File(tmp.root, "new_name.mkv")
        assertEquals("film", to.readText())
        assertEquals(listOf(v.key to video(to).key), moved)
        assertEquals(1, changes)
    }

    @Test
    fun renameNeverOverwrites() {
        val a = tmp.newFile("a.mkv").apply { writeText("a") }
        val b = tmp.newFile("b.mkv").apply { writeText("b") }
        actions.rename(video(a), "b")
        assertEquals("a", a.readText()); assertEquals("b", b.readText())
        assertTrue(moved.isEmpty())
    }

    @Test
    fun deleteRemovesAllOfThem() {
        val files = listOf("a.mkv", "b.mkv", "c.mkv").map(tmp::newFile)
        assertTrue(deletesForGood(files.map(::video)))
        actions.delete(files.map(::video))
        files.forEach { assertFalse(it.exists()) }
    }
}
