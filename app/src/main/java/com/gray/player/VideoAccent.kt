package com.gray.player

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import com.gray.player.browse.Thumb
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val known = ConcurrentHashMap<Uri, Color>()

/** The app colour for [mode]; a source with no colour yet passes on to the next. */
internal fun appColour(mode: String, fixed: Color, wallpaper: Color?, video: Color?): Color = when (mode) {
    "Fixed" -> fixed
    "Wallpaper" -> wallpaper ?: fixed
    else -> video ?: wallpaper ?: fixed
}

/** Keeps [Aether.wallpaper] and [Settings.lastVideoColor] up to date; call before the colours are read. */
@Composable
internal fun FollowColourSources() {
    val context = LocalContext.current
    // Written while composing, not in an effect, so the first frame already has the colour.
    remember(LocalConfiguration.current) {
        Aether.wallpaper = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) dynamicDarkColorScheme(context).primary else null
    }
    val mode = Settings.appColor.value
    if (mode == "Last played" || mode == "Per video") FollowLastPlayed()
}

@Composable
private fun FollowLastPlayed() {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val recent = app.store.recent
    val library by app.repository.library.collectAsStateWithLifecycle()
    // Only the newest key: the list is rewritten every few seconds during playback.
    val newest by remember(recent) { recent.map { it.firstOrNull() }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(recent.value.firstOrNull())
    val none = Settings.lastVideoColor.value == 0 // true again after a settings reset
    val uri = library?.byKey?.get(newest)?.uri
    LaunchedEffect(uri, none) {
        if (uri == null) return@LaunchedEffect
        // No colour (stream, deleted video) keeps the previous one.
        pickAccent(context, uri)?.let { Settings.lastVideoColor.value = it.toArgb() }
    }
}

/**
 * The accent for one video: its own colour with "Per video" (and in the [player] with "Last played" too),
 * else the app colour, which also stands in while the picture is read or when it has no colour.
 */
@Composable
internal fun videoAccent(uri: Uri?, player: Boolean = false): Color {
    val mode = Settings.appColor.value
    if (uri == null || mode != "Per video" && !(player && mode == "Last played")) return Aether.Indigo
    val context = LocalContext.current
    // key: the previous video's colour must not linger while the next one is read.
    val color = key(uri) { produceState(known[uri], uri) { value = pickAccent(context, uri) }.value }
    return color ?: Aether.Indigo
}

private suspend fun pickAccent(context: Context, uri: Uri): Color? = known[uri] ?: withContext(Dispatchers.Default) {
    // Streams have no thumbnail to read.
    if (uri.scheme != "content" && uri.scheme != "file") return@withContext null
    val result = SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(Thumb(uri)).size(256).build())
    val bitmap = (result as? SuccessResult)?.image?.toBitmap() ?: return@withContext null
    val palette = Palette.from(bitmap).generate()
    (palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.darkVibrantSwatch ?: palette.mutedSwatch ?: palette.dominantSwatch)
        ?.hsl?.let { readableAccent(it[0], it[1], it[2]) }?.also { known[uri] = it }
}

/** Buttons put near-black text on the accent, so a dark colour is lifted until that text has at least 6:1 contrast. */
internal fun readableAccent(hue: Float, saturation: Float, lightness: Float): Color {
    val ink = 0.0027f // luminance of the OLED background, #09090B
    var l = lightness.coerceAtMost(0.85f)
    var color = Color.hsl(hue, saturation, l)
    while ((color.luminance() + 0.05f) / (ink + 0.05f) < 6f && l < 0.95f) {
        l += 0.02f
        color = Color.hsl(hue, saturation, l)
    }
    return color
}
