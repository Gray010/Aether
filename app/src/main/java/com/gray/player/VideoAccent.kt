package com.gray.player

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import com.gray.player.browse.Thumb
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val known = ConcurrentHashMap<Uri, Color>()

/** The accent for one video: its own colour when "Accent from video" is on and its picture has one, else [fallback]. */
@Composable
internal fun videoAccent(uri: Uri?, fallback: Color = Aether.Indigo): Color {
    // Streams have no thumbnail to read.
    if (!Settings.accentFromVideo.value || uri == null || uri.scheme != "content" && uri.scheme != "file") return fallback
    val context = LocalContext.current
    val color by produceState(known[uri], uri) { value = known[uri] ?: pickAccent(context, uri)?.also { known[uri] = it } }
    return color ?: fallback
}

private suspend fun pickAccent(context: Context, uri: Uri): Color? = withContext(Dispatchers.Default) {
    val result = SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(Thumb(uri)).size(256).build())
    val bitmap = (result as? SuccessResult)?.image?.toBitmap() ?: return@withContext null
    val palette = Palette.from(bitmap).generate()
    (palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.darkVibrantSwatch ?: palette.mutedSwatch ?: palette.dominantSwatch)
        ?.hsl?.let { readableAccent(it[0], it[1], it[2]) }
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
