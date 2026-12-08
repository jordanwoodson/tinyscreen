package io.github.jordanwoodson.tinyscreen.settings

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import io.github.jordanwoodson.tinyscreen.net.Http
import java.io.IOException
import java.util.UUID

/** A damaged settings file starts over from the defaults instead of crashing every launch. */
internal val settingsCorruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }

private val hideNsflKey = booleanPreferencesKey("hide_nsfl")
private val hideNsfwKey = booleanPreferencesKey("hide_nsfw")

internal object SeparateNsflFilter : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences) = hideNsflKey !in currentData

    override suspend fun migrate(currentData: Preferences): Preferences =
        currentData.toMutablePreferences().also { it[hideNsflKey] = currentData[hideNsfwKey] ?: false }

    override suspend fun cleanUp() = Unit
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    produceMigrations = { listOf(SeparateNsflFilter, StoredSettings) },
    corruptionHandler = settingsCorruptionHandler,
)

@Serializable
enum class ThemeMode(val label: String, val summary: String) {
    Dark("Dark", "Always dark"),
    Light("Light", "Always light"),
    System("Auto (system)", "Follows your device day/night setting"),
    Scheduled("Scheduled", "Dark during the hours you pick"),
}

@Serializable
enum class AppTheme(val label: String, val summary: String) {
    Dynamic("Material You", "Uses your wallpaper colours"),
    Dgg("DGG Classic", "Destiny.gg blue & gold"),
    Nord("Nord", "Arctic slate & frost blue"),
    Warm("Warm", "Espresso, parchment & amber"),
    Rose("Rose", "Plum, blush & rose quartz"),
    Emerald("Emerald", "Deep pine & forest green"),
    HighContrast("High contrast", "Maximum legibility"),
}

/** Clock math for [ThemeMode.Scheduled] day/night transitions. */
object ThemeSchedule {
    const val MINUTES_PER_DAY = 24 * 60
    const val DEFAULT_DARK_START = 20 * 60 // 20:00
    const val DEFAULT_DARK_END = 7 * 60 // 07:00

    fun normalizeMinutes(minutes: Int): Int {
        val m = minutes % MINUTES_PER_DAY
        return if (m < 0) m + MINUTES_PER_DAY else m
    }

    /** True when [nowMinutes] (0..1439) falls inside the dark window `[startMinutes, endMinutes)`. */
    fun isDarkAt(nowMinutes: Int, startMinutes: Int, endMinutes: Int): Boolean {
        val now = normalizeMinutes(nowMinutes)
        val start = normalizeMinutes(startMinutes)
        val end = normalizeMinutes(endMinutes)
        return when {
            start == end -> false
            start < end -> now in start until end
            else -> now >= start || now < end
        }
    }

    /** Milliseconds from `(nowMinutes, nowSecond, nowMilli)` until the next start/end boundary. */
    fun millisUntilNextBoundary(
        nowMinutes: Int,
        nowSecond: Int,
        nowMilli: Int,
        startMinutes: Int,
        endMinutes: Int,
    ): Long {
        val start = normalizeMinutes(startMinutes)
        val end = normalizeMinutes(endMinutes)
        if (start == end) return 60_000L
        val nowMs = (normalizeMinutes(nowMinutes) * 60L + nowSecond.coerceIn(0, 59)) * 1_000L + nowMilli.coerceIn(0, 999)
        val dayMs = MINUTES_PER_DAY * 60_000L
        fun deltaTo(targetMinutes: Int): Long {
            val targetMs = targetMinutes * 60_000L
            val diff = targetMs - nowMs
            return if (diff > 0L) diff else diff + dayMs
        }
        return minOf(deltaTo(start), deltaTo(end))
    }
}

@Serializable
enum class PlatformPreference(val label: String) {
    Auto("Automatic"),
    Kick("Kick"),
    YouTube("YouTube"),
    Twitch("Twitch"),
    Rumble("Rumble"),
}

/**
 * Stream quality preferences: "auto" (adapts to the connection), "source" (always the best), a height
 * such as "720" (the best rendition up to 720p) or "audio" (audio only).
 */
object Quality {
    const val AUTO = "auto"
    const val SOURCE = "source"
    const val AUDIO = "audio"

    val choices = listOf(AUTO, SOURCE, "1080", "720", "480", "360", AUDIO)

    fun label(pref: String): String = when (pref) {
        AUTO -> "Auto"
        SOURCE -> "Source"
        AUDIO -> "Audio only"
        else -> pref.toIntOrNull()?.let { "${it}p" } ?: "Auto"
    }
}

@Serializable
data class AppSettings(
    // Appearance
    val theme: AppTheme = AppTheme.Dynamic,
    val themeMode: ThemeMode = ThemeMode.Dark,
    /** Minutes since midnight when Scheduled dark mode turns on (default 20:00). */
    val darkStartMinutes: Int = ThemeSchedule.DEFAULT_DARK_START,
    /** Minutes since midnight when Scheduled dark mode turns off (default 07:00). */
    val darkEndMinutes: Int = ThemeSchedule.DEFAULT_DARK_END,
    val pureBlack: Boolean = false,
    // Layout & UI presets (separate profiles for normal phone/cover and unfolded inner/tablet)
    val normalUi: NormalUiConfig = NormalUiPreset.Standard.config,
    val unfoldedUi: UnfoldedUiConfig = UnfoldedUiPreset.Balanced.config,
    val customNormalUiPresets: List<CustomNormalUiPreset> = emptyList(),
    val customUnfoldedUiPresets: List<CustomUnfoldedUiPreset> = emptyList(),
    // Playback
    val preferredPlatform: PlatformPreference = PlatformPreference.Auto,
    val qualityWifi: String = Quality.AUTO,
    val qualityMobile: String = Quality.AUTO,
    val rememberQuality: Boolean = true,
    val backgroundPlayback: Boolean = true,
    val autoPip: Boolean = true,
    /** Play without audio focus, so other apps' audio (Spotify) keeps playing alongside the stream. */
    val mixWithOtherApps: Boolean = true,
    val lowLatency: Boolean = true,
    val nativePlayer: Boolean = true,
    val adblock: Boolean = true,
    /** Skip sponsor/self-promo/intro segments on YouTube VODs using SponsorBlock. */
    val sponsorBlock: Boolean = true,
    /** Video player overlay buttons, gestures, seek steps, stats HUD, and boost. */
    val playerControls: PlayerControlsConfig = PlayerPreset.Xtra.config,
    /** User-saved custom player control presets. */
    val customPlayerPresets: List<CustomPlayerPreset> = emptyList(),
    // Chat
    val webChat: Boolean = false,
    val platformChatTabs: Boolean = true,
    /** Platforms (kick, youtube, …) whose chat tabs are switched off. */
    val hiddenChatPlatforms: Set<String> = emptySet(),
    val otherStreamChatTab: Boolean = true,
    val showTimestamps: Boolean = false,
    val hideFlairs: Boolean = false,
    val animateEmotes: Boolean = true,
    val chatFontScale: Float = 1f,
    val showRemoved: Boolean = false,
    val highlightMentions: Boolean = true,
    val greentext: Boolean = true,
    val formatEmbedLinks: Boolean = true,
    val inlineLinkPreviews: Boolean = false,
    val hideNsfw: Boolean = false,
    val hideNsfl: Boolean = false,
    /** Blur NSFW/NSFL/Spoilers links until tapped instead of hiding or showing them plain. */
    val blurTaggedLinks: Boolean = false,
    val showJoinLeave: Boolean = false,
    val showCombos: Boolean = true,
    val highlightWords: Set<String> = emptySet(),
    val ignoredUsers: Set<String> = emptySet(),
    val taggedUsers: Set<String> = emptySet(), // "nick=color"
    val hideIgnoredMentions: Boolean = false,
    val highlightNicks: Set<String> = emptySet(),
    val whispersInChat: Boolean = true,
    val notifyWhispers: Boolean = false,
    val notifyHighlights: Boolean = false,
    val notifyStreamLive: Boolean = false,
    /** Lines chat keeps while you're at the bottom; scrolled up it keeps up to [CHAT_LINES_UNPINNED]. */
    val chatLines: Int = 300,
    /** Emotes last picked from the emote picker, newest first. */
    val recentEmotes: List<String> = emptyList(),
    /** Pinned favorite emotes shown above recents in the emote picker. */
    val favoriteEmotes: List<String> = emptyList(),
) {
    /** [recentEmotes] with [prefix] moved to the front. */
    fun withRecentEmote(prefix: String): AppSettings =
        copy(recentEmotes = (listOf(prefix) + recentEmotes.filter { it != prefix }).take(RECENT_EMOTES))

    /** Toggles [prefix] in [favoriteEmotes]. */
    fun toggleFavoriteEmote(prefix: String): AppSettings =
        copy(favoriteEmotes = if (prefix in favoriteEmotes) favoriteEmotes - prefix else (listOf(prefix) + favoriteEmotes).take(FAVORITE_EMOTES))

    /** Applies a built-in [PlayerPreset], preserving transient stats/resize only when appropriate. */
    fun applyPlayerPreset(preset: PlayerPreset): AppSettings = copy(
        playerControls = preset.config.sanitized(),
        lowLatency = preset.lowLatencyOverride ?: lowLatency,
    )

    /** Applies a user-saved [CustomPlayerPreset]. */
    fun applyCustomPlayerPreset(preset: CustomPlayerPreset): AppSettings = copy(
        playerControls = preset.config.sanitized(),
    )

    /** Saves the current [playerControls] under [name], replacing any existing custom preset with the same name. */
    fun withSavedPlayerPreset(name: String): AppSettings {
        val clean = name.trim().take(32)
        if (clean.isEmpty()) return this
        val id = customPlayerPresets.firstOrNull { it.name.equals(clean, ignoreCase = true) }?.id ?: UUID.randomUUID().toString()
        val entry = CustomPlayerPreset(id = id, name = clean, config = playerControls.sanitized())
        val updated = (customPlayerPresets.filterNot { it.name.equals(clean, ignoreCase = true) } + entry)
            .takeLast(MAX_CUSTOM_PRESETS)
        return copy(customPlayerPresets = updated)
    }

    fun withoutCustomPlayerPreset(id: String): AppSettings =
        copy(customPlayerPresets = customPlayerPresets.filterNot { it.id == id })

    fun applyNormalUiPreset(preset: NormalUiPreset): AppSettings =
        copy(normalUi = preset.config.sanitized())

    fun applyCustomNormalUiPreset(preset: CustomNormalUiPreset): AppSettings =
        copy(normalUi = preset.config.sanitized())

    fun withSavedNormalUiPreset(name: String): AppSettings {
        val clean = name.trim().take(32)
        if (clean.isEmpty()) return this
        val id = customNormalUiPresets.firstOrNull { it.name.equals(clean, ignoreCase = true) }?.id ?: UUID.randomUUID().toString()
        val entry = CustomNormalUiPreset(id = id, name = clean, config = normalUi.sanitized().copy(cinemaRestore = null))
        val updated = (customNormalUiPresets.filterNot { it.name.equals(clean, ignoreCase = true) } + entry)
            .takeLast(MAX_CUSTOM_PRESETS)
        return copy(customNormalUiPresets = updated)
    }

    fun withoutCustomNormalUiPreset(id: String): AppSettings =
        copy(customNormalUiPresets = customNormalUiPresets.filterNot { it.id == id })

    fun applyUnfoldedUiPreset(preset: UnfoldedUiPreset): AppSettings =
        copy(unfoldedUi = preset.config.sanitized())

    fun applyCustomUnfoldedUiPreset(preset: CustomUnfoldedUiPreset): AppSettings =
        copy(unfoldedUi = preset.config.sanitized())

    fun withSavedUnfoldedUiPreset(name: String): AppSettings {
        val clean = name.trim().take(32)
        if (clean.isEmpty()) return this
        val id = customUnfoldedUiPresets.firstOrNull { it.name.equals(clean, ignoreCase = true) }?.id ?: UUID.randomUUID().toString()
        val entry = CustomUnfoldedUiPreset(id = id, name = clean, config = unfoldedUi.sanitized())
        val updated = (customUnfoldedUiPresets.filterNot { it.name.equals(clean, ignoreCase = true) } + entry)
            .takeLast(MAX_CUSTOM_PRESETS)
        return copy(customUnfoldedUiPresets = updated)
    }

    fun withoutCustomUnfoldedUiPreset(id: String): AppSettings =
        copy(customUnfoldedUiPresets = customUnfoldedUiPresets.filterNot { it.id == id })

    companion object {
        val chatLineChoices = listOf(150, 300, 500, 1000)
        const val CHAT_LINES_UNPINNED = 2_000
        const val RECENT_EMOTES = 16
        const val FAVORITE_EMOTES = 24
        const val MAX_CUSTOM_PRESETS = 12
    }
}

private fun AppSettings.sanitized() = copy(
    chatFontScale = if (chatFontScale.isNaN()) 1f else chatFontScale.coerceIn(CHAT_FONT_SCALE_RANGE),
    chatLines = AppSettings.chatLineChoices.minBy { kotlin.math.abs(it.toLong() - chatLines) },
    darkStartMinutes = ThemeSchedule.normalizeMinutes(darkStartMinutes),
    darkEndMinutes = ThemeSchedule.normalizeMinutes(darkEndMinutes),
    normalUi = normalUi.sanitized(),
    unfoldedUi = unfoldedUi.sanitized(),
    playerControls = playerControls.sanitized(),
    customNormalUiPresets = customNormalUiPresets.map { it.copy(config = it.config.sanitized()) },
    customUnfoldedUiPresets = customUnfoldedUiPresets.map { it.copy(config = it.config.sanitized()) },
    customPlayerPresets = customPlayerPresets.map { it.copy(config = it.config.sanitized()) },
)

internal val CHAT_FONT_SCALE_RANGE = 0.75f..1.6f

/** Earlier exports were plain settings objects, with layout options at the top level. */
@Serializable
private data class LegacyBackupFields(
    val dynamicColor: Boolean = true,
    val chatOnLeft: Boolean = false,
    val chatWidthFraction: Float = NormalUiConfig().landscapeChatWidthFraction,
    val landscapeChatVisible: Boolean = true,
    val showTopEmbeds: Boolean = true,
    val unfoldedChatBeside: Boolean = true,
    val unfoldedChatWidthFraction: Float = UnfoldedUiConfig().chatWidthFraction,
)

/** A decoded backup, validated before the settings write begins. */
class SettingsBackup private constructor(internal val settings: AppSettings) {
    companion object {
        private const val VERSION_KEY = "tinyscreenSettingsVersion"
        private const val VERSION = 1

        private val json = Json { ignoreUnknownKeys = true }

        internal fun encode(settings: AppSettings): String = buildJsonObject {
            put(VERSION_KEY, VERSION)
            json.encodeToJsonElement(AppSettings.serializer(), settings).jsonObject.forEach { (key, value) -> put(key, value) }
        }.toString()

        internal fun decode(raw: String): SettingsBackup {
            val fields = json.parseToJsonElement(raw) as? JsonObject
                ?: throw IllegalArgumentException("Not a Tinyscreen backup")
            val version = fields[VERSION_KEY]
            val current = AppSettings.serializer()
            val legacy = LegacyBackupFields.serializer()
            if (version != null) {
                require(version == JsonPrimitive(VERSION)) { "Unsupported Tinyscreen backup version" }
            } else {
                require(fields.keys.any {
                    current.descriptor.getElementIndex(it) >= 0 || legacy.descriptor.getElementIndex(it) >= 0
                }) { "Not a Tinyscreen backup" }
            }
            val settings = json.decodeFromJsonElement(current, fields)
            if (version != null) return SettingsBackup(settings.sanitized())

            val old = json.decodeFromJsonElement(legacy, fields)
            val side = if (old.chatOnLeft) ChatSide.Left else ChatSide.Right
            return SettingsBackup(settings.copy(
                theme = if ("theme" !in fields && !old.dynamicColor) AppTheme.Dgg else settings.theme,
                normalUi = if ("normalUi" in fields) settings.normalUi else settings.normalUi.copy(
                    landscapeChatSide = side,
                    landscapeChatWidthFraction = old.chatWidthFraction,
                    landscapeChatVisible = old.landscapeChatVisible,
                    showTopEmbeds = old.showTopEmbeds,
                    landscapeShowTopEmbeds = old.showTopEmbeds,
                ),
                unfoldedUi = if ("unfoldedUi" in fields) settings.unfoldedUi else settings.unfoldedUi.copy(
                    arrangement = if (old.unfoldedChatBeside) UnfoldedArrangement.Beside else UnfoldedArrangement.Stacked,
                    chatSide = side,
                    chatWidthFraction = old.unfoldedChatWidthFraction,
                    showTopEmbeds = old.showTopEmbeds,
                ),
            ).sanitized())
        }
    }
}

/** Repair files written by earlier releases with unchecked imported values. */
internal object StoredSettings : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences): Boolean {
        val settings = read(currentData)
        return settings != settings.sanitized()
    }

    override suspend fun migrate(currentData: Preferences): Preferences {
        val old = read(currentData)
        return currentData.toMutablePreferences().also { writeDiff(it, old, old.sanitized()) }
    }

    override suspend fun cleanUp() = Unit

    private object Keys {
        val legacyDynamicColor = booleanPreferencesKey("dynamic_color")
        val theme = stringPreferencesKey("theme")
        val themeMode = stringPreferencesKey("theme_mode")
        val darkStartMinutes = intPreferencesKey("dark_start_minutes")
        val darkEndMinutes = intPreferencesKey("dark_end_minutes")
        val pureBlack = booleanPreferencesKey("pure_black")
        val normalUi = stringPreferencesKey("normal_ui")
        val unfoldedUi = stringPreferencesKey("unfolded_ui")
        val customNormalUiPresets = stringPreferencesKey("custom_normal_ui_presets")
        val customUnfoldedUiPresets = stringPreferencesKey("custom_unfolded_ui_presets")
        val legacyChatOnLeft = booleanPreferencesKey("chat_on_left")
        val legacyChatWidth = floatPreferencesKey("chat_width")
        val legacyLandscapeChatVisible = booleanPreferencesKey("landscape_chat_visible")
        // Older versions saved the stacked default on every settings write, even if the user
        // never chose a layout. Give upgrades the new default and remember choices from here on.
        val legacyUnfoldedChatBeside = booleanPreferencesKey("unfolded_chat_beside")
        val legacyUnfoldedChatBesideVideo = booleanPreferencesKey("unfolded_chat_beside_video")
        val legacyUnfoldedChatWidth = floatPreferencesKey("unfolded_chat_width")
        val legacyShowTopEmbeds = booleanPreferencesKey("show_top_embeds")
        val preferredPlatform = stringPreferencesKey("preferred_platform")
        /** The old single "quality cap", read once to seed the Wi-Fi and mobile settings. */
        val legacyQuality = stringPreferencesKey("preferred_quality")
        val qualityWifi = stringPreferencesKey("quality_wifi")
        val qualityMobile = stringPreferencesKey("quality_mobile")
        val rememberQuality = booleanPreferencesKey("remember_quality")
        val backgroundPlayback = booleanPreferencesKey("background_playback")
        val autoPip = booleanPreferencesKey("auto_pip")
        val mixWithOtherApps = booleanPreferencesKey("mix_with_other_apps")
        val lowLatency = booleanPreferencesKey("low_latency")
        val nativePlayer = booleanPreferencesKey("native_player")
        val adblock = booleanPreferencesKey("adblock")
        val sponsorBlock = booleanPreferencesKey("sponsor_block")
        val playerControls = stringPreferencesKey("player_controls")
        val customPlayerPresets = stringPreferencesKey("custom_player_presets")
        val webChat = booleanPreferencesKey("web_chat")
        val platformChatTabs = booleanPreferencesKey("platform_chat_tabs")
        val hiddenChatPlatforms = stringSetPreferencesKey("hidden_chat_platforms")
        val otherStreamChatTab = booleanPreferencesKey("other_stream_chat_tab")
        val showTimestamps = booleanPreferencesKey("show_timestamps")
        val hideFlairs = booleanPreferencesKey("hide_flairs")
        val animateEmotes = booleanPreferencesKey("animate_emotes")
        val chatFontScale = floatPreferencesKey("chat_font_scale")
        val showRemoved = booleanPreferencesKey("show_removed")
        val highlightMentions = booleanPreferencesKey("highlight_mentions")
        val greentext = booleanPreferencesKey("greentext")
        val formatEmbedLinks = booleanPreferencesKey("format_embed_links")
        val inlineLinkPreviews = booleanPreferencesKey("inline_link_previews")
        val blurTaggedLinks = booleanPreferencesKey("blur_tagged_links")
        val showJoinLeave = booleanPreferencesKey("show_join_leave")
        val showCombos = booleanPreferencesKey("show_combos")
        val highlightWords = stringSetPreferencesKey("highlight_words")
        val ignoredUsers = stringSetPreferencesKey("ignored_users")
        val taggedUsers = stringSetPreferencesKey("tagged_users")
        val hideIgnoredMentions = booleanPreferencesKey("hide_ignored_mentions")
        val highlightNicks = stringSetPreferencesKey("highlight_nicks")
        val whispersInChat = booleanPreferencesKey("whispers_in_chat")
        val notifyWhispers = booleanPreferencesKey("notify_whispers")
        val notifyHighlights = booleanPreferencesKey("notify_highlights")
        val notifyStreamLive = booleanPreferencesKey("notify_stream_live")
        val chatLines = intPreferencesKey("chat_lines")
        /** Space-separated, which keeps the order a string set would lose. */
        val recentEmotes = stringPreferencesKey("recent_emotes")
        val favoriteEmotes = stringPreferencesKey("favorite_emotes")
    }

    fun read(prefs: Preferences): AppSettings = with(prefs) {
        val d = AppSettings()
        val resolvedTheme = this[Keys.theme]
            ?.let { runCatching { AppTheme.valueOf(it) }.getOrNull() }
            ?: if (this[Keys.legacyDynamicColor] == false) AppTheme.Dgg else d.theme
        val legacyNormalUi = d.normalUi.copy(
            landscapeChatSide = if (this[Keys.legacyChatOnLeft] == true) ChatSide.Left else d.normalUi.landscapeChatSide,
            landscapeChatWidthFraction = this[Keys.legacyChatWidth]?.takeUnless(Float::isNaN) ?: d.normalUi.landscapeChatWidthFraction,
            landscapeChatVisible = this[Keys.legacyLandscapeChatVisible] ?: d.normalUi.landscapeChatVisible,
            showTopEmbeds = this[Keys.legacyShowTopEmbeds] ?: d.normalUi.showTopEmbeds,
            landscapeShowTopEmbeds = this[Keys.legacyShowTopEmbeds] ?: d.normalUi.landscapeShowTopEmbeds,
        )
        val resolvedNormalUi = this[Keys.normalUi]
            ?.let { runCatching { Http.json.decodeFromString(NormalUiConfig.serializer(), it) }.getOrNull() }
            ?: legacyNormalUi
        val legacyUnfoldedUi = d.unfoldedUi.copy(
            arrangement = if (this[Keys.legacyUnfoldedChatBesideVideo] == false) UnfoldedArrangement.Stacked else d.unfoldedUi.arrangement,
            chatSide = if (this[Keys.legacyChatOnLeft] == true) ChatSide.Left else d.unfoldedUi.chatSide,
            chatWidthFraction = this[Keys.legacyUnfoldedChatWidth]?.takeUnless(Float::isNaN) ?: d.unfoldedUi.chatWidthFraction,
            showTopEmbeds = this[Keys.legacyShowTopEmbeds] ?: d.unfoldedUi.showTopEmbeds,
        )
        val resolvedUnfoldedUi = this[Keys.unfoldedUi]
            ?.let { runCatching { Http.json.decodeFromString(UnfoldedUiConfig.serializer(), it) }.getOrNull() }
            ?: legacyUnfoldedUi
        AppSettings(
            theme = resolvedTheme,
            themeMode = this[Keys.themeMode]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: d.themeMode,
            darkStartMinutes = this[Keys.darkStartMinutes] ?: d.darkStartMinutes,
            darkEndMinutes = this[Keys.darkEndMinutes] ?: d.darkEndMinutes,
            pureBlack = this[Keys.pureBlack] ?: d.pureBlack,
            normalUi = resolvedNormalUi,
            unfoldedUi = resolvedUnfoldedUi,
            customNormalUiPresets = this[Keys.customNormalUiPresets]
                ?.let { runCatching { Http.json.decodeFromString(ListSerializer(CustomNormalUiPreset.serializer()), it) }.getOrNull() }
                ?: d.customNormalUiPresets,
            customUnfoldedUiPresets = this[Keys.customUnfoldedUiPresets]
                ?.let { runCatching { Http.json.decodeFromString(ListSerializer(CustomUnfoldedUiPreset.serializer()), it) }.getOrNull() }
                ?: d.customUnfoldedUiPresets,
            preferredPlatform = this[Keys.preferredPlatform]
                ?.let { runCatching { PlatformPreference.valueOf(it) }.getOrNull() }
                ?: d.preferredPlatform,
            qualityWifi = this[Keys.qualityWifi] ?: this[Keys.legacyQuality] ?: d.qualityWifi,
            qualityMobile = this[Keys.qualityMobile] ?: this[Keys.legacyQuality] ?: d.qualityMobile,
            rememberQuality = this[Keys.rememberQuality] ?: d.rememberQuality,
            backgroundPlayback = this[Keys.backgroundPlayback] ?: d.backgroundPlayback,
            autoPip = this[Keys.autoPip] ?: d.autoPip,
            mixWithOtherApps = this[Keys.mixWithOtherApps] ?: d.mixWithOtherApps,
            lowLatency = this[Keys.lowLatency] ?: d.lowLatency,
            nativePlayer = this[Keys.nativePlayer] ?: d.nativePlayer,
            adblock = this[Keys.adblock] ?: d.adblock,
            sponsorBlock = this[Keys.sponsorBlock] ?: d.sponsorBlock,
            playerControls = this[Keys.playerControls]
                ?.let { runCatching { Http.json.decodeFromString(PlayerControlsConfig.serializer(), it) }.getOrNull() }
                ?: d.playerControls,
            customPlayerPresets = this[Keys.customPlayerPresets]
                ?.let { runCatching { Http.json.decodeFromString(ListSerializer(CustomPlayerPreset.serializer()), it) }.getOrNull() }
                ?: d.customPlayerPresets,
            webChat = this[Keys.webChat] ?: d.webChat,
            platformChatTabs = this[Keys.platformChatTabs] ?: d.platformChatTabs,
            hiddenChatPlatforms = this[Keys.hiddenChatPlatforms] ?: d.hiddenChatPlatforms,
            otherStreamChatTab = this[Keys.otherStreamChatTab] ?: d.otherStreamChatTab,
            showTimestamps = this[Keys.showTimestamps] ?: d.showTimestamps,
            hideFlairs = this[Keys.hideFlairs] ?: d.hideFlairs,
            animateEmotes = this[Keys.animateEmotes] ?: d.animateEmotes,
            chatFontScale = this[Keys.chatFontScale] ?: d.chatFontScale,
            showRemoved = this[Keys.showRemoved] ?: d.showRemoved,
            highlightMentions = this[Keys.highlightMentions] ?: d.highlightMentions,
            greentext = this[Keys.greentext] ?: d.greentext,
            formatEmbedLinks = this[Keys.formatEmbedLinks] ?: d.formatEmbedLinks,
            inlineLinkPreviews = this[Keys.inlineLinkPreviews] ?: d.inlineLinkPreviews,
            hideNsfw = this[hideNsfwKey] ?: d.hideNsfw,
            hideNsfl = this[hideNsflKey] ?: d.hideNsfl,
            blurTaggedLinks = this[Keys.blurTaggedLinks] ?: d.blurTaggedLinks,
            showJoinLeave = this[Keys.showJoinLeave] ?: d.showJoinLeave,
            showCombos = this[Keys.showCombos] ?: d.showCombos,
            highlightWords = this[Keys.highlightWords] ?: d.highlightWords,
            ignoredUsers = this[Keys.ignoredUsers] ?: d.ignoredUsers,
            taggedUsers = this[Keys.taggedUsers] ?: d.taggedUsers,
            hideIgnoredMentions = this[Keys.hideIgnoredMentions] ?: d.hideIgnoredMentions,
            highlightNicks = this[Keys.highlightNicks] ?: d.highlightNicks,
            whispersInChat = this[Keys.whispersInChat] ?: d.whispersInChat,
            notifyWhispers = this[Keys.notifyWhispers] ?: d.notifyWhispers,
            notifyHighlights = this[Keys.notifyHighlights] ?: d.notifyHighlights,
            notifyStreamLive = this[Keys.notifyStreamLive] ?: d.notifyStreamLive,
            chatLines = this[Keys.chatLines] ?: d.chatLines,
            recentEmotes = this[Keys.recentEmotes]?.split(' ')?.filter { it.isNotEmpty() } ?: d.recentEmotes,
            favoriteEmotes = this[Keys.favoriteEmotes]?.split(' ')?.filter { it.isNotEmpty() } ?: d.favoriteEmotes,
        )
    }

    private fun <T> MutablePreferences.putIfChanged(key: Preferences.Key<T>, old: T, new: T) {
        if (old != new) this[key] = new
    }

    fun writeDiff(prefs: MutablePreferences, old: AppSettings, new: AppSettings): Unit = with(prefs) {
        if (Keys.legacyDynamicColor in this) {
            this[Keys.theme] = new.theme.name
            remove(Keys.legacyDynamicColor)
        } else if (old.theme != new.theme) {
            this[Keys.theme] = new.theme.name
        }
        if (old.themeMode != new.themeMode) this[Keys.themeMode] = new.themeMode.name
        putIfChanged(Keys.darkStartMinutes, old.darkStartMinutes, new.darkStartMinutes)
        putIfChanged(Keys.darkEndMinutes, old.darkEndMinutes, new.darkEndMinutes)
        putIfChanged(Keys.pureBlack, old.pureBlack, new.pureBlack)
        if (Keys.legacyUnfoldedChatBeside in this) remove(Keys.legacyUnfoldedChatBeside)
        if (old.normalUi != new.normalUi) {
            this[Keys.normalUi] = Http.json.encodeToString(NormalUiConfig.serializer(), new.normalUi.sanitized())
        }
        if (old.unfoldedUi != new.unfoldedUi) {
            this[Keys.unfoldedUi] = Http.json.encodeToString(UnfoldedUiConfig.serializer(), new.unfoldedUi.sanitized())
        }
        if (old.customNormalUiPresets != new.customNormalUiPresets) {
            this[Keys.customNormalUiPresets] = Http.json.encodeToString(ListSerializer(CustomNormalUiPreset.serializer()), new.customNormalUiPresets)
        }
        if (old.customUnfoldedUiPresets != new.customUnfoldedUiPresets) {
            this[Keys.customUnfoldedUiPresets] = Http.json.encodeToString(ListSerializer(CustomUnfoldedUiPreset.serializer()), new.customUnfoldedUiPresets)
        }
        if (old.preferredPlatform != new.preferredPlatform) this[Keys.preferredPlatform] = new.preferredPlatform.name
        if (Keys.legacyQuality in this) {
            this[Keys.qualityWifi] = new.qualityWifi
            this[Keys.qualityMobile] = new.qualityMobile
            remove(Keys.legacyQuality)
        } else {
            putIfChanged(Keys.qualityWifi, old.qualityWifi, new.qualityWifi)
            putIfChanged(Keys.qualityMobile, old.qualityMobile, new.qualityMobile)
        }
        putIfChanged(Keys.rememberQuality, old.rememberQuality, new.rememberQuality)
        putIfChanged(Keys.backgroundPlayback, old.backgroundPlayback, new.backgroundPlayback)
        putIfChanged(Keys.autoPip, old.autoPip, new.autoPip)
        putIfChanged(Keys.mixWithOtherApps, old.mixWithOtherApps, new.mixWithOtherApps)
        putIfChanged(Keys.lowLatency, old.lowLatency, new.lowLatency)
        putIfChanged(Keys.nativePlayer, old.nativePlayer, new.nativePlayer)
        putIfChanged(Keys.adblock, old.adblock, new.adblock)
        putIfChanged(Keys.sponsorBlock, old.sponsorBlock, new.sponsorBlock)
        if (old.playerControls != new.playerControls) {
            this[Keys.playerControls] = Http.json.encodeToString(PlayerControlsConfig.serializer(), new.playerControls.sanitized())
        }
        if (old.customPlayerPresets != new.customPlayerPresets) {
            this[Keys.customPlayerPresets] = Http.json.encodeToString(ListSerializer(CustomPlayerPreset.serializer()), new.customPlayerPresets)
        }
        putIfChanged(Keys.webChat, old.webChat, new.webChat)
        putIfChanged(Keys.platformChatTabs, old.platformChatTabs, new.platformChatTabs)
        putIfChanged(Keys.hiddenChatPlatforms, old.hiddenChatPlatforms, new.hiddenChatPlatforms)
        putIfChanged(Keys.otherStreamChatTab, old.otherStreamChatTab, new.otherStreamChatTab)
        putIfChanged(Keys.showTimestamps, old.showTimestamps, new.showTimestamps)
        putIfChanged(Keys.hideFlairs, old.hideFlairs, new.hideFlairs)
        putIfChanged(Keys.animateEmotes, old.animateEmotes, new.animateEmotes)
        putIfChanged(Keys.chatFontScale, old.chatFontScale, new.chatFontScale)
        putIfChanged(Keys.showRemoved, old.showRemoved, new.showRemoved)
        putIfChanged(Keys.highlightMentions, old.highlightMentions, new.highlightMentions)
        putIfChanged(Keys.greentext, old.greentext, new.greentext)
        putIfChanged(Keys.formatEmbedLinks, old.formatEmbedLinks, new.formatEmbedLinks)
        putIfChanged(Keys.inlineLinkPreviews, old.inlineLinkPreviews, new.inlineLinkPreviews)
        putIfChanged(hideNsfwKey, old.hideNsfw, new.hideNsfw)
        putIfChanged(hideNsflKey, old.hideNsfl, new.hideNsfl)
        putIfChanged(Keys.blurTaggedLinks, old.blurTaggedLinks, new.blurTaggedLinks)
        putIfChanged(Keys.showJoinLeave, old.showJoinLeave, new.showJoinLeave)
        putIfChanged(Keys.showCombos, old.showCombos, new.showCombos)
        putIfChanged(Keys.highlightWords, old.highlightWords, new.highlightWords)
        putIfChanged(Keys.ignoredUsers, old.ignoredUsers, new.ignoredUsers)
        putIfChanged(Keys.taggedUsers, old.taggedUsers, new.taggedUsers)
        putIfChanged(Keys.hideIgnoredMentions, old.hideIgnoredMentions, new.hideIgnoredMentions)
        putIfChanged(Keys.highlightNicks, old.highlightNicks, new.highlightNicks)
        putIfChanged(Keys.whispersInChat, old.whispersInChat, new.whispersInChat)
        putIfChanged(Keys.notifyWhispers, old.notifyWhispers, new.notifyWhispers)
        putIfChanged(Keys.notifyHighlights, old.notifyHighlights, new.notifyHighlights)
        putIfChanged(Keys.notifyStreamLive, old.notifyStreamLive, new.notifyStreamLive)
        putIfChanged(Keys.chatLines, old.chatLines, new.chatLines)
        if (old.recentEmotes != new.recentEmotes) this[Keys.recentEmotes] = new.recentEmotes.joinToString(" ")
        if (old.favoriteEmotes != new.favoriteEmotes) this[Keys.favoriteEmotes] = new.favoriteEmotes.joinToString(" ")
    }
}

class SettingsRepository(private val store: DataStore<Preferences>, scope: CoroutineScope) {
    constructor(context: Context, scope: CoroutineScope) : this(context.dataStore, scope)

    val settings: StateFlow<AppSettings> = store.data
        // A file that can't be read at all (rather than a damaged one) shows the defaults
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { StoredSettings.read(it).sanitized() }
        .stateIn(scope, SharingStarted.Eagerly, AppSettings())

    /** The stored settings, read from disk: for background work that can't wait for [settings] to load. */
    suspend fun current(): AppSettings = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .first()
        .let { StoredSettings.read(it).sanitized() }

    suspend fun update(block: (AppSettings) -> AppSettings): Boolean =
        try {
            store.edit { prefs ->
                val current = StoredSettings.read(prefs)
                StoredSettings.writeDiff(prefs, current, block(current.sanitized()).sanitized())
            }
            true
        } catch (e: IOException) {
            // Losing one change beats crashing the app's scope
            Log.w("Settings", "couldn't save settings", e)
            false
        }

    fun exportJson(value: AppSettings = settings.value): String = SettingsBackup.encode(value)

    suspend fun importJson(raw: String): Boolean {
        val backup = try {
            SettingsBackup.decode(raw)
        } catch (_: IllegalArgumentException) {
            return false
        }
        return importJson(backup)
    }

    suspend fun importJson(backup: SettingsBackup): Boolean = update { backup.settings }

    fun launchUpdate(scope: CoroutineScope, block: (AppSettings) -> AppSettings) {
        scope.launch { update(block) }
    }
}
