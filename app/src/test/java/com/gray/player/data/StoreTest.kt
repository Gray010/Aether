package com.gray.player.data

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class StoreTest {
    private val old = "content://media/external/video/media/7"
    private val video = Video(7, Uri.parse(old), "a.mp4", "1", "Movies", "Movies/", 10_000, 1, 1, 1, 0)

    @Test
    fun movesWhatOlderVersionsSaved() {
        val store = Store(RuntimeEnvironment.getApplication())
        store.savePosition(old, 4_000, 10_000)
        store.toggleFavorite(old)
        store.saveEnginePick("auto:$old", "MPV:HARDWARE")
        store.adopt(listOf(video))

        // A new Store, so this reads what was written and not what is in memory.
        val again = Store(RuntimeEnvironment.getApplication())
        assertEquals(4_000L, again.progress.value["Movies/a.mp4"]?.positionMs)
        assertEquals(setOf("Movies/a.mp4"), again.favorites.value)
        assertEquals(listOf("Movies/a.mp4"), again.recent.value)
        assertEquals("MPV:HARDWARE", again.enginePick("auto:Movies/a.mp4"))
        assertTrue(old !in again.progress.value)
    }

    @Test
    fun aGlanceIsNotRecent() {
        val store = Store(RuntimeEnvironment.getApplication())
        store.savePosition("x", 1_000, 10_000, played = false)
        assertTrue("x" !in store.recent.value)
    }
}
