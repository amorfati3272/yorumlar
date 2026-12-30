package com.example.data.network

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.view.View
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.net.URI

internal sealed interface WebViewFetchResult {
    data class Success(val html: String, val finalUrl: String) : WebViewFetchResult
    data class ChallengeRequired(val url: String) : WebViewFetchResult
    data class Failure(val reason: String) : WebViewFetchResult
}

internal object WebViewHtmlFetcher {
    @Volatile
    private var appContext: Context? = null

    private val gate = Semaphore(permits = 1)

    private val MEDIA_STREAM_EXTENSIONS = listOf(
        ".mp4", ".m3u8", ".ts", ".webm", ".mkv", ".avi", ".mov", ".flv",
        ".mp3", ".ogg", ".wav", ".aac"
    )

    private val STATIC_ASSET_EXTENSIONS = listOf(
        ".woff", ".woff2", ".ttf", ".otf", ".eot",
        ".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg", ".ico", ".bmp"
    )

    private val BLOCKED_THIRD_PARTY_HOSTS = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "googletagmanager.com", "google-analytics.com", "facebook.net",
        "mc.yandex.ru", "yandex.ru", "popads.net", "popcash.net",
        "mgid.com", "taboola.com", "outbrain.com", "exoclick.com",
        "juicyads.com", "vidmoly.", "sibnet.", "filemoon.", "dood.",
        "streamtape.", "mixdrop.", "voe.sx", "uqload.", "ok.ru",
        "vk.com", "my.mail.ru", "dailymotion.com", "youtube.com",
        "youtu.be", "jwplatform.com", "jwpcdn.com"
    )

    fun init(context: Context) {
        appContext = context.applicationContext ?: context
    }

    fun isAvailable(): Boolean = appContext != null

    internal fun shouldDropHeavyMediaOrAd(mainHost: String, reqUrl: String): Boolean {
        val lower = reqUrl.lowercase()
        if (lower.startsWith("data:") || lower.startsWith("blob:")) return false
        if (lower.contains("challenges.cloudflare.com") || lower.contains("/cdn-cgi/")) return false
        val pathOnly = lower.substringBefore("?").substringBefore("#")
        if (MEDIA_STREAM_EXTENSIONS.any { pathOnly.endsWith(it) }) return true
        val reqHost = runCatching { URI(lower).host.orEmpty() }.getOrDefault("")
        if (reqHost.isBlank()) return false
        if (mainHost.isNotBlank() && ScraperUtils.rootDomainOf(reqHost) == ScraperUtils.rootDomainOf(mainHost)) {
            return false
        }
        return BLOCKED_THIRD_PARTY_HOSTS.any { frag ->
            reqHost == frag || reqHost.endsWith(".$frag") || (frag.endsWith(".") && reqHost.contains(frag))
        }
    }

    internal fun shouldDropSubresource(mainHost: String, reqUrl: String): Boolean {
        if (shouldDropHeavyMediaOrAd(mainHost, reqUrl)) return true
        val lower = reqUrl.lowercase()
        if (lower.startsWith("data:") || lower.startsWith("blob:")) return false
        if (lower.contains("challenges.cloudflare.com") || lower.contains("/cdn-cgi/")) return false
        val pathOnly = lower.substringBefore("?").substringBefore("#")
        return STATIC_ASSET_EXTENSIONS.any { pathOnly.endsWith(it) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun fetchHtml(
        url: String,
        timeoutMs: Long = 6_800L,
        fastBailOnTurnstileMs: Long = 3_000L,
        scrollForComments: Boolean = false,
        clickSelector: String = ""
    ): WebViewFetchResult? {
        val ctx = appContext ?: return null
        return gate.withPermit {
            try {
                withTimeoutOrNull(timeoutMs) {
                    runWebViewFetch(ctx, url, timeoutMs, fastBailOnTurnstileMs, scrollForComments, clickSelector)
                } ?: WebViewFetchResult.ChallengeRequired(url)
            } finally {
                delay(80)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun runWebViewFetch(
        ctx: Context,
        url: String,
        timeoutMs: Long,
        fastBailOnTurnstileMs: Long,
        scrollForComments: Boolean,
        clickSelector: String = ""
    ): WebViewFetchResult = withContext(Dispatchers.Main) {
        var webView: WebView? = null
        var renderProcessCrashed = false
        val mainHost = runCatching { URI(url).host.orEmpty() }.getOrDefault("")
        try {
            var pageFinishedOnce = false
            var mainFrameError: String? = null
            var mainFrameHttpStatus: Int? = null
            var currentUrl = url
            var didTriggerCommentScroll = false
            var nonChallengeReadyAt = 0L

            val wv = WebView(ctx).apply {
                setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                val cm = runCatching { CookieManager.getInstance() }.getOrNull()
                cm?.setAcceptCookie(true)
                cm?.setAcceptThirdPartyCookies(this, true)

                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.loadsImagesAutomatically = false
                settings.blockNetworkImage = true
                settings.mediaPlaybackRequiresUserGesture = true
                settings.setSupportMultipleWindows(false)
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    settings.safeBrowsingEnabled = false
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean = false

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        if (request != null && !request.isForMainFrame) {
                            val reqUrl = request.url?.toString().orEmpty()
                            if (reqUrl.isNotBlank() && shouldDropSubresource(mainHost, reqUrl)) {
                                return WebResourceResponse(
                                    "text/plain",
                                    "utf-8",
                                    ByteArrayInputStream(ByteArray(0))
                                )
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        if (request?.isForMainFrame == true) {
                            mainFrameError = error?.description?.toString().orEmpty().ifBlank { "WebView error" }
                        }
                    }

                    override fun onReceivedHttpError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        errorResponse: WebResourceResponse?
                    ) {
                        if (request?.isForMainFrame == true && errorResponse != null) {
                            mainFrameHttpStatus = errorResponse.statusCode
                        }
                    }

                    override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                        if (!finishedUrl.isNullOrBlank()) currentUrl = finishedUrl
                        pageFinishedOnce = true
                        runCatching { CookieManager.getInstance()?.flush() }
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?
                    ): Boolean {
                        renderProcessCrashed = true
                        return true
                    }
                }
                loadUrl(url)
            }
            webView = wv

            val startedAt = System.currentTimeMillis()
            while (System.currentTimeMillis() - startedAt < timeoutMs - 300L) {
                if (renderProcessCrashed) {
                    return@withContext WebViewFetchResult.Failure("WebView renderer reset")
                }

                val err = mainFrameError
                if (err != null) {
                    val friendly = if (err.contains("ERR_NAME_NOT_RESOLVED", ignoreCase = true)) {
                        val host = runCatching { URI(url).host.orEmpty() }.getOrDefault("")
                        "Unable to resolve host \"$host\""
                    } else {
                        err
                    }
                    return@withContext WebViewFetchResult.Failure(friendly)
                }

                val status = mainFrameHttpStatus
                if (status != null && status == 404) {
                    return@withContext WebViewFetchResult.Failure("HTTP 404")
                }

                if (pageFinishedOnce && !renderProcessCrashed) {
                    val probeJson = evaluateString(
                        wv,
                        "(function(){var t=(document.title||'').toLowerCase();var u=(location.href||'').toLowerCase();var b=(document.body?document.body.innerText:'').trim();var hasDom=!!document.querySelector('#challenge-running,#challenge-form,#cf-challenge-running,.cf-browser-verification');var hasTs=!!document.querySelector('.cf-turnstile,iframe[src*=\"challenges.cloudflare.com\"],input[name=\"cf-turnstile-response\"]');var cCount=document.querySelectorAll('.comment-item,.yorum-item,.yorum,.wpd-comment,.wc-comment,.comment-body,.commentlist li,#comments li,#yorumlar li,.yorum-satir,.yorum-box,.comment-box').length;var linkCount=document.querySelectorAll('a[href]').length;return JSON.stringify({title:t,url:u,len:b.length,head:b.slice(0,500).toLowerCase(),dom:hasDom,ts:hasTs,cc:cCount,lc:linkCount});})();"
                    )
                    if (renderProcessCrashed) {
                        return@withContext WebViewFetchResult.Failure("WebView renderer reset")
                    }
                    val decoded = probeJson?.let { raw ->
                        runCatching { JSONObject(raw) }.getOrNull()
                    }
                    if (decoded != null) {
                        val title = decoded.optString("title")
                        val curUrl = decoded.optString("url").ifBlank { currentUrl }
                        val bodyLen = decoded.optInt("len", 0)
                        val head = decoded.optString("head")
                        val hasDom = decoded.optBoolean("dom", false)
                        val hasTurnstile = decoded.optBoolean("ts", false)
                        val commentCount = decoded.optInt("cc", 0)
                        val linkCount = decoded.optInt("lc", 0)

                        if (CloudflareCookieStore.isSeizedOrErrorPage(curUrl, "$title $head")) {
                            return@withContext WebViewFetchResult.Failure("Blocked/Seized")
                        }

                        val isChallengeDom = hasDom ||
                            title.contains("just a moment") ||
                            title.contains("attention required") ||
                            title.contains("güvenlik doğrulaması") ||
                            title.contains("security check") ||
                            title.contains("ddos-guard") ||
                            (bodyLen < 1_000 && (
                                head.contains("checking your browser") ||
                                    head.contains("güvenlik doğrulaması") ||
                                    head.contains("verify you are human") ||
                                    head.contains("verifying you are human") ||
                                    head.contains("enable javascript and cookies") ||
                                    head.contains("please wait while we verify")
                                ))

                        val host = runCatching { URI(curUrl).host.orEmpty() }.getOrDefault("")
                        val hasCfCookie = host.isNotBlank() && CloudflareCookieStore.hasClearanceCookie(host)
                        val now = System.currentTimeMillis()

                        if (!isChallengeDom && (bodyLen > 350 || (hasCfCookie && bodyLen > 120))) {
                            if (nonChallengeReadyAt == 0L) nonChallengeReadyAt = now

                            if (scrollForComments && !didTriggerCommentScroll) {
                                didTriggerCommentScroll = true
                                val quotedRuleSel = if (clickSelector.isNotBlank()) {
                                    JSONObject.quote(clickSelector)
                                } else {
                                    "\"\""
                                }
                                evaluateString(
                                    wv,
                                    "(function(){try{var c=document.querySelector('#comments,#yorumlar,.comments-container,.yorum-alani,.yorumlar-listesi,#disqus_thread,.comment-list');if(c&&c.scrollIntoView){c.scrollIntoView({behavior:'instant',block:'center'});}else{window.scrollTo(0,Math.floor((document.body?document.body.scrollHeight:2000)*0.72));}window.dispatchEvent(new Event('scroll'));var ruleSel=$quotedRuleSel;if(ruleSel){try{var rBtns=document.querySelectorAll(ruleSel);for(var j=0;j<rBtns.length;j++){if(!rBtns[j].closest('form')){try{rBtns[j].click();}catch(e){}}}}catch(e){}}var btns=document.querySelectorAll('button,[role=\"button\"],.load-comments,.show-comments,.yorum-goster,.spoiler-toggle,.spoiler-btn');for(var i=0;i<btns.length;i++){var txt=(btns[i].innerText||'').toLowerCase();if(/yorum|comment|spoiler|göster|yükle|show|load/.test(txt)&&!btns[i].closest('form')){try{btns[i].click();}catch(e){}}}}catch(e){}return 'ok';})();"
                                )
                                delay(450)
                                continue
                            }

                            val readyAge = now - nonChallengeReadyAt
                            val shouldWaitMore = if (scrollForComments) {
                                commentCount == 0 && readyAge < 1_800L && (now - startedAt < timeoutMs - 1_200L)
                            } else {
                                linkCount < 4 && readyAge < 850L && (now - startedAt < timeoutMs - 1_000L)
                            }

                            if (!shouldWaitMore) {
                                delay(if (scrollForComments) 250L else 280L)
                                if (renderProcessCrashed) {
                                    return@withContext WebViewFetchResult.Failure("WebView renderer reset")
                                }
                                val html = evaluateString(wv, "document.documentElement.outerHTML")
                                runCatching { CookieManager.getInstance()?.flush() }
                                if (!html.isNullOrBlank() && html.length > 350) {
                                    return@withContext WebViewFetchResult.Success(html, wv.url ?: curUrl)
                                }
                            }
                        }

                        val elapsed = now - startedAt
                        if ((hasTurnstile || isChallengeDom) && elapsed >= fastBailOnTurnstileMs && hasTurnstile) {
                            runCatching { CookieManager.getInstance()?.flush() }
                            return@withContext WebViewFetchResult.ChallengeRequired(wv.url ?: curUrl)
                        }
                    }
                }
                delay(320)
            }

            runCatching { CookieManager.getInstance()?.flush() }
            if (renderProcessCrashed) {
                WebViewFetchResult.Failure("WebView renderer reset")
            } else {
                WebViewFetchResult.ChallengeRequired(wv.url ?: currentUrl)
            }
        } catch (t: Throwable) {
            WebViewFetchResult.Failure(t.localizedMessage ?: "WebView error")
        } finally {
            withContext(NonCancellable + Dispatchers.Main) {
                runCatching {
                    webView?.let { wv ->
                        wv.stopLoading()
                        wv.webChromeClient = null
                        if (!renderProcessCrashed) {
                            wv.loadUrl("about:blank")
                        }
                        wv.removeAllViews()
                        wv.destroy()
                    }
                }
            }
        }
    }

    private suspend fun evaluateString(webView: WebView, script: String): String? =
        kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            runCatching {
                webView.evaluateJavascript(script) { raw ->
                    val decoded = runCatching {
                        if (raw.isNullOrBlank() || raw == "null") null
                        else JSONTokener(raw).nextValue() as? String
                    }.getOrNull()
                    if (cont.isActive) cont.resume(decoded) {}
                }
            }.onFailure {
                if (cont.isActive) cont.resume(null) {}
            }
        }
}
