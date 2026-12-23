package com.gray.player.player

import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import com.gray.player.data.keyOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.gray.player.App
import com.gray.player.AppTheme

/** Full-screen player for videos opened from other apps (file managers, browsers). */
class PlayerActivity : ComponentActivity() {
    private val controller by lazy { PlaybackController(this, (application as App).store, lifecycleScope) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        if (!load(intent)) return
        setContent {
            AppTheme {
                controller.engine?.let { current ->
                    PlayerScreen(
                        controller = controller,
                        engine = current,
                        onVideoSize = { w, h -> requestedOrientation = orientationFor(w, h) },
                        onRotate = { requestedOrientation = flipped(requestedOrientation) },
                        onBack = ::finish,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.data != null) load(intent) // none when coming back from the playback notification
    }

    private fun load(intent: Intent): Boolean {
        val data = intent.data ?: run { finish(); return false }
        lifecycleScope.launch {
            // The address alone is often just a number: ask the other app what the file is called.
            val (name, key) = withContext(Dispatchers.IO) { titleOf(intent, data) to keyOf(this@PlayerActivity, data) }
            controller.load(data, name, key = key)
        }
        return true
    }

    /** With a file ending, which Auto goes by when it can't look inside the file. */
    private fun titleOf(intent: Intent, data: Uri): String {
        val name = intent.getStringExtra(EXTRA_TITLE) ?: displayName(this, data) ?: "Video"
        if ('.' in name) return name
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(intent.type ?: contentResolver.getType(data))
        return if (ext == null) name else "$name.$ext"
    }

    override fun onPause() {
        super.onPause()
        controller.onPause(isFinishing)
    }

    override fun onResume() {
        super.onResume()
        controller.onResume()
    }

    override fun onStop() {
        super.onStop()
        controller.onStop()
    }

    override fun onDestroy() {
        super.onDestroy()
        controller.release()
    }

    companion object {
        const val EXTRA_TITLE = "title"
    }
}

fun orientationFor(w: Int, h: Int) =
    if (w >= h) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT

fun flipped(current: Int) =
    if (current == ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
