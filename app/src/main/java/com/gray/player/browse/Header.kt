package com.gray.player.browse

import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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

/** Screen header: the title (with a back arrow inside folders) and an optional storage pill. */
@Composable
fun ScreenHeader(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(iconSize(32))) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Aether.Text, modifier = Modifier.size(iconSize(24)))
            }
            Spacer(Modifier.width(8.dp))
        }
        Text(
            title, color = Aether.Text, fontSize = Settings.titleSize.value.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.4).sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() },
        )
        actions()
        if (Settings.showStoragePill.value) StoragePill()
    }
}

@Composable
fun StoragePill() {
    val text = remember {
        runCatching {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            val gb = 1_000_000_000.0
            val total = stat.totalBytes / gb
            val used = (stat.totalBytes - stat.availableBytes) / gb
            "${used.toInt()} / ${total.toInt()} GB"
        }.getOrNull()
    } ?: return
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Aether.Pill).border(1.dp, Aether.Border, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
                Text(text, color = Aether.Sub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * A top bar that slides away as the list scrolls down and comes back as soon as you scroll up.
 * It moves only as far as the list really scrolls, so a list that fits the screen keeps its bar.
 * A new [key] (another folder or page) brings the bar back. [content] gets the bar's height to use as top padding, and where the bar's bottom edge is right now (px).
 */
@Composable
fun CollapsingHeader(key: Any? = null, header: @Composable () -> Unit, content: @Composable (top: Dp, barBottom: () -> Int) -> Unit) {
    var height by remember { mutableIntStateOf(0) }
    var offset by remember(key) { mutableFloatStateOf(0f) }
    val connection = remember(key) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // Leftover downward pull at the top also reveals the bar, in case the list shrank while it was hidden.
                offset = (offset + consumed.y + available.y.coerceAtLeast(0f)).coerceIn(-height.toFloat(), 0f)
                return Offset.Zero
            }
        }
    }
    Box(Modifier.fillMaxSize().clipToBounds().nestedScroll(connection)) {
        content(with(LocalDensity.current) { height.toDp() }) { (height + offset).toInt() }
        Box(
            Modifier.fillMaxWidth().onSizeChanged { height = it.height }
                .graphicsLayer { translationY = offset }.background(Aether.Oled),
        ) { header() }
    }
}
