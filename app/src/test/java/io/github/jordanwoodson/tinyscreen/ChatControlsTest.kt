package io.github.jordanwoodson.tinyscreen

import android.content.ComponentName
import android.content.Intent
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.jordanwoodson.tinyscreen.chat.Emote
import io.github.jordanwoodson.tinyscreen.chat.LinkTag
import io.github.jordanwoodson.tinyscreen.chat.PaidEvent
import io.github.jordanwoodson.tinyscreen.chat.Segment
import io.github.jordanwoodson.tinyscreen.chat.SpriteAnimation
import io.github.jordanwoodson.tinyscreen.chat.ui.InlineEmotePanel
import io.github.jordanwoodson.tinyscreen.chat.ui.LineActions
import io.github.jordanwoodson.tinyscreen.chat.ui.LineContext
import io.github.jordanwoodson.tinyscreen.chat.ui.appendSegments
import io.github.jordanwoodson.tinyscreen.chat.ui.eventColor
import io.github.jordanwoodson.tinyscreen.chat.ui.opensWhispers
import io.github.jordanwoodson.tinyscreen.chat.ui.quickReplySwipe
import io.github.jordanwoodson.tinyscreen.player.PlaybackService
import io.github.jordanwoodson.tinyscreen.screenshots.FixtureHttp
import io.github.jordanwoodson.tinyscreen.settings.AppTheme
import io.github.jordanwoodson.tinyscreen.settings.ThemeMode
import io.github.jordanwoodson.tinyscreen.stream.Embed
import io.github.jordanwoodson.tinyscreen.ui.theme.DarkChatPalette
import io.github.jordanwoodson.tinyscreen.ui.theme.HighContrastDarkChatPalette
import io.github.jordanwoodson.tinyscreen.ui.theme.HighContrastLightChatPalette
import io.github.jordanwoodson.tinyscreen.ui.theme.LightChatPalette
import io.github.jordanwoodson.tinyscreen.ui.theme.TinyscreenTheme
import io.github.jordanwoodson.tinyscreen.ui.theme.accentOn
import io.github.jordanwoodson.tinyscreen.ui.theme.colorSchemeFor
import io.github.jordanwoodson.tinyscreen.ui.theme.contrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Chat rows and the controls around them: swipes, the emote picker, hidden links, paid-event chips. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [FixtureHttp::class], instrumentedPackages = ["io.github.jordanwoodson.tinyscreen.net"])
class ChatControlsTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("en-rUS-w443dp-h961dp-port-notnight-390dpi")
        val app = ApplicationProvider.getApplicationContext<TinyscreenApp>()
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        val scenario = ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java))
        scenario.onActivity { it.setContent { TinyscreenTheme(theme = AppTheme.Dgg, themeMode = ThemeMode.Dark) { content() } } }
        compose.waitForIdle()
    }

    @Test fun leftSwipeOnAMessageSwitchesTabsAndRightSwipeReplies() {
        var replies = 0
        lateinit var pager: PagerState
        show {
            pager = rememberPagerState { 2 }
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                Box(Modifier.fillMaxSize().testTag("message$page").quickReplySwipe { replies++ })
            }
        }
        compose.onNodeWithTag("message0").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals("a leftward swipe goes on to the next tab", 1, pager.currentPage)
        assertEquals(0, replies)

        compose.onNodeWithTag("message1").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals("a rightward swipe is a quick reply", 1, replies)
        assertEquals("and doesn't move the tabs", 1, pager.currentPage)
    }

    @Test fun tappingASpriteEmoteInThePickerInsertsIt() {
        val sprite = Emote(
            prefix = "WAYTOODANK", url = "https://cdn.destiny.gg/emotes/waytoodank.png", mime = "image/png",
            width = 32, height = 32, sheetWidth = 320, minimumSubTier = 0, twitch = false, creator = null,
            sprite = SpriteAnimation(start = 0, end = -288, frames = 9, durationMs = 900, iterations = 0, holdEnd = false),
        )
        val picked = mutableListOf<String>()
        show {
            InlineEmotePanel(
                emotes = listOf(sprite), me = null, scale = 1f, animate = false, recent = emptyList(),
                onPick = { picked += it }, onDismiss = {},
            )
        }
        val cell = compose.onNode(hasContentDescription("WAYTOODANK") and hasClickAction())
        cell.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        // A real touch, landing on the picture in the middle of the cell
        cell.performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(listOf("WAYTOODANK"), picked)
    }

    @Test fun blurredTaggedMessagesHideHashLinksToo() {
        val embed = Embed("youtube", "dQw4w9WgXcQ")
        val ctx = LineContext(
            me = null, flairs = emptyMap(), fontSize = 14.sp, emoteScale = 1f, showTime = false,
            timeFormat = java.text.DateFormat.getTimeInstance(), hideFlairs = false, animate = false, greentext = true,
            formatEmbeds = true, tags = emptyMap(), spotlights = emptySet(), blurTaggedLinks = true,
        )
        val opened = mutableListOf<Embed>()
        val actions = LineActions(onUser = {}, onEmbed = { opened += it }, onUrl = {}, onReveal = {}, onEvent = {})
        val segments = listOf(Segment.Text("look "), Segment.HashLink(embed, "#youtube/dQw4w9WgXcQ"), Segment.Text(" nsfw"))
        var revealed = 0
        val hidden = buildAnnotatedString {
            appendSegments(segments, ctx, actions, LinkTag.Nsfw, blurLinks = true, onRevealTag = { revealed++ }, palette = DarkChatPalette)
        }
        assertFalse(hidden.text, "#youtube" in hidden.text)
        assertTrue(hidden.text, "[NSFW link — tap to reveal]" in hidden.text)
        val link = hidden.getLinkAnnotations(0, hidden.length).single().item as LinkAnnotation.Clickable
        link.linkInteractionListener!!.onClick(link)
        assertEquals(1, revealed)
        assertTrue("tapping the hidden link doesn't open it", opened.isEmpty())

        val shown = buildAnnotatedString {
            appendSegments(segments, ctx, actions, LinkTag.Nsfw, blurLinks = false, onRevealTag = { revealed++ }, palette = DarkChatPalette)
        }
        assertTrue(shown.text, "#youtube/dQw4w9WgXcQ" in shown.text)
    }

    @Test fun paidEventChipsAreReadableInEveryTheme() {
        val app = ApplicationProvider.getApplicationContext<TinyscreenApp>()
        val events = listOf(100_00L, 50_00L, 25_00L, 10_00L, 5_00L, 1_00L).map { donation(amountCents = it) } +
            (1..5).map { donation(tier = it) }
        for (theme in AppTheme.entries) for (dark in listOf(false, true)) for (pureBlack in listOf(false, true)) {
            if (pureBlack && !dark) continue
            val scheme = colorSchemeFor(theme, dark, pureBlack, app)
            val palette = when {
                theme == AppTheme.HighContrast && dark -> HighContrastDarkChatPalette
                theme == AppTheme.HighContrast -> HighContrastLightChatPalette
                dark -> DarkChatPalette
                else -> LightChatPalette
            }
            val where = "$theme dark=$dark pureBlack=$pureBlack"
            for (bg in listOf(scheme.surfaceContainerHighest, scheme.surfaceContainer)) {
                assertTrue("name on $where", contrastRatio(palette.bright, bg) >= 4.5f)
                for (ev in events) {
                    val accent = accentOn(eventColor(ev, palette), scheme.surfaceContainerHighest)
                    assertTrue("${ev.amountCents ?: ev.tier} accent on $where: ${contrastRatio(accent, bg)}", contrastRatio(accent, bg) >= 3f)
                }
            }
        }
        // A colour that already stands out is left as it is
        assertEquals(Color(0xFFE62117), accentOn(Color(0xFFE62117), Color(0xFF111111)))
    }

    @Test fun openCommandsAreRecognised() {
        assertTrue(opensWhispers("/open Alice"))
        assertTrue(opensWhispers("  /O alice "))
        assertFalse(opensWhispers("/open"))
        assertFalse(opensWhispers("/opening night"))
        assertFalse(opensWhispers("open Alice"))
        assertFalse(opensWhispers("/w Alice hi"))
    }

    private fun donation(amountCents: Long? = null, tier: Int? = null) = PaidEvent(
        uuid = "e$amountCents$tier", type = if (tier != null) "SUBSCRIPTION" else "DONATION", user = null,
        timestamp = 0, expiresAt = 0, title = "Alice", subtitle = null, message = null,
        tier = tier, amountCents = amountCents, audioUrl = null, url = null,
    )
}
