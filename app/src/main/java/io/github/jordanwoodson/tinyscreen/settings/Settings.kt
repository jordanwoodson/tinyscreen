package io.github.jordanwoodson.tinyscreen.settings

import android.content.Context
import android.util.Log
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
import io.github.jordanwoodson.tinyscreen.net.Http
import java.io.IOException

/** A damaged settings file starts over from the defaults instead of crashing every launch. */
internal val settingsCorruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    corruptionHandler = settingsCorruptionHandler,
)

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
    val dynamicColor: Boolean = true,
    val pureBlack: Boolean = false,
    // Layout
    val chatOnLeft: Boolean = false,
    val chatWidthFraction: Float = 0.34f,
    val landscapeChatVisible: Boolean = true,
    /** Unfolded (a foldable's inner screen, a tablet): chat down the side instead of under a full-width video. */
    val unfoldedChatBeside: Boolean = true,
    /** Chat's share of the width in that side-by-side layout. */
    val unfoldedChatWidthFraction: Float = 0.36f,
    val showTopEmbeds: Boolean = true,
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

    companion object {
        val chatLineChoices = listOf(150, 300, 500, 1000)
        const val CHAT_LINES_UNPINNED = 2_000
        const val RECENT_EMOTES = 16
        const val FAVORITE_EMOTES = 24
    }
}

class SettingsRepository(private val store: DataStore<Preferences>, scope: CoroutineScope) {
    constructor(context: Context, scope: CoroutineScope) : this(context.dataStore, scope)

    private object Keys {
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val pureBlack = booleanPreferencesKey("pure_black")
        val chatOnLeft = booleanPreferencesKey("chat_on_left")
        val chatWidth = floatPreferencesKey("chat_width")
        val landscapeChatVisible = booleanPreferencesKey("landscape_chat_visible")
        // Older versions saved the stacked default on every settings write, even if the user
        // never chose a layout. Give upgrades the new default and remember choices from here on.
        val legacyUnfoldedChatBeside = booleanPreferencesKey("unfolded_chat_beside")
        val unfoldedChatBeside = booleanPreferencesKey("unfolded_chat_beside_video")
        val unfoldedChatWidth = floatPreferencesKey("unfolded_chat_width")
        val showTopEmbeds = booleanPreferencesKey("show_top_embeds")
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
        val hideNsfw = booleanPreferencesKey("hide_nsfw")
        val hideNsfl = booleanPreferencesKey("hide_nsfl")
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

    val settings: StateFlow<AppSettings> = store.data
        // A file that can't be read at all (rather than a damaged one) shows the defaults
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it.toSettings() }
        .stateIn(scope, SharingStarted.Eagerly, AppSettings())

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            dynamicColor = this[Keys.dynamicColor] ?: d.dynamicColor,
            pureBlack = this[Keys.pureBlack] ?: d.pureBlack,
            chatOnLeft = this[Keys.chatOnLeft] ?: d.chatOnLeft,
            chatWidthFraction = this[Keys.chatWidth] ?: d.chatWidthFraction,
            landscapeChatVisible = this[Keys.landscapeChatVisible] ?: d.landscapeChatVisible,
            unfoldedChatBeside = this[Keys.unfoldedChatBeside] ?: d.unfoldedChatBeside,
            unfoldedChatWidthFraction = this[Keys.unfoldedChatWidth] ?: d.unfoldedChatWidthFraction,
            showTopEmbeds = this[Keys.showTopEmbeds] ?: d.showTopEmbeds,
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
            hideNsfw = this[Keys.hideNsfw] ?: d.hideNsfw,
            hideNsfl = this[Keys.hideNsfl] ?: this[Keys.hideNsfw] ?: d.hideNsfl,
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

    /** The stored settings, read from disk: for background work that can't wait for [settings] to load. */
    suspend fun current(): AppSettings = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .first()
        .toSettings()

    suspend fun update(block: (AppSettings) -> AppSettings) {
        try {
            store.edit { prefs ->
                val current = prefs.toSettings()
                val next = block(current)
                prefs.writeDiff(current, next)
            }
        } catch (e: IOException) {
            // Losing one change beats crashing the app's scope
            Log.w("Settings", "couldn't save settings", e)
        }
    }

    private fun <T> MutablePreferences.putIfChanged(key: Preferences.Key<T>, old: T, new: T) {
        if (old != new) this[key] = new
    }

    private fun MutablePreferences.writeDiff(old: AppSettings, new: AppSettings) {
        putIfChanged(Keys.dynamicColor, old.dynamicColor, new.dynamicColor)
        putIfChanged(Keys.pureBlack, old.pureBlack, new.pureBlack)
        putIfChanged(Keys.chatOnLeft, old.chatOnLeft, new.chatOnLeft)
        putIfChanged(Keys.chatWidth, old.chatWidthFraction, new.chatWidthFraction)
        putIfChanged(Keys.landscapeChatVisible, old.landscapeChatVisible, new.landscapeChatVisible)
        if (Keys.legacyUnfoldedChatBeside in this) remove(Keys.legacyUnfoldedChatBeside)
        putIfChanged(Keys.unfoldedChatBeside, old.unfoldedChatBeside, new.unfoldedChatBeside)
        putIfChanged(Keys.unfoldedChatWidth, old.unfoldedChatWidthFraction, new.unfoldedChatWidthFraction)
        putIfChanged(Keys.showTopEmbeds, old.showTopEmbeds, new.showTopEmbeds)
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
        putIfChanged(Keys.hideNsfw, old.hideNsfw, new.hideNsfw)
        putIfChanged(Keys.hideNsfl, old.hideNsfl, new.hideNsfl)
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

    fun exportJson(value: AppSettings = settings.value): String = Http.json.encodeToString(AppSettings.serializer(), value)

    suspend fun importJson(raw: String): Boolean {
        val parsed = runCatching { Http.json.decodeFromString(AppSettings.serializer(), raw) }.getOrNull() ?: return false
        update { parsed }
        return true
    }

    fun launchUpdate(scope: CoroutineScope, block: (AppSettings) -> AppSettings) {
        scope.launch { update(block) }
    }
}
