package com.gray.player.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gray.player.Aether
import com.gray.player.App
import com.gray.player.data.Backup
import com.gray.player.data.Release
import com.gray.player.data.UpdateState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SOURCE = "https://github.com/Gray010/Aether"

/** What Aether is built from, with the licence of each; shown because those licences ask for it. */
private val licences = listOf(
    "mpv and FFmpeg, through libmpv-android" to "GPL-3.0 as built here",
    "libass, HarfBuzz, FreeType, FriBidi" to "ISC, MIT, FreeType and LGPL-2.1",
    "dav1d" to "BSD-2-Clause",
    "Mbed TLS" to "Apache-2.0",
    "AndroidX, Jetpack Compose, Media3" to "Apache-2.0",
    "Kotlin and coroutines" to "Apache-2.0",
    "Coil" to "Apache-2.0",
    "smbj" to "Apache-2.0",
    "Roboto Slab, Roboto Condensed" to "Apache-2.0 and OFL-1.1",
)

internal fun Rows.aboutRows(app: App) {
    if (app.updater.supported) custom("Updates", "Aether version update download") { UpdateRow(app) }
    custom("Backup", "Save or restore a backup of settings, favorites, watch history and shares") { BackupRows(app) }
    custom("Source code", "Aether is free software under the GPL-3.0") {
        val open = LocalUriHandler.current
        Action("Source code", "Aether is free software under the GPL-3.0; anyone may read, change and share it") { open.openUri(SOURCE) }
    }
    custom("Licences", "The projects Aether is built on") {
        var shown by remember { mutableStateOf(false) }
        Action("Licences", "The projects Aether is built on") { shown = true }
        if (shown) AlertDialog(
            onDismissRequest = { shown = false },
            title = { Text("Licences") },
            text = { Text(licences.joinToString("\n\n") { (what, licence) -> "$what\n$licence" }) },
            confirmButton = { TextButton(onClick = { shown = false }) { Text("Close") } },
            containerColor = Aether.Card,
        )
    }
}

@Composable
private fun UpdateRow(app: App) {
    val state by app.updater.state.collectAsStateWithLifecycle()
    val release = (state as? UpdateState.Available)?.release
    var reading by remember { mutableStateOf(false) }
    val status = when (val s = state) {
        UpdateState.None -> "Checked once a day, at start"
        UpdateState.Checking -> "Checking…"
        UpdateState.UpToDate -> "This is the newest version"
        is UpdateState.Available -> "${s.release.name} is out. Tap to " + if (s.release.notes.isEmpty()) "download and install it" else "see what's new and update"
        is UpdateState.Downloading -> "Downloading ${s.release.name}: ${(s.fraction * 100).toInt()}%"
        is UpdateState.Failed -> s.message
    }
    Action("Aether ${app.updater.version}", status) {
        when {
            release == null -> app.updater.check()
            release.notes.isEmpty() -> app.updater.install(release)
            else -> reading = true
        }
    }
    if (reading && release != null) WhatsNew(release, onDismiss = { reading = false }) { app.updater.install(release) }
}

/** What an update brings, read before deciding on it. */
@Composable
internal fun WhatsNew(release: Release, onDismiss: () -> Unit, onUpdate: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("What's new in ${release.name}") },
        text = { Text(release.notes.joinToString("\n\n") { "• $it" }, Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = { onDismiss(); onUpdate() }) { Text("Update") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } },
        containerColor = Aether.Card,
    )
}

@Composable
private fun BackupRows(app: App) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var restoring by remember { mutableStateOf<Uri?>(null) }
    fun say(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val done = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Backup.write(context).toByteArray()) } }
            }
            say(if (done.isSuccess) "Backup saved" else "Couldn't save: ${done.exceptionOrNull()?.message}")
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoring = it }
    Column {
        Action("Save a backup", "Settings, favorites, watch history and shares, without passwords. Do this before removing Aether") { save.launch("aether-backup.json") }
        Action("Restore a backup", "Replaces what is here now") { pick.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
    }
    restoring?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoring = null },
            title = { Text("Restore this backup?") },
            text = { Text("It replaces all settings, favorites and watch history. Aether starts again afterwards.") },
            confirmButton = {
                TextButton(onClick = {
                    restoring = null
                    scope.launch {
                        val done = withContext(Dispatchers.IO) {
                            runCatching { Backup.read(context, context.contentResolver.openInputStream(uri)!!.use { it.reader().readText() }) }
                        }
                        if (done.isSuccess) restart(context) else say("That isn't an Aether backup")
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { restoring = null }) { Text("Cancel") } },
            containerColor = Aether.Card,
        )
    }
}

/** Everything saved is read once at start, so a restore needs a new one. */
private fun restart(context: Context) {
    context.startActivity(Intent.makeRestartActivityTask(context.packageManager.getLaunchIntentForPackage(context.packageName)!!.component))
    Runtime.getRuntime().exit(0)
}

/** The free key from opensubtitles.com that "Find subtitles online" needs. */
@Composable
internal fun SubtitleKeyRow(app: App) {
    var asking by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(app.subtitles.apiKey.isNotEmpty()) }
    Action("OpenSubtitles key", if (saved) "Saved on this phone, encrypted. Tap to change it" else "Needed to find subtitles online; free at opensubtitles.com") { asking = true }
    if (asking) SubtitleKeyDialog(app, onDismiss = { asking = false }) { saved = app.subtitles.apiKey.isNotEmpty(); asking = false }
}

@Composable
internal fun SubtitleKeyDialog(app: App, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val open = LocalUriHandler.current
    var key by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("OpenSubtitles key") },
        text = {
            Column {
                Text("Make a free account on opensubtitles.com, add an \"API consumer\" there and paste its key here. A search sends the video's name and a fingerprint of the file to them.")
                OutlinedTextField(key, { key = it }, label = { Text("API key") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                TextButton(onClick = { open.openUri("https://www.opensubtitles.com/consumers") }) { Text("Open the website") }
            }
        },
        confirmButton = { 
            val removes = key.isBlank() && app.subtitles.apiKey.isNotEmpty()
            TextButton(enabled = removes || key.isNotBlank(), onClick = { app.subtitles.apiKey = key.trim(); onSaved() }) { Text(if (removes) "Remove key" else "Save") }
         },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = Aether.Card,
    )
}
