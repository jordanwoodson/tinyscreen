package io.github.jordanwoodson.tinyscreen.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * A fold the window is bent along: the device is half open, so the two sides face different ways.
 * [position] is in pixels from the window's top ([horizontal]) or left edge.
 */
data class Fold(val horizontal: Boolean, val position: Int)

/**
 * The app window: its size, and the fold across it while the device is half open. [barsDp] is the
 * height the status and navigation bars take from it, hidden or not.
 */
data class WindowShape(val widthDp: Int = 0, val heightDp: Int = 0, val fold: Fold? = null, val barsDp: Int = 0) {
    /**
     * Room for the unfolded layouts: a foldable's inner screen or a tablet, not a phone or one side
     * of a split screen.
     */
    val large: Boolean get() = minOf(widthDp, heightDp) >= LARGE_MIN_DP

    /**
     * A full-width video at [videoHeightRatio] (height over width) still leaves chat enough of the
     * height between the system bars beneath it. A taller choice than 16:9 counts as 16:9: the stacked
     * layout shrinks it to keep chat's minimum, so it never needs more room than that.
     */
    fun stackedFits(videoHeightRatio: Float = DEFAULT_RATIO): Boolean =
        heightDp - barsDp - widthDp * minOf(videoHeightRatio, DEFAULT_RATIO) >= STACKED_MIN_BELOW_DP

    /** Flat and roomy either way, so which unfolded layout to use is the user's choice. */
    fun canChooseUnfolded(videoHeightRatio: Float = DEFAULT_RATIO): Boolean =
        large && fold == null && stackedFits(videoHeightRatio)

    /** Propped half open like a laptop: the video stands on the upper half. */
    val tabletop: Boolean get() = large && fold?.horizontal == true

    fun layout(chatBeside: Boolean, videoHeightRatio: Float = DEFAULT_RATIO): ScreenLayout = when {
        !large -> if (widthDp > heightDp) ScreenLayout.Landscape else ScreenLayout.Portrait
        // Half open, nothing straddles the fold: video above it on a table, chat across it like a book
        fold != null -> if (fold.horizontal) ScreenLayout.Stacked else ScreenLayout.Beside
        !stackedFits(videoHeightRatio) || chatBeside -> ScreenLayout.Beside
        else -> ScreenLayout.Stacked
    }

    companion object {
        const val LARGE_MIN_DP = 600
        const val STACKED_MIN_BELOW_DP = 300
        private const val DEFAULT_RATIO = 9f / 16f

        /**
         * The [Fold] for a hinge at [start]..[end] along a window [extent] pixels long, or null when it
         * doesn't divide the window into two usable sides (a split-screen window ending at the hinge).
         */
        fun foldAt(horizontal: Boolean, start: Int, end: Int, extent: Int): Fold? {
            val middle = (start + end) / 2
            if (extent <= 0 || middle < extent / 4 || middle > extent * 3 / 4) return null
            return Fold(horizontal, middle)
        }
    }
}

enum class ScreenLayout {
    /** Phone upright: video, details, top embeds and chat in one column. */
    Portrait,

    /** Phone sideways: the video fills the screen with chat beside it. */
    Landscape,

    /** Unfolded: the video across the full width, with the stream's details and chat side by side under it. */
    Stacked,

    /** Unfolded: chat down one side, the video and the stream's details down the other. */
    Beside,
}

/**
 * The video's height in the side-by-side layout's video column, [columnWidth] by [height] pixels; the
 * stream details take the rest of the column under it. The video gets [videoHeightRatio] of the width
 * while leaving the details at least [minDetailsHeight]. Given [detailsContentHeight] (the details
 * without the browse pane, which are only as tall as their content), the video also takes what the
 * details don't use, letterboxed, so the column has no empty space at the bottom.
 */
fun besideVideoHeight(
    columnWidth: Int,
    height: Int,
    videoHeightRatio: Float,
    minDetailsHeight: Int,
    detailsContentHeight: Int? = null,
): Int {
    val atRatio = (columnWidth * videoHeightRatio).roundToInt().coerceAtMost((height - minDetailsHeight).coerceAtLeast(0))
    return if (detailsContentHeight == null) atRatio else maxOf(atRatio, height - detailsContentHeight)
}

/** How far to pull each of a pane's edges in, in pixels. */
data class EdgeInsets(val left: Int = 0, val top: Int = 0, val right: Int = 0, val bottom: Int = 0)

/**
 * What it takes for [pane] to clear the camera [cutouts] it lies under. The inner screen's camera
 * sits in a corner, so padding a whole edge of the window for it would cost every pane a strip;
 * instead only the pane under it moves, along whichever side it has more of to give.
 */
fun clearOfCutouts(pane: IntRect, cutouts: List<IntRect>): EdgeInsets {
    var left = 0
    var top = 0
    var right = 0
    var bottom = 0
    for (cutout in cutouts) {
        if (cutout.isEmpty || pane.isEmpty || !cutout.overlaps(pane)) continue
        val fromLeft = cutout.right - pane.left
        val fromRight = pane.right - cutout.left
        val fromTop = cutout.bottom - pane.top
        val fromBottom = pane.bottom - cutout.top
        val sideways = minOf(fromLeft, fromRight)
        val upright = minOf(fromTop, fromBottom)
        // The smaller share of the pane: its width against its height
        if (sideways.toLong() * pane.height <= upright.toLong() * pane.width) {
            if (fromLeft <= fromRight) left = maxOf(left, fromLeft) else right = maxOf(right, fromRight)
        } else {
            if (fromTop <= fromBottom) top = maxOf(top, fromTop) else bottom = maxOf(bottom, fromBottom)
        }
    }
    return EdgeInsets(left, top, right, bottom)
}

/**
 * Pixel heights for portrait's stacked panes, keeping chat visible even over a tall keyboard.
 * All arguments and returned heights are in pixels.
 */
data class PortraitArrangement(
    val videoHeight: Int,
    val showMiniBar: Boolean,
    val showControls: Boolean,
    val showTopEmbeds: Boolean,
    val chatHeight: Int,
)

fun computePortraitLayout(
    width: Int,
    height: Int,
    chatOnly: Boolean,
    keyboardOpen: Boolean,
    controlsHeight: Int,
    topEmbedsHeight: Int,
    miniBarHeight: Int,
    minChatHeight: Int,
    minVideoHeight: Int,
    minChatWithMiniBar: Int,
    videoHeightRatio: Float = 9f / 16f,
): PortraitArrangement {
    if (height <= 0) return PortraitArrangement(0, false, false, false, 0)
    if (chatOnly) {
        val showMini = miniBarHeight > 0 && height - miniBarHeight >= minChatWithMiniBar
        val miniUsed = if (showMini) miniBarHeight else 0
        val showEmbeds = !keyboardOpen && topEmbedsHeight > 0 && height - miniUsed - topEmbedsHeight >= minChatHeight
        val embedsUsed = if (showEmbeds) topEmbedsHeight else 0
        return PortraitArrangement(
            videoHeight = 0,
            showMiniBar = showMini,
            showControls = false,
            showTopEmbeds = showEmbeds,
            chatHeight = (height - miniUsed - embedsUsed).coerceAtLeast(0),
        )
    }
    val idealVideo = if (videoHeightRatio == 9f / 16f) {
        (width * 9L / 16L).toInt().coerceAtLeast(0)
    } else {
        (width * videoHeightRatio).toInt().coerceAtLeast(0)
    }
    if (keyboardOpen) {
        // While typing (or using the inline emote tray), collapse stream details and top embeds
        // and let the keyboard borrow height from the video so chat never disappears.
        val roomForVideo = (height - minChatHeight).coerceAtMost(idealVideo)
        return if (roomForVideo >= minVideoHeight) {
            PortraitArrangement(
                videoHeight = roomForVideo,
                showMiniBar = false,
                showControls = false,
                showTopEmbeds = false,
                chatHeight = (height - roomForVideo).coerceAtLeast(0),
            )
        } else {
            val showMini = miniBarHeight > 0 && height - miniBarHeight >= minChatWithMiniBar
            val miniUsed = if (showMini) miniBarHeight else 0
            PortraitArrangement(
                videoHeight = 0,
                showMiniBar = showMini,
                showControls = false,
                showTopEmbeds = false,
                chatHeight = (height - miniUsed).coerceAtLeast(0),
            )
        }
    }
    val video = idealVideo.coerceAtMost((height - minChatHeight).coerceAtLeast(0))
    val afterVideo = (height - video).coerceAtLeast(0)
    val showControls = controlsHeight > 0 && afterVideo - controlsHeight >= minChatHeight
    val afterControls = afterVideo - if (showControls) controlsHeight else 0
    val showEmbeds = topEmbedsHeight > 0 && afterControls - topEmbedsHeight >= minChatHeight
    val afterEmbeds = afterControls - if (showEmbeds) topEmbedsHeight else 0
    return PortraitArrangement(
        videoHeight = video,
        showMiniBar = false,
        showControls = showControls,
        showTopEmbeds = showEmbeds,
        chatHeight = afterEmbeds.coerceAtLeast(0),
    )
}

/**
 * Lists and forms stop growing here and sit centred: across an unfolded screen, a row's label and
 * the switch at its other end are a hand apart.
 */
fun Modifier.readableWidth(): Modifier = wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth()

/**
 * The video's height across the top of the stacked layout. Half open ([foldY] given) it ends at the
 * hinge whatever the keyboard leaves below it; flat it's [ratio] of the width, giving way to keep
 * [minChat] for chat.
 */
internal fun stackedVideoHeight(foldY: Int?, width: Int, height: Int, ratio: Float, minChat: Int): Int =
    foldY?.coerceIn(0, height.coerceAtLeast(0))
        ?: (width * ratio).roundToInt().coerceAtMost((height - minChat).coerceAtLeast(0)).coerceAtLeast(0)

/** Chat beside the video is at least this wide, to fit its tabs, names and input. */
internal const val BESIDE_MIN_CHAT_DP = 280

/** The video beside chat keeps at least this much width. */
internal const val BESIDE_MIN_VIDEO_DP = 360

/**
 * The shares of a [widthDp] wide window that chat beside the video can really take: the saved share
 * is held between chat's own minimum and the video's, and the grip between them takes [gutterDp].
 * Null when there's no room to choose, and the layout fixes the width itself.
 */
internal fun besideChatWidthRange(widthDp: Float, gutterDp: Float = 8f): ClosedFloatingPointRange<Float>? {
    if (widthDp <= 0f) return null
    val low = maxOf(ChatWidthRange.start, BESIDE_MIN_CHAT_DP / widthDp)
    val high = minOf(ChatWidthRange.endInclusive, (widthDp - BESIDE_MIN_VIDEO_DP - gutterDp) / widthDp)
    return if (high - low >= 0.01f) low..high else null
}
