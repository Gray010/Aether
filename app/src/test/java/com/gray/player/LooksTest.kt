package com.gray.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LooksTest {
    @Test
    fun everyLookKeyIsASetting() {
        Looks.all.forEach { look -> assertTrue(look.name, Settings.defaults.keys.containsAll(look.values.keys)) }
    }

    @Test
    fun marqueeIsTheDefaultLook() {
        val marquee = Looks.all.first()
        marquee.values.forEach { (key, value) -> assertEquals(key, value, Settings.defaults[key]) }
    }
}
