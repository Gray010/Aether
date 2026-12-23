package com.gray.player.data

import android.content.Context
import androidx.core.content.edit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class BackupTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private fun prefs(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    @Test
    fun comesBackAsItWas() {
        prefs("settings").edit { putFloat("ui_scale", 1f); putInt("columns", 2); putBoolean("on", true); putString("accent", "Red") }
        prefs("store").edit { putStringSet("favorites", setOf("Movies/a.mp4")) }
        prefs("positions").edit { putString("Movies/a.mp4", "5/10/3") }
        prefs("network").edit { putString("smb", """[{"host":"nas","share":"m","password":"secret"}]"""); putString("opensubtitles", "alsosecret") }
        val before = listOf("settings", "store", "positions").map { prefs(it).all }

        val text = Backup.write(context)
        assertFalse(text.contains("secret"))
        listOf("settings", "store", "positions", "network").forEach { name -> prefs(name).edit { clear() } }
        Backup.read(context, text)

        assertEquals(before, listOf("settings", "store", "positions").map { prefs(it).all })
        assertEquals(true, prefs("network").getString("smb", "")!!.contains("nas"))
    }

    @Test
    fun refusesOtherFilesWithoutTouchingAnything() {
        prefs("settings").edit { putString("accent", "Red") }
        assertThrows(Exception::class.java) { Backup.read(context, "{}") }
        assertThrows(Exception::class.java) { Backup.read(context, "not json") }
        assertEquals("Red", prefs("settings").getString("accent", null))
    }
}
