package com.gray.player.network

import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gray.player.Aether
import com.gray.player.AetherText
import com.gray.player.Corners
import com.gray.player.LocalBarSpace
import com.gray.player.TouchSize
import com.gray.player.browse.AppIcons
import com.gray.player.browse.pageMargin
import com.gray.player.data.isVideoFile
import com.gray.player.iconSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Files tab "Network": saved SMB shares, their folders, and their videos. */
@Composable
fun NetworkBrowser(servers: SmbServers, top: Dp, active: Boolean, onPlay: (uri: Uri, name: String, key: String) -> Unit) {
    val list by servers.servers.collectAsStateWithLifecycle()
    var serverId by rememberSaveable { mutableStateOf<String?>(null) }
    var path by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<SmbServer?>(null) }
    var removing by remember { mutableStateOf<SmbServer?>(null) }
    val server = list.firstOrNull { it.id == serverId }

    BackHandler(enabled = active && server != null) {
        if (path.isEmpty()) serverId = null else path = path.substringBeforeLast('\\', "")
    }
    editing?.let { s -> ServerDialog(s, onDismiss = { editing = null }) { servers.save(it); editing = null } }

    removing?.let { s ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${s.label}?") },
            text = { Text("Its saved address and password are forgotten. Files on the share stay.") },
            confirmButton = { TextButton(onClick = { servers.remove(s.id); removing = null }) { Text("Remove", color = Aether.Danger) } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }

    if (server == null) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = pageMargin(), end = pageMargin(), top = top, bottom = 24.dp + LocalBarSpace.current)) {
            items(list, key = { it.id }) { s ->
                Row(
                    Modifier.fillMaxWidth().clip(Corners.Medium).clickable { if (s.passwordLost) editing = s else { serverId = s.id; path = "" } }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Folder, null, tint = Aether.Sub, modifier = Modifier.size(iconSize(28)))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.label, color = Aether.Text, fontSize = AetherText.Body)
                        if (s.passwordLost) Text("Enter the password again", color = Aether.Danger, fontSize = AetherText.Caption)
                        else Text(s.user.ifBlank { "Guest" }, color = Aether.Dim, fontSize = AetherText.Caption)
                    }
                    TextButton(onClick = { editing = s }) { Text("Edit", color = Aether.Sub) }
                    IconButton(onClick = { removing = s }) { Icon(Icons.Filled.Delete, "Remove ${s.label}", tint = Aether.Dim) }
                }
            }
            item {
                TextButton(onClick = { editing = SmbServer(host = "", share = "") }) {
                    Icon(Icons.Filled.Add, null, tint = Aether.Indigo)
                    Spacer(Modifier.width(8.dp))
                    Text("Add SMB share", color = Aether.Indigo)
                }
                if (list.isEmpty()) {
                    Text(
                        "Play videos from your NAS or computer. Let Aether look for it, or add it by its address and the name of the share, like 192.168.1.20 and Movies.",
                        color = Aether.Dim, fontSize = AetherText.Body, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            item { FindServers(list) { editing = SmbServer(host = it, share = "") } }
        }
        return
    }

    val context = LocalContext.current
    val entries by produceState<Result<List<SmbEntry>>?>(null, server, path) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { SmbBridge.list(server, path) } }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = pageMargin(), end = pageMargin(), top = top, bottom = 24.dp + LocalBarSpace.current)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (path.isEmpty()) serverId = null else path = path.substringBeforeLast('\\', "") }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Up", tint = Aether.Text)
                }
                Text(
                    server.label + if (path.isEmpty()) "" else "/" + path.replace('\\', '/'),
                    color = Aether.Sub, fontSize = AetherText.Body, maxLines = 1, overflow = TextOverflow.StartEllipsis,
                )
            }
        }
        when (val r = entries) {
            null -> item { Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator(color = Aether.Indigo) } }
            else -> r.fold(
                onSuccess = { found ->
                    val shown = found.filter { it.folder || isVideoFile(it.name) }
                    if (shown.isEmpty()) item { Text("No folders or videos here", color = Aether.Dim, modifier = Modifier.padding(16.dp)) }
                    items(shown, key = { it.path }) { e ->
                        Row(
                            Modifier.fillMaxWidth().clip(Corners.Medium).clickable {
                                if (e.folder) path = e.path else onPlay(SmbBridge.link(server, e.path), e.name, "smb://${server.label}/${e.path.replace('\\', '/')}")
                            }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(Modifier.size(iconSize(32)).clip(Corners.Small).background(Aether.Card), Alignment.Center) {
                                Icon(
                                    if (e.folder) AppIcons.Folder else Icons.Filled.PlayArrow, null,
                                    tint = if (e.folder) Aether.Sub else Aether.Indigo, modifier = Modifier.size(iconSize(18)),
                                )
                            }
                            Text(e.name, color = Aether.Text, fontSize = AetherText.Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (!e.folder) Text(Formatter.formatShortFileSize(context, e.size), color = Aether.Dim, fontSize = AetherText.Caption)
                        }
                    }
                },
                onFailure = { e ->
                    item {
                        Text(
                            "Can't open this share: ${e.message ?: e.javaClass.simpleName}",
                            color = Aether.Sub, modifier = Modifier.padding(16.dp),
                        )
                    }
                },
            )
        }
    }
}

/** Looks for computers on the Wi-Fi that share files; tapping one fills in its address. */
@Composable
private fun FindServers(known: List<SmbServer>, onPick: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var looking by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<FoundServer>?>(null) }
    Column {
        TextButton(enabled = !looking, onClick = {
            looking = true
            scope.launch {
                found = runCatching { findServers() }.getOrDefault(emptyList())
                looking = false
            }
        }) {
            if (looking) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = Aether.Indigo)
            else Icon(Icons.Filled.Search, null, tint = Aether.Indigo)
            Spacer(Modifier.width(8.dp))
            Text(if (looking) "Looking around your network…" else "Find my NAS or computer", color = Aether.Indigo)
        }
        val list = found ?: return@Column
        if (list.isEmpty()) Text(
            "Nothing found. Check that this phone is on the same Wi-Fi, and that sharing (SMB) is on at the other end.",
            color = Aether.Dim, fontSize = AetherText.Body,
        )
        list.forEach { s ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = TouchSize).clip(Corners.Medium).clickable { onPick(s.host) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Library, null, tint = Aether.Sub, modifier = Modifier.size(iconSize(28)))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(s.name ?: s.host, color = Aether.Text, fontSize = AetherText.Body)
                    val note = if (known.any { it.host == s.host || it.host.equals(s.name, ignoreCase = true) }) "already added" else "tap to add a share"
                    Text(if (s.name == null) note else "${s.host} · $note", color = Aether.Dim, fontSize = AetherText.Caption)
                }
            }
        }
    }
}

@Composable
private fun ServerDialog(server: SmbServer, onDismiss: () -> Unit, onSave: (SmbServer) -> Unit) {
    var host by remember { mutableStateOf(server.host) }
    var share by remember { mutableStateOf(server.share) }
    var user by remember { mutableStateOf(server.user) }
    var password by remember { mutableStateOf(server.password) }
    var domain by remember { mutableStateOf(server.domain) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (server.host.isEmpty()) "Add SMB share" else "Edit share") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(host, { host = it.trim() }, label = { Text("Server address") }, placeholder = { Text("192.168.1.20") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                OutlinedTextField(share, { share = it.trim().trim('/', '\\') }, label = { Text("Share name") }, singleLine = true)
                OutlinedTextField(user, { user = it }, label = { Text("User (empty for guest)") }, singleLine = true)
                OutlinedTextField(password, { password = it }, label = { Text("Password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                OutlinedTextField(domain, { domain = it }, label = { Text("Domain (optional)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = host.isNotBlank() && share.isNotBlank(), onClick = {
                onSave(server.copy(host = host, share = share, user = user.trim(), password = password, domain = domain.trim(), passwordLost = false))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
