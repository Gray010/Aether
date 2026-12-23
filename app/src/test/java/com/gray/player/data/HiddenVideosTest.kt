package com.gray.player.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CancellationException

class HiddenVideosTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun file(path: String) = File(tmp.root, path).apply { parentFile!!.mkdirs(); writeText("x") }

    @Test
    fun findsOnlyWhatMediaStoreSkips() {
        file("Movies/shown.mp4")
        file("Movies/.nomedia-not/dot.mkv")
        file("Quiet/.nomedia")
        file("Quiet/a.MP4")
        file("Quiet/notes.txt")
        file("Quiet/deep/b.webm")
        file("Android/data/.x/skipped.mp4")
        assertEquals(
            setOf("Movies/.nomedia-not/dot.mkv", "Quiet/a.MP4", "Quiet/deep/b.webm"),
            hiddenVideoFiles(tmp.root).map { it.relativeTo(tmp.root).path }.toSet(),
        )
    }

    @Test
    fun stopsWhenANewerRefreshTakesOver() {
        file(".a/one.mp4")
        var folders = 0
        assertThrows(CancellationException::class.java) {
            hiddenVideoFiles(tmp.root) { if (++folders == 2) throw CancellationException() }
        }
        assertEquals(2, folders)
    }
}
