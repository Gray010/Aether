package com.gray.player.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gray.player.AetherText
import com.gray.player.Settings
import com.gray.player.titleFont

/** Shown over the first video in full screen: the gestures have no buttons, so nobody finds them otherwise. */
@Composable
internal fun GestureGuide(onDone: () -> Unit) {
    val gestures = listOfNotNull(
        ("Tap" to "Show or hide the controls"),
        ("Double-tap the sides" to "Skip ${Settings.skipSeconds.value} seconds back or forward").takeIf { Settings.gestureDoubleTap.value },
        ("Double-tap the middle" to "Play or pause"),
        ("Swipe sideways" to "Move through the video").takeIf { Settings.gestureSeek.value },
        ("Swipe up or down on the left" to "Brightness").takeIf { Settings.gestureBrightness.value },
        ("Swipe up or down on the right" to "Volume").takeIf { Settings.gestureVolume.value },
        ("Press and hold" to "Play at ${Settings.holdSpeed.value.toString().removeSuffix(".0")}× until you let go").takeIf { Settings.gestureHold.value },
        ("Pinch" to "Zoom").takeIf { Settings.gesturePinch.value },
    )
    Column(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.82f)).clickable(interactionSource = null, indication = null, onClick = {})
            .safeDrawingPadding().padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Gestures", color = Color.White, fontSize = AetherText.Headline, fontFamily = titleFont, fontWeight = FontWeight.Bold)
        // On a low screen the list scrolls, and the button stays in sight.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = 12.dp), Arrangement.spacedBy(12.dp)) {
            gestures.forEach { (what, does) ->
                Row(Modifier.widthIn(max = 480.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(what, color = Color.White, fontSize = AetherText.Body, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text(does, color = Color.White.copy(alpha = 0.8f), fontSize = AetherText.Body, modifier = Modifier.weight(1f))
                }
            }
        }
        Button(onDone) { Text("Got it") }
    }
}
