package io.github.jordanwoodson.tinyscreen.net

import android.webkit.CookieManager
import android.webkit.WebStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

object Http {
    const val MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 16; motorola edge 2025) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/141.0.0.0 Mobile Safari/537.36"
    const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    /** Every connection's socket, so a switch to another network can close the ones left behind ([NetworkMonitor]). */
    val sockets = RouteSockets()

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .socketFactory(sockets)
            .cookieJar(WebViewCookieJar)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .pingInterval(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val req = chain.request()
                if (req.header("User-Agent") == null) {
                    chain.proceed(req.newBuilder().header("User-Agent", MOBILE_UA).build())
                } else {
                    chain.proceed(req)
                }
            }
            .build()
    }

    /**
     * For audio and video. A live stream has only seconds buffered, so a connection that stops
     * answering is given up on well before that runs out and the player tries again on a new one.
     * Shares [client]'s connections and sockets.
     */
    val mediaClient: OkHttpClient by lazy {
        client.newBuilder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .pingInterval(10, TimeUnit.SECONDS)
            .build()
    }

    /** Client without the WebView cookie jar, for public lookups that don't need destiny.gg's session. */
    val publicClient: OkHttpClient by lazy {
        client.newBuilder().cookieJar(CookieJar.NO_COOKIES).build()
    }

    suspend fun getString(
        url: String,
        headers: Map<String, String> = emptyMap(),
        okClient: OkHttpClient = client,
    ): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()
        okClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw HttpException(resp.code, url)
            resp.body!!.string()
        }
    }

    suspend fun getString(
        url: HttpUrl,
        headers: Map<String, String> = emptyMap(),
        okClient: OkHttpClient = client,
    ): String = getString(url.toString(), headers, okClient)
}

class HttpException(val code: Int, url: String) : IOException("HTTP $code for $url")

/** True when [host] is [domain] itself or one of its subdomains, never a lookalike such as `x<domain>`. */
fun isHostOrSubdomain(host: String?, domain: String): Boolean {
    val h = host?.lowercase()?.removeSuffix(".") ?: return false
    val d = domain.lowercase().removeSuffix(".")
    return h == d || h.endsWith(".$d")
}

/** destiny.gg itself or one of its subdomains, never a lookalike such as xdestiny.gg. */
fun isDestinyHost(host: String?): Boolean = isHostOrSubdomain(host, "destiny.gg")

/**
 * Shares cookies between OkHttp and WebView, so signing in through the destiny.gg login page
 * in a WebView also authenticates the chat socket and API calls.
 */
object WebViewCookieJar : CookieJar {
    private val manager: CookieManager by lazy {
        CookieManager.getInstance().apply { setAcceptCookie(true) }
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (!isDestinyHost(url.host)) return
        val target = url.toString()
        cookies.forEach { manager.setCookie(target, it.toString()) }
        manager.flush()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!isDestinyHost(url.host)) return emptyList()
        val header = manager.getCookie(url.toString()) ?: return emptyList()
        return header.split(";").mapNotNull { Cookie.parse(url, it.trim()) }
    }

    fun cookieHeader(url: String): String? = manager.getCookie(url)

    fun clearAll(onDone: () -> Unit = {}) {
        runCatching { WebStorage.getInstance().deleteAllData() }
        manager.removeAllCookies { manager.flush(); onDone() }
    }

    /**
     * Signs out of destiny.gg alone: expires its cookies (host-only and domain-wide, path `/`) and keeps
     * every other site's, such as Kick's or Twitch's in their web chats.
     */
    fun clearDestinyGg(onDone: () -> Unit = {}) {
        clearSiteCookies(
            urls = listOf("https://www.destiny.gg", "https://destiny.gg", "https://chat.destiny.gg"),
            domains = listOf(".destiny.gg"),
        )
        onDone()
    }

    /** Signs out of a single platform's web chat cookies without disturbing other sites. */
    fun clearPlatform(platform: String, onDone: () -> Unit = {}) {
        val (urls, domains) = platformCookieTargets(platform) ?: run {
            onDone()
            return
        }
        clearSiteCookies(urls, domains)
        onDone()
    }

    /** Signs out of all platform chat sessions while keeping destiny.gg's session intact. */
    fun clearAllPlatforms(onDone: () -> Unit = {}) {
        for (platform in PLATFORM_COOKIES.keys) {
            val (urls, domains) = PLATFORM_COOKIES.getValue(platform)
            clearSiteCookies(urls, domains, flush = false)
        }
        manager.flush()
        onDone()
    }

    private fun clearSiteCookies(urls: List<String>, domains: List<String>, flush: Boolean = true) {
        for (url in urls) {
            val names = manager.getCookie(url).orEmpty().split(";")
                .map { it.substringBefore('=').trim() }
                .filter { it.isNotEmpty() }
            names.forEach { name ->
                manager.setCookie(url, "$name=; Max-Age=0; Path=/; Secure")
                manager.setCookie(url, "$name=; Max-Age=0; Path=/")
                domains.forEach { domain ->
                    manager.setCookie(url, "$name=; Max-Age=0; Path=/; Secure; Domain=$domain")
                    manager.setCookie(url, "$name=; Max-Age=0; Path=/; Domain=$domain")
                }
            }
        }
        if (flush) manager.flush()
    }

    internal fun platformCookieTargets(platform: String): Pair<List<String>, List<String>>? =
        PLATFORM_COOKIES[platform.lowercase()]

    private val PLATFORM_COOKIES = mapOf(
        "kick" to (listOf("https://kick.com", "https://www.kick.com", "https://id.kick.com") to listOf(".kick.com")),
        "twitch" to (listOf("https://www.twitch.tv", "https://twitch.tv", "https://id.twitch.tv", "https://passport.twitch.tv") to listOf(".twitch.tv")),
        "youtube" to (listOf("https://www.youtube.com", "https://m.youtube.com", "https://youtube.com", "https://accounts.google.com", "https://www.google.com") to listOf(".youtube.com", ".google.com")),
        "rumble" to (listOf("https://rumble.com", "https://www.rumble.com", "https://auth.rumble.com") to listOf(".rumble.com")),
        "facebook" to (listOf("https://www.facebook.com", "https://m.facebook.com", "https://facebook.com") to listOf(".facebook.com")),
    )
}
