package com.gray.player.player

import org.junit.Assert.assertEquals
import org.junit.Test

/** Aether changes engines by itself (stutter, warm phone, errors); that must never start a paused video. */
class StaysPausedTest {
    private val stopped = EngineState(playing = false)

    @Test fun afterAPauseTheNextEngineWaits() = assertEquals(true, staysPaused(before = false, began = true, stopped))
    @Test fun whilePlayingItGoesOn() = assertEquals(false, staysPaused(before = true, began = true, EngineState(playing = true)))
    @Test fun afterAnErrorItGoesOn() = assertEquals(false, staysPaused(before = false, began = true, stopped.copy(error = "broken")))
    @Test fun beforeTheFirstFrameNothingChanges() {
        assertEquals(false, staysPaused(before = false, began = false, stopped))
        assertEquals(true, staysPaused(before = true, began = false, stopped))
    }
}
