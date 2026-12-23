package com.gray.player.browse

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gray.player.AetherText
import com.gray.player.Settings

/**
 * A slim seek line (3 dp, grows a little while dragging) instead of Material's thick slider. [height] is the touch
 * area; [label] (if given) shows a time bubble above the thumb while dragging.
 */
@Composable
fun SeekBar(
    fraction: Float,
    onSeek: (Float) -> Unit,
    onSeekEnd: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    height: Dp = 28.dp,
    label: ((Float) -> String)? = null,
    name: String = "Seek",
    valueText: String? = null,
    trackAlpha: Float = 0.25f,
    thumb: String = "Circle", // Circle, Bar, or None (shown only while dragging)
    /** A dark edge around the line, for on top of a picture. */
    outlined: Boolean = false,
) {
    val seek by rememberUpdatedState(onSeek)
    val end by rememberUpdatedState(onSeekEnd)
    var dragging by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier.fillMaxWidth().height(height)) {
        val boxWidth = constraints.maxWidth
        Canvas(
            Modifier
                .fillMaxSize()
                // Lets TalkBack read and move it like any slider.
                .semantics {
                    contentDescription = name
                    progressBarRangeInfo = ProgressBarRangeInfo(fraction.coerceIn(0f, 1f), 0f..1f)
                    (valueText ?: label?.invoke(fraction.coerceIn(0f, 1f)))?.let { stateDescription = it }
                    setProgress { seek(it.coerceIn(0f, 1f)); end(); true }
                }
                .pointerInput(Unit) {
                    detectTapGestures { seek((it.x / size.width).coerceIn(0f, 1f)); end() }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = true; seek((it.x / size.width).coerceIn(0f, 1f)) },
                        onDragEnd = { dragging = false; end() },
                        onDragCancel = { dragging = false; end() },
                    ) { change, _ -> seek((change.position.x / size.width).coerceIn(0f, 1f)) }
                },
        ) {
            val y = size.height / 2
            val x = size.width * fraction.coerceIn(0f, 1f)
            val stroke = (Settings.seekThickness.value.dp + if (dragging) 2.dp else 0.dp).toPx()
            if (outlined) drawLine(Color.Black.copy(alpha = 0.4f), Offset(0f, y), Offset(size.width, y), stroke + 2.dp.toPx(), StrokeCap.Round)
            drawLine(Color.White.copy(alpha = trackAlpha), Offset(0f, y), Offset(size.width, y), stroke, StrokeCap.Round)
            drawLine(color, Offset(0f, y), Offset(x, y), stroke, StrokeCap.Round)
            val r = (Settings.seekThickness.value.dp + if (dragging) 5.dp else 2.dp).toPx()
            when {
                thumb == "Bar" -> drawLine(color, Offset(x, y - r - 3.dp.toPx()), Offset(x, y + r + 3.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
                thumb != "None" || dragging -> drawCircle(color, radius = r, center = Offset(x, y))
            }
        }
        if (dragging && label != null) {
            Text(
                label(fraction.coerceIn(0f, 1f)), color = Color.White, fontSize = AetherText.Caption, fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    // Centred over the thumb, kept inside the bar's width, floating above its top edge.
                    .layout { measurable, c ->
                        val p = measurable.measure(c)
                        val x = (boxWidth * fraction.coerceIn(0f, 1f) - p.width / 2f).toInt().coerceIn(0, (boxWidth - p.width).coerceAtLeast(0))
                        layout(p.width, p.height) { p.place(x, -p.height - 4.dp.roundToPx()) }
                    }
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}
