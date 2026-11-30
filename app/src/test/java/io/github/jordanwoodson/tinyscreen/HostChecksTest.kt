package io.github.jordanwoodson.tinyscreen

import android.webkit.CookieManager
import io.github.jordanwoodson.tinyscreen.net.Http
import io.github.jordanwoodson.tinyscreen.net.WebViewCookieJar
import io.github.jordanwoodson.tinyscreen.net.isDestinyHost
import io.github.jordanwoodson.tinyscreen.net.isHostOrSubdomain
import io.github.jordanwoodson.tinyscreen.stream.resolvers.CloudflareBlockedException
import io.github.jordanwoodson.tinyscreen.stream.resolvers.checkNotChallenge
import io.github.jordanwoodson.tinyscreen.web.firstUrl
import io.github.jordanwoodson.tinyscreen.web.isBigscreenLink
import io.github.jordanwoodson.tinyscreen.web.isHttpUrl
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HostChecksTest {
    @Test
    fun destinyHostIsExactOrASubdomain() {
        assertTrue(isDestinyHost("destiny.gg"))
        assertTrue(isDestinyHost("www.destiny.gg"))
        assertTrue(isDestinyHost("WWW.Destiny.GG"))
        assertTrue(isDestinyHost("cdn.destiny.gg."))
        assertFalse(isDestinyHost("xdestiny.gg"))
        assertFalse(isDestinyHost("evil-destiny.gg"))
        assertFalse(isDestinyHost("destiny.gg.example.com"))
        assertFalse(isDestinyHost("gg"))
        assertFalse(isDestinyHost(""))
        assertFalse(isDestinyHost(null))
    }

    @Test
    fun recognisesBigscreenLinksWithOrWithoutAnEmbed() {
        assertTrue(isBigscreenLink("https://www.destiny.gg/bigscreen"))
        assertTrue(isBigscreenLink("https://destiny.gg/bigscreen#kick/destiny"))
        assertTrue(isBigscreenLink("http://www.destiny.gg/bigscreen?x=1"))
        assertFalse(isBigscreenLink("https://www.destiny.gg/embed/chat"))
        assertFalse(isBigscreenLink("https://xdestiny.gg/bigscreen"))
        assertFalse(isBigscreenLink("https://example.com/bigscreen"))
        assertFalse(isBigscreenLink("javascript:alert(1)//www.destiny.gg/bigscreen"))
    }

    @Test
    fun findsTheLinkInSharedText() {
        assertEquals("https://www.destiny.gg/bigscreen", firstUrl("watch this https://www.destiny.gg/bigscreen now"))
        assertNull(firstUrl("no link here"))
    }

    // One test, because the jar keeps the first CookieManager it sees and Robolectric makes a new one per test
    @Test
    fun cookieJarOnlySharesDestinyGgCookies() {
        val manager = CookieManager.getInstance()
        manager.setCookie("https://xdestiny.gg", "sid=lookalike")
        manager.setCookie("https://www.destiny.gg", "sid=real")

        assertTrue(WebViewCookieJar.loadForRequest("https://xdestiny.gg/embed/chat".toHttpUrl()).isEmpty())
        val sent = WebViewCookieJar.loadForRequest("https://www.destiny.gg/api/chat/me".toHttpUrl())
        assertEquals(listOf("sid" to "real"), sent.map { it.name to it.value })

        val evil = "https://evil-destiny.gg/".toHttpUrl()
        WebViewCookieJar.saveFromResponse(evil, listOf(Cookie.parse(evil, "rememberme=stolen")!!))
        assertNull(manager.getCookie("https://evil-destiny.gg"))

        val dgg = "https://www.destiny.gg/".toHttpUrl()
        WebViewCookieJar.saveFromResponse(dgg, listOf(Cookie.parse(dgg, "rememberme=ok")!!))
        assertTrue(manager.getCookie("https://www.destiny.gg").orEmpty().contains("rememberme=ok"))
    }

    @Test
    fun platformCookieTargetsCoverAllSupportedChatPlatforms() {
        for (platform in listOf("kick", "twitch", "youtube", "rumble", "facebook")) {
            val target = WebViewCookieJar.platformCookieTargets(platform)
            assertTrue("expected cookie target for $platform", target != null && target.first.isNotEmpty() && target.second.isNotEmpty())
        }
        assertNull(WebViewCookieJar.platformCookieTargets("unknown"))
    }

    @Test
    fun hostCheckRequiresADotBoundary() {
        assertTrue(isHostOrSubdomain("x.com", "x.com"))
        assertTrue(isHostOrSubdomain("www.x.com", "x.com"))
        assertFalse(isHostOrSubdomain("dropbox.com", "x.com"))
        assertFalse(isHostOrSubdomain("netflix.com", "x.com"))
        assertTrue(isHostOrSubdomain("usher.ttvnw.net", "ttvnw.net"))
        assertFalse(isHostOrSubdomain("evilttvnw.net", "ttvnw.net"))
        assertTrue(isHostOrSubdomain("rr1---sn.googlevideo.com", "googlevideo.com"))
        assertFalse(isHostOrSubdomain("notgooglevideo.com", "googlevideo.com"))
        assertTrue(isHostOrSubdomain("kick.com", "kick.com"))
        assertFalse(isHostOrSubdomain("notkick.com", "kick.com"))
    }

    @Test
    fun onlyHttpAndHttpsAreAllowedAsExternalUrls() {
        assertTrue(isHttpUrl("https://example.com/path"))
        assertTrue(isHttpUrl("http://example.com"))
        assertFalse(isHttpUrl("tel:123"))
        assertFalse(isHttpUrl("intent://kick.com#Intent;end"))
        assertFalse(isHttpUrl("javascript:alert(1)"))
        assertFalse(isHttpUrl("mailto:user@example.com"))
    }

    @Test
    fun publicClientDoesNotAttachCookies() {
        assertEquals(CookieJar.NO_COOKIES, Http.publicClient.cookieJar)
    }

    @Test
    fun cloudflareChallengeCheckIgnoresJsonResponses() {
        checkNotChallenge("""{"title":"Just a moment with Destiny"}""")
        checkNotChallenge("""  [{"session_title":"Just a moment..."}]""")
        var blocked = false
        try {
            checkNotChallenge("<html><title>Just a moment...</title></html>")
        } catch (_: CloudflareBlockedException) {
            blocked = true
        }
        assertTrue(blocked)
    }
}
