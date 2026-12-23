package com.gray.player

import android.Manifest
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.gray.player.browse.AppIcons
import com.gray.player.browse.BrowseScreen
import com.gray.player.browse.EmptyState
import com.gray.player.browse.FilesRequest
import com.gray.player.browse.LocalVideoMenu
import com.gray.player.browse.VideoMenu
import com.gray.player.browse.VideoMenuHost
import com.gray.player.browse.formatDuration
import com.gray.player.browse.rememberFileActions
import com.gray.player.data.Video
import com.gray.player.data.hasAllFiles
import com.gray.player.home.HomeScreen
import com.gray.player.home.NowPlayingScreen
import com.gray.player.player.PlaybackController
import com.gray.player.player.PlayerScreen
import com.gray.player.player.SubtitleFiles
import com.gray.player.player.flipped
import com.gray.player.player.orientationFor
import com.gray.player.settings.SettingsScreen
import kotlin.math.abs
import kotlinx.coroutines.launch

private val videoPermissions =
    if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

/** Whether Android lets Aether read every file, asked again each time it comes back to the front. */
internal val LocalAllFiles = compositionLocalOf { false }

class MainActivity : ComponentActivity() {
    private val app get() = application as App
    internal val controller by lazy { PlaybackController(this, app.store, lifecycleScope) }
    private var granted by mutableStateOf(false)
    /** Android 14: only the videos picked in the system's dialog. */
    private var partial by mutableStateOf(false)
    private var allFiles by mutableStateOf(false)
    /** Android doesn't show its question any more; only its settings can change the answer. */
    private var refused by mutableStateOf(false)

    override fun onPause() {
        super.onPause()
        controller.onPause(isFinishing)
    }

    override fun onStop() {
        super.onStop()
        controller.onStop()
    }

    override fun onDestroy() {
        super.onDestroy()
        controller.release()
    }

    override fun onResume() {
        super.onResume()
        controller.onResume()
        // Access may have been changed in Android's settings in the meantime.
        checkAccess()
    }

    private fun checkAccess() {
        val before = Triple(granted, partial, allFiles)
        granted = videoPermissions.any(::has) // "selected videos" also counts: we show what was shared
        partial = Build.VERSION.SDK_INT >= 34 && granted && !has(videoPermissions.first())
        allFiles = hasAllFiles()
        if (granted && before != Triple(granted, partial, allFiles)) app.repository.start()
    }

    private fun has(permission: String) = ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Before the UI, so the library is read while the first frame is being built.
        checkAccess()
        app.updater.checkDaily()
        setContent {
            AppTheme {
                val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                    checkAccess()
                    if (granted) app.repository.refresh() // other videos may have been picked
                    refused = !granted && !shouldShowRequestPermissionRationale(videoPermissions.first())
                }
                val ask = { request.launch(videoPermissions) }
                if (granted) {
                    CompositionLocalProvider(LocalAllFiles provides allFiles) { AetherApp(app, controller, onAddMore = ask.takeIf { partial }) }
                } else {
                    LaunchedEffect(Unit) { ask() }
                    PermissionScreen(refused) {
                        if (refused) startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) else ask()
                    }
                }
            }
        }
    }
}

@Composable
private fun AetherApp(app: App, controller: PlaybackController, onAddMore: (() -> Unit)?) {
    // Home, Files and Player are pages to swipe between; Settings lies on top of them.
    val pager = rememberPagerState(remember { swipeTabs.indexOfFirst { it.name == Settings.startTab.value }.coerceAtLeast(0) }) { swipeTabs.size }
    var inSettings by rememberSaveable { mutableStateOf(false) }
    // The page the swipe has settled on, so passing by the Player neither loads nor pauses anything.
    val tab = if (inSettings) Tab.SETTINGS else swipeTabs[pager.settledPage]
    val swiping = rememberCoroutineScope()
    val goTo: (Tab) -> Unit = { t ->
        when {
            t == Tab.SETTINGS -> inSettings = true
            inSettings -> { inSettings = false; pager.requestScrollToPage(swipeTabs.indexOf(t)) }
            else -> { swiping.launch { pager.animateScrollToPage(swipeTabs.indexOf(t)) } }
        }
    }
    var folderId by rememberSaveable { mutableStateOf<String?>(null) }
    // Not saveable: a restored activity has a new controller with nothing loaded, and full screen would wait for it forever.
    var fullscreen by remember { mutableStateOf(false) }
    var filesRequest by remember { mutableStateOf<FilesRequest?>(null) }
    val showFiles = { request: FilesRequest -> folderId = null; filesRequest = request; goTo(Tab.FILES) }
    val openFolder = { id: String -> folderId = id; goTo(Tab.FILES) }
    var askResume by remember { mutableStateOf<Pair<Video, Long>?>(null) }
    // Outside the Player tab a tap goes straight to full screen; inside it, the video plays in place.
    val play = { video: Video, fromStart: Boolean ->
        controller.load(video.uri, video.name, fromStart, video.key)
        if (tab != Tab.PLAYER) fullscreen = true
    }
    val onOpen = { video: Video ->
        val at = app.store.resumePosition(video.key)
        when {
            controller.key == video.key -> { controller.engine?.play(); if (tab != Tab.PLAYER) fullscreen = true }
            Settings.resumeMode.value == "Ask" && at > 5_000 -> askResume = video to at
            else -> play(video, false)
        }
    }
    val menu = remember { VideoMenu() }
    val library = app.repository.library.collectAsStateWithLifecycle().value
    val actions = rememberFileActions(
        onMoved = { from, to -> app.store.rekey(mapOf(from to to)); SubtitleFiles.rekey(app, from, to) },
        onChanged = app.repository::refresh,
    )
    VideoMenuHost(menu, library?.folders.orEmpty(), app.store, actions, onOpen = onOpen, onStartOver = { play(it, true) })
    askResume?.let { (video, at) ->
        AlertDialog(
            onDismissRequest = { askResume = null },
            title = { Text(video.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = { Text("You stopped at ${formatDuration(at)}.") },
            confirmButton = { TextButton(onClick = { askResume = null; play(video, false) }) { Text("Resume") } },
            dismissButton = { TextButton(onClick = { askResume = null; play(video, true) }) { Text("Start over") } },
        )
    }
    // Settings and Files close their own pages first: their handlers are composed later, so they win.
    BackHandler(enabled = tab != Tab.HOME) { if (inSettings) inSettings = false else goTo(Tab.HOME) }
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

    val wide = isWide()
    val floating = !wide && Settings.navStyle.value == "Split"
    val shownTab = if (inSettings) Tab.SETTINGS else swipeTabs[pager.currentPage]
    val onTab = { t: Tab -> if (tab == t && t == Tab.FILES) folderId = null else goTo(t) }
    Row {
        if (wide) AetherNavRail(shownTab, onTab)
        Scaffold(
            containerColor = Aether.Oled,
            contentWindowInsets = if (wide) WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End) else ScaffoldDefaults.contentWindowInsets,
            bottomBar = { if (!wide) AetherNavBar(shownTab, onTab, position = { pager.currentPage + pager.currentPageOffsetFraction }) },
        ) { padding ->
            // Screens run on behind a floating bar, and keep the space it covers free at the end of their lists.
            val bar = padding.calculateBottomPadding()
            val side = LocalLayoutDirection.current
            Box(
                Modifier.padding(
                    padding.calculateStartPadding(side), padding.calculateTopPadding(), padding.calculateEndPadding(side), if (floating) 0.dp else bar,
                ).fillMaxSize(),
            ) {
                CompositionLocalProvider(LocalBarSpace provides if (floating) bar else 0.dp, LocalVideoMenu provides menu) {
                    if (inSettings) SettingsScreen(app, library?.videos.orEmpty())
                    else HorizontalPager(pager, Modifier.fillMaxSize(), flingBehavior = stickyPages(pager), key = { swipeTabs[it] }) { page ->
                        val active = pager.settledPage == page
                        when (swipeTabs[page]) {
                            Tab.HOME -> HomeScreen(
                                app.repository, app.store, onOpen, onStartOver = { play(it, true) }, onFolder = openFolder,
                                onAllFolders = { folderId = null; goTo(Tab.FILES) }, onSeeAll = { showFiles(FilesRequest()) },
                                onSearch = { showFiles(FilesRequest(search = true)) }, onNetwork = { showFiles(FilesRequest(network = true)) },
                                updater = app.updater, onAddMore = onAddMore,
                            )
                            Tab.FILES -> BrowseScreen(
                                app.repository, app.store, folderId, onFolder = { folderId = it }, onOpen = onOpen,
                                servers = app.servers, onPlayLink = { uri, name, key -> controller.load(uri, name, key = key); fullscreen = true },
                                active = active, request = filesRequest, onRequestHandled = { filesRequest = null },
                            )
                            else -> NowPlayingScreen(
                                app.repository, app.store, controller, onOpen, onFullscreen = { fullscreen = true }, active = active,
                                onOpenLink = { link ->
                                    controller.load(Uri.parse(link), link.substringBefore('?').trimEnd('/').substringAfterLast('/').ifBlank { link })
                                },
                                onBrowse = { goTo(Tab.FILES) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Compose switches pages on any flick; here one that covered less than a quarter of the page falls back, and a slow drag needs half. */
@Composable
private fun stickyPages(pager: PagerState): TargetedFlingBehavior {
    val snap = PagerDefaults.flingBehavior(pager)
    return remember(pager, snap) {
        object : TargetedFlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float, onRemainingDistanceUpdated: (Float) -> Unit): Float {
                val moved = abs(pager.getOffsetDistanceInPages(pager.settledPage))
                return with(snap) { performFling(if (moved < 0.25f) 0f else initialVelocity, onRemainingDistanceUpdated) }
            }
        }
    }
}

@Composable
private fun PermissionScreen(refused: Boolean, onGrant: () -> Unit) {
    Column(Modifier.fillMaxSize(), Arrangement.Center) {
        EmptyState(
            AppIcons.FilesLine, "Allow access to your videos",
            if (refused) "Android won't ask again. Open its settings, tap Permissions, then allow videos." else "Aether shows and plays the videos on this phone. They stay on it.",
            if (refused) "Open settings" else "Allow", onGrant,
        )
    }
}
