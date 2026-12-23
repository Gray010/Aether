package com.gray.player.player

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gray.player.Aether
import com.gray.player.AetherText
import com.gray.player.App
import com.gray.player.Settings
import com.gray.player.TouchSize
import com.gray.player.settings.SubtitleKeyDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Searches OpenSubtitles for the playing video, and hands the picked file to [onFound]. */
@Composable
internal fun FindSubtitles(uri: Uri, videoKey: String, title: String, onDismiss: () -> Unit, onFound: (Uri) -> Unit) {
    val context = LocalContext.current
    val online = (context.applicationContext as App).subtitles
    var hasKey by remember { mutableStateOf(online.apiKey.isNotEmpty()) }
    if (!hasKey) {
        SubtitleKeyDialog(context.applicationContext as App, onDismiss) { if (online.apiKey.isEmpty()) onDismiss() else hasKey = true }
        return
    }
    val scope = rememberCoroutineScope()
    var words by remember { mutableStateOf(OnlineSubtitles.titleOf(title)) }
    var results by remember { mutableStateOf<List<OnlineSubtitle>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun attempt(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { message = OnlineSubtitles.explain(e) } finally { busy = false }
        }
    }
    fun search() = attempt {
        // Read from the file only now: over the network or from another app it can take a moment.
        val hash = withContext(Dispatchers.IO) { movieHash(context, uri) }
        results = online.search(words, Settings.subtitleLanguage.value, hash)
        if (results.isEmpty()) message = "Nothing found. Try fewer words, or another language in Settings"
    }
    LaunchedEffect(Unit) { search() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Find subtitles") },
        text = {
            Column {
                OutlinedTextField(
                    words, { words = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { TextButton(onClick = ::search, enabled = !busy && words.isNotBlank()) { Text("Search") } },
                )
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                message?.let { Text(it, color = Aether.Sub, fontSize = AetherText.Body, modifier = Modifier.padding(top = 12.dp)) }
                LazyColumn(Modifier.heightIn(max = 360.dp).padding(top = 8.dp)) {
                    items(results, key = { it.fileId }) { s ->
                        Column(
                            Modifier.fillMaxWidth().heightIn(min = TouchSize)
                                .clickable(enabled = !busy) { attempt { onFound(online.download(context, s, videoKey)) } }.padding(vertical = 8.dp),
                        ) {
                            Text(s.release, color = Aether.Text, fontSize = AetherText.Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(if (s.exact) "Made for this file" else null, s.language, "${s.downloads} downloads", if (s.forDeaf) "with sounds described" else null).joinToString(" · "),
                                color = if (s.exact) Aether.Indigo else Aether.Dim, fontSize = AetherText.Caption,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        containerColor = Aether.Card,
    )
}
