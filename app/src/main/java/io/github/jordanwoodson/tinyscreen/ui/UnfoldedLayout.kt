package io.github.jordanwoodson.tinyscreen.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import kotlin.math.roundToInt

/** Chat's share of the width, between a readable column and one that leaves the video some room. */
internal val ChatWidthRange = 0.15f..0.7f

/** The strip the grip between the video and chat is drawn on, which is all the room it takes from them. */
internal val ChatHandleGutter = 8.dp

/**
 * The grip between the video and chat where they sit side by side. [fraction] is chat's share of
 * the width; dragging reports the pixels chat grew by.
 *
 * It's wider than the [ChatHandleGutter] it draws: lay it out centred on the gutter and over the
 * panes' edges, so there's enough of it to grab between two panels that both take touches.
 */
@Composable
internal fun ChatWidthHandle(
    fraction: Float,
    onDrag: (delta: Float) -> Unit,
    onDragStopped: () -> Unit,
    onStep: (delta: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dragState = rememberDraggableState(onDrag)
    Box(
        modifier
            .width(24.dp)
            .draggable(dragState, Orientation.Horizontal, onDragStopped = { onDragStopped() })
            // TalkBack can't drag: offer the same as actions
            .semantics {
                contentDescription = "Chat width"
                stateDescription = "${(fraction * 100).roundToInt()}%"
                customActions = listOf(
                    CustomAccessibilityAction("Make chat wider") { onStep(0.05f); true },
                    CustomAccessibilityAction("Make chat narrower") { onStep(-0.05f); true },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(ChatHandleGutter).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceContainerLow), contentAlignment = Alignment.Center) {
            Box(Modifier.width(4.dp).height(40.dp).background(MaterialTheme.colorScheme.outline, CircleShape))
        }
    }
}

/** Places the grip centred on its gutter, which starts at [gutterX], and above the panes it overlaps. */
internal fun Placeable.PlacementScope.placeChatHandle(handle: Placeable, gutterX: Int, gutterWidth: Int) {
    handle.place(gutterX - (handle.width - gutterWidth) / 2, 0, zIndex = 1f)
}

private enum class UnfoldedPart { Stream, Details, DetailsBackdrop, Handle, Chat, ChatBackdrop, Hidden }

/**
 * The layouts for a foldable's inner screen (and tablets), which is nearly square: a phone's column
 * would give all of it to the video, and a phone's landscape would leave most of it black.
 *
 * - [ScreenLayout.Stacked] puts the video across the full width with the stream's details and chat
 *   side by side under it.
 * - [ScreenLayout.Beside] runs chat down one side at a width you can drag, with the details filling
 *   the room under the video. With [detailsFitContent] the details are only as tall as they need and
 *   the video takes the rest of the column, letterboxed, rather than leaving it empty.
 *
 * Half open, the same two layouts divide at the [fold] instead, so nothing lies across the bend:
 * the video stands above it with chat on the half lying flat, or chat takes the facing page.
 * [immersive] gives the video the whole window, and [chatOnly] gives chat all of it instead.
 */
@Composable
internal fun UnfoldedLayout(
    layout: ScreenLayout,
    fold: Fold?,
    /** Camera cutouts in window pixels. */
    cutouts: List<IntRect>,
    immersive: Boolean,
    /** The video put away (still loaded, at no size) and chat across the whole window. */
    chatOnly: Boolean = false,
    chatOnLeft: Boolean,
    chatWidthFraction: Float,
    onChatWidth: (Float) -> Unit,
    detailsWidthFraction: Float = DETAILS_SHARE,
    videoHeightRatio: Float = 9f / 16f,
    /** The details have no browse pane to fill the column with, so they take only their own height. */
    detailsFitContent: Boolean = false,
    stream: @Composable (Modifier) -> Unit,
    /** Badges, title, buttons and top embeds; null in Cinema Mode. */
    details: (@Composable (Modifier) -> Unit)?,
    chat: @Composable (Modifier) -> Unit,
    /** Chat kept composed but out of sight, so it's still there after fullscreen. */
    hiddenChat: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val beside = layout == ScreenLayout.Beside
    val chatAlone = chatOnly && !immersive
    // Keyed, so a width saved before the settings finished loading isn't kept over the stored one
    var dragFraction by remember(chatWidthFraction) { mutableFloatStateOf(chatWidthFraction) }
    var totalWidth by remember { mutableIntStateOf(0) }
    // The fold and the cutouts are given in window coordinates; the panes are laid out inside the system bars
    var origin by remember { mutableStateOf(IntOffset.Zero) }
    val density = LocalDensity.current
    // What the layout below really allows, so the grip stops where chat does and says what it shows
    val widthRange = with(density) { besideChatWidthRange(totalWidth.toDp().value, ChatHandleGutter.value) }
    val shownFraction = widthRange?.let { dragFraction.coerceIn(it) } ?: dragFraction
    fun resizeBy(fractionDelta: Float, save: Boolean) {
        dragFraction = (shownFraction + fractionDelta).coerceIn(widthRange ?: ChatWidthRange)
        if (save) onChatWidth(dragFraction)
    }

    val scheme = MaterialTheme.colorScheme
    val insets = if (immersive) {
        // The player's controls reach into the corners, so here the camera gets its whole edge
        Modifier.windowInsetsPadding(WindowInsets.displayCutout)
    } else {
        Modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime).only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
    }
    Column(modifier.fillMaxSize().background(if (immersive) Color.Black else scheme.background).then(insets)) {
        // The video sits right under the status bar, on black like the player itself; chat alone has its own surface there
        if (!immersive) Spacer(Modifier.fillMaxWidth().background(if (chatAlone) scheme.surfaceContainerLow else Color.Black).windowInsetsTopHeight(WindowInsets.statusBars))
        // A plain Layout rather than BoxWithConstraints, which composes in a separate composition that
        // the stream and chat slots can't move into
        Layout(
            content = {
                Box(Modifier.layoutId(UnfoldedPart.Stream)) { stream(Modifier.fillMaxSize()) }
                if (immersive) {
                    Box(Modifier.layoutId(UnfoldedPart.Hidden)) { hiddenChat() }
                } else {
                    // What shows where a pane has moved out from under the camera
                    Box(Modifier.layoutId(UnfoldedPart.DetailsBackdrop).background(scheme.surfaceContainerLow))
                    Box(Modifier.layoutId(UnfoldedPart.ChatBackdrop).background(scheme.surfaceContainerLow))
                    if (!chatAlone) details?.let { it(Modifier.layoutId(UnfoldedPart.Details)) }
                    // Half open, the hinge is the divider
                    if (beside && fold == null && !chatAlone) {
                        ChatWidthHandle(
                            fraction = shownFraction,
                            onDrag = { delta ->
                                if (totalWidth > 0) resizeBy((if (chatOnLeft) delta else -delta) / totalWidth, save = false)
                            },
                            onDragStopped = { onChatWidth(dragFraction) },
                            onStep = { resizeBy(it, save = true) },
                            modifier = Modifier.layoutId(UnfoldedPart.Handle),
                        )
                    }
                    Column(Modifier.layoutId(UnfoldedPart.Chat).background(scheme.background)) {
                        chat(Modifier.weight(1f).fillMaxWidth())
                    }
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth().onGloballyPositioned {
                totalWidth = it.size.width
                origin = it.positionInWindow().round()
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            fun part(id: UnfoldedPart) = measurables.firstOrNull { it.layoutId == id }
            val streamPart = part(UnfoldedPart.Stream)!!
            val chatPart = part(UnfoldedPart.Chat)
            if (chatPart == null) {
                val video = streamPart.measure(Constraints.fixed(width, height))
                val hidden = part(UnfoldedPart.Hidden)?.measure(constraints)
                return@Layout layout(width, height) {
                    hidden?.place(0, 0)
                    video.place(0, 0)
                }
            }
            val detailsPart = part(UnfoldedPart.Details)
            val handle = part(UnfoldedPart.Handle)?.measure(Constraints.fixedHeight(height))
            val handleWidth = if (handle != null) ChatHandleGutter.roundToPx() else 0

            // Where each pane goes, in this layout's own coordinates
            var fittedDetails: Pair<Placeable, IntOffset>? = null
            val videoBox: IntRect
            val detailsBox: IntRect
            val chatBox: IntRect
            if (chatAlone) {
                // The video keeps playing as sound, measured at no size so it comes back where it was
                videoBox = IntRect(0, 0, 0, 0)
                detailsBox = IntRect(0, 0, 0, 0)
                chatBox = IntRect(0, 0, width, height)
            } else if (beside) {
                val minChat = MIN_CHAT_WIDTH.roundToPx()
                val foldX = fold?.takeIf { !it.horizontal }?.let { it.position - origin.x }
                val chatWidth = when {
                    foldX != null -> (if (chatOnLeft) foldX else width - foldX).coerceIn(0, width)
                    else -> (width * dragFraction).roundToInt()
                        .coerceIn(minChat, (width - MIN_VIDEO_WIDTH.roundToPx() - handleWidth).coerceAtLeast(minChat))
                }
                val columnWidth = (width - chatWidth - handleWidth).coerceAtLeast(0)
                val columnX = if (chatOnLeft) chatWidth + handleWidth else 0
                // Without the details the column is the video's alone, centred like a player
                val minDetails = (if (detailsFitContent) MIN_COMPACT_DETAILS_HEIGHT else MIN_DETAILS_HEIGHT).roundToPx()
                val atRatio = besideVideoHeight(columnWidth, height, videoHeightRatio, minDetails)
                val videoHeight = when {
                    detailsPart == null -> height
                    detailsFitContent -> {
                        // Measured here, at the height it needs, so the video can grow into the rest
                        val most = IntRect(columnX, atRatio, columnX + columnWidth, height)
                        val clear = clearOfCutouts(most.translate(origin), cutouts)
                        val placeable = detailsPart.measure(
                            Constraints(
                                minWidth = (columnWidth - clear.left - clear.right).coerceAtLeast(0),
                                maxWidth = (columnWidth - clear.left - clear.right).coerceAtLeast(0),
                                maxHeight = (most.height - clear.top - clear.bottom).coerceAtLeast(0),
                            ),
                        )
                        val taken = placeable.height + clear.top + clear.bottom
                        fittedDetails = placeable to IntOffset(columnX + clear.left, height - clear.bottom - placeable.height)
                        besideVideoHeight(columnWidth, height, videoHeightRatio, minDetails, detailsContentHeight = taken)
                    }
                    else -> atRatio
                }
                val chatX = if (chatOnLeft) 0 else columnWidth + handleWidth
                videoBox = IntRect(columnX, 0, columnX + columnWidth, videoHeight)
                detailsBox = IntRect(columnX, videoHeight, columnX + columnWidth, height)
                chatBox = IntRect(chatX, 0, chatX + chatWidth, height)
            } else {
                val foldY = fold?.takeIf { it.horizontal }?.let { it.position - origin.y }
                // The whole width at the chosen ratio, or everything above the fold. Flat, the keyboard takes its
                // height from the video rather than squeezing chat down to its input; half open, the split stays
                // at the hinge so chat never climbs onto the standing half, and the lower pane gives way instead.
                val videoHeight = stackedVideoHeight(foldY, width, height, videoHeightRatio, MIN_CHAT_HEIGHT.roundToPx())
                val detailsWidth = if (detailsPart == null) {
                    0
                } else {
                    val minW = MIN_DETAILS_WIDTH.roundToPx()
                    val maxW = maxOf(MAX_DETAILS_WIDTH.roundToPx(), width / 2)
                    (width * detailsWidthFraction).roundToInt().coerceIn(minW, maxW).coerceAtMost(width / 2)
                }
                val chatWidth = width - detailsWidth
                val detailsX = if (chatOnLeft) chatWidth else 0
                val chatX = if (chatOnLeft) 0 else detailsWidth
                videoBox = IntRect(0, 0, width, videoHeight)
                detailsBox = IntRect(detailsX, videoHeight, detailsX + detailsWidth, height)
                chatBox = IntRect(chatX, videoHeight, chatX + chatWidth, height)
            }

            /** [box] measured clear of the camera, with where its top left corner goes. */
            fun Measurable.measureClear(box: IntRect): Pair<Placeable, IntOffset> {
                val clear = clearOfCutouts(box.translate(origin), cutouts)
                val placeable = measure(
                    Constraints.fixed(
                        (box.width - clear.left - clear.right).coerceAtLeast(0),
                        (box.height - clear.top - clear.bottom).coerceAtLeast(0),
                    ),
                )
                return placeable to IntOffset(box.left + clear.left, box.top + clear.top)
            }
            val video = streamPart.measure(Constraints.fixed(videoBox.width, videoBox.height))
            val detailsBackdrop = part(UnfoldedPart.DetailsBackdrop)?.takeIf { detailsPart != null }
                ?.measure(Constraints.fixed(detailsBox.width, detailsBox.height))
            val chatBackdrop = part(UnfoldedPart.ChatBackdrop)?.measure(Constraints.fixed(chatBox.width, chatBox.height))
            val info = fittedDetails ?: detailsPart?.measureClear(detailsBox)
            val chatPanel = chatPart.measureClear(chatBox)
            layout(width, height) {
                video.place(videoBox.topLeft)
                detailsBackdrop?.place(detailsBox.topLeft)
                chatBackdrop?.place(chatBox.topLeft)
                info?.let { (placeable, at) -> placeable.place(at) }
                chatPanel.let { (placeable, at) -> placeable.place(at) }
                handle?.let { placeChatHandle(it, if (chatOnLeft) chatBox.right else videoBox.right, handleWidth) }
            }
        }
    }
}

private val MIN_CHAT_WIDTH = BESIDE_MIN_CHAT_DP.dp
private val MIN_VIDEO_WIDTH = BESIDE_MIN_VIDEO_DP.dp

/** Under the video in the side-by-side layout: the badges, title and buttons at least. */
private val MIN_DETAILS_HEIGHT = 140.dp
private val MIN_COMPACT_DETAILS_HEIGHT = 88.dp

/** Chat's tabs, a few lines and its input, which is what's left of it over the keyboard. */
private val MIN_CHAT_HEIGHT = 280.dp

private const val DETAILS_SHARE = 0.35f
private val MIN_DETAILS_WIDTH = 200.dp
private val MAX_DETAILS_WIDTH = 340.dp
