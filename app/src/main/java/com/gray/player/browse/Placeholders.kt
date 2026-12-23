package com.gray.player.browse

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gray.player.Aether
import com.gray.player.AetherText
import com.gray.player.Settings
import com.gray.player.iconSize

/** The shapes of what is about to appear, while the library is read. */
@Composable
fun LoadingTiles(modifier: Modifier = Modifier, columns: Int, rows: Boolean = false) {
    val glow by rememberInfiniteTransition(label = "loading").animateFloat(1f, 0.5f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "glow")
    Column(
        modifier.fillMaxWidth().padding(horizontal = pageMargin()).graphicsLayer { alpha = glow }.semantics { contentDescription = "Loading your videos" },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        repeat(if (rows) 7 else 4) {
            Row(horizontalArrangement = Arrangement.spacedBy(Settings.gapAcross.value.dp)) {
                repeat(columns) {
                    if (rows) Box(Modifier.weight(1f).height(72.dp).clip(CardShape).background(Aether.Card))
                    else Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1.6f).clip(TileShape).background(Aether.Card))
                        Box(Modifier.fillMaxWidth(0.7f).height(12.dp).clip(CircleShape).background(Aether.Card))
                    }
                }
            }
        }
    }
}

/** Nothing to show: why, and what to do about it. */
@Composable
fun EmptyState(icon: ImageVector, title: String, text: String?, action: String?, onAction: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = Aether.Dim, modifier = Modifier.size(iconSize(48)))
        Text(title, color = Aether.Text, fontSize = AetherText.Title, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        if (text != null) Text(text, color = Aether.Sub, fontSize = AetherText.Body, textAlign = TextAlign.Center)
        if (action != null) Button(onAction, Modifier.padding(top = 8.dp)) { Text(action) }
    }
}
