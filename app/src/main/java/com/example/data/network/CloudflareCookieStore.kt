package com.example.data.network

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit

object CloudflareCookieStore {
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"

    @Volatile
    private var runtimeUserAgent: String = USER_AGENT

    val currentUserAgent: String
        get() = runtimeUserAgent

    fun init(context: Context) {
        val appCtx = context.applicationContext ?: context
        runCatching {
            val defaultUa = WebSettings.getDefaultUserAgent(appCtx)
            if (!defaultUa.isNullOrBlank()) {
                runtimeUserAgent = defaultUa
            }
        }
        runCatching {
            CookieManager.getInstance()?.setAcceptCookie(true)
        }
        WebViewHtmlFetcher.init(appCtx)
    }

    private val cookieLock = Any()

    private fun cookieLookupUrlsForHost(host: String): List<String> {
        val clean = host.lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore("?")
            .trim()
        if (clean.isBlank()) return emptyList()
        val bare = clean.removePrefix("www.").removePrefix("m.")
        val rootHost = ScraperUtils.rootDomainOf(clean)
        return linkedSetOf<String>().apply {
            add("https://$clean/")
            if (bare.isNotBlank() && bare != clean) add("https://$bare/")
            if (bare.isNotBlank() && !clean.startsWith("www.")) add("https://www.$bare/")
            if (rootHost.isNotBlank()) add("https://$rootHost/")
        }.toList()
    }

    private val webViewCookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            synchronized(cookieLock) {
                runCatching {
                    val manager = CookieManager.getInstance() ?: return
                    val urlString = url.toString()
                    cookies.forEach { cookie ->
                        manager.setCookie(urlString, cookie.toString())
                    }
                    manager.flush()
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            return synchronized(cookieLock) {
                runCatching {
                    val manager = CookieManager.getInstance() ?: return@runCatching emptyList()
                    val byName = LinkedHashMap<String, Cookie>()
                    val urlsToQuery = (cookieLookupUrlsForHost(url.host) + url.toString()).distinct()
                    for (candidateUrl in urlsToQuery) {
                        val rawHeader = manager.getCookie(candidateUrl) ?: continue
                        rawHeader.split(";").forEach { part ->
                            val trimmed = part.trim()
                            val eqIndex = trimmed.indexOf('=')
                            if (eqIndex <= 0) return@forEach
                            val name = trimmed.substring(0, eqIndex).trim()
                            val value = trimmed.substring(eqIndex + 1).trim()
                            if (name.isBlank()) return@forEach
                            runCatching {
                                Cookie.Builder()
                                    .name(name)
                                    .value(value)
                                    .domain(url.host)
                                    .path("/")
                                    .build()
                            }.getOrNull()?.let { byName[name] = it }
                        }
                    }
                    byName.values.toList()
                }.getOrDefault(emptyList())
            }
        }
    }

    val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .cookieJar(webViewCookieJar)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val orig = chain.request()
                val builder = orig.newBuilder()
                val isJsonReq = orig.header("Accept")?.contains("application/json", ignoreCase = true) == true ||
                    orig.url.encodedPath.endsWith(".json") ||
                    orig.url.host.startsWith("api.") ||
                    orig.url.host.startsWith("graphql.") ||
                    orig.url.host.startsWith("caching.graphql.")
                if (orig.header("User-Agent") == null) {
                    builder.header("User-Agent", runtimeUserAgent)
                }
                if (orig.header("Accept") == null) {
                    builder.header(
                        "Accept",
                        "text/html,application/xhtml+xml,application/xml;q=0.9,application/json;q=0.8,*/*;q=0.7"
                    )
                }
                if (orig.header("Accept-Language") == null) {
                    builder.header("Accept-Language", "tr-TR,tr;q=0.9,en-US;q=0.8,en;q=0.7")
                }
                if (!isJsonReq) {
                    if (orig.header("Sec-Fetch-Dest") == null) builder.header("Sec-Fetch-Dest", "document")
                    if (orig.header("Sec-Fetch-Mode") == null) builder.header("Sec-Fetch-Mode", "navigate")
                    if (orig.header("Sec-Fetch-Site") == null) builder.header("Sec-Fetch-Site", "none")
                    if (orig.header("Upgrade-Insecure-Requests") == null) builder.header("Upgrade-Insecure-Requests", "1")
                }
                chain.proceed(builder.build())
            }
            .addNetworkInterceptor { chain ->
                val response = chain.proceed(chain.request())
                val location = response.header("Location")
                if (response.isRedirect && location != null && location.startsWith("http://", ignoreCase = true)) {
                    response.newBuilder()
                        .header("Location", "https://" + location.substring(7))
                        .build()
                } else {
                    response
                }
            }
            .addInterceptor(logging)
            .build()
    }

    fun hasClearanceCookie(domain: String): Boolean {
        val manager = runCatching { CookieManager.getInstance() }.getOrNull() ?: return false
        return cookieLookupUrlsForHost(domain).any { candidate ->
            val header = manager.getCookie(candidate).orEmpty()
            header.contains("cf_clearance=", ignoreCase = true) ||
                header.contains("__cf_bm=", ignoreCase = true)
        }
    }

    private val TITLE_REGEX = Regex("(?is)<title[^>]*>(.*?)</title>")

    fun isCloudflareChallenge(statusCode: Int, headers: Headers, body: String): Boolean {
        val server = headers["Server"].orEmpty().lowercase()
        val cfMitigated = headers["cf-mitigated"].orEmpty().lowercase()
        if (cfMitigated.contains("challenge")) return true

        val sample = body.take(16_000)
        val lowerBody = sample.lowercase()
        val titleText = TITLE_REGEX.find(sample)?.groupValues?.get(1)?.trim()?.lowercase().orEmpty()

        if (statusCode == 202 && (
                lowerBody.contains("awswaf") ||
                    lowerBody.contains("challenge.js") ||
                    lowerBody.contains("aws-waf") ||
                    headers["x-amzn-waf-action"] != null
                )
        ) {
            return true
        }

        val hasChallengeTitle = titleText.contains("just a moment") ||
            titleText.contains("attention required") ||
            titleText.contains("güvenlik doğrulaması") ||
            titleText.contains("ddos-guard") ||
            titleText.contains("security check") ||
            titleText == "access denied"

        val hasHardChallengeDom = lowerBody.contains("window._cf_chl_opt") ||
            lowerBody.contains("cf-challenge-running") ||
            lowerBody.contains("cf-browser-verification") ||
            lowerBody.contains("id=\"challenge-form\"") ||
            lowerBody.contains("id='challenge-form'") ||
            lowerBody.contains("id=\"challenge-running\"") ||
            lowerBody.contains("px-captcha") ||
            lowerBody.contains("geo.captcha-delivery.com") ||
            lowerBody.contains("incapsula incident") ||
            lowerBody.contains("sucuri website firewall") ||
            lowerBody.contains("enable javascript and cookies to continue") ||
            lowerBody.contains("attention required! | cloudflare")

        if (hasChallengeTitle || hasHardChallengeDom) return true

        // Avoid false positives on large HTTP 200 pages that merely mention words like
        // "just a moment", "turnstile", or "human verification" in reviews or login widgets.
        val isBlockedStatus = statusCode == 403 || statusCode == 429 || statusCode == 503
        if (isBlockedStatus && (
                server.contains("cloudflare") ||
                    server.contains("ddos-guard") ||
                    server.contains("sucuri") ||
                    headers["CF-RAY"] != null ||
                    headers["X-DataDome"] != null ||
                    headers["X-PX-Blocked"] != null
                )
        ) {
            return true
        }

        if (body.length <= 28_000) {
            val hasSoftChallengeMarker = lowerBody.contains("checking your browser") ||
                lowerBody.contains("please wait while we verify your access") ||
                lowerBody.contains("güvenlik doğrulaması yapılıyor") ||
                lowerBody.contains("verify you are human") ||
                lowerBody.contains("verifying you are human") ||
                lowerBody.contains("pardon our interruption") ||
                lowerBody.contains("access to this page has been denied") ||
                lowerBody.contains("datadome") ||
                lowerBody.contains("perimeterx") ||
                lowerBody.contains("/cdn-cgi/challenge-platform/")
            if (hasSoftChallengeMarker && (isBlockedStatus || statusCode == 200)) return true
        }

        return false
    }

    private val SEIZED_HOST_MARKERS = listOf(
        "alliance4creativity.com",
        "btk.gov.tr",
        "tib.gov.tr",
        "erisimengellendi",
        "sedoparking.com",
        "parkingcrew.net",
        "dan.com",
        "hugedomains.com"
    )

    private val SEIZED_OR_ERROR_BODY_MARKERS = listOf(
        "net::err_name_not_resolved",
        "net::err_connection",
        "net::err_timed_out",
        "net::err_ssl",
        "web sayfası mevcut değil",
        "webpage not available",
        "alliance for creativity",
        "this domain has been seized",
        "this website has been seized",
        "erişim engellenmiştir",
        "erisim engellenmistir",
        "mahkeme kararı ile erişim",
        "5651 sayılı kanun",
        "domain is parked",
        "buy this domain"
    )

    fun isSeizedOrErrorPage(url: String, body: String): Boolean {
        val lowerUrl = url.lowercase()
        if (SEIZED_HOST_MARKERS.any { lowerUrl.contains(it) }) return true
        val lowerBody = body.take(8_000).lowercase()
        return SEIZED_OR_ERROR_BODY_MARKERS.any { lowerBody.contains(it) }
    }
}
