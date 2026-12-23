package com.gray.player

import android.Manifest
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.gray.player.player.GestureGuide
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
