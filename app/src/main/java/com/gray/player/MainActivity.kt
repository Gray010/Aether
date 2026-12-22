package com.gray.player

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.style.TextOverflow
import com.gray.player.browse.formatDuration
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.gray.player.browse.AppIcons
import com.gray.player.browse.BrowseScreen
import com.gray.player.browse.FilesRequest
import com.gray.player.data.Video
import com.gray.player.home.HomeScreen
import com.gray.player.home.NowPlayingScreen
import com.gray.player.settings.SettingsScreen
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import android.content.pm.ActivityInfo
import androidx.activity.compose.LocalActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.gray.player.player.PlaybackController
import com.gray.player.player.PlayerScreen
import com.gray.player.player.flipped
import com.gray.player.player.orientationFor

private val videoPermissions =
    if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

class MainActivity : ComponentActivity() {
    private val controller by lazy { PlaybackController(this, (application as App).store, lifecycleScope) }

    override fun onStop() {
        super.onStop()
        controller.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        controller.release()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as App
        setContent {
            AppTheme {
                var granted by remember { mutableStateOf(hasAccess()) }
                val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                    granted = hasAccess()
                }
                if (granted) {
                    LaunchedEffect(Unit) { app.repository.start() }
                    AetherApp(app, controller)
                } else {
                    LaunchedEffect(Unit) { request.launch(videoPermissions) }
                    PermissionScreen { request.launch(videoPermissions) }
                }
            }
        }
    }

    // Android 14 "selected photos and videos" also counts as access: we show what was shared.
    private fun hasAccess() = videoPermissions.any {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }
}

@Composable
private fun AetherApp(app: App, controller: PlaybackController) {
    var tab by rememberSaveable { mutableStateOf(runCatching { Tab.valueOf(Settings.startTab.value) }.getOrDefault(Tab.HOME)) }
    var folderId by rememberSaveable { mutableStateOf<String?>(null) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var filesRequest by remember { mutableStateOf<FilesRequest?>(null) }
    val showAllVideos = { search: Boolean -> folderId = null; filesRequest = FilesRequest(search); tab = Tab.FILES }
    val openFolder = { id: String -> folderId = id; tab = Tab.FILES }
    var askResume by remember { mutableStateOf<Pair<Video, Long>?>(null) }
    // Outside the Player tab a tap goes straight to full screen; inside it, the video plays in place.
    val play = { video: Video, fromStart: Boolean ->
        controller.load(video.uri, video.name, fromStart)
        if (tab != Tab.PLAYER) fullscreen = true
    }
    val onOpen = { video: Video ->
        val at = app.store.resumePosition(video.key)
        when {
            controller.uri == video.uri -> { controller.engine?.play(); if (tab != Tab.PLAYER) fullscreen = true }
            Settings.resumeMode.value == "Ask" && at > 5_000 -> askResume = video to at
            else -> play(video, false)
        }
    }
    askResume?.let { (video, at) ->
        AlertDialog(
            onDismissRequest = { askResume = null },
            title = { Text(video.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = { Text("You stopped at ${formatDuration(at)}.") },
            confirmButton = { TextButton(onClick = { askResume = null; play(video, false) }) { Text("Resume") } },
            dismissButton = { TextButton(onClick = { askResume = null; play(video, true) }) { Text("Start over") } },
        )
    }
    BackHandler(enabled = tab != Tab.HOME && folderId == null) { tab = Tab.HOME }
    LaunchedEffect(tab, fullscreen) { if (tab != Tab.PLAYER && !fullscreen) controller.pause() }

    val activity = LocalActivity.current
    LaunchedEffect(fullscreen) {
        val window = activity?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (fullscreen) hide(WindowInsetsCompat.Type.systemBars()) else show(WindowInsetsCompat.Type.systemBars())
        }
        if (!fullscreen) activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    val engine = controller.engine
    if (fullscreen) {
        BackHandler { fullscreen = false }
        if (engine == null) {
            Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) { CircularProgressIndicator(color = Color.White) }
            return
        }
        PlayerScreen(
            controller = controller,
            engine = engine,
            onVideoSize = { w, h -> activity?.requestedOrientation = orientationFor(w, h) },
            onRotate = { activity?.let { it.requestedOrientation = flipped(it.requestedOrientation) } },
            onBack = { fullscreen = false },
            onFullscreen = { fullscreen = false },
        )
        return
    }

    Scaffold(
        containerColor = Aether.Oled,
        bottomBar = {
            AetherNavBar(tab, onSelect = { if (tab == it && it == Tab.FILES) folderId = null else tab = it })
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (tab) {
                Tab.HOME -> HomeScreen(app.repository, app.store, onOpen, onStartOver = { play(it, true) }, onFolder = openFolder, onAllFolders = { folderId = null; tab = Tab.FILES }, onSeeAll = { showAllVideos(false) }, onSearch = { showAllVideos(true) })
                Tab.FILES -> BrowseScreen(
                    app.repository, app.store, folderId, onFolder = { folderId = it }, onOpen = onOpen, onStartOver = { play(it, true) },
                    servers = app.servers, onPlayLink = { uri, name -> controller.load(uri, name); fullscreen = true },
                    request = filesRequest, onRequestHandled = { filesRequest = null },
                )
                Tab.PLAYER -> NowPlayingScreen(
                    app.repository, app.store, controller, onOpen, onFullscreen = { fullscreen = true },
                    onOpenLink = { link ->
                        controller.load(Uri.parse(link), link.substringBefore('?').trimEnd('/').substringAfterLast('/').ifBlank { link })
                    },
                )
                Tab.SETTINGS -> SettingsScreen(app.store, app.repository.videos.collectAsStateWithLifecycle().value.orEmpty())
            }
        }
    }
}

@Composable
private fun PermissionScreen(onGrant: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Allow access to your videos", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "The player needs to read the videos on this phone to show them here.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onGrant) { Text("Allow") }
    }
}
