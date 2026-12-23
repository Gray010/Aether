package com.gray.player.browse

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.gray.player.Settings
import android.util.Size
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.disk.DiskCache
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import coil3.size.pxOrElse
import java.io.File

/** A MediaStore video whose thumbnail we want. */
data class Thumb(val uri: Uri)

/**
 * Uses the system thumbnail cache (ContentResolver.loadThumbnail) instead of decoding frames
 * ourselves: it is near-instant after the first view and costs no battery on scroll.
 */
class ThumbFetcher(private val data: Thumb, private val options: Options, private val cache: DiskCache?) : Fetcher {
    override suspend fun fetch(): FetchResult {
        // Ask for a square box: the system fits the frame inside it, so portrait videos keep their full resolution.
        val w = maxOf(options.size.width.pxOrElse { 512 }, options.size.height.pxOrElse { 512 }).coerceIn(96, 1280)
        val percent = Settings.thumbFrame.value
        // Files outside MediaStore (hidden folders) have no system thumbnail.
        val bitmap = if (percent > 0 || data.uri.scheme == "file") savedFrame(percent.coerceAtLeast(10), w) else options.context.contentResolver.loadThumbnail(data.uri, Size(w, w), null)
        return ImageFetchResult(bitmap.asImage(), isSampled = true, dataSource = DataSource.DISK)
    }

    /** Decoding a frame is slow and no system cache keeps it, so it is done once and saved as a JPEG. */
    private fun savedFrame(percent: Int, size: Int): Bitmap {
        val key = "frame:${data.uri}:$percent:$size"
        cache?.openSnapshot(key)?.use { BitmapFactory.decodeFile(it.data.toString()) }?.let { return it }
        val frame = frameAt(percent, size, size)
        cache?.openEditor(key)?.let { edit ->
            val saved = runCatching { File(edit.data.toString()).outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 85, it) } }.getOrDefault(false)
            if (saved) edit.commit() else edit.abort()
        }
        return frame
    }

    /** Decodes a frame [percent] of the way in: slower than the system thumbnail, so only on request. */
    private fun frameAt(percent: Int, w: Int, h: Int): Bitmap = MediaMetadataRetriever().use { r ->
        r.setDataSource(options.context, data.uri)
        val durationUs = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) * 1000
        r.getScaledFrameAtTime(durationUs * percent / 100, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, w, h)
            ?: error("No frame in ${data.uri}")
    }

    class Factory : Fetcher.Factory<Thumb> {
        override fun create(data: Thumb, options: Options, imageLoader: ImageLoader): Fetcher =
            ThumbFetcher(data, options, imageLoader.diskCache)
    }

    class Keyer : coil3.key.Keyer<Thumb> {
        override fun key(data: Thumb, options: Options): String = "thumb:${data.uri}:${Settings.thumbFrame.value}"
    }
}
