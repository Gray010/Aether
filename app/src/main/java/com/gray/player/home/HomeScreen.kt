package com.gray.player.home

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gray.player.Aether
import com.gray.player.SectionLabel
import com.gray.player.Settings
import com.gray.player.browse.AppIcons
import com.gray.player.browse.CardShape
import com.gray.player.browse.FolderIconBox
import com.gray.player.browse.ParentLabel
import com.gray.player.iconSize
import com.gray.player.browse.ScreenHeader
import com.gray.player.browse.CollapsingHeader
import com.gray.player.browse.Thumbnail
import com.gray.player.browse.formatDuration
import com.gray.player.browse.toFolders
import com.gray.player.data.Store
import com.gray.player.data.Video
import com.gray.player.data.VideoRepository

/** Landing tab: what's new, the main folders, and what you were watching. */
@Composable
fun HomeScreen(
    repository: VideoRepository,
    store: Store,
    onOpen: (Video) -> Unit,
    onFolder: (String) -> Unit,
    onAllFolders: () -> Unit,
) {
    val context = LocalContext.current
    val videos by repository.videos.collectAsStateWithLifecycle()
    val progress by store.progress.collectAsStateWithLifecycle()
    val recent by store.recent.collectAsStateWithLifecycle()
    val hidden by store.hiddenFolders.collectAsStateWithLifecycle()

    val all = videos ?: run {
        Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = Aether.Indigo) }
        return
    }
    val visible = remember(all, hidden) { all.filter { it.folderId !in hidden } }
    val added = remember(visible) { visible.sortedByDescending { it.dateAdded }.take(12) }
    val spaces = remember(visible) { visible.toFolders().sortedByDescending { it.latest.dateAdded } }
    val lastPlayed = remember(all, recent, progress) {
        val byKey = all.associateBy { it.key }
        recent.mapNotNull { byKey[it] }.filter { progress[it.key]?.watched == false }.take(5)
    }

    CollapsingHeader(header = { ScreenHeader("Aether", AppIcons.Logo) }) { top, _ ->
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top, bottom = 26.dp)) {
        if (all.isEmpty()) {
            item { Text("No videos on this phone yet", color = Aether.Sub, modifier = Modifier.padding(18.dp)) }
        }
        if (added.isNotEmpty()) {
            item { Section("Recently added", "${added.size} videos") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(13.dp),
                ) {
                    items(added, key = { it.id }) { video ->
                        // Same thumbnail height for every tile (a landscape tile at 210 dp); portrait clips are just narrower.
                        val tileWidth = 210.dp / Settings.thumbRatio * Settings.thumbRatio(video.width, video.height)
                        Column(Modifier.width(tileWidth).clip(RoundedCornerShape(14.dp)).clickable { onOpen(video) }) {
                            Thumbnail(video, progress[video.key], Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            Text(video.name, color = Aether.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${Formatter.formatShortFileSize(context, video.size)} · in ${video.folderName}", color = Aether.Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        if (spaces.isNotEmpty()) {
            item { Section("Spaces", "All ${spaces.size} folders", onHint = onAllFolders) }
            spaces.take(6).chunked(2).forEach { pair ->
                item(key = "space-${pair.first().id}") {
                    Row(
                        Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { folder ->
                            // Compact and light: a tinted folder glyph and two lines, no box inside a box.
                            Row(
                                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Aether.Card)
                                    .clickable { onFolder(folder.id) }.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(AppIcons.Folder, null, tint = Aether.folderColor(folder.name), modifier = Modifier.size(iconSize(22)))
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(folder.name, color = Aether.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${videoCount(folder.videos.size)} · in ${folder.parent}", color = Aether.Dim, fontSize = 12.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        if (lastPlayed.isNotEmpty()) {
            item { Section("Last played", "Resume", onHint = { onOpen(lastPlayed.first()) }) }
            items(lastPlayed, key = { "last-${it.id}" }) { video ->
                val p = progress[video.key]
                Row(
                    Modifier.padding(horizontal = 18.dp).padding(bottom = 10.dp).fillMaxWidth().clip(CardShape)
                        .background(Aether.Card).border(1.dp, Aether.Border, CardShape).clickable { onOpen(video) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Fixed height (a landscape thumbnail at 96 dp), so every row is equally tall; width follows the clip's shape.
                    Thumbnail(video, null, Modifier.width(96.dp / Settings.thumbRatio * Settings.thumbRatio(video.width, video.height)), radius = 10.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(video.name, color = Aether.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (p != null) {
                            Text("${formatDuration(p.durationMs - p.positionMs)} left · in ${video.folderName}", color = Aether.Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(7.dp))
                            Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Aether.Hover)) {
                                Box(Modifier.fillMaxHeight().fillMaxWidth(p.fraction).background(Aether.Indigo))
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun Section(label: String, hint: String, onHint: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionLabel(label, Modifier.weight(1f))
        Text(
            hint,
            color = if (onHint != null) Aether.Indigo else Aether.Dim,
            fontSize = 12.sp,
            // Padding inside the click area so the link is a real tap target, not just its text.
            modifier = if (onHint != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onHint).padding(horizontal = 8.dp, vertical = 10.dp) else Modifier,
        )
    }
}

private fun videoCount(n: Int) = if (n == 1) "1 video" else "$n videos"
