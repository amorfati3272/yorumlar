package com.example.data.network

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit

object CloudflareCookieStore {
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val cookieLock = Any()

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
                    val rawHeader = manager.getCookie(url.toString()) ?: return@runCatching emptyList()
                    rawHeader.split(";").mapNotNull { part ->
                        val trimmed = part.trim()
                        val eqIndex = trimmed.indexOf('=')
                        if (eqIndex <= 0) return@mapNotNull null
                        val name = trimmed.substring(0, eqIndex).trim()
                        val value = trimmed.substring(eqIndex + 1).trim()
                        runCatching {
                            Cookie.Builder()
                                .name(name)
                                .value(value)
                                .domain(url.host)
                                .path("/")
                                .build()
                        }.getOrNull()
                    }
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
            .readTimeout(10, TimeUnit.SECONDS)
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
                    builder.header("User-Agent", USER_AGENT)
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
            .addInterceptor(logging)
            .build()
    }

    fun hasClearanceCookie(domain: String): Boolean {
        val manager = runCatching { CookieManager.getInstance() }.getOrNull() ?: return false
        val cleanDomain = domain.removePrefix("https://").removePrefix("http://").substringBefore("/")
        val cookieHeader = manager.getCookie("https://$cleanDomain") ?: return false
        return cookieHeader.contains("cf_clearance=", ignoreCase = true)
    }

    fun isCloudflareChallenge(statusCode: Int, headers: Headers, body: String): Boolean {
        val server = headers["Server"].orEmpty().lowercase()
        val cfMitigated = headers["cf-mitigated"].orEmpty().lowercase()
        if (cfMitigated.contains("challenge")) return true
        val lowerBody = body.take(8000).lowercase()
        if (statusCode == 202 && (
                lowerBody.contains("awswaf") ||
                    lowerBody.contains("challenge.js") ||
                    lowerBody.contains("aws-waf") ||
                    headers["x-amzn-waf-action"] != null
                )
        ) {
            return true
        }
        val hasChallengeMarkers = lowerBody.contains("just a moment") ||
            lowerBody.contains("cf-browser-verification") ||
            lowerBody.contains("challenge-platform") ||
            lowerBody.contains("turnstile") ||
            lowerBody.contains("güvenlik doğrulaması yapılıyor") ||
            lowerBody.contains("checking your browser") ||
            lowerBody.contains("please wait while we verify your access") ||
            lowerBody.contains("verify you are human") ||
            lowerBody.contains("verifying you are human") ||
            lowerBody.contains("human verification") ||
            lowerBody.contains("pardon our interruption") ||
            lowerBody.contains("access to this page has been denied") ||
            lowerBody.contains("px-captcha") ||
            lowerBody.contains("perimeterx") ||
            lowerBody.contains("geo.captcha-delivery.com") ||
            lowerBody.contains("datadome") ||
            lowerBody.contains("ddos-guard") ||
            lowerBody.contains("incapsula incident") ||
            lowerBody.contains("sucuri website firewall") ||
            lowerBody.contains("enable javascript and cookies to continue") ||
            lowerBody.contains("attention required! | cloudflare")
        if (hasChallengeMarkers) return true
        return (statusCode == 403 || statusCode == 429 || statusCode == 503) &&
            (server.contains("cloudflare") ||
                server.contains("ddos-guard") ||
                server.contains("sucuri") ||
                headers["CF-RAY"] != null ||
                headers["X-DataDome"] != null ||
                headers["X-PX-Blocked"] != null)
    }
}
