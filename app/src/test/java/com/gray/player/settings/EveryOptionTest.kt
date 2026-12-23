package com.gray.player.settings

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.gray.player.AppTheme
import com.gray.player.Looks
import com.gray.player.Settings
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File

/** Draws every settings preview, which are the app's real parts, once for each look and each option there is. */
@RunWith(RobolectricTestRunner::class)
class EveryOptionTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }).around(compose)

    /** Each choice setting with its values, read from the settings screens, so a new option is covered by itself. */
    private fun choices(): List<Pair<Settings.Setting<String>, List<String>>> =
        listOf("Knobs.kt", "SettingsScreen.kt").flatMap { file ->
            val source = File("src/main/java/com/gray/player/settings/$file").readText()
            // Lists built from an enum or a map (engines, subtitle fonts) don't match; no preview shows those.
            Regex("""Choice\(\s*"(?:(?!Choice).)*?(?:opts|listOf)\(([^\n]*?)\)(\.map \{ it to [^}]*\}*[^}]*\})?, Settings\.(\w+)""", RegexOption.DOT_MATCHES_ALL).findAll(source).map { m ->
                val pairs = " to \"" in m.groupValues[1]
                val values = Regex(if (pairs) "\"([^\"]*)\" to" else "\"([^\"]*)\"").findAll(m.groupValues[1]).map { it.groupValues[1] }.toList()
                @Suppress("UNCHECKED_CAST")
                val setting = Settings::class.java.getMethod("get" + m.groupValues[3].replaceFirstChar(Char::uppercase)).invoke(Settings) as Settings.Setting<String>
                setting to values
            }
        }

    private fun drawnFor(what: String) = try { compose.waitForIdle() } catch (e: Throwable) { throw AssertionError("Fails with $what", e) }

    @Test
    fun everyLookAndOptionDraws() {
        val choices = choices()
        assertTrue("Only ${choices.size} choices found", choices.size >= 36)
        compose.setContent {
            AppTheme { Column(Modifier.verticalScroll(rememberScrollState())) { Preview.entries.forEach { PreviewPane(it, Modifier.size(360.dp, 240.dp)) } } }
        }
        for (look in Looks.all) {
            compose.runOnUiThread { Settings.applyLook(look.values) }
            drawnFor("the look ${look.name}")
        }
        compose.runOnUiThread { Settings.resetAll() }
        for ((setting, values) in choices) {
            assertTrue("${setting.key}: the default isn't an option", setting.default in values)
            for (value in values) {
                compose.runOnUiThread { setting.value = value }
                drawnFor("${setting.key} = $value")
            }
            compose.runOnUiThread { setting.reset() }
        }
    }
}
