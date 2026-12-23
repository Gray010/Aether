package com.gray.player.player

import android.net.Uri
import android.view.SurfaceView
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ActivityScenario
import com.gray.player.AppTheme
import com.gray.player.MainActivity
import com.gray.player.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowEnvironment
import java.io.File

/** A notice in full screen must leave the play button alone, wherever the settings put it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerNoticeTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Before fun storage() = ShadowEnvironment.addExternalDir("primary").let {}

    @Test @Config(qualifiers = "w411dp-h891dp-xhdpi") fun upright() = check("upright")
    @Test @Config(qualifiers = "w891dp-h411dp-land-xhdpi") fun lyingDown() = check("land")
    @Test @Config(qualifiers = "w640dp-h320dp-land-xhdpi") fun smallLyingDown() = check("small-land")

    private fun check(name: String) = ActivityScenario.launch(MainActivity::class.java).use { scenario ->
        Settings.gesturesSeen.value = true
        compose.mainClock.autoAdvance = false // or the notice is gone before anyone looks
        lateinit var controller: PlaybackController
        scenario.onActivity { a ->
            controller = a.controller
            a.setContent { AppTheme { PlayerScreen(controller, Still, onVideoSize = { _, _ -> }, onRotate = {}, onBack = {}) } }
        }
        for (place in listOf("Center", "Middle", "Left", "Right")) {
            scenario.onActivity {
                Settings.playerPlayPos.value = place
                controller.notice = "The phone can't decode this video. Trying mpv instead."
            }
            compose.mainClock.advanceTimeBy(500)
            val notice = compose.onNode(hasText("Trying mpv", substring = true)).fetchSemanticsNode().boundsInRoot
            val play = compose.onNode(hasText("Play") or hasContentDescription("Play")).fetchSemanticsNode().boundsInRoot
            if (place == "Middle") File("build/screens/notice-$name.png").apply { parentFile!!.mkdirs() }.outputStream().use {
                compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it)
            }
            assertFalse("$place: $notice over $play", notice.overlaps(play))
            scenario.onActivity { controller.notice = null }
            compose.mainClock.advanceTimeBy(100)
        }
    }

    /** A video standing still. */
    private object Still : Engine {
        override val kind = EngineKind.MEDIA3
        override val decoder = Decoder.HARDWARE
        override val state = MutableStateFlow(EngineState(buffering = false, durationMs = 60_000, videoWidth = 1920, videoHeight = 1080))
        override val positionMs = 1000L
        override val shownMs = 1000L
        override fun attach(view: SurfaceView) = Unit
        override fun play() = Unit
        override fun pause() = Unit
        override fun seekTo(ms: Long, exact: Boolean) = Unit
        override fun setSpeed(speed: Float) = Unit
        override fun setMuted(muted: Boolean) = Unit
        override fun release() = Unit
        override fun selectSubtitle(id: String?) = Unit
        override fun addSubtitle(uri: Uri) = Unit
        override fun selectAudio(id: String) = Unit
        override fun setBoost(times: Float) = Unit
        override fun setVideo(on: Boolean) = Unit
    }
}
