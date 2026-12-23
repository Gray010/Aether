package com.gray.player.browse

import android.os.Environment
import android.os.StatFs
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gray.player.Aether
import com.gray.player.AetherText
import com.gray.player.Settings
import com.gray.player.TouchSize
import com.gray.player.iconSize
import com.gray.player.titleFont
import com.gray.player.windowWidth
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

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
        // As tall with buttons as without, so the title stays put from tab to tab.
        modifier.fillMaxWidth().padding(start = if (onBack != null) iconMargin() else pageMargin(), end = iconMargin(), top = Settings.headerTop.value.dp, bottom = Settings.headerBottom.value.dp).heightIn(min = TouchSize),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(maxOf(iconSize(32), TouchSize))) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Aether.Text, modifier = Modifier.size(iconSize(24)))
            }
            Spacer(Modifier.width(8.dp))
        }
        Text(
            title, color = Aether.Text, fontSize = (Settings.titleSize.value * if (compact) 0.82f else 1f).sp,
            fontFamily = titleFont, fontWeight = FontWeight.Bold, letterSpacing = Settings.titleTracking.value.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).fadesWhenPulled().semantics { heading() },
        )
        actions()
    }
}

/** The space left and right of everything on every screen, so headers, lists and tiles share one edge. */
fun pageMargin(): Dp = Settings.sideMargin.value.dp

/** The margin for an icon button at the edge: its drawing lines up, not the empty space around it. */
private fun iconMargin(): Dp = (pageMargin() - (TouchSize - iconSize(24)) / 2).coerceAtLeast(0.dp)

/** A pill-shaped choice: drawn [Settings.chipHeight] tall, with a 48 dp tap area. */
@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, fill: Boolean = false) {
    val height = Settings.chipHeight.value.dp
    val shape = CircleShape
    Box(
        modifier.heightIn(min = TouchSize).selectable(selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.then(if (fill) Modifier.fillMaxWidth() else Modifier).height(height).clip(shape).background(if (selected) Aether.Text else Color.Transparent)
                .border(1.dp, if (selected) Aether.Text else Aether.BorderHi, shape).padding(horizontal = if (fill) 4.dp else 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = if (selected) Aether.Oled else Aether.Sub, fontSize = AetherText.Body, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

/** Chips of equal width that fill the row together; when there are too many for that, they scroll sideways. */
@Composable
internal fun ChipRow(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    if (labels.size > 4 && windowWidth() < 480.dp) {
        // Scrolls out to the edges of the screen, not just to the margin.
        val out = pageMargin()
        Row(
            modifier.layout { row, room ->
                val width = room.maxWidth + out.roundToPx() * 2
                val placed = row.measure(room.copy(minWidth = width, maxWidth = width))
                layout(room.maxWidth, placed.height) { placed.place(-out.roundToPx(), 0) }
            }.horizontalScroll(rememberScrollState()).padding(horizontal = out).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            labels.forEachIndexed { i, label -> Chip(label, i == selected, onClick = { onSelect(i) }) }
        }
        return
    }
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
    Row(modifier.fillMaxWidth().padding(horizontal = pageMargin()), verticalAlignment = Alignment.CenterVertically) {
        Text("$videos videos \u00B7 $folders folders", color = Aether.Dim, fontSize = size, maxLines = 1)
        if (usage == null) return@Row
        val (used, total) = usage
        if (Settings.storageStyle.value == "Bar") {
            Box(Modifier.padding(horizontal = 10.dp).weight(1f).height(4.dp).clip(CircleShape).background(Aether.Pill)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth((used / total).toFloat().coerceIn(0f, 1f)).background(Aether.Sub))
            }
        } else Spacer(Modifier.weight(1f))
        Text("${used.toInt()} / ${total.toInt()} GB", color = Aether.Dim, fontSize = size, maxLines = 1)
    }
}

/** The title area right now: how far it pushes the list down ([px]) and how open it is ([open], 0 to 1). */
internal class Pull(val px: () -> Float, val open: () -> Float)

internal val LocalPull = compositionLocalOf { Pull({ 0f }, { 0f }) }

/** For something floating over the list: stays where it is while the list is pulled down. */
@Composable
internal fun Modifier.unpulled(): Modifier {
    val pull = LocalPull.current
    return offset { IntOffset(0, -pull.px().roundToInt()) }
}

/** The small title, which gives way to the large one. */
@Composable
internal fun Modifier.fadesWhenPulled(): Modifier {
    val pull = LocalPull.current
    return graphicsLayer { alpha = (1f - pull.open() * 2f).coerceIn(0f, 1f) }
}

/** Where a let-go title area goes: with the swipe when it is fast enough, else to the nearer end. */
internal fun settlePull(at: Float, max: Float, velocity: Float, minVelocity: Float): Float = when {
    velocity > minVelocity -> max
    velocity < -minVelocity -> 0f
    else -> if (at * 2 > max) max else 0f
}

/**
 * A top bar that slides away as the list scrolls down and comes back as soon as you scroll up.
 * It moves only as far as the list really scrolls, so a list that fits the screen keeps its bar.
 * Pulling down at the top of the list opens a large area with [title] in its centre, One UI style: the list comes within reach
 * of the thumb and stays there until you scroll up.
 * [pinned] sits under the header and stays when the header slides away.
 * A new [key] (another folder or page) brings the bar back. [content] gets the bar's height to use as top padding, and where the bar's bottom edge is right now (px).
 */
@Composable
fun CollapsingHeader(
    title: String,
    key: Any? = null,
    header: @Composable () -> Unit,
    pinned: (@Composable () -> Unit)? = null,
    content: @Composable (top: Dp, barBottom: () -> Int) -> Unit,
) {
    var height by remember { mutableIntStateOf(0) }
    var pinnedHeight by remember { mutableIntStateOf(0) }
    var screen by remember { mutableIntStateOf(0) }
    var offset by remember(key) { mutableFloatStateOf(0f) }
    var pull by remember(key) { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val minVelocity = with(LocalDensity.current) { 400.dp.toPx() }
    val connection = remember(key) {
        object : NestedScrollConnection {
            private val max get() = screen * PULL
            private var settling: Job? = null

            /** Moves the open title area by up to [by] and says how much of it was used. */
            private fun pullBy(by: Float): Float {
                val next = (pull + by).coerceIn(0f, max)
                return (next - pull).also { pull = next }
            }

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) settling?.cancel()
                // Scrolling up folds the title area before the list moves.
                return if (pull > 0f && available.y < 0f) Offset(0f, pullBy(available.y)) else Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // Leftover downward pull at the top also reveals the bar, in case the list shrank while it was hidden.
                val hidden = offset
                offset = (offset + consumed.y + available.y.coerceAtLeast(0f)).coerceIn(-(height - pinnedHeight).toFloat(), 0f)
                // Only a finger opens the title area; a fast scroll to the top stops at the normal header.
                val spare = available.y - (offset - hidden - consumed.y).coerceAtLeast(0f)
                return if (source == NestedScrollSource.UserInput && spare > 0f && offset == 0f) Offset(0f, pullBy(spare)) else Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull <= 0f || pull >= max) return Velocity.Zero
                val target = settlePull(pull, max, available.y, minVelocity)
                // On its own, so the next touch isn't held up until it has arrived.
                settling = scope.launch {
                    animate(pull, target, available.y, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)) { v, _ -> pull = v.coerceIn(0f, max) }
                }
                return available
            }
        }
    }
    val state = remember(connection) { Pull({ pull }, { if (screen == 0) 0f else pull / (screen * PULL) }) }
    CompositionLocalProvider(LocalPull provides state) {
        Box(Modifier.fillMaxSize().clipToBounds().onSizeChanged { screen = it.height }.nestedScroll(connection)) {
            // The whole list moves down, so nothing in it is measured again while pulling.
            Box(Modifier.fillMaxSize().offset { IntOffset(0, pull.roundToInt()) }) {
                content(with(LocalDensity.current) { height.toDp() }) { (height + offset).toInt() }
            }
            Text(
                title, color = Aether.Text, fontSize = (Settings.titleSize.value * 1.25f).sp, fontFamily = titleFont, fontWeight = FontWeight.Bold,
                letterSpacing = Settings.titleTracking.value.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp)
                    .layout { measurable, c ->
                        // Centred in the open area, however far it is open.
                        val p = measurable.measure(c)
                        layout(p.width, p.height) { p.place(0, ((pull - p.height) / 2).roundToInt()) }
                    }
                    .graphicsLayer { alpha = ((state.open() - 0.35f) / 0.65f).coerceIn(0f, 1f) }
                    .clearAndSetSemantics {}, // the header below already says it
            )
            Column(
                Modifier.fillMaxWidth().onSizeChanged { height = it.height }
                    .graphicsLayer { translationY = offset + pull }.background(Aether.Oled),
            ) {
                header()
                if (pinned != null) Column(Modifier.onSizeChanged { pinnedHeight = it.height }) { pinned() }
            }
        }
    }
}

/** How much of the screen the open title area takes; the list then starts about 40% down. */
private const val PULL = 0.3f
