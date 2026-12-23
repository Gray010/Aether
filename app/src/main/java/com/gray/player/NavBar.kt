package com.gray.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gray.player.browse.AppIcons
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class Tab(val label: String) { HOME("Home"), FILES("Files"), PLAYER("Player"), SETTINGS("Settings") }

/** The tabs you can swipe between, in order; Settings opens only by tapping it. */
internal val swipeTabs = listOf(Tab.HOME, Tab.FILES, Tab.PLAYER)

/** Space a floating tab bar covers at the bottom of a screen; lists add it to their bottom padding. 0 for the other styles. */
internal val LocalBarSpace = compositionLocalOf { 0.dp }

/**
 * The tab bar in the style picked in Settings: Split (a floating pill and a round Settings button), Pill (indicator behind the
 * icon), Bar (line on top) or Icons only. The last three are drawn by hand (not Material's NavigationBar) so "Tab bar height" can set their height.
 * [position] is where a swipe between tabs is right now: 1.5 is halfway between Files and Player.
 */
@Composable
internal fun AetherNavBar(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    windowInsets: WindowInsets = NavigationBarDefaults.windowInsets,
    position: () -> Float = { swipeTabs.indexOf(selected).coerceAtLeast(0).toFloat() },
) {
    if (Settings.navStyle.value == "Split") SplitBar(selected, onSelect, windowInsets, position) else FullBar(selected, onSelect, windowInsets)
}

/** The tabs down the left side, for windows that are wide and often low. */
@Composable
internal fun AetherNavRail(selected: Tab, onSelect: (Tab) -> Unit) {
    Column(
        Modifier.background(Aether.Oled).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
            .fillMaxHeight().width(80.dp).verticalScroll(rememberScrollState()).selectableGroup(),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Tab.entries.forEach { t ->
            val on = selected == t
            Column(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).selectable(on, role = Role.Tab) { onSelect(t) },
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(56.dp, 32.dp).clip(CircleShape).background(if (on) Aether.Indigo.copy(alpha = 0.17f) else Color.Transparent), Alignment.Center) {
                    Icon(t.lineIcon, null, tint = if (on) Aether.Indigo else Aether.Sub, modifier = Modifier.size(iconSize(22)))
                }
                Text(t.label, color = if (on) Aether.Text else Aether.Sub, fontSize = AetherText.Caption, maxLines = 1)
            }
        }
    }
}

private val Tab.lineIcon get() = when (this) {
    Tab.HOME -> AppIcons.HomeLine
    Tab.FILES -> AppIcons.FilesLine
    Tab.PLAYER -> AppIcons.PlayLine
    Tab.SETTINGS -> AppIcons.SettingsLine
}

/** The bar never changes width, whichever tab is open, so the Settings button stays put. */
@Composable
private fun SplitBar(selected: Tab, onSelect: (Tab) -> Unit, windowInsets: WindowInsets, position: () -> Float) {
    val height = 52.dp
    val slim = 56.dp
    val wide = slim + with(LocalDensity.current) { 52.sp.toDp() } // room for the longest name
    val glass = Aether.Pill.copy(alpha = 0.9f)
    val onTab by animateFloatAsState(if (selected == Tab.SETTINGS) 0f else 1f, label = "tab")
    Row(
        Modifier.windowInsetsPadding(windowInsets).fillMaxWidth().padding(bottom = 12.dp, top = 8.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        val full = slim * 2 + wide
        Box(Modifier.width(full + 8.dp).height(height).clip(CircleShape).background(glass).border(1.dp, Aether.BorderHi, CircleShape).padding(horizontal = 4.dp)) {
            // The highlight and the widths follow the finger in the layout step, without recomposing.
            Box(
                Modifier.offset { IntOffset((slim.toPx() * position()).roundToInt(), 0) }.padding(vertical = 5.dp).width(wide).fillMaxHeight()
                    .graphicsLayer { alpha = onTab }.clip(CircleShape).background(Aether.Indigo.copy(alpha = 0.17f)),
            )
            Row {
                swipeTabs.forEachIndexed { i, t ->
                    val near = { (1f - abs(position() - i)).coerceIn(0f, 1f) * onTab }
                    val on = selected == t
                    Row(
                        Modifier
                            .layout { measurable, c ->
                                // With Settings open no tab is wide: the three share the space.
                                val open = slim.toPx() + (wide - slim).toPx() * (1f - abs(position() - i)).coerceIn(0f, 1f)
                                val w = (full.toPx() / 3 + (open - full.toPx() / 3) * onTab).roundToInt()
                                val p = measurable.measure(c.copy(minWidth = w, maxWidth = w))
                                layout(w, p.height) { p.place(0, 0) }
                            }
                            .fillMaxHeight().clip(CircleShape)
                            .selectable(on, role = Role.Tab) { onSelect(t) }
                            .semantics { contentDescription = t.label }.clipToBounds(),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(t.lineIcon, null, tint = if (on) Aether.Indigo else Aether.Sub, modifier = Modifier.size(iconSize(20)))
                        Text(
                            t.label, color = Aether.Indigo, fontSize = AetherText.Body, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false,
                            modifier = Modifier.clearAndSetSemantics {}.layout { measurable, c ->
                                val p = measurable.measure(Constraints(maxHeight = c.maxHeight))
                                val gap = 7.dp.roundToPx()
                                layout(((p.width + gap) * near()).roundToInt(), p.height) { p.place(gap, 0) }
                            }.graphicsLayer { alpha = near() },
                        )
                    }
                }
            }
        }
        val on = selected == Tab.SETTINGS
        Box(
            Modifier.size(height).clip(CircleShape).background(glass).background(Aether.Indigo.copy(alpha = 0.17f * (1f - onTab)))
                .border(1.dp, Aether.BorderHi, CircleShape).selectable(on, role = Role.Tab) { onSelect(Tab.SETTINGS) },
            Alignment.Center,
        ) { Icon(Tab.SETTINGS.lineIcon, Tab.SETTINGS.label, tint = if (on) Aether.Indigo else Aether.Sub, modifier = Modifier.size(iconSize(20))) }
    }
}

@Composable
private fun FullBar(selected: Tab, onSelect: (Tab) -> Unit, windowInsets: WindowInsets) {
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
                        Modifier.defaultMinSize(minWidth = 64.dp, minHeight = 32.dp).clip(CircleShape)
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
                        t.label, color = if (on) Aether.Text else Aether.Sub, fontSize = AetherText.Caption, maxLines = 1,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}
