package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Build
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.network.CloudflareChallengeTask
import com.example.data.network.CloudflareCookieStore
import com.example.data.network.WebViewHtmlFetcher
import com.example.i18n.LocalAppStrings
import kotlinx.coroutines.delay
import org.json.JSONTokener
import java.io.ByteArrayInputStream

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CloudflareChallengeSheet(
    task: CloudflareChallengeTask,
    onCleared: (task: CloudflareChallengeTask, renderedHtml: String?, finalUrl: String?) -> Unit,
    onDismiss: () -> Unit,
    queuePosition: Int? = null,
    queueTotal: Int? = null,
    onSkip: (() -> Unit)? = null,
    onMarkDoneManually: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isQueueMode = queuePosition != null && queueTotal != null && queueTotal > 1

    var showWebView by remember(task.targetId, task.challengeUrl) { mutableStateOf(false) }
    var webViewRef by remember(task.targetId, task.challengeUrl) { mutableStateOf<WebView?>(null) }
    var hasNotifiedCleared by remember(task.targetId, task.challengeUrl) { mutableStateOf(false) }
    var pageLoadedOnce by remember(task.targetId, task.challengeUrl) { mutableStateOf(false) }
    var mainFrameError by remember(task.targetId, task.challengeUrl) { mutableStateOf<String?>(null) }
    var rendererCrashed by remember(task.targetId, task.challengeUrl) { mutableStateOf(false) }
    var reloadNonce by remember(task.targetId, task.challengeUrl) { mutableStateOf(0) }

    fun finishWithDomCapture(wv: WebView?) {
        if (hasNotifiedCleared) return
        hasNotifiedCleared = true
        runCatching { CookieManager.getInstance().flush() }
        if (wv == null || rendererCrashed) {
            onCleared(task, null, task.challengeUrl)
            return
        }
        val currentUrl = wv.url ?: task.challengeUrl
        val dispatched = runCatching {
            wv.evaluateJavascript("document.documentElement.outerHTML") { raw ->
                val decoded = runCatching {
                    if (raw.isNullOrBlank() || raw == "null") null
                    else JSONTokener(raw).nextValue() as? String
                }.getOrNull()
                onCleared(task, decoded, currentUrl)
            }
            true
        }.getOrDefault(false)
        if (!dispatched) {
            onCleared(task, null, currentUrl)
        }
    }

    // Auto-reveal WebView after a short delay if interactive verification (e.g. Turnstile checkbox) is needed
    LaunchedEffect(task.targetId, task.challengeUrl) {
        delay(3200)
        if (!hasNotifiedCleared) {
            showWebView = true
        }
    }

    LaunchedEffect(task.targetId, task.challengeUrl) {
        delay(1400)
        while (!hasNotifiedCleared) {
            val hasCfCookie = CloudflareCookieStore.hasClearanceCookie(task.domain)
            val wv = webViewRef
            if (wv != null && !rendererCrashed && pageLoadedOnce && mainFrameError == null) {
                runCatching {
                    wv.evaluateJavascript(
                        "(function(){var t=(document.title||'').toLowerCase();var u=(location.href||'').toLowerCase();var b=(document.body?document.body.innerText:'').trim();var hasDom=!!document.querySelector('#challenge-running,#challenge-form,#cf-challenge-running,.cf-browser-verification');return JSON.stringify({title:t,url:u,len:b.length,head:b.slice(0,500).toLowerCase(),dom:hasDom});})();"
                    ) { raw ->
                        val decoded = runCatching {
                            if (raw.isNullOrBlank() || raw == "null") null
                            else org.json.JSONObject(JSONTokener(raw).nextValue() as String)
                        }.getOrNull() ?: return@evaluateJavascript
                        val title = decoded.optString("title")
                        val currentUrl = decoded.optString("url")
                        val bodyLen = decoded.optInt("len", 0)
                        val head = decoded.optString("head")
                        val hasDom = decoded.optBoolean("dom", false)
                        val isDeadOrSeized = CloudflareCookieStore.isSeizedOrErrorPage(currentUrl, "$title $head")
                        if (isDeadOrSeized) {
                            mainFrameError = "Offline / Seized"
                            showWebView = true
                            return@evaluateJavascript
                        }
                        val isErrorTitle = title.contains("404") ||
                            title.contains("not found") ||
                            title.contains("bulunamadı") ||
                            title.contains("error")
                        val stillChallenge = hasDom ||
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
                        if (!stillChallenge && !isErrorTitle && (hasCfCookie || bodyLen > 1_200)) {
                            finishWithDomCapture(wv)
                        }
                    }
                }
            }
            delay(950)
        }
    }

    DisposableEffect(task.targetId, task.challengeUrl) {
        onDispose {
            runCatching {
                webViewRef?.let { wv ->
                    wv.stopLoading()
                    wv.webChromeClient = null
                    wv.webViewClient = WebViewClient()
                    (wv.parent as? android.view.ViewGroup)?.removeView(wv)
                    wv.removeAllViews()
                    wv.destroy()
                }
            }
            webViewRef = null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        modifier = Modifier.testTag("cloudflare_challenge_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(560.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
        ) {
            if (isQueueMode && queuePosition != null && queueTotal != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${strings.verificationTaskProgressLabel} $queuePosition / $queueTotal",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${((queuePosition.toFloat() / queueTotal.toFloat()) * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { (queuePosition.toFloat() / queueTotal.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(99.dp))
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = "${task.targetName} • ${task.domain}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                IconButton(
                    onClick = { showWebView = !showWebView },
                    modifier = Modifier.testTag("cloudflare_webview_toggle_button")
                ) {
                    Icon(
                        imageVector = if (showWebView) {
                            Icons.Outlined.VisibilityOff
                        } else {
                            Icons.Outlined.Visibility
                        },
                        contentDescription = strings.cfToggleWebViewCd,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.background)
            ) {
                if (!rendererCrashed) {
                    key(task.targetId, task.challengeUrl, reloadNonce) {
                        AndroidView(
                            factory = { context ->
                                WebView(context).apply {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                                    }
                                    val cookieManager = CookieManager.getInstance()
                                    cookieManager.setAcceptCookie(true)
                                    cookieManager.setAcceptThirdPartyCookies(this, true)

                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.useWideViewPort = true
                                    settings.loadWithOverviewMode = true
                                    settings.mediaPlaybackRequiresUserGesture = true
                                    settings.setSupportMultipleWindows(false)
                                    settings.javaScriptCanOpenWindowsAutomatically = false
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        settings.safeBrowsingEnabled = false
                                    }

                                    webChromeClient = WebChromeClient()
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
                                                if (reqUrl.isNotBlank() &&
                                                    WebViewHtmlFetcher.shouldDropHeavyMediaOrAd(task.domain, reqUrl)
                                                ) {
                                                    return WebResourceResponse(
                                                        "text/plain",
                                                        "utf-8",
                                                        ByteArrayInputStream(ByteArray(0))
                                                    )
                                                }
                                            }
                                            return super.shouldInterceptRequest(view, request)
                                        }

                                        override fun onPageStarted(
                                            view: WebView?,
                                            url: String?,
                                            favicon: Bitmap?
                                        ) {
                                            super.onPageStarted(view, url, favicon)
                                            mainFrameError = null
                                        }

                                        override fun onReceivedError(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                            error: android.webkit.WebResourceError?
                                        ) {
                                            super.onReceivedError(view, request, error)
                                            if (request?.isForMainFrame == true) {
                                                mainFrameError = error?.description?.toString().orEmpty().ifBlank { "Load error" }
                                                showWebView = true
                                            }
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            super.onPageFinished(view, url)
                                            pageLoadedOnce = true
                                            runCatching { CookieManager.getInstance().flush() }
                                        }

                                        override fun onRenderProcessGone(
                                            view: WebView?,
                                            detail: RenderProcessGoneDetail?
                                        ): Boolean {
                                            WebViewHtmlFetcher.recordRendererCrash()
                                            rendererCrashed = true
                                            mainFrameError = "WebView renderer reset"
                                            showWebView = true
                                            webViewRef = null
                                            runCatching {
                                                view?.stopLoading()
                                                view?.webChromeClient = null
                                                (view?.parent as? android.view.ViewGroup)?.removeView(view)
                                                view?.removeAllViews()
                                                view?.destroy()
                                            }
                                            return true
                                        }
                                    }
                                    loadUrl(task.challengeUrl)
                                    webViewRef = this
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(if (showWebView) 1f else 0f)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = strings.cfRendererResetTitle,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        FilledTonalButton(
                            onClick = {
                                rendererCrashed = false
                                mainFrameError = null
                                pageLoadedOnce = false
                                reloadNonce++
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("cloudflare_reload_webview_button")
                        ) {
                            Text(strings.cfRendererResetAction)
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = !showWebView,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(48.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 4.dp
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = strings.cfSolvingTitle,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = strings.cfSolvingDesc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        TextButton(
                            onClick = { showWebView = true },
                            modifier = Modifier.testTag("cloudflare_open_webview_text_btn")
                        ) {
                            Text(strings.cfOpenWebView)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("cloudflare_dismiss_button")
                ) {
                    Text(if (isQueueMode) strings.verificationTaskStop else strings.cfCancel)
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showWebView && onMarkDoneManually != null) {
                        FilledTonalButton(
                            onClick = {
                                hasNotifiedCleared = true
                                CookieManager.getInstance().flush()
                                onMarkDoneManually()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("cloudflare_mark_done_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.verificationTaskMarkDone, maxLines = 1)
                        }
                    }
                    if (isQueueMode && onSkip != null) {
                        TextButton(
                            onClick = onSkip,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("cloudflare_skip_button")
                        ) {
                            Text(strings.verificationTaskSkip)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Outlined.SkipNext,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
