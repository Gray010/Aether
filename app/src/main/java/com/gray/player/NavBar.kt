package com.gray.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gray.player.browse.AppIcons

internal enum class Tab(val label: String) { HOME("Home"), FILES("Files"), PLAYER("Player"), SETTINGS("Settings") }

/**
 * The tab bar in the style picked in Settings: Pill (indicator behind the icon), Bar (line on top) or Icons only.
 * Drawn by hand (not Material's NavigationBar) so "Tab bar height" can set its height.
 */
@Composable
internal fun AetherNavBar(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    windowInsets: WindowInsets = NavigationBarDefaults.windowInsets,
) {
    val style = Settings.navStyle.value
    Column(Modifier.fillMaxWidth().background(Aether.Oled)) {
        if (Settings.showBorders.value) HorizontalDivider(color = Aether.BorderHi)
        Row(Modifier.windowInsetsPadding(windowInsets).fillMaxWidth().height(Settings.navHeight.value.dp).selectableGroup()) {
            Tab.entries.forEach { t ->
                val on = selected == t
                val tint = if (on) Aether.Indigo else Aether.Sub
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .selectable(selected = on, role = Role.Tab, onClick = { onSelect(t) })
                        .then(
                            if (style == "Bar" && on) Modifier.drawBehind {
                                drawRect(Aether.Indigo, Offset(size.width * 0.3f, 0f), Size(size.width * 0.4f, 3.dp.toPx()))
                            } else Modifier,
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Column(
                        Modifier.defaultMinSize(minWidth = 64.dp, minHeight = 32.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (style != "Bar" && on) Aether.Pill else Color.Transparent),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            when (t) {
                                Tab.HOME -> AppIcons.Home
                                Tab.FILES -> AppIcons.Folder
                                Tab.PLAYER -> AppIcons.Play
                                Tab.SETTINGS -> Icons.Filled.SettingsIcon
                            },
                            if (style == "Icons only") t.label else null,
                            tint = tint,
                            modifier = Modifier.size(iconSize(24)),
                        )
                    }
                    if (style != "Icons only") Text(
                        t.label, color = if (on) Aether.Text else Aether.Sub, fontSize = 12.sp, maxLines = 1,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}
