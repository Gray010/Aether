package com.gray.player

import android.Manifest
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import com.gray.player.data.Release
import com.gray.player.data.UpdateState
import com.gray.player.data.Updater
import com.gray.player.player.GestureGuide
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowEnvironment
import java.io.File

/** Opens the real app on a made-up library, on screens of three shapes. Pictures land in app/build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WholeAppTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Before
    fun library() {
        Robolectric.buildContentProvider(Library::class.java).create(MediaStore.AUTHORITY)
        Library.empty = false
        ShadowEnvironment.setExternalStorageState(android.os.Environment.MEDIA_MOUNTED)
        ShadowEnvironment.addExternalDir("primary")
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { compose.onAllNodes(androidx.compose.ui.test.isRoot()).onFirst().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) }
    }

    private fun tab(name: String) = compose.onNode(hasContentDescription(name) or (hasText(name) and androidx.compose.ui.test.isSelectable())).performClick()

    private fun look(at: String) = ActivityScenario.launch(MainActivity::class.java).use {
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Recently added")).fetchSemanticsNodes().isNotEmpty() }
        shot("$at-home")
        tab("Files"); shot("$at-files")
        compose.onNode(hasText("Series")).performClick(); shot("$at-series")
        tab("Settings"); shot("$at-settings")
    }

    @Test @Config(qualifiers = "w411dp-h891dp-xhdpi") fun phone() { look("phone") }
    @Test @Config(qualifiers = "w891dp-h411dp-land-xhdpi") fun phoneLyingDown() { look("land") }
    @Test @Config(qualifiers = "w1200dp-h750dp-land-hdpi") fun tablet() { look("tablet") }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun settingsPages() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForIdle()
            tab("Settings")
            for ((page, row) in listOf("About & backup" to "Licences", "Gestures & subtitles" to "OpenSubtitles key")) {
                compose.onAllNodes(hasText(page)).onFirst().performClick()
                compose.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText(row))
                shot("settings-$row")
                it.onActivity { a -> a.onBackPressedDispatcher.onBackPressed() }
            }
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h700dp-xhdpi") // low enough for the short list to push the video out
    fun theVideoScrollsAwayAndStaysAlive() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForIdle()
            tab("Player")
            val video = compose.onNode(hasContentDescription("Video"))
            compose.waitUntil(10_000) { compose.onAllNodes(hasContentDescription("Video")).fetchSemanticsNodes().isNotEmpty() }
            video.assertIsDisplayed()
            shot("player")
            repeat(2) { compose.onAllNodes(hasScrollToNodeAction()).onLast().performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.1f) } }
            compose.waitForIdle(); shot("player-scrolled")
            // Still there, so it plays on, but out of sight.
            video.assertExists().assertIsNotDisplayed()
        }
    }

    /** The made-up files don't exist, so the player must say so, offer a way on, and not a Play button that does nothing. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun aMissingFileSaysSo() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForIdle()
            tab("Player")
            compose.waitUntil(10_000) { compose.onAllNodes(hasText("Try again")).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasText("The file is gone", substring = true)).assertIsDisplayed()
            compose.onNode(hasText("Play")).assertDoesNotExist()
            shot("player-missing")
            compose.onNode(hasContentDescription("Engine settings")).performClick()
            compose.onNode(hasText("Decoder")).assertIsDisplayed()
            it.onActivity { a -> a.onBackPressedDispatcher.onBackPressed() }
            // A notice in this tab stays off the picture and its buttons.
            it.onActivity { a -> a.controller.notice = "Stutter detected: switched to mpv (Hardware compatible)" }
            shot("player-notice")
            val notice = compose.onNode(hasText("Stutter detected", substring = true)).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue(notice.top >= compose.onNode(hasContentDescription("Video")).fetchSemanticsNode().boundsInRoot.bottom)
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun aFolderLinesUpWithItsHeader() {
        ActivityScenario.launch(MainActivity::class.java).use {
            Settings.sideMargin.value = 12
            compose.waitForIdle()
            tab("Files")
            compose.waitUntil(10_000) { compose.onAllNodes(hasText("Trips")).fetchSemanticsNodes().isNotEmpty() }
            compose.onAllNodes(hasText("Trips")).onLast().performClick()
            compose.waitUntil(10_000) { compose.onAllNodes(hasText("6 items")).fetchSemanticsNodes().isNotEmpty() }
            shot("folder")
            fun left(what: SemanticsMatcher) = compose.onAllNodes(what).onFirst().fetchSemanticsNode().boundsInRoot.left
            val edge = 12 * 2f // xhdpi
            assertEquals(edge, left(hasText("6 items")), 1f)
            assertEquals(edge, left(isHeading() and hasText("19", substring = true)), 1f) // the month
            assertEquals(edge, left(hasText("Clip", substring = true) and hasClickAction()), 1f)
        }
    }

    /** Slides a finger sideways over [part] of the screen, fast enough to be a flick, and says which tab is open then. */
    private fun flick(part: Float): String {
        compose.onAllNodes(androidx.compose.ui.test.isRoot()).onFirst().performTouchInput {
            swipe(Offset(width * 0.95f, height * 0.6f), Offset(width * (0.95f - part), height * 0.6f), 100)
        }
        compose.waitForIdle()
        return listOf("Home", "Files", "Player").first { compose.onAllNodes(hasContentDescription(it) and isSelected() or (hasText(it) and isSelected())).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun onlyALongSwipeSwitchesTabs() {
        Library.empty = true // no rows that scroll sideways themselves
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForIdle()
            assertEquals("Home", flick(0.2f))
            assertEquals("Files", flick(0.5f))
        }
    }

    /** A small phone lying down: the button must be in sight, or nobody gets past the guide. */
    @Test
    @Config(qualifiers = "w640dp-h320dp-land-mdpi")
    fun gestureGuideCanBeClosed() {
        var done = false
        ActivityScenario.launch(MainActivity::class.java).use {
            it.onActivity { a -> a.setContent { AppTheme { GestureGuide { done = true } } } }
            shot("guide")
            compose.onNode(hasText("Got it")).assertIsDisplayed().performClick()
        }
        assertTrue(done)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun anUpdateSaysWhatIsNew() {
        val app = RuntimeEnvironment.getApplication() as App
        app.getSharedPreferences("updates", 0).edit().putLong("checked", System.currentTimeMillis()).commit() // no real check
        @Suppress("UNCHECKED_CAST")
        val state = Updater::class.java.getDeclaredField("_state").apply { isAccessible = true }.get(app.updater) as MutableStateFlow<UpdateState>
        state.value = UpdateState.Available(Release("2.2.99", "", null, 1, List(30) { "Change $it, told in a line that is long enough to wrap" }))
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(10_000) { compose.onAllNodes(hasText("What's new")).fetchSemanticsNodes().isNotEmpty() }
            shot("update-card")
            compose.onNode(hasText("What's new")).performClick()
            compose.onNode(hasText("Change 0,", substring = true)).assertIsDisplayed()
            compose.onNode(hasText("Not now")).assertIsDisplayed().performClick()
            tab("Settings")
            compose.onAllNodes(hasText("About & backup")).onFirst().performClick()
            compose.onNode(hasText("see what's new", substring = true)).performClick()
            compose.onNode(hasText("What's new in 2.2.99")).assertIsDisplayed()
            compose.onNode(hasText("Update")).assertIsDisplayed()
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun nothingYet() {
        Library.empty = true
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForIdle(); Thread.sleep(300); shot("empty-home")
            tab("Files"); shot("empty-files")
            tab("Player"); shot("empty-player")
        }
    }

    class Library : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor {
            val c = MatrixCursor(projection)
            if (!empty) (names + (1..12).map { "Clip $it.mp4" }).forEachIndexed { i, name ->
                val folder = if (".S0" in name) "Shows" else if (i % 2 == 0) "Camera" else "Trips"
                c.addRow(projection!!.map { column ->
                    when (column) {
                        MediaStore.Video.Media._ID -> i + 1
                        MediaStore.Video.Media.DISPLAY_NAME -> name
                        MediaStore.Video.Media.BUCKET_ID -> folder
                        MediaStore.Video.Media.BUCKET_DISPLAY_NAME -> folder
                        MediaStore.Video.Media.RELATIVE_PATH -> "Movies/$folder/"
                        MediaStore.Video.Media.VOLUME_NAME -> "external_primary"
                        MediaStore.Video.Media.WIDTH -> 1920
                        MediaStore.Video.Media.HEIGHT -> 1080
                        MediaStore.Video.Media.DURATION -> 3_600_000
                        else -> 1_700_000 + i
                    }
                })
            }
            return c
        }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, v: ContentValues?): Uri? = null
        override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
        override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0

        companion object {
            var empty = false
            private val names = listOf("The.Show.S01E01.mkv", "The.Show.S01E02.mkv", "The.Show.S02E01.mkv", "Other.S01E01.mkv")
        }
    }
}
