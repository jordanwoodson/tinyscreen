package io.github.jordanwoodson.tinyscreen.settings

import kotlinx.serialization.Serializable
import kotlin.math.abs

/** Which device form-factor profile is being configured. */
enum class UiMode(val label: String) {
    Normal("Normal (phone)"),
    Unfolded("Unfolded"),
}

/** Side of the screen where chat sits in side-by-side layouts. */
@Serializable
enum class ChatSide(val label: String) {
    Right("Right"),
    Left("Left"),
}

/** Vertical spacing and line density of chat messages. */
@Serializable
enum class ChatDensity(
    val label: String,
    val rowVerticalPaddingDp: Float,
    val rowHorizontalPaddingDp: Float,
    val lineHeightMultiplier: Float,
) {
    Compact("Compact", 1f, 6f, 1.32f),
    Normal("Normal", 2f, 8f, 1.43f),
    Comfortable("Comfortable", 5f, 12f, 1.55f),
}

/** Placement of the chat tab and action strip. */
@Serializable
enum class ChatBarPosition(val label: String) {
    Top("Top"),
    Bottom("Bottom"),
}

/** How the stream title and badge bar appears under the video in portrait phone mode. */
@Serializable
enum class PortraitDetailsBar(val label: String) {
    Compact("Compact"),
    Expanded("Expanded"),
    Hidden("Hidden"),
}

/** Relative height of the video frame in portrait phone mode. */
@Serializable
enum class PortraitVideoSize(val label: String, val heightOverWidth: Float) {
    Compact("Compact", 9f / 21f),
    Standard("16:9", 9f / 16f),
    Large("Large", 10f / 16f),
}

/** Primary pane arrangement on unfolded inner screens and tablets. */
@Serializable
enum class UnfoldedArrangement(val label: String) {
    Beside("Side by side"),
    Stacked("Stacked"),
}

/** Relative video height ratio in unfolded mode (when a details pane or stacked chat shares vertical room). */
@Serializable
enum class UnfoldedVideoHeight(val label: String, val heightOverWidth: Float) {
    Compact("Compact", 0.45f),
    Standard("16:9", 9f / 16f),
    Large("Large", 0.68f),
}

/** The portrait bars that Cinema Mode hid. */
@Serializable
data class PortraitCinemaRestore(
    val detailsBar: PortraitDetailsBar,
    val showTopEmbeds: Boolean,
)

/**
 * Full UI layout customization for normal phone & foldable cover screens (portrait and landscape).
 */
@Serializable
data class NormalUiConfig(
    val videoSize: PortraitVideoSize = PortraitVideoSize.Standard,
    val detailsBar: PortraitDetailsBar = PortraitDetailsBar.Compact,
    val showTopEmbeds: Boolean = true,
    val chatDensity: ChatDensity = ChatDensity.Normal,
    val chatBarPosition: ChatBarPosition = ChatBarPosition.Top,
    val showInlineChatActions: Boolean = true,
    val landscapeChatVisible: Boolean = true,
    val landscapeChatSide: ChatSide = ChatSide.Right,
    val landscapeChatWidthFraction: Float = 0.34f,
    val landscapeShowTopEmbeds: Boolean = true,
    val landscapeShowControls: Boolean = true,
    /** While portrait Cinema Mode is on: the bars it put away, so turning it off brings them back. */
    val cinemaRestore: PortraitCinemaRestore? = null,
) {
    fun sanitized(): NormalUiConfig = copy(
        landscapeChatWidthFraction = landscapeChatWidthFraction.coerceIn(0.15f, 0.70f),
    )

    /** Portrait Cinema Mode is the stream details bar hidden, as the Cinema preset has it. */
    val portraitCinema: Boolean get() = detailsBar == PortraitDetailsBar.Hidden

    /**
     * Turns portrait Cinema Mode on (hides the stream details bar and the top embeds, like the Cinema
     * preset) or off (brings back what it hid, or the defaults when a preset hid them).
     */
    fun withPortraitCinema(on: Boolean): NormalUiConfig = when {
        on == portraitCinema -> this
        on -> copy(
            detailsBar = PortraitDetailsBar.Hidden,
            showTopEmbeds = false,
            cinemaRestore = PortraitCinemaRestore(detailsBar, showTopEmbeds),
        )
        else -> {
            val defaults = NormalUiConfig()
            copy(
                detailsBar = cinemaRestore?.detailsBar?.takeUnless { it == PortraitDetailsBar.Hidden } ?: defaults.detailsBar,
                showTopEmbeds = cinemaRestore?.showTopEmbeds ?: defaults.showTopEmbeds,
                cinemaRestore = null,
            )
        }
    }

    /** Cinema Mode on a tall landscape screen is the stream controls under the video hidden. */
    val landscapeCinema: Boolean get() = !landscapeShowControls

    fun withLandscapeCinema(on: Boolean): NormalUiConfig = copy(landscapeShowControls = !on)

    fun matchesPreset(other: NormalUiConfig): Boolean =
        videoSize == other.videoSize &&
            detailsBar == other.detailsBar &&
            showTopEmbeds == other.showTopEmbeds &&
            chatDensity == other.chatDensity &&
            chatBarPosition == other.chatBarPosition &&
            showInlineChatActions == other.showInlineChatActions &&
            landscapeChatVisible == other.landscapeChatVisible &&
            landscapeChatSide == other.landscapeChatSide &&
            abs(landscapeChatWidthFraction - other.landscapeChatWidthFraction) <= WIDTH_TOLERANCE &&
            landscapeShowTopEmbeds == other.landscapeShowTopEmbeds &&
            landscapeShowControls == other.landscapeShowControls

    companion object {
        private const val WIDTH_TOLERANCE = 0.02f
    }
}

/**
 * Full UI layout customization for unfolded foldable inner screens and tablets.
 */
@Serializable
data class UnfoldedUiConfig(
    val arrangement: UnfoldedArrangement = UnfoldedArrangement.Beside,
    val chatSide: ChatSide = ChatSide.Right,
    val chatWidthFraction: Float = 0.36f,
    val detailsWidthFraction: Float = 0.35f,
    val showDetailsPane: Boolean = true,
    val showBrowsePane: Boolean = true,
    val showTopEmbeds: Boolean = true,
    val videoHeight: UnfoldedVideoHeight = UnfoldedVideoHeight.Standard,
    val chatDensity: ChatDensity = ChatDensity.Normal,
    val chatBarPosition: ChatBarPosition = ChatBarPosition.Top,
    val showInlineChatActions: Boolean = true,
) {
    fun sanitized(): UnfoldedUiConfig = copy(
        chatWidthFraction = chatWidthFraction.coerceIn(0.15f, 0.70f),
        detailsWidthFraction = detailsWidthFraction.coerceIn(0.22f, 0.48f),
    )

    /** Cinema Mode on the unfolded screen is the details pane hidden, leaving video and chat. */
    val cinema: Boolean get() = !showDetailsPane

    fun withCinema(on: Boolean): UnfoldedUiConfig = copy(showDetailsPane = !on)

    fun matchesPreset(other: UnfoldedUiConfig): Boolean =
        arrangement == other.arrangement &&
            chatSide == other.chatSide &&
            abs(chatWidthFraction - other.chatWidthFraction) <= WIDTH_TOLERANCE &&
            abs(detailsWidthFraction - other.detailsWidthFraction) <= WIDTH_TOLERANCE &&
            showDetailsPane == other.showDetailsPane &&
            showBrowsePane == other.showBrowsePane &&
            showTopEmbeds == other.showTopEmbeds &&
            videoHeight == other.videoHeight &&
            chatDensity == other.chatDensity &&
            chatBarPosition == other.chatBarPosition &&
            showInlineChatActions == other.showInlineChatActions

    companion object {
        private const val WIDTH_TOLERANCE = 0.02f
    }
}

/** Built-in one-tap UI presets for normal phone & foldable cover screens. */
enum class NormalUiPreset(
    val label: String,
    val summary: String,
    val config: NormalUiConfig,
) {
    Standard(
        label = "Default",
        summary = "16:9 video, compact details bar, top embeds & balanced chat",
        config = NormalUiConfig(),
    ),
    Cinema(
        label = "Cinema",
        summary = "Borderless 16:9 video & chat with no extra bars; fullscreen landscape",
        config = NormalUiConfig(
            videoSize = PortraitVideoSize.Standard,
            detailsBar = PortraitDetailsBar.Hidden,
            showTopEmbeds = false,
            chatDensity = ChatDensity.Normal,
            chatBarPosition = ChatBarPosition.Top,
            showInlineChatActions = false,
            landscapeChatVisible = false,
            landscapeChatSide = ChatSide.Right,
            landscapeChatWidthFraction = 0.30f,
            landscapeShowTopEmbeds = false,
            landscapeShowControls = false,
        ),
    ),
    ChatFocus(
        label = "Chat focus",
        summary = "Slim video, hidden bars, dense chat & wider landscape chat",
        config = NormalUiConfig(
            videoSize = PortraitVideoSize.Compact,
            detailsBar = PortraitDetailsBar.Hidden,
            showTopEmbeds = false,
            chatDensity = ChatDensity.Compact,
            chatBarPosition = ChatBarPosition.Top,
            showInlineChatActions = true,
            landscapeChatVisible = true,
            landscapeChatSide = ChatSide.Right,
            landscapeChatWidthFraction = 0.44f,
            landscapeShowTopEmbeds = false,
            landscapeShowControls = false,
        ),
    ),
    OneHanded(
        label = "One-handed",
        summary = "Bottom chat bar & comfortable rows built for thumb reach",
        config = NormalUiConfig(
            videoSize = PortraitVideoSize.Standard,
            detailsBar = PortraitDetailsBar.Compact,
            showTopEmbeds = false,
            chatDensity = ChatDensity.Comfortable,
            chatBarPosition = ChatBarPosition.Bottom,
            showInlineChatActions = true,
            landscapeChatVisible = true,
            landscapeChatSide = ChatSide.Right,
            landscapeChatWidthFraction = 0.36f,
            landscapeShowTopEmbeds = false,
            landscapeShowControls = true,
        ),
    ),
    StreamInfo(
        label = "Stream info",
        summary = "Larger video frame, expanded stream details & top embeds",
        config = NormalUiConfig(
            videoSize = PortraitVideoSize.Large,
            detailsBar = PortraitDetailsBar.Expanded,
            showTopEmbeds = true,
            chatDensity = ChatDensity.Normal,
            chatBarPosition = ChatBarPosition.Top,
            showInlineChatActions = true,
            landscapeChatVisible = true,
            landscapeChatSide = ChatSide.Right,
            landscapeChatWidthFraction = 0.34f,
            landscapeShowTopEmbeds = true,
            landscapeShowControls = true,
        ),
    ),
    ;

    companion object {
        fun matching(config: NormalUiConfig): NormalUiPreset? =
            entries.firstOrNull { config.matchesPreset(it.config) }
    }
}

/** Built-in one-tap UI presets for unfolded foldable screens and tablets. */
enum class UnfoldedUiPreset(
    val label: String,
    val summary: String,
    val config: UnfoldedUiConfig,
) {
    Balanced(
        label = "Default",
        summary = "Video & browse column beside a 36% chat pane",
        config = UnfoldedUiConfig(),
    ),
    Theater(
        label = "Theater",
        summary = "Full-width video on top with full-width chat underneath",
        config = UnfoldedUiConfig(
            arrangement = UnfoldedArrangement.Stacked,
            chatSide = ChatSide.Right,
            chatWidthFraction = 0.36f,
            detailsWidthFraction = 0.35f,
            showDetailsPane = false,
            showBrowsePane = false,
            showTopEmbeds = false,
            videoHeight = UnfoldedVideoHeight.Standard,
            chatDensity = ChatDensity.Normal,
            chatBarPosition = ChatBarPosition.Top,
            showInlineChatActions = true,
        ),
    ),
    StackedHub(
        label = "Stacked hub",
        summary = "Full-width video above stream details, embeds & chat",
        config = UnfoldedUiConfig(
            arrangement = UnfoldedArrangement.Stacked,
            chatSide = ChatSide.Right,
            chatWidthFraction = 0.36f,
            detailsWidthFraction = 0.35f,
            showDetailsPane = true,
            showBrowsePane = true,
            showTopEmbeds = true,
            videoHeight = UnfoldedVideoHeight.Standard,
            chatDensity = ChatDensity.Normal,
            chatBarPosition = ChatBarPosition.Top,
            showInlineChatActions = true,
        ),
    ),
    CinemaSplit(
        label = "Cinema split",
        summary = "Tall borderless video beside a clean chat column",
        config = UnfoldedUiConfig(
            arrangement = UnfoldedArrangement.Beside,
            chatSide = ChatSide.Right,
            chatWidthFraction = 0.32f,
            detailsWidthFraction = 0.35f,
            showDetailsPane = false,
            showBrowsePane = false,
            showTopEmbeds = false,
            videoHeight = UnfoldedVideoHeight.Standard,
            chatDensity = ChatDensity.Normal,
            chatBarPosition = ChatBarPosition.Top,
            showInlineChatActions = false,
        ),
    ),
    ChatHeavy(
        label = "Chat heavy",
        summary = "Wide 50% dense chat column beside video & stream info",
        config = UnfoldedUiConfig(
            arrangement = UnfoldedArrangement.Beside,
            chatSide = ChatSide.Right,
            chatWidthFraction = 0.50f,
            detailsWidthFraction = 0.30f,
            showDetailsPane = true,
            showBrowsePane = false,
            showTopEmbeds = false,
            videoHeight = UnfoldedVideoHeight.Compact,
            chatDensity = ChatDensity.Compact,
            chatBarPosition = ChatBarPosition.Top,
            showInlineChatActions = true,
        ),
    ),
    LeftHanded(
        label = "Left-handed",
        summary = "Chat on the left with bottom controls for left-thumb reach",
        config = UnfoldedUiConfig(
            arrangement = UnfoldedArrangement.Beside,
            chatSide = ChatSide.Left,
            chatWidthFraction = 0.38f,
            detailsWidthFraction = 0.34f,
            showDetailsPane = true,
            showBrowsePane = true,
            showTopEmbeds = true,
            videoHeight = UnfoldedVideoHeight.Standard,
            chatDensity = ChatDensity.Comfortable,
            chatBarPosition = ChatBarPosition.Bottom,
            showInlineChatActions = true,
        ),
    ),
    ;

    companion object {
        fun matching(config: UnfoldedUiConfig): UnfoldedUiPreset? =
            entries.firstOrNull { config.matchesPreset(it.config) }
    }
}

/** A user-saved named UI layout preset for normal phone mode. */
@Serializable
data class CustomNormalUiPreset(
    val id: String,
    val name: String,
    val config: NormalUiConfig,
)

/** A user-saved named UI layout preset for unfolded mode. */
@Serializable
data class CustomUnfoldedUiPreset(
    val id: String,
    val name: String,
    val config: UnfoldedUiConfig,
)
