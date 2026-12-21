package com.gray.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.gray.player.browse.AppIcons

internal enum class Tab(val label: String) { HOME("Home"), FILES("Files"), PLAYER("Player"), SETTINGS("Settings") }

/** The tab bar in the style picked in Settings: Pill (indicator behind the icon), Bar (line on top) or Icons only. */
@Composable
internal fun AetherNavBar(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    windowInsets: WindowInsets = NavigationBarDefaults.windowInsets,
) {
    val style = Settings.navStyle.value
    Column {
        if (Settings.showBorders.value) HorizontalDivider(color = Aether.BorderHi)
        NavigationBar(containerColor = Aether.Oled, tonalElevation = 0.dp, windowInsets = windowInsets) {
            Tab.entries.forEach { t ->
                NavigationBarItem(
                    selected = selected == t,
                    onClick = { onSelect(t) },
                    modifier = if (style == "Bar" && selected == t) Modifier.drawBehind {
                        drawRect(Aether.Indigo, Offset(size.width * 0.3f, 0f), Size(size.width * 0.4f, 3.dp.toPx()))
                    } else Modifier,
                    icon = {
                        Icon(
                            when (t) {
                                Tab.HOME -> AppIcons.Home
                                Tab.FILES -> AppIcons.Folder
                                Tab.PLAYER -> AppIcons.Play
                                Tab.SETTINGS -> Icons.Filled.SettingsIcon
                            },
                            if (style == "Icons only") t.label else null,
                            modifier = Modifier.size(iconSize(24)),
                        )
                    },
                    label = if (style == "Icons only") null else ({ Text(t.label, maxLines = 1) }),
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Aether.Indigo,
                        selectedTextColor = Aether.Text,
                        indicatorColor = if (style == "Bar") Color.Transparent else Aether.Pill,
                        unselectedIconColor = Aether.Sub,
                        unselectedTextColor = Aether.Sub,
                    ),
                )
            }
        }
    }
}
