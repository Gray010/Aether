package com.gray.player.browse

import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import com.gray.player.titleFont
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.RowScope
import com.gray.player.Aether
import com.gray.player.Settings
import com.gray.player.iconSize

/** Screen header: the title (with a back arrow inside folders) and optional actions. */
@Composable
fun ScreenHeader(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val compact = Settings.homeHeader.value == "Compact"
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = Settings.headerTop.value.dp, bottom = Settings.headerBottom.value.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(maxOf(iconSize(32), 48.dp))) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Aether.Text, modifier = Modifier.size(iconSize(24)))
            }
            Spacer(Modifier.width(8.dp))
        }
        Text(
            title, color = Aether.Text, fontSize = (Settings.titleSize.value * if (compact) 0.82f else 1f).sp,
            fontFamily = titleFont, fontWeight = FontWeight.Bold, letterSpacing = Settings.titleTracking.value.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() },
        )
        actions()
    }
}

/** A pill-shaped choice: drawn [Settings.chipHeight] tall, with a 48 dp tap area. */
@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, fill: Boolean = false) {
    val height = Settings.chipHeight.value.dp
    val shape = RoundedCornerShape(50)
    Box(
        modifier.heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.then(if (fill) Modifier.fillMaxWidth() else Modifier).height(height).clip(shape).background(if (selected) Aether.Text else Color.Transparent)
                .border(1.dp, if (selected) Aether.Text else Aether.BorderHi, shape).padding(horizontal = if (fill) 4.dp else 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = if (selected) Aether.Oled else Aether.Sub, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

/** Chips of equal width that fill the row together. */
@Composable
internal fun ChipRow(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, label -> Chip(label, i == selected, onClick = { onSelect(i) }, Modifier.weight(1f), fill = true) }
    }
}

/** "N videos · N folders", then a thin bar of the used space and "used / total GB". */
@Composable
fun StorageMeter(videos: Int, folders: Int, modifier: Modifier = Modifier) {
    val usage = remember {
        runCatching {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            val gb = 1_000_000_000.0
            (stat.totalBytes - stat.availableBytes) / gb to stat.totalBytes / gb
        }.getOrNull()
    }
    val size = Settings.metaSize.value.sp
    Row(modifier.fillMaxWidth().padding(horizontal = Settings.sideMargin.value.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$videos videos \u00B7 $folders folders", color = Aether.Dim, fontSize = size, maxLines = 1)
        if (usage == null) return@Row
        val (used, total) = usage
        if (Settings.storageStyle.value == "Bar") {
            Box(Modifier.padding(horizontal = 10.dp).weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Aether.Pill)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth((used / total).toFloat().coerceIn(0f, 1f)).background(Aether.Sub))
            }
        } else Spacer(Modifier.weight(1f))
        Text("${used.toInt()} / ${total.toInt()} GB", color = Aether.Dim, fontSize = size, maxLines = 1)
    }
}

/**
 * A top bar that slides away as the list scrolls down and comes back as soon as you scroll up.
 * It moves only as far as the list really scrolls, so a list that fits the screen keeps its bar.
 * [pinned] sits under the header and stays when the header slides away.
 * A new [key] (another folder or page) brings the bar back. [content] gets the bar's height to use as top padding, and where the bar's bottom edge is right now (px).
 */
@Composable
fun CollapsingHeader(key: Any? = null, header: @Composable () -> Unit, pinned: (@Composable () -> Unit)? = null, content: @Composable (top: Dp, barBottom: () -> Int) -> Unit) {
    var height by remember { mutableIntStateOf(0) }
    var pinnedHeight by remember { mutableIntStateOf(0) }
    var offset by remember(key) { mutableFloatStateOf(0f) }
    val connection = remember(key) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // Leftover downward pull at the top also reveals the bar, in case the list shrank while it was hidden.
                offset = (offset + consumed.y + available.y.coerceAtLeast(0f)).coerceIn(-(height - pinnedHeight).toFloat(), 0f)
                return Offset.Zero
            }
        }
    }
    Box(Modifier.fillMaxSize().clipToBounds().nestedScroll(connection)) {
        content(with(LocalDensity.current) { height.toDp() }) { (height + offset).toInt() }
        Column(
            Modifier.fillMaxWidth().onSizeChanged { height = it.height }
                .graphicsLayer { translationY = offset }.background(Aether.Oled),
        ) {
            header()
            if (pinned != null) Column(Modifier.onSizeChanged { pinnedHeight = it.height }) { pinned() }
        }
    }
}
