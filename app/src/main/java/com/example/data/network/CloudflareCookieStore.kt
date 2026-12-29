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

    private val webViewCookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val manager = runCatching { CookieManager.getInstance() }.getOrNull() ?: return
            val urlString = url.toString()
            cookies.forEach { cookie ->
                manager.setCookie(urlString, cookie.toString())
            }
            manager.flush()
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val manager = runCatching { CookieManager.getInstance() }.getOrNull() ?: return emptyList()
            val rawHeader = manager.getCookie(url.toString()) ?: return emptyList()
            return rawHeader.split(";").mapNotNull { part ->
                val trimmed = part.trim()
                val eqIndex = trimmed.indexOf('=')
                if (eqIndex <= 0) return@mapNotNull null
                val name = trimmed.substring(0, eqIndex).trim()
                val value = trimmed.substring(eqIndex + 1).trim()
                Cookie.Builder()
                    .name(name)
                    .value(value)
                    .domain(url.host)
                    .path("/")
                    .build()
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
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", USER_AGENT)
                    .header(
                        "Accept",
                        "text/html,application/xhtml+xml,application/xml;q=0.9,application/json;q=0.8,*/*;q=0.7"
                    )
                    .header("Accept-Language", "tr-TR,tr;q=0.9,en-US;q=0.8,en;q=0.7")
                    .build()
                chain.proceed(req)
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
        val lowerBody = body.take(6000).lowercase()
        val hasChallengeMarkers = lowerBody.contains("just a moment") ||
            lowerBody.contains("cf-browser-verification") ||
            lowerBody.contains("challenge-platform") ||
            lowerBody.contains("turnstile") ||
            lowerBody.contains("güvenlik doğrulaması yapılıyor") ||
            lowerBody.contains("checking your browser")
        if (hasChallengeMarkers) return true
        return (statusCode == 403 || statusCode == 503) &&
            (server.contains("cloudflare") || headers["CF-RAY"] != null)
    }
}
