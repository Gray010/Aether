package com.gray.player.browse

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/** Where the sheet rests: only the head, up to the end of Details, or everything. */
internal enum class Rest { Closed, Details, Open }

/**
 * Where a let-go sheet goes: the next stop in the swipe's direction when it is faster than [minVelocity], else the nearest one.
 * [stops] are ascending. Null means stay: past [grown] the sheet can't get taller and its content scrolls freely.
 */
internal fun restingPlace(at: Float, velocity: Float, stops: List<Float>, grown: Float, minVelocity: Float): Float? {
    if (at > grown) return null
    val below = stops.last { it <= at }
    val above = stops.firstOrNull { it >= at } ?: return null
    // A stop that lies past full height is reached as far as the sheet grows; the rest is scrolling.
    val top = minOf(above, grown)
    return when {
        velocity > minVelocity -> top
        velocity < -minVelocity -> below
        else -> if (at - below < top - at) below else top
    }
}

/** How much of the part below the head shows, in px, and where it is going. */
@Stable
internal class StickyState {
    var shown by mutableFloatStateOf(0f)
    var below by mutableIntStateOf(0)
    var details by mutableIntStateOf(0)
    var grown by mutableFloatStateOf(0f)
    var rest by mutableStateOf<Rest?>(Rest.Closed)
    /** A swipe is bringing the sheet to [rest] itself, with its own speed. */
    var flinging = false

    val scroll = ScrollableState { delta ->
        val next = (shown - delta).coerceIn(0f, below.toFloat())
        (shown - next).also { shown = next }
    }

    fun stop(r: Rest): Float = when (r) {
        Rest.Closed -> 0f
        Rest.Details -> minOf(details.toFloat(), grown)
        Rest.Open -> grown
    }

    suspend fun glideTo(target: Float, velocity: Float = 0f) = scroll.scroll(MutatePriority.Default) { glide(target, velocity) }

    suspend fun ScrollScope.glide(target: Float, velocity: Float) {
        var last = shown
        animate(shown, target, velocity, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)) { value, _ ->
            scrollBy(last - value)
            last = value
        }
    }
}

/**
 * A fixed [head] with [below] tucked under it. Swiping up brings [below] out and always ends on a stop, never halfway;
 * swiping down on a closed sheet is left to the bottom sheet around it, which closes.
 */
@Composable
internal fun StickySheet(state: StickyState, modifier: Modifier = Modifier, head: @Composable () -> Unit, below: @Composable () -> Unit) {
    val minVelocity = with(LocalDensity.current) { 400.dp.toPx() }
    val decay = ScrollableDefaults.flingBehavior()
    val fling = remember(state, decay, minVelocity) {
        object : FlingBehavior {
            // Scroll velocities are positive downward; "shown" grows upward.
            override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                val stops = buildList {
                    add(0f)
                    if (state.details in 1..<state.below) add(state.details.toFloat())
                    add(state.below.toFloat())
                }
                val target = restingPlace(state.shown, -initialVelocity, stops, state.grown, minVelocity)
                if (target == null) {
                    state.rest = null
                    return with(decay) { performFling(initialVelocity) }
                }
                state.rest = Rest.entries.firstOrNull { state.stop(it) == target }
                if (target == state.shown) return initialVelocity
                state.flinging = true
                try { with(state) { glide(target, -initialVelocity) } } finally { state.flinging = false }
                return 0f
            }
        }
    }
    // Follows taps on the handle and Details, and details that grow when the file has been read.
    LaunchedEffect(state.rest, state.details, state.below) {
        val target = state.rest?.let(state::stop) ?: return@LaunchedEffect
        if (target != state.shown && !state.flinging) state.glideTo(target)
    }
    Layout(
        contents = listOf(head, below),
        modifier = modifier.fillMaxWidth().clipToBounds().scrollable(state.scroll, Orientation.Vertical, flingBehavior = fling),
    ) { (heads, belows), constraints ->
        val loose = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val top = heads.map { it.measure(loose) }
        val rest = belows.map { it.measure(loose) }
        val topHeight = top.sumOf { it.height }
        state.below = rest.sumOf { it.height }
        state.grown = (constraints.maxHeight - topHeight).toFloat().coerceIn(0f, state.below.toFloat())
        val wanted = topHeight + state.shown.toInt().coerceAtMost(state.below)
        val height = minOf(wanted, constraints.maxHeight)
        layout(constraints.maxWidth, height) {
            var y = height - wanted
            (top + rest).forEach { it.place(0, y); y += it.height }
        }
    }
}
