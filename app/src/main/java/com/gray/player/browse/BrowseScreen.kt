package com.gray.player.browse

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gray.player.Aether
import com.gray.player.AetherText
import com.gray.player.Corners
import com.gray.player.LocalBarSpace
import com.gray.player.PillText
import com.gray.player.Settings
import com.gray.player.TouchSize
import com.gray.player.columnsFor
import com.gray.player.data.Folder
import com.gray.player.data.Layout
import com.gray.player.data.SortBy
import com.gray.player.data.Store
import com.gray.player.data.Video
import com.gray.player.data.VideoRepository
import com.gray.player.data.episode
import com.gray.player.iconSize
import com.gray.player.network.NetworkBrowser
import com.gray.player.network.SmbServers
import com.gray.player.titleFont
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Layout.listLike get() = this == Layout.LIST || this == Layout.TREE

private val layouts = listOf(Layout.GRID to "Grid", Layout.LIST to "List", Layout.BIG to "Big", Layout.TREE to "Tree")

private enum class Scope(val label: String) { FOLDERS("Folders"), SERIES("Series"), ALL("All"), FAVORITES("Favorites"), NETWORK("Network") }

/** What the Files tab lists right now, filtered and sorted off the main thread; [place] tells which page it is for. */
private class Listing(val place: Any, val folders: List<Folder>, val videos: List<Video>, val unwatched: Map<String, Int>)

/** Asks the Files tab to show "All videos", with the search field open for [search], or the shares for [network]. */
class FilesRequest(val search: Boolean = false, val network: Boolean = false)

/** The Files tab: folders, all videos and favorites, with search, layouts and sort. */
@Composable
fun BrowseScreen(
    repository: VideoRepository,
    store: Store,
    folderId: String?,
    onFolder: (String?) -> Unit,
    onOpen: (Video) -> Unit,
    servers: SmbServers,
    onPlayLink: (uri: Uri, name: String, key: String) -> Unit,
    active: Boolean = true,
    request: FilesRequest? = null,
    onRequestHandled: () -> Unit = {},
) {
    val library by repository.library.collectAsStateWithLifecycle()
    val favorites by store.favorites.collectAsStateWithLifecycle()
    val hidden by store.hiddenFolders.collectAsStateWithLifecycle()
    val progress by store.progress.collectAsStateWithLifecycle()
    val sort by store.sort.collectAsStateWithLifecycle()
    val descending by store.descending.collectAsStateWithLifecycle()
    val layout by store.layout.collectAsStateWithLifecycle()

    var scope by rememberSaveable { mutableStateOf(Scope.FOLDERS) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var focusSearch by remember { mutableStateOf(false) }
    LaunchedEffect(request) {
        val r = request ?: return@LaunchedEffect
        scope = if (r.network) Scope.NETWORK else Scope.ALL
        query = ""
        if (r.search) { searchOpen = true; focusSearch = true }
        onRequestHandled()
    }
    val searchStyle = Settings.searchStyle.value
    val floating = searchStyle == "Floating"
    val showHidden = Settings.showHidden.value
    var selected by remember { mutableStateOf(setOf<Long>()) }
    val selecting = selected.isNotEmpty()
    val menu = LocalVideoMenu.current

    val all = library?.videos.orEmpty()
    // Deleted or moved away while selected.
    LaunchedEffect(all) { if (selecting) selected = selected intersect all.map { it.id }.toSet() }
    val scopes = remember(library) { Scope.entries.filter { it != Scope.SERIES || library?.series.orEmpty().isNotEmpty() } }
    if (library != null && scope !in scopes) scope = Scope.FOLDERS
    val currentFolder = remember(library, folderId) {
        folderId?.let { id -> library?.run { series.firstOrNull { it.id == id } ?: folderAt(id, folders) } }
    }
    val crumbs = remember(library, currentFolder) { currentFolder?.takeIf { !it.isSeries }?.let { crumbsFor(it.path, library!!.folders) }.orEmpty() }
    val up = { onFolder(crumbs.dropLast(1).lastOrNull()?.folderId) }
    val atRoot = query.isBlank() && currentFolder == null
    // Inside a folder that holds only folders, those are the list; next to videos they are chips in the header.
    val showFolders = query.isBlank() && if (currentFolder == null) scope == Scope.FOLDERS || scope == Scope.SERIES else currentFolder.videos.isEmpty()
    val videoOrder = remember(sort, descending) { videoComparator(sort, descending) }
    val place = Triple(currentFolder?.id, scope, query.isBlank())
    val listing by produceState<Listing?>(null, library, place, query, favorites, progress, hidden, showHidden, sort, descending) {
        val lib = library ?: return@produceState
        value = withContext(Dispatchers.Default) {
            val visible = if (showHidden) lib.videos else lib.videos.filter { it.folderId !in hidden }
            val open = lib.folders.filter { showHidden || it.id !in hidden }
            val folders = when {
                query.isNotBlank() || currentFolder?.isSeries == true -> emptyList()
                currentFolder != null -> foldersIn(currentFolder.path, open).sortedWith(folderComparator(sort, descending))
                scope == Scope.SERIES -> lib.series.sortedBy { it.name.lowercase() }
                else -> open.sortedWith(folderComparator(sort, descending))
            }
            val videos = when {
                query.isNotBlank() -> visible.filter { it.name.contains(query.trim(), ignoreCase = true) }.sortedWith(videoOrder)
                currentFolder != null -> if (currentFolder.isSeries) currentFolder.videos else currentFolder.videos.sortedWith(videoOrder)
                scope == Scope.ALL -> visible.sortedWith(videoOrder)
                scope == Scope.FAVORITES -> visible.filter { it.key in favorites }.sortedWith(videoOrder)
                else -> emptyList()
            }
            Listing(place, folders, videos, folders.associate { f -> f.id to f.videos.count { it.key !in progress } })
        }
    }
    val ready = listing?.takeIf { it.place == place }
    val folders = ready?.folders.orEmpty()
    val shown = ready?.videos.orEmpty()

    // Not while another tab is on screen and this one is only kept nearby for a swipe.
    BackHandler(enabled = active && (selecting || query.isNotEmpty() || folderId != null)) {
        when {
            selecting -> selected = emptySet()
            query.isNotEmpty() -> query = ""
            else -> up()
        }
    }

    val selectedVideos = remember(all, selected) { all.filter { it.id in selected } }
    CollapsingHeader(if (selecting) "${selected.size} selected" else currentFolder?.name ?: "Files", key = listOf(folderId, scope, layout), header = { Column {
        if (selecting) {
            SelectionBar(
                count = selected.size,
                onClose = { selected = emptySet() },
                onSelectAll = { selected = shown.map { it.id }.toSet() },
                onFavorite = {
                    val keys = selectedVideos.map { it.key }
                    store.setFavorite(keys, favorite = !favorites.containsAll(keys))
                    selected = emptySet()
                },
                onShare = { menu.share(selectedVideos) },
                onDelete = { menu.delete(selectedVideos) },
            )
        } else ScreenHeader(
            title = currentFolder?.name ?: "Files",
            icon = AppIcons.Folder,
            onBack = if (currentFolder != null) up else null,
        ) {
            if (searchStyle == "Icon") IconButton(onClick = { if (searchOpen) query = ""; searchOpen = !searchOpen }) {
                Icon(Icons.Filled.Search, "Search", tint = Aether.Text, modifier = Modifier.size(iconSize(24)))
            }
        }
        Column(Modifier.padding(horizontal = pageMargin()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (crumbs.isNotEmpty() && !selecting) AddressBar(crumbs, onFolder)
            if (searchStyle == "Field" || searchOpen) SearchField(query, onChange = { query = it }, autoFocus = searchStyle != "Field" || focusSearch)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (ready != null && scope != Scope.NETWORK) {
                    val count = if (showFolders) folders.size else shown.size
                    PillText("$count ${if (count == 1) "item" else "items"}")
                }
                if (!floating) {
                    Spacer(Modifier.weight(1f))
                    LayoutStrip(layout) { Settings.look.value = "Custom"; store.setLayout(it) }
                    SortMenu(sort, descending, store::setSort, showHidden, onToggleHidden = { Settings.showHidden.value = !showHidden })
                }
            }
            if (atRoot) {
                if (Settings.scopeStyle.value == "Tabs") {
                    ScopeTabs(scopes.map { it.label }, scopes.indexOf(scope)) { scope = scopes[it] }
                } else ChipRow(scopes.map { it.label }, scopes.indexOf(scope)) { scope = scopes[it] }
            }
            if (currentFolder != null && !selecting && !showFolders && folders.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    folders.forEach { Chip(it.name, false, onClick = { onFolder(it.id) }) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    } }) { top, barBottom ->
        val openMenu = { v: Video -> menu.open(v, onSelect = { selected = selected + v.id }) }
        val side = Settings.sideMargin.value.dp
        val gapX = Settings.gapAcross.value.dp
        val gapY = if (layout.listLike) 10.dp else Settings.gapDown.value.dp
        val bottom = (if (floating) 96.dp else 32.dp) + LocalBarSpace.current
        Box(Modifier.fillMaxSize()) {
        val folderColumns = when (layout) {
            Layout.LIST, Layout.TREE -> GridCells.Adaptive(400.dp)
            Layout.GRID -> Settings.folderColumns.value.let { if (it > 0) GridCells.Fixed(columnsFor(it)) else GridCells.Adaptive(Settings.tileMinWidth.value.dp) }
            Layout.BIG -> GridCells.Adaptive((Settings.tileMinWidth.value * 2).dp)
        }
        when {
            atRoot && scope == Scope.NETWORK -> NetworkBrowser(servers, top, active, onPlayLink)
            library == null -> LoadingTiles(Modifier.padding(top = top), if (layout.listLike) 1 else columnsFor(2), rows = layout.listLike)
            ready == null -> Unit // for a frame or two, while it is sorted
            atRoot && (scope == Scope.FOLDERS || scope == Scope.ALL) && layout == Layout.TREE -> TreeList(
                if (scope == Scope.ALL) remember(library, hidden, showHidden) { library!!.folders.filter { showHidden || it.id !in hidden } } else folders, hidden, videoOrder, top, selected,
                onOpen = onOpen,
                onToggleSelect = { v -> selected = if (v.id in selected) selected - v.id else selected + v.id },
                onHold = { v -> if (selecting) selected = if (v.id in selected) selected - v.id else selected + v.id else openMenu(v) },
                onMore = openMenu,
                onOpenFolder = { onFolder(it) },
                onToggleHidden = { store.toggleHidden(it) },
            )
            shown.isEmpty() && folders.isEmpty() -> Column(Modifier.padding(top = top)) {
                when {
                    query.isNotBlank() -> EmptyState(AppIcons.SearchLine, "No videos match \"$query\"", null, "Clear search") { query = "" }
                    scope == Scope.FAVORITES && all.isNotEmpty() -> EmptyState(
                        AppIcons.HeartLine, "No favorites yet", "Press and hold a video, then tap Favorite.", "Show all videos",
                    ) { scope = Scope.ALL }
                    hidden.isNotEmpty() && !showHidden && all.isNotEmpty() -> EmptyState(
                        AppIcons.FilesLine, "Every folder is hidden", null, "Show hidden folders",
                    ) { Settings.showHidden.value = true }
                    else -> EmptyState(
                        AppIcons.FilesLine, "No videos on this phone yet", "Copy some over, or play them from your computer or NAS.", "Add a network share",
                    ) { scope = Scope.NETWORK; onFolder(null) }
                }
            }
            showFolders -> LazyVerticalGrid(
                columns = folderColumns,
                contentPadding = PaddingValues(start = side, end = side, top = top, bottom = bottom),
                horizontalArrangement = Arrangement.spacedBy(gapX),
                verticalArrangement = Arrangement.spacedBy(gapY),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(folders, key = { it.id }) { folder ->
                    // Hiding a folder that only holds folders hides all of those.
                    val ids = remember(folder) { if (folder.isSeries) listOf(folder.id) else folder.videos.map { it.folderId }.distinct() }
                    val isHidden = ids.all { it in hidden }
                    FolderItem(
                        folder, isHidden, layout,
                        unwatched = ready.unwatched[folder.id] ?: 0,
                        onOpen = { onFolder(folder.id) },
                        onToggleHidden = { ids.filter { (it in hidden) == isHidden }.forEach(store::toggleHidden) },
                    )
                }
            }
            else -> VideoGallery(shown, if (currentFolder?.isSeries == true && query.isBlank()) "Season" else Settings.groupBy.value, layout, PaddingValues(start = side, end = side, top = top, bottom = bottom), gapX, gapY, barBottom) { video, original ->
                val isSelected = if (selecting) video.id in selected else null
                val toggle = { selected = if (video.id in selected) selected - video.id else selected + video.id }
                val click = { if (selecting) toggle() else onOpen(video) }
                // Press and hold previews the video; while selecting it adds to the selection.
                val hold = { if (selecting) toggle() else openMenu(video) }
                val location = if (currentFolder == null) video.folderName else null
                if (layout.listLike) {
                    VideoRow(video, progress[video.key], isSelected, onClick = click, onLongClick = hold, onMore = { openMenu(video) }, location = location)
                } else {
                    VideoTile(video, progress[video.key], isSelected, onClick = click, onLongClick = hold, onMore = { openMenu(video) }, original = original, location = location)
                }
            }
        }
        if (floating && !selecting) FloatingBar(
            onSearch = { searchOpen = !searchOpen; if (!searchOpen) query = "" },
            sort = sort, descending = descending, onSort = store::setSort, showHidden = showHidden,
            onToggleHidden = { Settings.showHidden.value = !showHidden }, layout = layout,
            onLayout = { Settings.look.value = "Custom"; store.setLayout(it) },
            modifier = Modifier.align(Alignment.BottomCenter).unpulled().padding(bottom = LocalBarSpace.current),
        )
        }
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onFavorite: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Cancel selection", tint = Aether.Text) }
        Text("$count selected", color = Aether.Text, fontSize = AetherText.Title, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        TextButton(onClick = onSelectAll) { Text("All", color = Aether.Indigo) }
        IconButton(onClick = onFavorite) { Icon(Icons.Filled.Favorite, "Favorite", tint = Aether.Text) }
        IconButton(onClick = onShare) { Icon(Icons.Filled.Share, "Share", tint = Aether.Text) }
        IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete", tint = Aether.Danger) }
    }
}

@Composable
private fun FolderItem(
    folder: Folder,
    hidden: Boolean,
    layout: Layout,
    unwatched: Int,
    onOpen: () -> Unit,
    onToggleHidden: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        if (layout.listLike) {
            FolderRow(folder, hidden, unwatched, onClick = onOpen, onMore = { menu = true })
        } else {
            FolderTile(folder, hidden, unwatched, onClick = onOpen, onMore = { menu = true })
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Open") }, onClick = { menu = false; onOpen() })
            DropdownMenuItem(
                text = { Text(if (hidden) "Show folder" else "Hide folder") },
                onClick = { menu = false; onToggleHidden() },
            )
        }
    }
}

/** "Storage › DCIM › Camera": tap any level to open it. Long paths scroll sideways and start at their end. */
@Composable
private fun AddressBar(crumbs: List<Crumb>, onFolder: (String?) -> Unit) {
    val scroll = rememberScrollState()
    LaunchedEffect(crumbs, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    val shape = Corners.Large
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Aether.Card).border(1.dp, Aether.Border, shape).horizontalScroll(scroll).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        crumbs.forEachIndexed { i, c ->
            if (i > 0) Icon(AppIcons.ChevronRight, null, tint = Aether.Dim, modifier = Modifier.size(16.dp))
            val last = i == crumbs.lastIndex
            Box(
                Modifier.heightIn(min = TouchSize).clip(Corners.Small)
                    .then(if (last) Modifier else Modifier.clickable(onClickLabel = "Open folder") { onFolder(c.folderId) }).padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(c.label, color = if (last) Aether.Text else Aether.Sub, fontSize = AetherText.Body, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun SearchField(query: String, onChange: (String) -> Unit, autoFocus: Boolean = false, hint: String = "Search") {
    val focus = remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { focus.requestFocus() }
    val shape = Corners.Large
    Row(
        Modifier.fillMaxWidth().heightIn(min = TouchSize).clip(shape).background(Aether.Card).border(1.dp, Aether.Border, shape)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, null, tint = Aether.Dim, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(12.dp))
        BasicTextField(
            value = query,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = Aether.Text, fontSize = AetherText.Body),
            cursorBrush = SolidColor(Aether.Indigo),
            modifier = Modifier.weight(1f).focusRequester(focus),
            decorationBox = { field ->
                if (query.isEmpty()) Text(hint, color = Aether.Dim, fontSize = AetherText.Body)
                field()
            },
        )
        if (query.isNotEmpty()) {
            IconButton(onClick = { onChange("") }) { Icon(Icons.Filled.Close, "Clear search", tint = Aether.Sub) }
        }
    }
}

/** The layout switch: an icon each, and the chosen one opens up to show its name. */
@Composable
internal fun LayoutStrip(selected: Layout, onSelect: (Layout) -> Unit) {
    Row(Modifier.selectableGroup()) {
        layouts.forEach { (layout, name) ->
            val on = layout == selected
            val tint = if (on) Aether.Indigo else Aether.Sub
            Box(
                Modifier.defaultMinSize(TouchSize, TouchSize).selectable(on, role = Role.RadioButton) { onSelect(layout) }.semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    Modifier.height(36.dp).clip(CircleShape).background(if (on) Aether.Indigo.copy(alpha = 0.17f) else Color.Transparent)
                        .padding(horizontal = if (on) 12.dp else 0.dp).animateContentSize().clearAndSetSemantics {},
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(layout.icon, null, tint = tint, modifier = Modifier.size(iconSize(18)))
                    if (on) Text(name, color = tint, fontSize = AetherText.Caption, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(start = 7.dp))
                }
            }
        }
    }
}

private val Layout.icon get() = when (this) {
    Layout.GRID -> AppIcons.GridLine
    Layout.LIST -> AppIcons.ListLine
    Layout.BIG -> AppIcons.BigLine
    Layout.TREE -> AppIcons.TreeLine
}

@Composable
internal fun ScopeTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, label ->
                val on = selected == i
                Box(
                    Modifier.weight(1f).heightIn(min = TouchSize).selectable(on, role = Role.Tab) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (on) Aether.Text else Aether.Sub, fontSize = AetherText.Body, fontWeight = FontWeight.Medium, maxLines = 1)
                    if (on) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp).background(Aether.Indigo))
                }
            }
        }
        HorizontalDivider(color = Aether.BorderHi)
    }
}

/** Search, sort and layout in a pill pinned to the bottom of the screen. */
@Composable
internal fun FloatingBar(
    onSearch: () -> Unit,
    sort: SortBy,
    descending: Boolean,
    onSort: (SortBy) -> Unit,
    showHidden: Boolean,
    onToggleHidden: () -> Unit,
    layout: Layout,
    onLayout: (Layout) -> Unit,
    modifier: Modifier = Modifier,
) {
    var layoutMenu by remember { mutableStateOf(false) }
    val shape = CircleShape
    Row(
        modifier.padding(bottom = 12.dp).shadow(12.dp, shape).clip(shape).background(Aether.Pill).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.heightIn(min = TouchSize).clip(CircleShape).clickable(onClick = onSearch).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Search, null, tint = Aether.Text, modifier = Modifier.size(iconSize(20)))
            Spacer(Modifier.width(8.dp))
            Text("Search", color = Aether.Text, fontSize = AetherText.Body, fontWeight = FontWeight.Medium)
        }
        SortMenu(sort, descending, onSort, showHidden, onToggleHidden)
        Box {
            IconButton(onClick = { layoutMenu = true }) { Icon(AppIcons.GridView, "Layout", tint = Aether.Text, modifier = Modifier.size(iconSize(20))) }
            DropdownMenu(expanded = layoutMenu, onDismissRequest = { layoutMenu = false }) {
                layouts.forEach { (l, name) ->
                    DropdownMenuItem(
                        text = { Text(name) },
                        leadingIcon = { if (l == layout) Icon(Icons.Filled.Check, null) },
                        onClick = { layoutMenu = false; onLayout(l) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SortMenu(
    sort: SortBy,
    descending: Boolean,
    onSort: (SortBy) -> Unit,
    showHidden: Boolean,
    onToggleHidden: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val label = { s: SortBy ->
        when (s) {
            SortBy.NAME -> "Name"
            SortBy.DATE -> "Recent"
            SortBy.SIZE -> "Size"
            SortBy.LENGTH -> "Length"
        }
    }
    Box {
        Box(
            Modifier.heightIn(min = TouchSize).clickable(role = Role.Button, onClickLabel = "Change the order") { open = true }.padding(start = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier.height(36.dp).clip(CircleShape).border(1.dp, Aether.BorderHi, CircleShape).padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.SortLine, null, tint = Aether.Sub, modifier = Modifier.size(iconSize(16)))
                Text(
                    "${label(sort)} ${if (descending) "↓" else "↑"}", color = Aether.Text, fontSize = AetherText.Caption, fontWeight = FontWeight.Medium, maxLines = 1,
                    modifier = Modifier.semantics { contentDescription = "Sorted by ${label(sort)}, ${if (descending) "descending" else "ascending"}" },
                )
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            SortBy.entries.forEach { s ->
                DropdownMenuItem(
                    text = { Text(label(s)) },
                    leadingIcon = { if (s == sort) Icon(Icons.Filled.Check, null) },
                    onClick = { onSort(s) },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(if (showHidden) "Hide hidden folders" else "Show hidden folders") },
                onClick = { open = false; onToggleHidden() },
            )
        }
    }
}

private fun videoComparator(sort: SortBy, descending: Boolean): Comparator<Video> {
    val base: Comparator<Video> = when (sort) {
        SortBy.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        SortBy.DATE -> compareBy { it.dateAdded }
        SortBy.SIZE -> compareBy { it.size }
        SortBy.LENGTH -> compareBy { it.durationMs }
    }
    return if (descending) base.reversed() else base
}

private fun folderComparator(sort: SortBy, descending: Boolean): Comparator<Folder> {
    val base: Comparator<Folder> = when (sort) {
        SortBy.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        SortBy.DATE -> compareBy { it.latest.dateAdded }
        SortBy.SIZE -> compareBy { it.totalSize }
        SortBy.LENGTH -> compareBy { it.videos.size }
    }
    return if (descending) base.reversed() else base
}

/** Videos split into sections by the "Group by" setting; date groups come newest first. */
internal fun sections(videos: List<Video>, mode: String): List<Pair<String, List<Video>>> {
    if (mode == "None") return listOf("" to videos)
    if (mode == "Season") return videos.groupBy { "Season ${it.episode?.season}" }.toList() // they come in order
    if (mode == "Folder") return videos.groupBy { it.folderName }.toList()
    return dateSections(videos, byDay = mode == "Day") { it.dateAdded }
}

/** Groups by calendar day or month and formats each title once, not once per video. */
internal fun <T> dateSections(items: List<T>, byDay: Boolean, date: (T) -> Long): List<Pair<String, List<T>>> {
    val format = SimpleDateFormat(if (byDay) "EEE, d MMM yyyy" else "MMMM yyyy", Locale.getDefault())
    val zone = ZoneId.systemDefault()
    return items.groupBy { item -> Instant.ofEpochMilli(date(item)).atZone(zone).toLocalDate().let { if (byDay) it else it.withDayOfMonth(1) } }
        .toList().sortedByDescending { it.first }
        .map { (_, group) -> format.format(Date(date(group.first()))) to group }
}

/**
 * The video gallery: uniform grid, or masonry where each tile keeps the video's own shape,
 * with section headers that stick under the top bar while their videos scroll past.
 */
@Composable
private fun VideoGallery(
    videos: List<Video>,
    mode: String,
    layout: Layout,
    padding: PaddingValues,
    gapX: Dp,
    gapY: Dp,
    barBottom: () -> Int,
    tile: @Composable (Video, Boolean) -> Unit,
) {
    val groups = remember(videos, mode) { sections(videos, mode) }
    // Section title for each position in the list, headers included, to know which header to pin.
    val titleAt = remember(groups) {
        buildList { groups.forEach { (t, v) -> if (t.isNotEmpty()) add(t); repeat(v.size) { add(t) } } }
    }
    val masonry = Settings.galleryStyle.value == "Masonry" && !layout.listLike
    val fixed = columnsFor(Settings.gridColumns.value) // stays 0, for as many as fit
    val minWidth = when (layout) {
        Layout.LIST, Layout.TREE -> 400.dp
        Layout.BIG -> (Settings.tileMinWidth.value * 2).dp
        Layout.GRID -> Settings.tileMinWidth.value.dp
    }
    val useFixed = layout == Layout.GRID && fixed > 0
    val gridState = rememberLazyGridState()
    val staggeredState = rememberLazyStaggeredGridState()
    // Derive only the pinned title, so scrolling within a section doesn't recompose the gallery every frame.
    val pinned by remember(masonry, titleAt) {
        derivedStateOf {
            val index = if (masonry) staggeredState.firstVisibleItemIndex else gridState.firstVisibleItemIndex
            val scrolled = if (masonry) staggeredState.firstVisibleItemScrollOffset else gridState.firstVisibleItemScrollOffset
            if (index > 0 || scrolled > 0) titleAt.getOrNull(index).orEmpty() else ""
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (masonry) {
            LazyVerticalStaggeredGrid(
                columns = if (useFixed) StaggeredGridCells.Fixed(fixed) else StaggeredGridCells.Adaptive(minWidth),
                state = staggeredState,
                contentPadding = padding,
                horizontalArrangement = Arrangement.spacedBy(gapX),
                verticalItemSpacing = gapY,
                modifier = Modifier.fillMaxSize(),
            ) {
                groups.forEach { (title, list) ->
                    if (title.isNotEmpty()) item(key = "h:$title", contentType = "header", span = StaggeredGridItemSpan.FullLine) { SectionHeader(title) }
                    staggeredItems(list, key = { it.id }, contentType = { "video" }) { Box(Modifier.animateItem()) { tile(it, true) } }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = if (useFixed) GridCells.Fixed(fixed) else GridCells.Adaptive(minWidth),
                state = gridState,
                contentPadding = padding,
                horizontalArrangement = Arrangement.spacedBy(gapX),
                verticalArrangement = Arrangement.spacedBy(gapY),
                modifier = Modifier.fillMaxSize(),
            ) {
                groups.forEach { (title, list) ->
                    if (title.isNotEmpty()) item(key = "h:$title", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { SectionHeader(title) }
                    items(list, key = { it.id }, contentType = { "video" }) { Box(Modifier.animateItem()) { tile(it, false) } }
                }
            }
        }
        if (Settings.stickySections.value && pinned.isNotEmpty()) {
            SectionHeader(
                pinned,
                Modifier.offset { IntOffset(0, barBottom()) }.fillMaxWidth().background(Aether.Oled)
                    .padding(start = padding.calculateLeftPadding(LayoutDirection.Ltr)),
            )
        }
    }
}

@Composable
internal fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        title, color = Aether.Text, fontSize = AetherText.Body, fontFamily = titleFont, fontWeight = FontWeight.Bold,
        modifier = modifier.padding(top = 4.dp, bottom = 12.dp).semantics { heading() },
    )
}
