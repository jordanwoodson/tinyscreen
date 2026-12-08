package io.github.jordanwoodson.tinyscreen.screenshots

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.view.Display.DEFAULT_DISPLAY
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.github.jordanwoodson.tinyscreen.MainActivity
import io.github.jordanwoodson.tinyscreen.TinyscreenApp
import io.github.jordanwoodson.tinyscreen.player.ContinueWatching
import io.github.jordanwoodson.tinyscreen.player.PlaybackService
import io.github.jordanwoodson.tinyscreen.settings.AppSettings
import io.github.jordanwoodson.tinyscreen.settings.AppTheme
import io.github.jordanwoodson.tinyscreen.settings.NormalUiPreset
import io.github.jordanwoodson.tinyscreen.settings.ThemeMode
import io.github.jordanwoodson.tinyscreen.settings.UiMode
import io.github.jordanwoodson.tinyscreen.settings.UnfoldedUiPreset
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.ui.SettingsScreen
import io.github.jordanwoodson.tinyscreen.ui.theme.TinyscreenTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ErrorCollector
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], shadows = [FixtureHttp::class], instrumentedPackages = ["io.github.jordanwoodson.tinyscreen.net"])
class ScreenshotTest(private val display: Display) {
    enum class Display(val suffix: String, val qualifiers: String) {
        Phone("phone", "w511dp-h1136dp-port-notnight-382dpi"),
        PhoneDark("phone-dark", "w511dp-h1136dp-port-night-382dpi"),
        Cover("cover", "w443dp-h961dp-port-notnight-390dpi"),
        Unfolded("unfolded", "w852dp-h883dp-port-notnight-390dpi"),
    }

    @get:Rule val compose = createEmptyComposeRule()

    @get:Rule val differences = ErrorCollector()

    @Test fun mainScreens() {
        RuntimeEnvironment.setQualifiers("en-rUS-${display.qualifiers}")
        SystemClock.setCurrentTimeMillis(1750000006000L)
        val app = ApplicationProvider.getApplicationContext<TinyscreenApp>()
        if (display == Display.Cover) {
            // 443 dp rounds to 1079 px at 390 dpi. Use the cover panel’s actual pixel width.
            val panel = app.getSystemService(DisplayManager::class.java).getDisplay(DEFAULT_DISPLAY)
            shadowOf(panel).setWidth(1080)
            shadowOf(panel).setRealWidth(1080)
        }
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        runBlocking { app.graph.settings.update { it.copy(theme = AppTheme.Dgg, nativePlayer = false) } }
        val history = ContinueWatching(app)
        history.record(Embed("youtube", "discussion"), "Studio discussion", 987_000, ended = false)
        history.record(Embed("twitch-vod", "1024"), "Weekend chess", 248_000, ended = false)

        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java)).use { scenario ->
            waitFor("The replay is up in Latest VOD.")
            waitFor("The afternoon stream")
            capture("start")

            if (display == Display.Phone || display == Display.Unfolded) {
                runBlocking { app.graph.settings.update { it.copy(themeMode = ThemeMode.Light) } }
                compose.waitForIdle()
                capture("start-light")
                if (display == Display.Phone) {
                    runBlocking { app.graph.settings.update { it.copy(theme = AppTheme.Warm, themeMode = ThemeMode.Light) } }
                    compose.waitForIdle()
                    capture("start-warm-light")
                    runBlocking { app.graph.settings.update { it.copy(theme = AppTheme.Nord, themeMode = ThemeMode.Dark) } }
                    compose.waitForIdle()
                    capture("start-nord-dark")
                }
                runBlocking { app.graph.settings.update { it.copy(theme = AppTheme.Dgg, themeMode = ThemeMode.Dark) } }
                compose.waitForIdle()
            }

            if (display == Display.Phone) {
                runBlocking { app.graph.settings.update { it.applyNormalUiPreset(NormalUiPreset.ChatFocus) } }
                compose.waitForIdle()
                capture("start-chat-focus")
                runBlocking { app.graph.settings.update { it.applyNormalUiPreset(NormalUiPreset.OneHanded) } }
                compose.waitForIdle()
                capture("start-one-handed")
                runBlocking { app.graph.settings.update { it.applyNormalUiPreset(NormalUiPreset.Standard) } }
                compose.waitForIdle()
            }

            if (display == Display.Unfolded) {
                val divider = compose.onAllNodes(hasContentDescription("Chat width"))
                runBlocking { app.graph.settings.update { it.applyUnfoldedUiPreset(UnfoldedUiPreset.StackedHub) } }
                compose.waitUntil(10_000) { divider.fetchSemanticsNodes().isEmpty() }
                capture("start-stacked")
                runBlocking { app.graph.settings.update { it.applyUnfoldedUiPreset(UnfoldedUiPreset.Theater) } }
                compose.waitForIdle()
                capture("start-theater")
                runBlocking { app.graph.settings.update { it.applyUnfoldedUiPreset(UnfoldedUiPreset.LeftHanded) } }
                compose.waitUntil(10_000) { divider.fetchSemanticsNodes().isNotEmpty() }
                capture("start-left-handed")
                runBlocking { app.graph.settings.update { it.applyUnfoldedUiPreset(UnfoldedUiPreset.Balanced) } }
                compose.waitUntil(10_000) { divider.fetchSemanticsNodes().isNotEmpty() }
            }

            openMenu()
            capture("drawer")
            click("Continue watching")
            waitFor("Weekend chess")
            capture("history")
            click("Clear history")
            click("Clear")
            waitFor("Recently watched videos will appear here.")
            capture("history-empty")
            click("Close")

            fun openVideo(id: String) {
                scenario.onActivity { it.incomingLinks.tryEmit("https://www.destiny.gg/bigscreen#youtube/$id") }
            }
            openVideo("discussion")
            waitFor("Studio discussion")
            compose.onNode(hasContentDescription("Close Embed") or hasText("Close Embed")).assertIsDisplayed()
            capture("embed")

            openVideo("unavailable")
            waitFor("This video is restricted.")
            capture("blocked")

            if (display == Display.Cover) {
                click("Back to Destiny's stream")
                compose.onNodeWithContentDescription("Chat only").performSemanticsAction(SemanticsActions.OnClick)
                app.graph.chat.stop()
                waitFor("Disconnected — tap to reconnect")
                capture("chat-only-disconnected")
            }

            // Exercise both real Settings layouts with a stable footer and local preferences.
            scenario.onActivity { activity ->
                activity.setContent {
                    TinyscreenTheme(theme = AppTheme.Dgg, themeMode = ThemeMode.Dark) {
                        SettingsScreen(
                            settings = AppSettings(theme = AppTheme.Dgg, themeMode = ThemeMode.Dark), metered = false, nick = null,
                            onChange = {}, onLogin = {}, onSwitchAccount = {}, onLogout = {},
                            onClearPlatformLogins = {}, onBack = {}, appLabel = "Tinyscreen",
                            activeUiMode = if (display == Display.Unfolded) UiMode.Unfolded else UiMode.Normal,
                        )
                    }
                }
            }
            waitFor("Search settings")
            capture("settings")
            if (display == Display.Phone || display == Display.Unfolded) {
                click("Playback")
                waitFor("Player controls preset")
                capture("settings-playback")
                if (display == Display.Phone) {
                    compose.onNodeWithContentDescription("Back").performSemanticsAction(SemanticsActions.OnClick)
                    waitFor("Layout and appearance")
                }
                click("Layout and appearance")
                waitFor("Theme mode")
                capture("settings-look")
            }
            if (display == Display.Cover) {
                shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
                shadowOf(app.packageManager).setShouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS, true)
                click("Notifications")
                click("Whisper notifications")
                waitFor("Allow notifications?")
                capture("notification-permission")
            }
            if (display == Display.Phone || display == Display.Unfolded) {
                scenario.onActivity { activity ->
                    activity.setContent {
                        TinyscreenTheme(theme = AppTheme.Dgg, themeMode = ThemeMode.Light) {
                            SettingsScreen(
                                settings = AppSettings(theme = AppTheme.Dgg, themeMode = ThemeMode.Light), metered = false, nick = null,
                                onChange = {}, onLogin = {}, onSwitchAccount = {}, onLogout = {},
                                onClearPlatformLogins = {}, onBack = {}, appLabel = "Tinyscreen",
                                activeUiMode = if (display == Display.Unfolded) UiMode.Unfolded else UiMode.Normal,
                            )
                        }
                    }
                }
                waitFor("Search settings")
                click("Layout and appearance")
                waitFor("Theme mode")
                capture("settings-look-light")
                if (display == Display.Phone) {
                    compose.onNodeWithContentDescription("Back").performSemanticsAction(SemanticsActions.OnClick)
                }
                compose.onNode(hasSetTextAction()).performTextReplacement("chat bar position")
                waitFor(if (display == Display.Unfolded) "Unfolded · Active" else "Normal · Active")
                capture("settings-search")
            }
        }
    }

    private fun openMenu() {
        compose.onNodeWithContentDescription("Menu").performSemanticsAction(SemanticsActions.OnClick)
        waitFor("Big Screen Live")
    }

    private fun click(label: String) = compose.onNodeWithText(label).performSemanticsAction(SemanticsActions.OnClick)

    private fun waitFor(label: String) {
        val matcher = hasText(label, substring = true)
        compose.waitUntil(10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String) {
        compose.waitForIdle()
        differences.checkSucceeds {
            captureScreenRoboImage(
                "${name}_${display.suffix}.png",
                RoborazziOptions(
                    recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5),
                    compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f),
                ),
            )
        }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun displays() = Display.entries.map { arrayOf<Any>(it) }
    }
}
