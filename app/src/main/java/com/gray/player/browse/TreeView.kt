package com.gray.player.browse

import android.text.format.Formatter
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.gray.player.Aether
import com.gray.player.LocalBarSpace
import com.gray.player.Settings
import com.gray.player.iconSize
import com.gray.player.data.Folder
import com.gray.player.data.Video

/** One directory level of the storage tree; [folder] is set when it holds videos itself. */
class TreeNode(val name: String, val path: String) {
    val dirs = sortedMapOf<String, TreeNode>(String.CASE_INSENSITIVE_ORDER)
    var folder: Folder? = null
    // Read only once the tree is built; every folder row shows it.
    val size: Long by lazy { (folder?.totalSize ?: 0L) + dirs.values.sumOf { it.size } }
    val allPaths: List<String> get() = listOf(path) + dirs.values.flatMap { it.allPaths }
}

/** Rebuilds the directory tree from the folders' storage paths (e.g. "Movies/Trips/"). */
fun buildTree(folders: List<Folder>): List<TreeNode> {
    val root = TreeNode("", "")
    for (folder in folders) {
        var node = root
        folder.path.trim('/').split('/').filter { it.isNotBlank() }.ifEmpty { listOf(folder.name) }.forEach { seg ->
            val path = if (node.path.isEmpty()) seg else "${node.path}/$seg"
            node = node.dirs.getOrPut(seg) { TreeNode(seg, path) }
        }
        node.folder = folder
    }
    return root.dirs.values.toList()
}

private sealed interface TreeRow {
    val depth: Int
    data class Dir(val node: TreeNode, override val depth: Int) : TreeRow
    data class File(val video: Video, override val depth: Int) : TreeRow
}

private fun flatten(nodes: List<TreeNode>, collapsed: Set<String>, order: Comparator<Video>, depth: Int = 0): List<TreeRow> =
    nodes.flatMap { node ->
        listOf(TreeRow.Dir(node, depth)) + if (node.path in collapsed) emptyList() else
            flatten(node.dirs.values.toList(), collapsed, order, depth + 1) +
                node.folder?.videos.orEmpty().sortedWith(order).map { TreeRow.File(it, depth + 1) }
    }

/** Files tab "Tree" layout: every folder nested under its parent, expandable, with its videos inline. */
@Composable
fun TreeList(
    folders: List<Folder>,
    hidden: Set<String>,
    order: Comparator<Video>,
    top: Dp,
    selected: Set<Long>,
    onOpen: (Video) -> Unit,
    onToggleSelect: (Video) -> Unit,
    onHold: (Video) -> Unit,
    onMore: (Video) -> Unit,
    onOpenFolder: (String) -> Unit,
    onToggleHidden: (String) -> Unit,
) {
    val tree = remember(folders) { buildTree(folders) }
    val everything = remember(tree) { tree.flatMap { it.allPaths }.toSet() }
    val startExpanded = Settings.treeExpanded.value
    var collapsed by rememberSaveable(startExpanded) { mutableStateOf(if (startExpanded) setOf() else everything) }
    val rows = remember(tree, collapsed, order) { flatten(tree, collapsed, order) }
    val allCollapsed = collapsed.containsAll(everything)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 4.dp, top = top, bottom = 24.dp + LocalBarSpace.current)) {
        item {
            Row(Modifier.fillMaxWidth().padding(end = 8.dp, bottom = 6.dp), horizontalArrangement = Arrangement.End) {
                Text(
                    if (allCollapsed) "Expand all" else "Collapse all",
                    color = Aether.Sub, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Aether.Pill)
                        .combinedClickable(onClick = { collapsed = if (allCollapsed) emptySet() else everything })
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
        items(rows, key = { r -> if (r is TreeRow.Dir) "d:${r.node.path}" else "v:${(r as TreeRow.File).video.id}" }, contentType = { it is TreeRow.Dir }) { row ->
            when (row) {
                is TreeRow.Dir -> DirRow(
                    row.node, row.depth, open = row.node.path !in collapsed,
                    hidden = row.node.folder?.id in hidden,
                    onToggle = { collapsed = if (row.node.path in collapsed) collapsed - row.node.path else collapsed + row.node.path },
                    onOpenFolder = onOpenFolder, onToggleHidden = onToggleHidden,
                )
                is TreeRow.File -> FileRow(
                    row.video, row.depth, selected = row.video.id in selected,
                    onClick = { if (selected.isNotEmpty()) onToggleSelect(row.video) else onOpen(row.video) },
                    onLongClick = { onHold(row.video) },
                    onMore = { onMore(row.video) },
                )
            }
        }
    }
}

/** The indent for [depth] levels, drawn as thin guide lines like a file tree. */
@Composable
private fun Guides(depth: Int) {
    repeat(depth) {
        Box(Modifier.width(Settings.treeIndent.value.dp).fillMaxHeight()) {
            Box(Modifier.align(Alignment.Center).width(1.dp).fillMaxHeight().background(Aether.Border))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DirRow(
    node: TreeNode,
    depth: Int,
    open: Boolean,
    hidden: Boolean,
    onToggle: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onToggleHidden: (String) -> Unit,
) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val folder = node.folder
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).alpha(if (hidden) 0.45f else 1f)
            .combinedClickable(onClick = onToggle, onLongClick = { folder?.let { onOpenFolder(it.id) } }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Guides(depth)
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Aether.Dim,
            modifier = Modifier.size(iconSize(20)).rotate(if (open) 90f else 0f),
        )
        Spacer(Modifier.width(6.dp))
        Box(Modifier.padding(vertical = 5.dp)) {
            FolderIconBox(folder ?: Folder(node.path, node.name, node.path, emptyList()), iconSize(40), iconSize(22))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            node.name, color = Aether.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Text(Formatter.formatShortFileSize(context, node.size), color = Aether.Dim, fontSize = 12.sp)
        Box {
            MoreButton(onClick = { menu = true }, label = "More options for ${node.name}")
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (folder != null) {
                    DropdownMenuItem(text = { Text("Open folder") }, onClick = { menu = false; onOpenFolder(folder.id) })
                    DropdownMenuItem(
                        text = { Text(if (hidden) "Show folder" else "Hide folder") },
                        onClick = { menu = false; onToggleHidden(folder.id) },
                    )
                }
                DropdownMenuItem(text = { Text(if (open) "Collapse" else "Expand") }, onClick = { menu = false; onToggle() })
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(video: Video, depth: Int, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, onMore: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(shape)
            .background(if (selected) Aether.Indigo.copy(alpha = 0.12f) else Aether.Oled)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Guides(depth)
        Spacer(Modifier.width(iconSize(20) + 6.dp))
        AsyncImage(
            model = Thumb(video.uri), contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.padding(vertical = 5.dp).size(iconSize(40)).clip(RoundedCornerShape(9.dp))
                .background(Aether.Card).border(if (selected) 2.dp else 1.dp, if (selected) Aether.Indigo else Aether.Border, RoundedCornerShape(9.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            video.name, color = Aether.Text, fontSize = 14.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Text(Formatter.formatShortFileSize(context, video.size), color = Aether.Dim, fontSize = 12.sp)
        MoreButton(onMore, "More options for ${video.name}")
    }
}
