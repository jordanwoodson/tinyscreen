package io.github.jordanwoodson.tinyscreen.settings

import kotlinx.serialization.Serializable

/** Quick-action controls that can be placed directly on the video player overlay. */
@Serializable
enum class PlayerButton(val label: String, val shortLabel: String) {
    Quality("Quality badge", "Quality"),
    Reload("Reload stream", "Reload"),
    AudioOnly("Audio only", "Audio"),
    Speed("Playback speed", "Speed"),
    Stats("Stats HUD", "Stats"),
    SleepTimer("Sleep timer", "Sleep"),
    LowLatency("Low latency", "Latency"),
    Captions("Captions", "CC"),
    VolumeBoost("Volume boost", "Boost"),
    Mute("Mute / unmute", "Mute"),
    Resize("Resize mode", "Resize"),
    Lock("Lock controls", "Lock"),
    Pip("Picture-in-picture", "PiP"),
}

/** How the video frame fits its player bounds. */
@Serializable
enum class VideoResizeMode(val label: String) {
    Fit("Fit"),
    Fill("Fill"),
    Stretch("Stretch"),
    FitWidth("Fit width"),
    ;

    fun next(): VideoResizeMode = entries[(ordinal + 1) % entries.size]
}

/** Where vertical edge swipes adjust screen brightness and media volume. */
@Serializable
enum class GestureScope(val label: String) {
    Off("Off"),
    FullscreenOnly("Fullscreen"),
    Always("Always"),
}

/** Full configuration for the native video player's HUD, gestures, and quick tweaks. */
@Serializable
data class PlayerControlsConfig(
    val buttons: Set<PlayerButton> = PlayerPreset.Xtra.config.buttons,
    val seekStepSeconds: Int = 10,
    val controlsTimeoutMs: Long = 3_500L,
    val swipeBrightnessVolume: GestureScope = GestureScope.Always,
    val swipeSeek: Boolean = true,
    val doubleTapSeek: Boolean = true,
    /** Speed applied while long-pressing a seekable video; 0f disables hold-to-speed. */
    val holdSpeed: Float = 2f,
    val pinchResize: Boolean = true,
    val resizeMode: VideoResizeMode = VideoResizeMode.Fit,
    val showStatsOverlay: Boolean = false,
    /** Audio loudness enhancer target gain in dB (0 = off). */
    val audioBoostDb: Int = 0,
) {
    /**
     * Core control signature used to match presets so transient playback toggles
     * (like flipping the Stats HUD or cycling aspect ratio mid-stream) keep the preset selected.
     */
    fun matchesPreset(other: PlayerControlsConfig): Boolean =
        buttons == other.buttons &&
            seekStepSeconds == other.seekStepSeconds &&
            controlsTimeoutMs == other.controlsTimeoutMs &&
            swipeBrightnessVolume == other.swipeBrightnessVolume &&
            swipeSeek == other.swipeSeek &&
            doubleTapSeek == other.doubleTapSeek &&
            holdSpeed == other.holdSpeed &&
            pinchResize == other.pinchResize &&
            audioBoostDb == other.audioBoostDb

    fun sanitized(): PlayerControlsConfig = copy(
        seekStepSeconds = seekStepSeconds.coerceIn(3, 120),
        controlsTimeoutMs = if (controlsTimeoutMs <= 0L) 0L else controlsTimeoutMs.coerceIn(1_500L, 15_000L),
        holdSpeed = if (holdSpeed <= 0f) 0f else holdSpeed.coerceIn(1.25f, 3f),
        audioBoostDb = audioBoostDb.coerceIn(0, 12),
    )

    companion object {
        val seekStepChoices = listOf(5, 10, 15, 30, 60)
        val controlsTimeoutChoices = listOf(2_000L, 3_500L, 5_000L, 8_000L, 0L)
        val holdSpeedChoices = listOf(0f, 1.5f, 2f, 2.5f, 3f)
        val audioBoostChoices = listOf(0, 3, 6, 9, 12)

        fun formatTimeout(ms: Long): String = when {
            ms <= 0L -> "Never"
            ms % 1_000L == 0L -> "${ms / 1_000L}s"
            else -> "${"%.1f".format(ms / 1_000f)}s"
        }

        fun formatHoldSpeed(speed: Float): String = when {
            speed <= 0f -> "Off"
            speed % 1f == 0f -> "${speed.toInt()}×"
            else -> "${speed}×"
        }

        fun formatBoost(db: Int): String = if (db <= 0) "Off" else "+$db dB"
    }
}

/** Built-in one-tap player control presets inspired by Xtra for Twitch. */
enum class PlayerPreset(
    val label: String,
    val summary: String,
    val config: PlayerControlsConfig,
    /** Optional playback setting override applied with the preset (null leaves user's setting alone). */
    val lowLatencyOverride: Boolean? = null,
) {
    Xtra(
        label = "Xtra Pro",
        summary = "Quick quality, reload, speed, audio-only, stats & full gestures",
        config = PlayerControlsConfig(
            buttons = setOf(
                PlayerButton.Quality,
                PlayerButton.Reload,
                PlayerButton.AudioOnly,
                PlayerButton.Speed,
                PlayerButton.Stats,
                PlayerButton.Resize,
                PlayerButton.Mute,
                PlayerButton.Lock,
                PlayerButton.Pip,
            ),
            seekStepSeconds = 10,
            controlsTimeoutMs = 3_500L,
            swipeBrightnessVolume = GestureScope.Always,
            swipeSeek = true,
            doubleTapSeek = true,
            holdSpeed = 2f,
            pinchResize = true,
            resizeMode = VideoResizeMode.Fit,
            showStatsOverlay = false,
            audioBoostDb = 0,
        ),
    ),
    Live(
        label = "Live stream",
        summary = "Low latency, quick reload, quality, stats & snappy 5s DVR skips",
        config = PlayerControlsConfig(
            buttons = setOf(
                PlayerButton.Quality,
                PlayerButton.Reload,
                PlayerButton.LowLatency,
                PlayerButton.AudioOnly,
                PlayerButton.Stats,
                PlayerButton.Mute,
                PlayerButton.Lock,
                PlayerButton.Pip,
            ),
            seekStepSeconds = 5,
            controlsTimeoutMs = 3_500L,
            swipeBrightnessVolume = GestureScope.Always,
            swipeSeek = false,
            doubleTapSeek = true,
            holdSpeed = 2f,
            pinchResize = true,
            resizeMode = VideoResizeMode.Fit,
            showStatsOverlay = false,
            audioBoostDb = 0,
        ),
        lowLatencyOverride = true,
    ),
    Vod(
        label = "VOD & catch-up",
        summary = "15s jumps, swipe scrub, speed, captions & 2× hold",
        config = PlayerControlsConfig(
            buttons = setOf(
                PlayerButton.Quality,
                PlayerButton.Speed,
                PlayerButton.Captions,
                PlayerButton.Resize,
                PlayerButton.Mute,
                PlayerButton.Lock,
                PlayerButton.Pip,
            ),
            seekStepSeconds = 15,
            controlsTimeoutMs = 5_000L,
            swipeBrightnessVolume = GestureScope.Always,
            swipeSeek = true,
            doubleTapSeek = true,
            holdSpeed = 2f,
            pinchResize = true,
            resizeMode = VideoResizeMode.Fit,
            showStatsOverlay = false,
            audioBoostDb = 0,
        ),
    ),
    Clean(
        label = "Minimal",
        summary = "Uncluttered overlay with only essential controls",
        config = PlayerControlsConfig(
            buttons = setOf(
                PlayerButton.Mute,
                PlayerButton.Resize,
                PlayerButton.Pip,
            ),
            seekStepSeconds = 10,
            controlsTimeoutMs = 2_000L,
            swipeBrightnessVolume = GestureScope.FullscreenOnly,
            swipeSeek = false,
            doubleTapSeek = true,
            holdSpeed = 2f,
            pinchResize = true,
            resizeMode = VideoResizeMode.Fit,
            showStatsOverlay = false,
            audioBoostDb = 0,
        ),
    ),
    Bedtime(
        label = "Bedtime & audio",
        summary = "Sleep timer, audio-only, touch lock, gentle boost & 30s jumps",
        config = PlayerControlsConfig(
            buttons = setOf(
                PlayerButton.SleepTimer,
                PlayerButton.AudioOnly,
                PlayerButton.VolumeBoost,
                PlayerButton.Mute,
                PlayerButton.Lock,
            ),
            seekStepSeconds = 30,
            controlsTimeoutMs = 5_000L,
            swipeBrightnessVolume = GestureScope.Always,
            swipeSeek = false,
            doubleTapSeek = true,
            holdSpeed = 0f,
            pinchResize = false,
            resizeMode = VideoResizeMode.Fit,
            showStatsOverlay = false,
            audioBoostDb = 3,
        ),
    ),
    ;

    companion object {
        fun matching(config: PlayerControlsConfig): PlayerPreset? =
            entries.firstOrNull { config.matchesPreset(it.config) }
    }
}

/** Which preset the player's current controls belong to: at most one of the two is set. */
data class PlayerPresetMatch(val builtIn: PlayerPreset? = null, val custom: CustomPlayerPreset? = null)

/**
 * The preset to mark as selected for [config]. A saved preset that matches the whole config wins, so
 * one saved as "a built-in plus the stats overlay" is the one shown, not the built-in it started from.
 * Otherwise the core controls decide, built-ins first, so flipping stats or resize mid-stream keeps
 * the preset selected.
 */
fun matchPlayerPreset(config: PlayerControlsConfig, customPresets: List<CustomPlayerPreset>): PlayerPresetMatch {
    val clean = config.sanitized()
    customPresets.firstOrNull { it.config.sanitized() == clean }?.let { return PlayerPresetMatch(custom = it) }
    PlayerPreset.matching(config)?.let { return PlayerPresetMatch(builtIn = it) }
    return PlayerPresetMatch(custom = customPresets.firstOrNull { config.matchesPreset(it.config) })
}

/** A user-saved named preset for player controls and gestures. */
@Serializable
data class CustomPlayerPreset(
    val id: String,
    val name: String,
    val config: PlayerControlsConfig,
)
