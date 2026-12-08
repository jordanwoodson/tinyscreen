package io.github.jordanwoodson.tinyscreen

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.jordanwoodson.tinyscreen.settings.AppSettings
import io.github.jordanwoodson.tinyscreen.settings.AppTheme
import io.github.jordanwoodson.tinyscreen.settings.ChatBarPosition
import io.github.jordanwoodson.tinyscreen.settings.ChatDensity
import io.github.jordanwoodson.tinyscreen.settings.ChatSide
import io.github.jordanwoodson.tinyscreen.settings.CustomNormalUiPreset
import io.github.jordanwoodson.tinyscreen.settings.CustomPlayerPreset
import io.github.jordanwoodson.tinyscreen.settings.CustomUnfoldedUiPreset
import io.github.jordanwoodson.tinyscreen.settings.GestureScope
import io.github.jordanwoodson.tinyscreen.settings.NormalUiConfig
import io.github.jordanwoodson.tinyscreen.settings.NormalUiPreset
import io.github.jordanwoodson.tinyscreen.settings.PlatformPreference
import io.github.jordanwoodson.tinyscreen.settings.PlayerButton
import io.github.jordanwoodson.tinyscreen.settings.PlayerControlsConfig
import io.github.jordanwoodson.tinyscreen.settings.PlayerPreset
import io.github.jordanwoodson.tinyscreen.settings.PortraitDetailsBar
import io.github.jordanwoodson.tinyscreen.settings.PortraitVideoSize
import io.github.jordanwoodson.tinyscreen.settings.Quality
import io.github.jordanwoodson.tinyscreen.settings.SeparateNsflFilter
import io.github.jordanwoodson.tinyscreen.settings.SettingsRepository
import io.github.jordanwoodson.tinyscreen.settings.StoredSettings
import io.github.jordanwoodson.tinyscreen.ui.readSettingsBackup
import io.github.jordanwoodson.tinyscreen.settings.ThemeMode
import io.github.jordanwoodson.tinyscreen.settings.ThemeSchedule
import io.github.jordanwoodson.tinyscreen.settings.UnfoldedArrangement
import io.github.jordanwoodson.tinyscreen.settings.UnfoldedUiConfig
import io.github.jordanwoodson.tinyscreen.settings.UnfoldedUiPreset
import io.github.jordanwoodson.tinyscreen.settings.UnfoldedVideoHeight
import io.github.jordanwoodson.tinyscreen.settings.VideoResizeMode
import io.github.jordanwoodson.tinyscreen.settings.settingsCorruptionHandler
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException
import java.lang.reflect.Modifier

@RunWith(RobolectricTestRunner::class)
class SettingsRepositoryTest {
    private val failures = mutableListOf<Throwable>()
    private val scopes = mutableListOf<CoroutineScope>()
    private val file = File.createTempFile("settings", ".preferences_pb").apply { delete() }

    private fun newScope() = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e -> failures += e })
        .also { scopes += it }

    private fun repository(scope: CoroutineScope = newScope()) = SettingsRepository(
        PreferenceDataStoreFactory.create(corruptionHandler = settingsCorruptionHandler, migrations = listOf(SeparateNsflFilter, StoredSettings), scope = scope) { file },
        scope,
    )

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        file.delete()
    }

    /** Every setting changed from its default. */
    private val custom = AppSettings(
        theme = AppTheme.Nord,
        themeMode = ThemeMode.Scheduled,
        darkStartMinutes = 21 * 60 + 30,
        darkEndMinutes = 6 * 60 + 15,
        pureBlack = true,
        normalUi = NormalUiPreset.OneHanded.config.copy(
            landscapeChatSide = ChatSide.Left,
            landscapeChatWidthFraction = 0.48f,
            landscapeChatVisible = false,
        ).withPortraitCinema(true), // what Cinema Mode put away is kept across restarts
        unfoldedUi = UnfoldedUiPreset.LeftHanded.config.copy(
            arrangement = UnfoldedArrangement.Stacked,
            detailsWidthFraction = 0.42f,
            videoHeight = UnfoldedVideoHeight.Large,
        ),
        customNormalUiPresets = listOf(
            CustomNormalUiPreset(
                id = "commute-phone",
                name = "Commute phone",
                config = NormalUiPreset.ChatFocus.config.copy(chatBarPosition = ChatBarPosition.Bottom),
            ),
        ),
        customUnfoldedUiPresets = listOf(
            CustomUnfoldedUiPreset(
                id = "desk-split",
                name = "Desk split",
                config = UnfoldedUiPreset.CinemaSplit.config.copy(chatWidthFraction = 0.44f),
            ),
        ),
        preferredPlatform = PlatformPreference.Twitch,
        qualityWifi = Quality.SOURCE,
        qualityMobile = "480",
        rememberQuality = false,
        backgroundPlayback = false,
        autoPip = false,
        mixWithOtherApps = false,
        lowLatency = false,
        nativePlayer = false,
        adblock = false,
        sponsorBlock = false,
        playerControls = PlayerPreset.Bedtime.config.copy(
            resizeMode = VideoResizeMode.Fill,
            showStatsOverlay = true,
        ),
        customPlayerPresets = listOf(
            CustomPlayerPreset(
                id = "gym",
                name = "Gym",
                config = PlayerControlsConfig(
                    buttons = setOf(PlayerButton.AudioOnly, PlayerButton.VolumeBoost, PlayerButton.Lock),
                    seekStepSeconds = 30,
                    controlsTimeoutMs = 5_000L,
                    swipeBrightnessVolume = GestureScope.Always,
                    swipeSeek = false,
                    doubleTapSeek = true,
                    holdSpeed = 1.5f,
                    pinchResize = false,
                    resizeMode = VideoResizeMode.Stretch,
                    showStatsOverlay = false,
                    audioBoostDb = 9,
                ),
            ),
        ),
        webChat = true,
        platformChatTabs = false,
        hiddenChatPlatforms = setOf("kick", "rumble"),
        otherStreamChatTab = false,
        showTimestamps = true,
        hideFlairs = true,
        animateEmotes = false,
        chatFontScale = 1.25f,
        showRemoved = true,
        highlightMentions = false,
        greentext = false,
        formatEmbedLinks = false,
        inlineLinkPreviews = true,
        hideNsfw = true,
        hideNsfl = true,
        blurTaggedLinks = true,
        showJoinLeave = true,
        showCombos = false,
        highlightWords = setOf("rust", "debate"),
        ignoredUsers = setOf("troll"),
        taggedUsers = setOf("friend=#ff0000"),
        hideIgnoredMentions = true,
        highlightNicks = setOf("destiny"),
        whispersInChat = false,
        notifyWhispers = true,
        notifyHighlights = true,
        notifyStreamLive = true,
        chatLines = 1000,
        recentEmotes = listOf("PEPE", "OMEGALUL", "Klappa"),
        favoriteEmotes = listOf("dggL", "SWEATSTINY"),
    )

    @Test
    fun everySettingSurvivesARoundTripThroughDisk() = runBlocking {
        val defaults = AppSettings()
        for (field in AppSettings::class.java.declaredFields) {
            if (Modifier.isStatic(field.modifiers) || field.isSynthetic) continue
            field.isAccessible = true
            assertNotEquals("custom must override default for ${field.name}", field.get(defaults), field.get(custom))
        }

        val writer = newScope()
        repository(writer).update { custom }
        // A fresh store reads the file back, as on the next launch
        writer.coroutineContext.job.cancelAndJoin()

        val read = withTimeout(10_000) { repository().settings.first { it != AppSettings() } }
        assertEquals(custom, read)
        assertTrue(failures.isEmpty())
    }

    @Test
    fun updatingOneSettingWritesOnlyThatKey() = runBlocking {
        val scope = newScope()
        val store = PreferenceDataStoreFactory.create(scope = scope) { file }
        val repo = SettingsRepository(store, scope)

        repo.update { it.copy(pureBlack = true) }

        val storedKeys = store.data.first().asMap().keys.map { it.name }.toSet()
        assertEquals(setOf("pure_black"), storedKeys)
    }

    @Test
    fun currentFallsBackToDefaultsOnIoError() = runBlocking {
        val broken = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("disk read failed") }
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException("disk write failed")
        }
        val repo = SettingsRepository(broken, newScope())
        assertEquals(AppSettings(), repo.current())
        assertFalse(repo.importJson(repo.exportJson(custom)))
    }

    // Uses the app's own corruption handler. (The app's store itself can't be tested here: Robolectric
    // starts TinyscreenApp for every test, which binds the process-wide store to an earlier test's files.)
    @Test
    fun aDamagedFileFallsBackToDefaultsInsteadOfCrashing() = runBlocking {
        file.writeBytes(ByteArray(16) { 0xFF.toByte() })

        val repo = repository()
        repo.update { it.copy(pureBlack = true) }
        val read = withTimeout(10_000) { repo.settings.first { it.pureBlack } }
        assertEquals(AppSettings().copy(pureBlack = true), read)
        assertTrue(failures.toString(), failures.isEmpty())
    }

    @Test
    fun freshNsfwAndNsflSwitchesAreIndependent() = runBlocking {
        val repo = repository()
        repo.update { it.copy(hideNsfw = true) }
        assertFalse(repo.current().hideNsfl)
        repo.update { it.copy(hideNsfw = false, hideNsfl = true) }
        assertTrue(repo.current().hideNsfl)
        assertFalse(repo.current().hideNsfw)
    }

    @Test
    fun legacyNsflIsSeededOnlyOnce() = runBlocking {
        val old = newScope()
        PreferenceDataStoreFactory.create(scope = old) { file }.edit {
            it[booleanPreferencesKey("hide_nsfw")] = true
        }
        old.coroutineContext.job.cancelAndJoin()
        val repo = repository()
        assertTrue(repo.current().hideNsfl)
        repo.update { it.copy(hideNsfw = false) }
        assertTrue(repo.current().hideNsfl)
    }

    @Test
    fun presetNamesCanDifferOnlyByPunctuation() {
        fun save(settings: AppSettings, name: String) = settings.withSavedPlayerPreset(name)
            .withSavedNormalUiPreset(name).withSavedUnfoldedUiPreset(name)
        fun ids(settings: AppSettings) = listOf(
            settings.customPlayerPresets.map { it.id },
            settings.customNormalUiPresets.map { it.id },
            settings.customUnfoldedUiPresets.map { it.id },
        )
        val both = save(save(AppSettings(), "Night"), "Night!")
        ids(both).forEach { assertEquals(2, it.distinct().size) }
        val replaced = save(both, "NIGHT!")
        assertEquals(ids(both), ids(replaced))
        assertEquals(listOf("Night", "NIGHT!"), replaced.customPlayerPresets.map { it.name })
    }

    @Test
    fun upgradingFromTheOldStackedDefaultPutsChatOnTheRight() = runBlocking {
        val scope = newScope()
        val store = PreferenceDataStoreFactory.create(scope = scope) { file }
        store.edit { it[booleanPreferencesKey("unfolded_chat_beside")] = false }

        val settings = SettingsRepository(store, scope).current()
        assertEquals(UnfoldedArrangement.Beside, settings.unfoldedUi.arrangement)
        assertEquals(ChatSide.Right, settings.unfoldedUi.chatSide)
    }

    @Test
    fun legacyLayoutPreferencesMigrateToNormalAndUnfoldedConfigs() = runBlocking {
        val scope = newScope()
        val store = PreferenceDataStoreFactory.create(scope = scope) { file }
        store.edit {
            it[booleanPreferencesKey("chat_on_left")] = true
            it[floatPreferencesKey("chat_width")] = 0.42f
            it[booleanPreferencesKey("landscape_chat_visible")] = false
            it[booleanPreferencesKey("unfolded_chat_beside_video")] = false
            it[floatPreferencesKey("unfolded_chat_width")] = 0.46f
            it[booleanPreferencesKey("show_top_embeds")] = false
        }

        val settings = SettingsRepository(store, scope).current()
        assertEquals(ChatSide.Left, settings.normalUi.landscapeChatSide)
        assertEquals(0.42f, settings.normalUi.landscapeChatWidthFraction)
        assertFalse(settings.normalUi.landscapeChatVisible)
        assertFalse(settings.normalUi.showTopEmbeds)
        assertFalse(settings.normalUi.landscapeShowTopEmbeds)
        assertEquals(UnfoldedArrangement.Stacked, settings.unfoldedUi.arrangement)
        assertEquals(ChatSide.Left, settings.unfoldedUi.chatSide)
        assertEquals(0.46f, settings.unfoldedUi.chatWidthFraction)
        assertFalse(settings.unfoldedUi.showTopEmbeds)
    }

    @Test
    fun theOldQualityCapSeedsBothQualitySettings() = runBlocking {
        val scope = newScope()
        val store = PreferenceDataStoreFactory.create(scope = scope) { file }
        store.edit { it[stringPreferencesKey("preferred_quality")] = "720" }

        val read = withTimeout(10_000) { SettingsRepository(store, scope).settings.first { it != AppSettings() } }
        assertEquals("720", read.qualityWifi)
        assertEquals("720", read.qualityMobile)
    }

    @Test
    fun legacyDynamicColorFalseMigratesToDggTheme() = runBlocking {
        val scope = newScope()
        val store = PreferenceDataStoreFactory.create(scope = scope) { file }
        store.edit { it[booleanPreferencesKey("dynamic_color")] = false }

        val repo = SettingsRepository(store, scope)
        assertEquals(AppTheme.Dgg, repo.current().theme)
        assertEquals(ThemeMode.Dark, repo.current().themeMode)

        repo.update { it.copy(theme = AppTheme.Warm) }
        val keys = store.data.first().asMap().keys.map { it.name }.toSet()
        assertFalse("dynamic_color" in keys)
        assertTrue("theme" in keys)
        assertEquals(AppTheme.Warm, repo.current().theme)
    }

    @Test
    fun themeScheduleHandlesOvernightAndDaytimeWindows() {
        // Overnight: 20:00 -> 07:00
        assertTrue(ThemeSchedule.isDarkAt(20 * 60, 20 * 60, 7 * 60))
        assertTrue(ThemeSchedule.isDarkAt(23 * 60 + 59, 20 * 60, 7 * 60))
        assertTrue(ThemeSchedule.isDarkAt(0, 20 * 60, 7 * 60))
        assertTrue(ThemeSchedule.isDarkAt(6 * 60 + 59, 20 * 60, 7 * 60))
        assertFalse(ThemeSchedule.isDarkAt(7 * 60, 20 * 60, 7 * 60))
        assertFalse(ThemeSchedule.isDarkAt(12 * 60, 20 * 60, 7 * 60))
        assertFalse(ThemeSchedule.isDarkAt(19 * 60 + 59, 20 * 60, 7 * 60))

        // Daytime range: 09:00 -> 17:00
        assertFalse(ThemeSchedule.isDarkAt(8 * 60 + 59, 9 * 60, 17 * 60))
        assertTrue(ThemeSchedule.isDarkAt(9 * 60, 9 * 60, 17 * 60))
        assertTrue(ThemeSchedule.isDarkAt(16 * 60 + 59, 9 * 60, 17 * 60))
        assertFalse(ThemeSchedule.isDarkAt(17 * 60, 9 * 60, 17 * 60))

        // Equal start and end means empty dark window
        assertFalse(ThemeSchedule.isDarkAt(12 * 60, 12 * 60, 12 * 60))

        // Millis until next boundary: 19:59:30 -> 20:00:00 is 30_000ms
        assertEquals(
            30_000L,
            ThemeSchedule.millisUntilNextBoundary(19 * 60 + 59, 30, 0, 20 * 60, 7 * 60),
        )
        // 23:00:00 -> 07:00:00 next morning is 8 hours
        assertEquals(
            8L * 3600_000L,
            ThemeSchedule.millisUntilNextBoundary(23 * 60, 0, 0, 20 * 60, 7 * 60),
        )
    }

    @Test
    fun exportAndImportJsonRoundTripAllSettings() = runBlocking {
        val repo = repository()
        val exported = repo.exportJson(custom)
        assertTrue(repo.importJson(exported))
        assertEquals(custom, repo.current())
        assertFalse(repo.importJson("not valid json"))
    }

    @Test
    fun rejectsUnrecognizedBackupsWithoutChangingSettings() = runBlocking {
        val repo = repository()
        repo.update { custom }
        val invalidFiles = listOf(
            "{}", "[]", """{"unrelated":true}""", """{"theme":"forest"}""",
            """{"tinyscreenSettingsVersion":2,"pureBlack":false}""",
        )
        for (invalid in invalidFiles) {
            assertFalse(repo.importJson(invalid))
            assertEquals(custom, repo.current())
        }
        assertTrue(repo.importJson(repo.exportJson(AppSettings())))
        assertEquals(AppSettings(), repo.current())
    }

    @Test
    fun oldBackupLayoutAndPaletteSurviveImport() = runBlocking {
        val repo = repository()
        assertTrue(repo.importJson("""{
            "dynamicColor":false, "chatOnLeft":true, "chatWidthFraction":0.42, "landscapeChatVisible":false,
            "unfoldedChatBeside":false, "unfoldedChatWidthFraction":0.46, "showTopEmbeds":false
        }"""))
        val settings = repo.current()
        assertEquals(AppTheme.Dgg, settings.theme)
        assertEquals(NormalUiConfig(
            landscapeChatSide = ChatSide.Left, landscapeChatWidthFraction = 0.42f, landscapeChatVisible = false,
            showTopEmbeds = false, landscapeShowTopEmbeds = false,
        ), settings.normalUi)
        assertEquals(UnfoldedUiConfig(
            arrangement = UnfoldedArrangement.Stacked, chatSide = ChatSide.Left, chatWidthFraction = 0.46f,
            showTopEmbeds = false,
        ), settings.unfoldedUi)
        assertTrue(repo.importJson("""{"theme":"Nord","normalUi":{},"unfoldedUi":{},"dynamicColor":false,"chatOnLeft":true}"""))
        assertEquals(AppSettings(theme = AppTheme.Nord), repo.current())
    }

    @Test
    fun importingClampsNumbersInSettingsAndSavedPresets() = runBlocking {
        val scope = newScope()
        val store = PreferenceDataStoreFactory.create(scope = scope) { file }
        val repo = SettingsRepository(store, scope)
        assertTrue(repo.importJson("""{
            "chatFontScale":-3, "chatLines":2147483647, "darkStartMinutes":1440, "darkEndMinutes":-1,
            "normalUi":{"landscapeChatWidthFraction":100}, "unfoldedUi":{"detailsWidthFraction":-3},
            "customNormalUiPresets":[{"id":"n","name":"N","config":{"landscapeChatWidthFraction":100}}],
            "customUnfoldedUiPresets":[{"id":"u","name":"U","config":{"detailsWidthFraction":-3}}],
            "customPlayerPresets":[{"id":"p","name":"P","config":{"audioBoostDb":20}}],
            "playerControls":{"audioBoostDb":20}
        }"""))
        val settings = repo.current()
        assertEquals(0.75f, store.data.first()[floatPreferencesKey("chat_font_scale")])
        assertEquals(1000, settings.chatLines)
        assertEquals(0, settings.darkStartMinutes)
        assertEquals(1439, settings.darkEndMinutes)
        assertEquals(0.70f, settings.normalUi.landscapeChatWidthFraction)
        assertEquals(settings.normalUi, settings.customNormalUiPresets.single().config)
        assertEquals(0.22f, settings.unfoldedUi.detailsWidthFraction)
        assertEquals(settings.unfoldedUi, settings.customUnfoldedUiPresets.single().config)
        assertEquals(12, settings.playerControls.audioBoostDb)
        assertEquals(settings.playerControls, settings.customPlayerPresets.single().config)
    }

    @Test
    fun repairsPreviouslyStoredNumbersOnFirstRead() = runBlocking {
        val old = newScope()
        val scale = floatPreferencesKey("chat_font_scale")
        val lines = intPreferencesKey("chat_lines")
        PreferenceDataStoreFactory.create(scope = old) { file }.edit {
            it[scale] = Float.NaN
            it[lines] = Int.MIN_VALUE
        }
        old.coroutineContext.job.cancelAndJoin()
        val scope = newScope()
        val store = PreferenceDataStoreFactory.create(migrations = listOf(StoredSettings), scope = scope) { file }
        val repaired = SettingsRepository(store, scope).current()
        assertEquals(1f, repaired.chatFontScale)
        assertEquals(150, repaired.chatLines)
        assertEquals(1f, store.data.first()[scale])
        assertEquals(150, store.data.first()[lines])
    }

    @Test
    fun documentImportEnforcesSizeLimitAndIdentifiesUnrelatedFiles() {
        val valid = """{"pureBlack":true}""".padEnd(1024 * 1024)
        assertTrue(valid.byteInputStream().readSettingsBackup().settings.pureBlack)
        fun error(text: String) = runCatching { text.byteInputStream().readSettingsBackup() }.exceptionOrNull()?.message
        assertEquals("Settings backup exceeds 1 MiB", error(valid + " "))
        assertEquals("Not a Tinyscreen backup", error("""{"unrelated":true}"""))
    }

    @Test
    fun builtInPresetsMatchAndApplyCleanly() {
        for (preset in PlayerPreset.entries) {
            assertEquals(preset, PlayerPreset.matching(preset.config))
            // Transient stats / resize toggles keep the preset matched
            val tweaked = preset.config.copy(
                showStatsOverlay = !preset.config.showStatsOverlay,
                resizeMode = preset.config.resizeMode.next(),
            )
            assertEquals(preset, PlayerPreset.matching(tweaked))
        }

        // Changing a core control field makes it Custom (null)
        val customized = PlayerPreset.Xtra.config.copy(seekStepSeconds = 60)
        assertEquals(null, PlayerPreset.matching(customized))

        // Live preset enables low latency override
        val base = AppSettings(lowLatency = false)
        val liveApplied = base.applyPlayerPreset(PlayerPreset.Live)
        assertEquals(PlayerPreset.Live.config, liveApplied.playerControls)
        assertTrue(liveApplied.lowLatency)
    }

    @Test
    fun customPlayerPresetsCanBeSavedAppliedAndDeleted() {
        val tweaked = AppSettings().copy(
            playerControls = PlayerPreset.Vod.config.copy(seekStepSeconds = 30, audioBoostDb = 6),
        )
        val saved = tweaked.withSavedPlayerPreset("Commute")
        assertEquals(1, saved.customPlayerPresets.size)
        assertEquals("Commute", saved.customPlayerPresets.first().name)
        assertEquals(30, saved.customPlayerPresets.first().config.seekStepSeconds)

        // Saving under the same name updates in place instead of duplicating
        val updated = saved.copy(playerControls = PlayerPreset.Clean.config).withSavedPlayerPreset("commute")
        assertEquals(1, updated.customPlayerPresets.size)
        assertEquals(PlayerPreset.Clean.config, updated.customPlayerPresets.first().config)

        // Applying and deleting work as expected
        val applied = AppSettings().applyCustomPlayerPreset(saved.customPlayerPresets.first())
        assertEquals(30, applied.playerControls.seekStepSeconds)
        assertEquals(6, applied.playerControls.audioBoostDb)
        assertTrue(updated.withoutCustomPlayerPreset(updated.customPlayerPresets.first().id).customPlayerPresets.isEmpty())
    }

    @Test
    fun resizeModeCyclesAndConfigSanitizesOutOfRangeValues() {
        assertEquals(VideoResizeMode.Fill, VideoResizeMode.Fit.next())
        assertEquals(VideoResizeMode.Stretch, VideoResizeMode.Fill.next())
        assertEquals(VideoResizeMode.FitWidth, VideoResizeMode.Stretch.next())
        assertEquals(VideoResizeMode.Fit, VideoResizeMode.FitWidth.next())

        val dirty = PlayerControlsConfig(
            seekStepSeconds = 999,
            controlsTimeoutMs = -50L,
            holdSpeed = 9f,
            audioBoostDb = 42,
        ).sanitized()
        assertEquals(120, dirty.seekStepSeconds)
        assertEquals(0L, dirty.controlsTimeoutMs)
        assertEquals(3f, dirty.holdSpeed)
        assertEquals(12, dirty.audioBoostDb)
    }

    @Test
    fun builtInNormalAndUnfoldedUiPresetsMatchAndApplyCleanly() {
        for (preset in NormalUiPreset.entries) {
            assertEquals(preset, NormalUiPreset.matching(preset.config))
            val applied = AppSettings().applyNormalUiPreset(preset)
            assertEquals(preset.config, applied.normalUi)
        }
        // Slight width drag within tolerance keeps preset matched; larger change makes it custom
        val nudgedNormal = NormalUiPreset.ChatFocus.config.copy(landscapeChatWidthFraction = 0.45f)
        assertEquals(NormalUiPreset.ChatFocus, NormalUiPreset.matching(nudgedNormal))
        val customNormal = NormalUiPreset.Standard.config.copy(chatBarPosition = ChatBarPosition.Bottom)
        assertEquals(null, NormalUiPreset.matching(customNormal))

        for (preset in UnfoldedUiPreset.entries) {
            assertEquals(preset, UnfoldedUiPreset.matching(preset.config))
            val applied = AppSettings().applyUnfoldedUiPreset(preset)
            assertEquals(preset.config, applied.unfoldedUi)
        }
        val nudgedUnfolded = UnfoldedUiPreset.ChatHeavy.config.copy(chatWidthFraction = 0.51f)
        assertEquals(UnfoldedUiPreset.ChatHeavy, UnfoldedUiPreset.matching(nudgedUnfolded))
        val customUnfolded = UnfoldedUiPreset.Balanced.config.copy(showBrowsePane = false)
        assertEquals(null, UnfoldedUiPreset.matching(customUnfolded))
    }

    @Test
    fun cinemaModeIsTheActiveProfilesOwnLayoutChoice() {
        // Portrait: on hides the details bar and top embeds, as the Cinema preset does; off brings back the same bars
        val streamInfo = NormalUiPreset.StreamInfo.config
        val cinema = streamInfo.withPortraitCinema(true)
        assertTrue(cinema.portraitCinema)
        assertEquals(PortraitDetailsBar.Hidden, cinema.detailsBar)
        assertFalse(cinema.showTopEmbeds)
        assertEquals(cinema, cinema.withPortraitCinema(true))
        val restored = cinema.withPortraitCinema(false)
        assertFalse(restored.portraitCinema)
        assertEquals(streamInfo, restored)
        assertEquals(NormalUiPreset.StreamInfo, NormalUiPreset.matching(restored))
        // The sheet shows what the screen shows: Default with Cinema Mode on is no longer Default
        assertEquals(null, NormalUiPreset.matching(NormalUiPreset.Standard.config.withPortraitCinema(true)))
        assertEquals(NormalUiPreset.Standard, NormalUiPreset.matching(NormalUiPreset.Standard.config.withPortraitCinema(true).withPortraitCinema(false)))

        // A preset that hides the details is Cinema Mode on; turning it off brings back the default bars
        val fromPreset = AppSettings().applyNormalUiPreset(NormalUiPreset.Cinema).normalUi
        assertTrue(fromPreset.portraitCinema)
        val off = fromPreset.withPortraitCinema(false)
        assertEquals(PortraitDetailsBar.Compact, off.detailsBar)
        assertTrue(off.showTopEmbeds)
        // Applying a preset while Cinema Mode is on is never overridden by it
        val applied = AppSettings(normalUi = cinema).applyNormalUiPreset(NormalUiPreset.StreamInfo).normalUi
        assertFalse(applied.portraitCinema)
        assertEquals(PortraitDetailsBar.Expanded, applied.detailsBar)
        // A preset saved in Cinema Mode doesn't carry what Cinema Mode put away
        val saved = AppSettings(normalUi = cinema).withSavedNormalUiPreset("Mine").customNormalUiPresets.single().config
        assertEquals(null, saved.cinemaRestore)

        // Tall landscape: the stream controls under the video
        val landscape = NormalUiPreset.Standard.config.withLandscapeCinema(true)
        assertTrue(landscape.landscapeCinema)
        assertFalse(landscape.landscapeShowControls)
        assertEquals(NormalUiPreset.Standard.config, landscape.withLandscapeCinema(false))

        // Unfolded: the details pane
        val hub = UnfoldedUiPreset.StackedHub.config.withCinema(true)
        assertTrue(hub.cinema)
        assertFalse(hub.showDetailsPane)
        assertEquals(UnfoldedUiPreset.StackedHub, UnfoldedUiPreset.matching(hub.withCinema(false)))
        assertTrue(UnfoldedUiPreset.CinemaSplit.config.cinema)
        assertFalse(AppSettings(unfoldedUi = hub).applyUnfoldedUiPreset(UnfoldedUiPreset.StackedHub).unfoldedUi.cinema)
    }

    @Test
    fun customNormalAndUnfoldedUiPresetsCanBeSavedAppliedAndDeleted() {
        val tweakedNormal = AppSettings().copy(
            normalUi = NormalUiConfig(
                videoSize = PortraitVideoSize.Compact,
                detailsBar = PortraitDetailsBar.Expanded,
                chatDensity = ChatDensity.Comfortable,
                chatBarPosition = ChatBarPosition.Bottom,
                landscapeChatWidthFraction = 0.99f,
            ),
        )
        val savedNormal = tweakedNormal.withSavedNormalUiPreset("Cover thumb")
        assertEquals(1, savedNormal.customNormalUiPresets.size)
        assertEquals("Cover thumb", savedNormal.customNormalUiPresets.first().name)
        assertEquals(0.70f, savedNormal.customNormalUiPresets.first().config.landscapeChatWidthFraction)

        // Updating under same name (case-insensitive) replaces instead of duplicating
        val replacedNormal = savedNormal.applyNormalUiPreset(NormalUiPreset.Cinema).withSavedNormalUiPreset("cover thumb")
        assertEquals(1, replacedNormal.customNormalUiPresets.size)
        assertEquals(NormalUiPreset.Cinema.config, replacedNormal.customNormalUiPresets.first().config)

        val appliedNormal = AppSettings().applyCustomNormalUiPreset(savedNormal.customNormalUiPresets.first())
        assertEquals(PortraitVideoSize.Compact, appliedNormal.normalUi.videoSize)
        assertEquals(ChatBarPosition.Bottom, appliedNormal.normalUi.chatBarPosition)
        assertTrue(replacedNormal.withoutCustomNormalUiPreset(replacedNormal.customNormalUiPresets.first().id).customNormalUiPresets.isEmpty())

        val tweakedUnfolded = AppSettings().copy(
            unfoldedUi = UnfoldedUiConfig(
                arrangement = UnfoldedArrangement.Stacked,
                chatSide = ChatSide.Left,
                chatWidthFraction = 0.05f,
                detailsWidthFraction = 0.9f,
                showDetailsPane = true,
                showBrowsePane = false,
            ),
        )
        val savedUnfolded = tweakedUnfolded.withSavedUnfoldedUiPreset("Desk rail")
        assertEquals(1, savedUnfolded.customUnfoldedUiPresets.size)
        assertEquals(0.15f, savedUnfolded.customUnfoldedUiPresets.first().config.chatWidthFraction)
        assertEquals(0.48f, savedUnfolded.customUnfoldedUiPresets.first().config.detailsWidthFraction)

        val appliedUnfolded = AppSettings().applyCustomUnfoldedUiPreset(savedUnfolded.customUnfoldedUiPresets.first())
        assertEquals(UnfoldedArrangement.Stacked, appliedUnfolded.unfoldedUi.arrangement)
        assertEquals(ChatSide.Left, appliedUnfolded.unfoldedUi.chatSide)
        assertFalse(appliedUnfolded.unfoldedUi.showBrowsePane)
        assertTrue(savedUnfolded.withoutCustomUnfoldedUiPreset(savedUnfolded.customUnfoldedUiPresets.first().id).customUnfoldedUiPresets.isEmpty())
    }
}
