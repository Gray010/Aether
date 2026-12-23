package com.gray.player.browse

import android.content.Context
import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import com.gray.player.Aether
import com.gray.player.AetherText
import com.gray.player.data.Video
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

internal typealias DetailRow = Pair<String, String>

/** The file's tracks, read from its headers without opening a decoder; null when Media3 can't read the file. */
private suspend fun readTracks(context: Context, uri: Uri): List<Format>? {
    val player = ExoPlayer.Builder(context).build()
    try {
        val found = CompletableDeferred<List<Format>?>()
        player.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                if (!tracks.isEmpty) found.complete(tracks.groups.map { it.getTrackFormat(0) })
            }

            override fun onPlayerError(error: PlaybackException) { found.complete(null) }
        })
        // Nothing gets decoded: this only wants the list.
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        return withTimeoutOrNull(8_000) { found.await() }
    } finally {
        player.release()
    }
}

internal fun codecName(mime: String?): String? = when (mime) {
    null -> null
    MimeTypes.VIDEO_H264 -> "H.264"
    MimeTypes.VIDEO_H265 -> "H.265 (HEVC)"
    MimeTypes.VIDEO_AV1 -> "AV1"
    MimeTypes.VIDEO_VP9 -> "VP9"
    MimeTypes.VIDEO_VP8 -> "VP8"
    MimeTypes.VIDEO_MP4V -> "MPEG-4"
    MimeTypes.VIDEO_MPEG2 -> "MPEG-2"
    MimeTypes.VIDEO_DOLBY_VISION -> "Dolby Vision"
    MimeTypes.AUDIO_AAC -> "AAC"
    MimeTypes.AUDIO_MPEG -> "MP3"
    MimeTypes.AUDIO_AC3 -> "Dolby Digital"
    MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC -> "Dolby Digital Plus"
    MimeTypes.AUDIO_TRUEHD -> "Dolby TrueHD"
    MimeTypes.AUDIO_DTS, MimeTypes.AUDIO_DTS_HD, MimeTypes.AUDIO_DTS_EXPRESS -> "DTS"
    else -> mime.substringAfter('/').removePrefix("x-").uppercase(Locale.US)
}

private fun language(code: String?): String? =
    code?.takeUnless { it == C.LANGUAGE_UNDETERMINED }?.let { Locale.forLanguageTag(it).displayLanguage }?.ifBlank { null }

private fun channels(count: Int): String? = when {
    count <= 0 -> null
    count == 1 -> "Mono"
    count == 2 -> "Stereo"
    count == 6 -> "5.1"
    count == 8 -> "7.1"
    else -> "$count channels"
}

private fun hdr(f: Format): String = when {
    f.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION -> "Dolby Vision"
    f.colorInfo?.colorTransfer == C.COLOR_TRANSFER_ST2084 -> "HDR10"
    f.colorInfo?.colorTransfer == C.COLOR_TRANSFER_HLG -> "HLG"
    else -> "No"
}

private fun fileRows(context: Context, v: Video): List<DetailRow> = listOfNotNull(
    "Folder" to v.folderPath.trimEnd('/').ifEmpty { "Internal storage" },
    "Size" to Formatter.formatShortFileSize(context, v.size),
    "Added" to DateUtils.formatDateTime(context, v.dateAdded, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_ABBREV_MONTH),
    v.name.substringAfterLast('.', "").takeIf { it.isNotEmpty() }?.let { "Format" to it.uppercase(Locale.US) },
)

private fun videoRows(v: Video, tracks: List<Format>): List<DetailRow> {
    val f = tracks.firstOrNull { MimeTypes.isVideo(it.sampleMimeType) }
    val w = if (v.width > 0) v.width else f?.width ?: 0
    val h = if (v.height > 0) v.height else f?.height ?: 0
    return listOfNotNull(
        if (v.durationMs > 0) "Length" to formatDuration(v.durationMs) else null,
        if (w > 0 && h > 0) "Resolution" to listOfNotNull("$w × $h", v.quality).joinToString(" · ") else null,
        f?.frameRate?.takeIf { it > 0 }?.let { "Frame rate" to "${"%.2f".format(Locale.US, it).trimEnd('0').trimEnd('.')} fps" },
        // Of the whole file: containers rarely store the video track's own rate.
        if (v.durationMs > 0 && v.size > 0) "Bitrate" to "${(v.size * 8.0 / v.durationMs / 100).roundToInt() / 10.0} Mbps" else null,
        codecName(f?.sampleMimeType)?.let { "Codec" to it },
        f?.let { "HDR" to hdr(it) },
    )
}

private fun soundRows(tracks: List<Format>): List<DetailRow> {
    val audio = tracks.filter { MimeTypes.isAudio(it.sampleMimeType) }
    // Subtitles can arrive wrapped in Media3's own type, with the real one in `codecs`.
    val subs = tracks.filter { MimeTypes.isText(it.sampleMimeType) || it.sampleMimeType == MimeTypes.APPLICATION_MEDIA3_CUES }
    return audio.mapIndexed { i, f ->
        (if (audio.size > 1) "Audio ${i + 1}" else "Audio") to
            listOfNotNull(language(f.language), codecName(f.sampleMimeType), channels(f.channelCount)).joinToString(" · ")
    } + ("Subtitles" to if (subs.isEmpty()) "None" else subs.mapIndexed { i, f -> language(f.language) ?: f.label ?: "Track ${i + 1}" }.distinct().joinToString(", "))
}

/** File, video, and sound properties in groups. Track details are read from the file, so they show up a moment later. */
@Composable
internal fun DetailsBlock(video: Video, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val file = remember(video) { fileRows(context, video) }
    // null while reading; an empty list when the file can't be read.
    val tracks by produceState<List<Format>?>(null, video.uri) { value = readTracks(context, video.uri).orEmpty() }
    Column(modifier) {
        DetailGroup("File", file)
        DetailGroup("Video", videoRows(video, tracks.orEmpty()))
        when {
            tracks == null -> Note("Reading the file…")
            tracks!!.isEmpty() -> Note("This file doesn't report its codec, sound or subtitles.")
            else -> DetailGroup("Audio and subtitles", soundRows(tracks!!))
        }
    }
}

@Composable
private fun Note(text: String) = Text(text, color = Aether.Dim, fontSize = AetherText.Caption, modifier = Modifier.padding(vertical = 8.dp))

@Composable
private fun DetailGroup(title: String, rows: List<DetailRow>) {
    if (rows.isEmpty()) return
    Text(
        title, color = Aether.Sub, fontSize = AetherText.Caption, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp).semantics { heading() },
    )
    rows.forEach { (name, value) ->
        // Merged, so TalkBack reads "Size, 1.2 GB" as one item.
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {}) {
            Text(name, color = Aether.Dim, fontSize = AetherText.Body, modifier = Modifier.width(96.dp))
            Text(value, color = Aether.Text, fontSize = AetherText.Body, modifier = Modifier.weight(1f))
        }
    }
}

/** The same details as a sheet of their own, for the Player tab. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailsSheet(video: Video, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Aether.Card) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(video.name, color = Aether.Text, fontSize = AetherText.Title, fontWeight = FontWeight.Medium)
            DetailsBlock(video)
        }
    }
}
