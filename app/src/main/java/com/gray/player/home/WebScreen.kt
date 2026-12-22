package com.gray.player.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gray.player.Aether
import com.gray.player.browse.toFolders
import com.gray.player.data.Store
import com.gray.player.data.Video
import com.gray.player.data.VideoRepository
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private class Node(
    val pos: Offset,
    val radius: Float,
    val color: Color,
    val label: String,
    val filled: Boolean,
    val parent: Offset?,
    val folderId: String? = null,
    val video: Video? = null,
)

private const val MAX_FOLDERS = 8
private const val LEAVES = 3

/** Spatial map of the library: storage in the middle, folders around it, newest videos around each folder. */
@Composable
fun WebScreen(
    repository: VideoRepository,
    store: Store,
    onFolder: (String) -> Unit,
    onOpen: (Video) -> Unit,
) {
    val videos by repository.videos.collectAsStateWithLifecycle()
    val hidden by store.hiddenFolders.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    val nodes = remember(videos, hidden, density) {
        val px = { dp: Float -> dp * density.density }
        val folders = videos.orEmpty().filter { it.folderId !in hidden }.toFolders()
            .sortedByDescending { it.videos.size }.take(MAX_FOLDERS)
        val out = mutableListOf(Node(Offset.Zero, px(22f), Aether.Indigo, "Storage", filled = true, parent = null))
        folders.forEachIndexed { i, folder ->
            val angle = 2 * PI * i / folders.size - PI / 2 + PI / 8
            val fp = Offset(cos(angle).toFloat(), sin(angle).toFloat()) * px(125f)
            out += Node(fp, px(14f), Aether.folderColor(folder.name), folder.name, false, Offset.Zero, folderId = folder.id)
            folder.videos.sortedByDescending { it.dateAdded }.take(LEAVES).forEachIndexed { j, video ->
                val a = angle + (j - (LEAVES - 1) / 2.0) * 0.55
                val vp = fp + Offset(cos(a).toFloat(), sin(a).toFloat()) * px(78f)
                out += Node(vp, px(8f), Aether.folderColor(video.name), video.name.substringBeforeLast('.'), false, fp, video = video)
            }
        }
        out.toList()
    }
    val currentNodes by rememberUpdatedState(nodes)

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, dragged, zoom, _ ->
                        scale = (scale * zoom).coerceIn(0.4f, 3f)
                        pan += dragged
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { tap ->
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val world = (tap - center - pan) / scale
                        val hit = currentNodes.lastOrNull { (it.pos - world).getDistance() < it.radius + 24f / scale }
                        hit?.folderId?.let(onFolder)
                        hit?.video?.let(onOpen)
                    }
                },
        ) {
            val center = Offset(size.width / 2f, size.height / 2f) + pan
            fun screen(p: Offset) = center + p * scale
            nodes.forEach { n ->
                n.parent?.let { drawLine(Color.White.copy(alpha = 0.18f), screen(it), screen(n.pos), 1.dp.toPx()) }
            }
            nodes.forEach { n ->
                val c = screen(n.pos)
                val r = n.radius * scale
                if (n.filled) {
                    drawCircle(n.color.copy(alpha = 0.25f), r * 1.6f, c)
                    drawCircle(n.color, r, c)
                } else {
                    drawCircle(Aether.Card, r, c)
                    drawCircle(n.color, r, c, style = Stroke(1.5.dp.toPx()))
                }
                val text = measurer.measure(
                    n.label.take(22),
                    TextStyle(
                        color = if (n.video != null) Aether.Sub else Aether.Text,
                        fontSize = 12.sp,
                        fontWeight = if (n.video != null) FontWeight.Normal else FontWeight.Medium,
                    ),
                )
                drawText(text, topLeft = Offset(c.x - text.size.width / 2f, c.y + r + 4.dp.toPx()))
            }
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(Aether.Pill).border(1.dp, Aether.Border, RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(Aether.Dim))
                Spacer(Modifier.width(7.dp))
                Text("Spatial Web", color = Aether.Text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.weight(1f))
            Text(
                "Re-center",
                color = Aether.Sub, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Aether.Pill)
                    .border(1.dp, Aether.Border, RoundedCornerShape(50))
                    .clickable { scale = 1f; pan = Offset.Zero }.padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
        Column(
            Modifier.align(Alignment.TopEnd).padding(top = 64.dp, end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ZoomButton("+", "Zoom in") { scale = (scale * 1.25f).coerceAtMost(3f) }
            ZoomButton("−", "Zoom out") { scale = (scale / 1.25f).coerceAtLeast(0.4f) }
        }
    }
}

@Composable
private fun ZoomButton(label: String, name: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).semantics(mergeDescendants = true) { contentDescription = name; role = Role.Button }.clip(CircleShape).background(Aether.Pill).border(1.dp, Aether.Border, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Aether.Text, fontSize = 18.sp, modifier = Modifier.clearAndSetSemantics {}) }
}
