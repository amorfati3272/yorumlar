package com.example.data.network

import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.ScrapingTargetEntity
import com.example.data.local.SourceGroups
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.currentCoroutineContext

private class HeadlessWebViewPolicy(val allowed: Boolean) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<HeadlessWebViewPolicy>
}

class CommentScraperEngine {
    private val client = CloudflareCookieStore.okHttpClient
    private val imdbIdCache = ConcurrentHashMap<String, String>()
    private val localizedTitleCache = ConcurrentHashMap<String, LocalizedTitlePair>()
    private val htmlParser = CommentHtmlParser(client)
    private val communityScrapers = CommunityCommentScrapers(
        client = client,
        fetchHtml = { url -> fetchHtml(url, allowWebViewFallback = true) },
        htmlParser = htmlParser
    )
    private val portalScrapers = PortalCommentScrapers(
        client = client,
        fetchHtml = { url -> fetchHtml(url, allowWebViewFallback = true) },
        htmlParser = htmlParser
    )

    suspend fun scanTargetsForMedia(
        title: String,
        episodeLabel: String,
        targets: List<ScrapingTargetEntity>,
        traktClientId: String = "",
        tmdbApiKey: String = "",
        imdbId: String? = null,
        mediaType: String? = null,
        existingCommentIds: Set<String> = emptySet(),
        existingCommentFingerprints: Set<String> = emptySet(),
        allowHeadlessWebView: Boolean = true,
        onSourceCompleted: ((completed: Int, total: Int, foundSoFar: Int) -> Unit)? = null
    ): ScrapeBatchResult = withContext(Dispatchers.IO + HeadlessWebViewPolicy(allowHeadlessWebView)) {
        val enabledTargets = targets.filter { it.isEnabled && isTargetCompatibleWithMediaType(it, mediaType) }
        if (enabledTargets.isEmpty()) {
            return@withContext ScrapeBatchResult(emptyList(), emptyList(), 0, emptyList(), emptyList())
        }

        val normalizedTitleKey = title.trim().lowercase()

        val initialImdbId = imdbId?.takeIf { it.isNotBlank() }
            ?: imdbIdCache[normalizedTitleKey]
            ?: resolveImdbIdQuick(title)?.also { imdbIdCache[normalizedTitleKey] = it }

        val localized = localizedTitleCache[normalizedTitleKey] ?: (
            withTimeoutOrNull(3_500L) {
                resolveLocalizedTitles(title, initialImdbId)
            } ?: LocalizedTitlePair(turkishTitle = title.trim(), originalTitle = title.trim())
            ).also { localizedTitleCache[normalizedTitleKey] = it }

        val resolvedImdbId = initialImdbId
            ?: resolveImdbIdQuick(localized.originalTitle)?.also { imdbIdCache[normalizedTitleKey] = it }

        val allComments = mutableListOf<AggregatedCommentEntity>()
        val cfTasks = mutableListOf<CloudflareChallengeTask>()
        val reports = mutableListOf<SourceScanReport>()
        val errors = mutableListOf<String>()

        val fastAdapterIds = setOf(
            "imdb", "reddit", "tmdb", "letterboxd", "trakt", "beyazperde",
            "rottentomatoes", "sinemalar", "eksisozluk", "metacritic"
        )
        val orderedTargets = enabledTargets.sortedByDescending { if (it.id in fastAdapterIds) 1 else 0 }
        val concurrencyGate = Semaphore(permits = 10)
        val unverifiedCfWebViewBudget = AtomicInteger(if (allowHeadlessWebView) 5 else 0)
        val jsRenderWebViewBudget = AtomicInteger(if (allowHeadlessWebView) 8 else 0)
        val completedCount = AtomicInteger(0)
        val foundCount = AtomicInteger(0)
        val liveSeenKeys = Collections.synchronizedSet(HashSet<String>())
        val totalTargets = orderedTargets.size
        onSourceCompleted?.invoke(0, totalTargets, 0)

        coroutineScope {
            val jobs = orderedTargets.map { target ->
                async {
                    concurrencyGate.withPermit {
                        val isCfMarked = target.protectionType.equals("CLOUDFLARE", ignoreCase = true) ||
                            target.status.equals("CLOUDFLARE", ignoreCase = true)
                        val hasVerifiedCookie = target.hasValidCfCookie ||
                            CloudflareCookieStore.hasClearanceCookie(target.activeDomain)
                        val allowWebViewFallback = allowHeadlessWebView && (
                            !isCfMarked ||
                                hasVerifiedCookie ||
                                unverifiedCfWebViewBudget.getAndDecrement() > 0
                            )
                        val timeoutMs = when {
                            target.id in fastAdapterIds -> 16_000L
                            allowWebViewFallback && isCfMarked -> 22_000L
                            else -> 18_000L
                        }
                        val outcome = withTimeoutOrNull(timeoutMs) {
                            scrapeSingleTarget(
                                target = target,
                                displayTitle = title.trim(),
                                localized = localized,
                                episodeLabel = episodeLabel,
                                traktClientId = traktClientId,
                                tmdbApiKey = tmdbApiKey,
                                imdbId = resolvedImdbId,
                                allowWebViewFallback = allowWebViewFallback,
                                jsRenderBudget = jsRenderWebViewBudget
                            )
                        } ?: SingleTargetOutcome(error = "Timeout")
                        val newFromTarget = outcome.comments.count { comment ->
                            val fp = commentFingerprint(comment)
                            comment.id !in existingCommentIds &&
                                fp !in existingCommentFingerprints &&
                                liveSeenKeys.add("id:${comment.id}") &&
                                liveSeenKeys.add("fp:$fp")
                        }
                        val doneNow = completedCount.incrementAndGet()
                        val foundNow = foundCount.addAndGet(newFromTarget)
                        onSourceCompleted?.invoke(doneNow, totalTargets, foundNow)
                        Triple(target, outcome, newFromTarget)
                    }
                }
            }
            jobs.awaitAll().forEach { (target, outcome, newFromTarget) ->
                allComments.addAll(outcome.comments)
                outcome.cfTask?.let { cfTasks.add(it) }
                outcome.error?.let { errors.add("${target.name}: $it") }
                reports.add(
                    SourceScanReport(
                        targetId = target.id,
                        sourceName = target.name,
                        sourceGroup = target.sourceGroup,
                        commentCount = outcome.comments.size,
                        needsCloudflare = outcome.cfTask != null,
                        error = outcome.error,
                        resolvedDomain = outcome.resolvedDomain ?: outcome.cfTask?.domain,
                        newCommentCount = newFromTarget
                    )
                )
            }
        }

        val uniqueComments = ScraperUtils.deduplicateComments(allComments)
        val newCommentsCount = uniqueComments.count { comment ->
            comment.id !in existingCommentIds &&
                commentFingerprint(comment) !in existingCommentFingerprints
        }

        ScrapeBatchResult(
            comments = uniqueComments,
            cloudflareTasks = cfTasks,
            sourcesScanned = enabledTargets.size,
            reports = reports,
            errors = errors,
            turkishTitle = localized.turkishTitle,
            originalTitle = localized.originalTitle,
            newCommentsCount = newCommentsCount
        )
    }

    suspend fun scrapeCustomUrl(
        url: String,
        mediaTitle: String,
        episodeLabel: String,
        sourceName: String = "",
        sourceGroup: String = SourceGroups.CUSTOM
    ): ScrapeBatchResult = withContext(Dispatchers.IO) {
        val normalizedUrl = if (url.startsWith("http")) url else "https://$url"
        val host = runCatching { java.net.URI(normalizedUrl).host ?: "custom" }.getOrDefault("custom")
        val label = sourceName.ifBlank { host }

        when (val fetch = fetchHtml(normalizedUrl, allowWebViewFallback = true)) {
            is FetchOutcome.CloudflareRequired -> {
                ScrapeBatchResult(
                    comments = emptyList(),
                    cloudflareTasks = listOf(
                        CloudflareChallengeTask(
                            targetId = "custom_${host.hashCode()}",
                            targetName = label,
                            domain = host,
                            challengeUrl = normalizedUrl,
                            sourceGroup = sourceGroup
                        )
                    ),
                    sourcesScanned = 1,
                    reports = listOf(SourceScanReport("custom", label, sourceGroup, 0, needsCloudflare = true)),
                    errors = emptyList()
                )
            }
            is FetchOutcome.Success -> {
                val customRule = SiteConfigRegistry.getRule("", host, label)
                val parsed = extractCommentsFromContentPage(
                    initialDoc = fetch.document,
                    initialUrl = fetch.finalUrl,
                    mediaTitle = mediaTitle.ifBlank { fetch.document.title().take(60) },
                    episodeLabel = episodeLabel.ifBlank { "Genel" },
                    sourceName = label,
                    sourceDomain = host,
                    sourceGroup = sourceGroup,
                    siteId = customRule?.siteId.orEmpty(),
                    rule = customRule,
                    allowCfWebView = true,
                    allowJsRenderWebView = true
                )
                ScrapeBatchResult(
                    comments = parsed,
                    cloudflareTasks = emptyList(),
                    sourcesScanned = 1,
                    reports = listOf(SourceScanReport("custom", label, sourceGroup, parsed.size)),
                    errors = emptyList()
                )
            }
            is FetchOutcome.Failure -> {
                ScrapeBatchResult(
                    comments = emptyList(),
                    cloudflareTasks = emptyList(),
                    sourcesScanned = 1,
                    reports = listOf(SourceScanReport("custom", label, sourceGroup, 0, error = fetch.reason)),
                    errors = listOf("$label: ${fetch.reason}")
                )
            }
        }
    }

    fun parseHtmlDirectly(
        html: String,
        pageUrl: String,
        mediaTitle: String,
        episodeLabel: String,
        sourceName: String,
        sourceDomain: String,
        sourceGroup: String
    ): List<AggregatedCommentEntity> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html, pageUrl)
        return htmlParser.parseCommentsFromHtml(
            doc = doc,
            pageUrl = pageUrl,
            mediaTitle = mediaTitle.ifBlank { doc.title().take(60) },
            episodeLabel = episodeLabel.ifBlank { "Genel" },
            sourceName = sourceName,
            sourceDomain = sourceDomain,
            sourceGroup = sourceGroup
        )
    }

    private fun isTurkishSite(target: ScrapingTargetEntity): Boolean {
        val trIds = setOf(
            "yabancidizi", "hdfilmcehennemi", "dizibox", "dizilla", "filmmodu",
            "sinefy", "dizipal", "dizigom", "fullhdfilmizlesene",
            "webteizle", "jetfilmizle", "sezonlukdizi", "dizipub", "yabancidizibox",
            "dizimore", "hdfilmizle", "turkanimetv",
            "diziyou", "roketdizi", "dizifun", "dizikorea",
            "asyafanatikleri", "hdfilmgecesi", "bicaps",
            "720pizle", "setfilmizle", "selcukflix", "dizimag", "filmmakinesi",
            "beyazperde", "sinemalar", "sinematurk", "eksisozluk", "boxofficeturkiye",
            "filmloverss", "kayiprihtim", "22dakika", "raninitv", "altyazi", "episodedergi"
        )
        if (target.id in trIds) return true
        return !target.categoriesCsv.contains("Global", ignoreCase = true)
    }

    private fun logDebug(message: String) {
        runCatching { android.util.Log.d("CommentScraper", message) }
    }

    private suspend fun collectCommentsWithPagination(
        initialDoc: org.jsoup.nodes.Document,
        initialUrl: String,
        mediaTitle: String,
        episodeLabel: String,
        sourceName: String,
        sourceDomain: String,
        sourceGroup: String,
        siteId: String = "",
        rule: SiteConfigSpec? = null,
        maxAdditionalPages: Int = 3,
        allowWebViewFallback: Boolean = true
    ): List<AggregatedCommentEntity> {
        val all = mutableListOf<AggregatedCommentEntity>()
        val firstPage = htmlParser.parseCommentsFromHtml(
            doc = initialDoc,
            pageUrl = initialUrl,
            mediaTitle = mediaTitle,
            episodeLabel = episodeLabel,
            sourceName = sourceName,
            sourceDomain = sourceDomain,
            sourceGroup = sourceGroup,
            siteId = siteId,
            ruleOverride = rule
        )
        all.addAll(firstPage)
        if (firstPage.isEmpty() || maxAdditionalPages <= 0) {
            return ScraperUtils.deduplicateComments(all)
        }

        val visitedUrls = hashSetOf(initialUrl.substringBefore("#"))
        var currentDoc = initialDoc
        var currentUrl = initialUrl
        repeat(maxAdditionalPages) {
            val nextUrl = CommentHtmlParser.findNextCommentsPageUrl(
                doc = currentDoc,
                currentUrl = currentUrl,
                allowedHost = sourceDomain,
                nextPageSelectorOverride = rule?.nextPageSelector.orEmpty()
            ) ?: return@repeat
            if (!visitedUrls.add(nextUrl.substringBefore("#"))) return@repeat
            when (val nextFetch = fetchHtml(nextUrl, allowWebViewFallback = allowWebViewFallback)) {
                is FetchOutcome.Success -> {
                    val pageComments = htmlParser.parseCommentsFromHtml(
                        doc = nextFetch.document,
                        pageUrl = nextFetch.finalUrl,
                        mediaTitle = mediaTitle,
                        episodeLabel = episodeLabel,
                        sourceName = sourceName,
                        sourceDomain = sourceDomain,
                        sourceGroup = sourceGroup,
                        siteId = siteId,
                        ruleOverride = rule
                    )
                    if (pageComments.isEmpty()) return ScraperUtils.deduplicateComments(all)
                    all.addAll(pageComments)
                    currentDoc = nextFetch.document
                    currentUrl = nextFetch.finalUrl
                }
                else -> return ScraperUtils.deduplicateComments(all)
            }
        }
        return ScraperUtils.deduplicateComments(all)
    }

    private fun fetchDisqusCommentsForDoc(
        doc: org.jsoup.nodes.Document,
        pageUrl: String,
        mediaTitle: String,
        episodeLabel: String,
        sourceName: String,
        sourceDomain: String,
        sourceGroup: String
    ): List<AggregatedCommentEntity> {
        val cfg = CommentHtmlParser.extractDisqusConfig(doc) ?: return emptyList()
        val targetThreadUrl = cfg.threadUrl?.takeIf { it.startsWith("http") } ?: pageUrl
        val embedUrl = buildString {
            append("https://disqus.com/embed/comments/?base=default")
            append("&f=").append(URLEncoder.encode(cfg.shortname, "UTF-8"))
            append("&t_u=").append(URLEncoder.encode(targetThreadUrl, "UTF-8"))
            if (!cfg.identifier.isNullOrBlank()) {
                append("&t_i=").append(URLEncoder.encode(cfg.identifier, "UTF-8"))
            }
        }
        return runCatching {
            val req = Request.Builder()
                .url(embedUrl)
                .header("Referer", pageUrl)
                .header("User-Agent", CloudflareCookieStore.currentUserAgent)
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use emptyList()
                val body = res.body?.string().orEmpty()
                if (body.isBlank()) return@use emptyList()
                CommentHtmlParser.parseDisqusEmbedThreadData(
                    disqusHtml = body,
                    pageUrl = pageUrl,
                    mediaTitle = mediaTitle,
                    episodeLabel = episodeLabel,
                    sourceName = sourceName,
                    sourceDomain = sourceDomain,
                    sourceGroup = sourceGroup
                )
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun fetchRuleAjaxComments(
        initialDoc: org.jsoup.nodes.Document,
        initialUrl: String,
        mediaTitle: String,
        episodeLabel: String,
        sourceName: String,
        sourceDomain: String,
        sourceGroup: String,
        siteId: String,
        rule: SiteConfigSpec,
        allowCfWebView: Boolean
    ): List<AggregatedCommentEntity> {
        val template = rule.ajaxUrlTemplate.trim()
        if (template.isBlank()) return emptyList()

        val htmlStr = initialDoc.outerHtml()
        val postIdFromRegex = if (rule.ajaxPostIdRegex.isNotBlank()) {
            runCatching {
                val match = Regex(rule.ajaxPostIdRegex).find(htmlStr)
                match?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() } ?: match?.value
            }.getOrNull()
        } else null
        val postId = postIdFromRegex ?: CommentHtmlParser.extractWordPressPostId(initialDoc)?.toString()
        if (template.contains("{postId}") && postId.isNullOrBlank()) return emptyList()

        val resolvedUrl = template
            .replace("{domain}", sourceDomain)
            .replace("{postId}", postId.orEmpty())
            .replace("{url}", URLEncoder.encode(initialUrl, "UTF-8"))
            .let { raw ->
                if (raw.startsWith("http://") || raw.startsWith("https://")) raw
                else runCatching { java.net.URI(initialUrl).resolve(raw).toString() }.getOrDefault("https://$sourceDomain/${raw.trimStart('/')}")
            }

        val docResult: org.jsoup.nodes.Document? = if (rule.fetchMode == SiteFetchModes.AJAX_POST) {
            runCatching {
                val form = FormBody.Builder().apply {
                    if (!postId.isNullOrBlank()) {
                        add("post_id", postId)
                        add("id", postId)
                    }
                }.build()
                val req = Request.Builder()
                    .url(resolvedUrl)
                    .header("Referer", initialUrl)
                    .header("Origin", "https://$sourceDomain")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .post(form)
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use null
                    val body = res.body?.string().orEmpty()
                    if (body.isBlank()) return@use null
                    Jsoup.parse(body, initialUrl)
                }
            }.getOrNull()
        } else {
            (fetchHtml(resolvedUrl, allowWebViewFallback = allowCfWebView) as? FetchOutcome.Success)?.document
        }

        if (docResult == null) return emptyList()
        return htmlParser.parseCommentsFromHtml(
            doc = docResult,
            pageUrl = initialUrl,
            mediaTitle = mediaTitle,
            episodeLabel = episodeLabel,
            sourceName = sourceName,
            sourceDomain = sourceDomain,
            sourceGroup = sourceGroup,
            siteId = siteId,
            ruleOverride = rule
        )
    }

    private suspend fun extractCommentsFromContentPage(
        initialDoc: org.jsoup.nodes.Document,
        initialUrl: String,
        mediaTitle: String,
        episodeLabel: String,
        sourceName: String,
        sourceDomain: String,
        sourceGroup: String,
        siteId: String = "",
        rule: SiteConfigSpec? = null,
        allowCfWebView: Boolean = true,
        allowJsRenderWebView: Boolean = true,
        jsRenderBudget: AtomicInteger? = null
    ): List<AggregatedCommentEntity> {
        if (rule?.fetchMode == SiteFetchModes.DISQUS) {
            val disqusFirst = fetchDisqusCommentsForDoc(
                doc = initialDoc,
                pageUrl = initialUrl,
                mediaTitle = mediaTitle,
                episodeLabel = episodeLabel,
                sourceName = sourceName,
                sourceDomain = sourceDomain,
                sourceGroup = sourceGroup
            )
            if (disqusFirst.isNotEmpty()) {
                logDebug("$sourceDomain: Disqus rule hit ${disqusFirst.size} comments on $initialUrl")
                return disqusFirst
            }
        }

        val direct = collectCommentsWithPagination(
            initialDoc = initialDoc,
            initialUrl = initialUrl,
            mediaTitle = mediaTitle,
            episodeLabel = episodeLabel,
            sourceName = sourceName,
            sourceDomain = sourceDomain,
            sourceGroup = sourceGroup,
            siteId = siteId,
            rule = rule,
            maxAdditionalPages = 3,
            allowWebViewFallback = allowCfWebView
        )
        if (direct.isNotEmpty()) return direct

        if (rule != null &&
            (rule.fetchMode == SiteFetchModes.AJAX_GET ||
                rule.fetchMode == SiteFetchModes.AJAX_POST ||
                rule.ajaxUrlTemplate.isNotBlank())
        ) {
            val ruleAjax = fetchRuleAjaxComments(
                initialDoc = initialDoc,
                initialUrl = initialUrl,
                mediaTitle = mediaTitle,
                episodeLabel = episodeLabel,
                sourceName = sourceName,
                sourceDomain = sourceDomain,
                sourceGroup = sourceGroup,
                siteId = siteId,
                rule = rule,
                allowCfWebView = allowCfWebView
            )
            if (ruleAjax.isNotEmpty()) {
                logDebug("$sourceDomain: Rule AJAX hit ${ruleAjax.size} comments")
                return ruleAjax
            }
        }

        val wpPostId = CommentHtmlParser.extractWordPressPostId(initialDoc)
        if (wpPostId != null) {
            val wpComments = portalScrapers.fetchWordPressCommentsByPostId(
                cleanDomain = sourceDomain,
                postId = wpPostId,
                postLink = initialUrl,
                sourceName = sourceName,
                sourceGroup = sourceGroup,
                mediaTitle = mediaTitle,
                episodeLabel = episodeLabel
            )
            if (wpComments.isNotEmpty()) {
                logDebug("$sourceDomain: WP post-ID $wpPostId hit ${wpComments.size} comments")
                return wpComments
            }
        }

        val disqusComments = fetchDisqusCommentsForDoc(
            doc = initialDoc,
            pageUrl = initialUrl,
            mediaTitle = mediaTitle,
            episodeLabel = episodeLabel,
            sourceName = sourceName,
            sourceDomain = sourceDomain,
            sourceGroup = sourceGroup
        )
        if (disqusComments.isNotEmpty()) {
            logDebug("$sourceDomain: Disqus hit ${disqusComments.size} comments on $initialUrl")
            return disqusComments
        }

        val ajaxCommentUrl = initialDoc
            .selectFirst("[data-comments-url], [data-comment-url], [data-url*=comment], [data-url*=yorum]")
            ?.let { el ->
                el.attr("data-comments-url").ifBlank { el.attr("data-comment-url") }.ifBlank { el.attr("data-url") }
            }
            ?.trim()
            .orEmpty()
        if (ajaxCommentUrl.isNotBlank()) {
            val resolvedAjax = runCatching {
                if (ajaxCommentUrl.startsWith("http")) ajaxCommentUrl
                else java.net.URI(initialUrl).resolve(ajaxCommentUrl).toString()
            }.getOrNull()
            if (!resolvedAjax.isNullOrBlank()) {
                val ajaxFetch = fetchHtml(resolvedAjax, allowWebViewFallback = allowCfWebView)
                if (ajaxFetch is FetchOutcome.Success) {
                    val ajaxComments = htmlParser.parseCommentsFromHtml(
                        doc = ajaxFetch.document,
                        pageUrl = initialUrl,
                        mediaTitle = mediaTitle,
                        episodeLabel = episodeLabel,
                        sourceName = sourceName,
                        sourceDomain = sourceDomain,
                        sourceGroup = sourceGroup,
                        siteId = siteId,
                        ruleOverride = rule
                    )
                    if (ajaxComments.isNotEmpty()) return ajaxComments
                }
            }
        }

        if (allowJsRenderWebView &&
            WebViewHtmlFetcher.isAvailable() &&
            (jsRenderBudget == null || jsRenderBudget.getAndDecrement() > 0)
        ) {
            val wvResult = WebViewHtmlFetcher.fetchHtml(
                url = initialUrl,
                timeoutMs = 8_500L,
                fastBailOnTurnstileMs = 2_400L,
                scrollForComments = true,
                clickSelector = rule?.clickBeforeParseSelector.orEmpty()
            )
            if (wvResult is WebViewFetchResult.Success) {
                val renderedDoc = Jsoup.parse(wvResult.html, wvResult.finalUrl)
                val renderedComments = htmlParser.parseCommentsFromHtml(
                    doc = renderedDoc,
                    pageUrl = wvResult.finalUrl,
                    mediaTitle = mediaTitle,
                    episodeLabel = episodeLabel,
                    sourceName = sourceName,
                    sourceDomain = sourceDomain,
                    sourceGroup = sourceGroup,
                    siteId = siteId,
                    ruleOverride = rule
                )
                if (renderedComments.isNotEmpty()) {
                    logDebug("$sourceDomain: Scrolled WebView hit ${renderedComments.size} comments on ${wvResult.finalUrl}")
                    return renderedComments
                }
                val renderedDisqus = fetchDisqusCommentsForDoc(
                    doc = renderedDoc,
                    pageUrl = wvResult.finalUrl,
                    mediaTitle = mediaTitle,
                    episodeLabel = episodeLabel,
                    sourceName = sourceName,
                    sourceDomain = sourceDomain,
                    sourceGroup = sourceGroup
                )
                if (renderedDisqus.isNotEmpty()) return renderedDisqus
            }
        }

        return emptyList()
    }

    private fun hasJsRenderedListingCues(doc: org.jsoup.nodes.Document): Boolean {
        val anchorCount = doc.select("a[href]").size
        if (anchorCount < 6) return true
        val htmlLower = doc.html().take(20_000).lowercase()
        return htmlLower.contains("__next_data__") ||
            htmlLower.contains("__nuxt") ||
            htmlLower.contains("livewire") ||
            htmlLower.contains("x-data=") ||
            htmlLower.contains("ajax/search") ||
            htmlLower.contains("searchcontent")
    }

    private suspend fun tryEpisodeCommentsFallback(
        seriesDoc: org.jsoup.nodes.Document,
        seriesUrl: String,
        target: ScrapingTargetEntity,
        cleanDomain: String,
        displayTitle: String,
        allowCfWebView: Boolean,
        jsRenderBudget: AtomicInteger? = null,
        rule: SiteConfigSpec? = null
    ): SingleTargetOutcome? {
        if (target.sourceGroup != SourceGroups.STREAMING) return null
        val candidates = ScraperUtils.findEpisodeCandidates(seriesDoc, seriesUrl, maxCount = 2)
        for ((epUrl, epTag) in candidates) {
            when (val epFetch = fetchHtml(epUrl, allowWebViewFallback = allowCfWebView)) {
                is FetchOutcome.Success -> {
                    val host = runCatching { java.net.URI(epFetch.finalUrl).host ?: cleanDomain }.getOrDefault(cleanDomain)
                    val epComments = extractCommentsFromContentPage(
                        initialDoc = epFetch.document,
                        initialUrl = epFetch.finalUrl,
                        mediaTitle = displayTitle,
                        episodeLabel = epTag,
                        sourceName = target.name,
                        sourceDomain = host,
                        sourceGroup = target.sourceGroup,
                        siteId = target.id,
                        rule = rule,
                        allowCfWebView = allowCfWebView,
                        allowJsRenderWebView = true,
                        jsRenderBudget = jsRenderBudget
                    )
                    if (epComments.isNotEmpty()) {
                        logDebug("${target.id}: Episode fallback ($epTag) hit ${epComments.size} comments on ${epFetch.finalUrl}")
                        return SingleTargetOutcome(comments = epComments, resolvedDomain = host)
                    }
                }
                else -> continue
            }
        }
        return null
    }

    private data class DomainAttemptOutcome(
        val outcome: SingleTargetOutcome? = null,
        val responded: Boolean = false,
        val cfTask: CloudflareChallengeTask? = null,
        val lastError: String? = null
    )

    private suspend fun resolveContentFromListingDoc(
        listingDoc: org.jsoup.nodes.Document,
        listingFinalUrl: String,
        target: ScrapingTargetEntity,
        cleanDomain: String,
        displayTitle: String,
        matchTitles: List<String>,
        episodeLabel: String,
        allowWebViewFallback: Boolean,
        jsRenderBudget: AtomicInteger? = null,
        visitedContentUrls: MutableSet<String>? = null,
        rule: SiteConfigSpec? = null
    ): Pair<SingleTargetOutcome?, String?> {
        var matchedUrl = ScraperUtils.findBestContentLink(
            doc = listingDoc,
            targetId = target.id,
            allowedHost = cleanDomain,
            titles = matchTitles,
            episodeLabel = episodeLabel,
            preferredResultSelector = rule?.resultLinkSelector.orEmpty()
        )
        if (matchedUrl == null &&
            WebViewHtmlFetcher.isAvailable() &&
            hasJsRenderedListingCues(listingDoc) &&
            (jsRenderBudget == null || jsRenderBudget.getAndDecrement() > 0)
        ) {
            val wvListing = WebViewHtmlFetcher.fetchHtml(
                url = listingFinalUrl,
                timeoutMs = 6_800L,
                fastBailOnTurnstileMs = 2_400L,
                scrollForComments = false
            )
            if (wvListing is WebViewFetchResult.Success) {
                val renderedDoc = Jsoup.parse(wvListing.html, wvListing.finalUrl)
                matchedUrl = ScraperUtils.findBestContentLink(
                    doc = renderedDoc,
                    targetId = target.id,
                    allowedHost = cleanDomain,
                    titles = matchTitles,
                    episodeLabel = episodeLabel,
                    preferredResultSelector = rule?.resultLinkSelector.orEmpty()
                )
            }
        }
        if (matchedUrl == null) return null to "No matching title"
        val matchedKey = ScraperUtils.normalizeUrlKey(matchedUrl)
        if (visitedContentUrls != null && matchedKey in visitedContentUrls) {
            return null to "0 comments on page"
        }

        val targetPage = if (matchedUrl != listingFinalUrl) {
            when (val pageFetch = fetchHtml(matchedUrl, allowWebViewFallback = allowWebViewFallback)) {
                is FetchOutcome.CloudflareRequired -> {
                    return SingleTargetOutcome(
                        cfTask = CloudflareChallengeTask(
                            targetId = target.id,
                            targetName = target.name,
                            domain = cleanDomain,
                            challengeUrl = pageFetch.url,
                            sourceGroup = target.sourceGroup
                        ),
                        resolvedDomain = cleanDomain
                    ) to null
                }
                is FetchOutcome.Success -> pageFetch
                is FetchOutcome.Failure -> return null to pageFetch.reason
            }
        } else {
            FetchOutcome.Success(listingDoc, listingFinalUrl)
        }

        val finalPage = if (episodeLabel.isNotBlank() && !ScraperUtils.urlMatchesEpisode(targetPage.finalUrl, episodeLabel)) {
            val epUrl = ScraperUtils.findEpisodeLink(
                doc = targetPage.document,
                episodeLabel = episodeLabel,
                preferredEpisodeSelector = rule?.episodeLinkSelector.orEmpty()
            )
            if (epUrl != null && epUrl != targetPage.finalUrl) {
                when (val epFetch = fetchHtml(epUrl, allowWebViewFallback = allowWebViewFallback)) {
                    is FetchOutcome.Success -> epFetch
                    is FetchOutcome.CloudflareRequired -> {
                        return SingleTargetOutcome(
                            cfTask = CloudflareChallengeTask(
                                targetId = target.id,
                                targetName = target.name,
                                domain = cleanDomain,
                                challengeUrl = epFetch.url,
                                sourceGroup = target.sourceGroup
                            ),
                            resolvedDomain = cleanDomain
                        ) to null
                    }
                    is FetchOutcome.Failure -> targetPage
                }
            } else targetPage
        } else targetPage

        val finalUrlKey = ScraperUtils.normalizeUrlKey(finalPage.finalUrl)
        if (visitedContentUrls != null) {
            val isNewFinal = visitedContentUrls.add(finalUrlKey)
            visitedContentUrls.add(matchedKey)
            if (!isNewFinal) {
                return null to "0 comments on page"
            }
        }

        val finalHost = runCatching { java.net.URI(finalPage.finalUrl).host ?: cleanDomain }
            .getOrDefault(cleanDomain)
        val comments = extractCommentsFromContentPage(
            initialDoc = finalPage.document,
            initialUrl = finalPage.finalUrl,
            mediaTitle = displayTitle,
            episodeLabel = episodeLabel.ifBlank { "Genel" },
            sourceName = target.name,
            sourceDomain = finalHost,
            sourceGroup = target.sourceGroup,
            siteId = target.id,
            rule = rule,
            allowCfWebView = allowWebViewFallback,
            allowJsRenderWebView = true,
            jsRenderBudget = jsRenderBudget
        )
        if (comments.isNotEmpty()) {
            logDebug("${target.id}: Parsed ${comments.size} comments from ${finalPage.finalUrl}")
            return SingleTargetOutcome(comments = comments, resolvedDomain = finalHost) to null
        }

        if (episodeLabel.isBlank()) {
            val epFallback = tryEpisodeCommentsFallback(
                seriesDoc = finalPage.document,
                seriesUrl = finalPage.finalUrl,
                target = target,
                cleanDomain = finalHost,
                displayTitle = displayTitle,
                allowCfWebView = allowWebViewFallback,
                jsRenderBudget = jsRenderBudget,
                rule = rule
            )
            if (epFallback != null) return epFallback to null
        }

        logDebug("${target.id}: 0 comments parsed on ${finalPage.finalUrl}")
        return null to "0 comments on page"
    }

    private suspend fun scrapeSingleDomain(
        target: ScrapingTargetEntity,
        cleanDomain: String,
        displayTitle: String,
        episodeLabel: String,
        queriesToTry: List<String>,
        matchTitles: List<String>,
        slugsToTry: List<String>,
        fallbackSearchTemplates: List<String>,
        wpEditorialIds: Set<String>,
        allowWebViewFallback: Boolean,
        jsRenderBudget: AtomicInteger? = null,
        rule: SiteConfigSpec? = null
    ): DomainAttemptOutcome {
        if (target.id in wpEditorialIds || rule?.fetchMode == SiteFetchModes.WP_REST) {
            for (q in queriesToTry) {
                val wpComments = portalScrapers.fetchWordPressJsonComments(
                    cleanDomain = cleanDomain,
                    sourceName = target.name,
                    sourceGroup = target.sourceGroup,
                    title = q,
                    episodeLabel = episodeLabel
                )
                if (wpComments.isNotEmpty()) {
                    logDebug("${target.id}: WP-JSON hit ${wpComments.size} on $cleanDomain")
                    return DomainAttemptOutcome(
                        outcome = SingleTargetOutcome(
                            comments = wpComments.map { it.copy(mediaTitle = displayTitle) },
                            resolvedDomain = cleanDomain
                        ),
                        responded = true
                    )
                }
            }
        }

        var anySuccessOnDomain = false
        var anyHttpResponseOnDomain = false
        var domainNetworkFailed = false
        var wpProbedForDomain = target.id in wpEditorialIds || rule?.fetchMode == SiteFetchModes.WP_REST
        var lastError: String? = null
        val testedUrls = HashSet<String>()
        val visitedContentUrls = HashSet<String>()
        val triedTemplates = LinkedHashSet<String>()

        fun updateDomainError(newError: String?, isFromSuccessPage: Boolean) {
            if (newError.isNullOrBlank()) return
            if (isFromSuccessPage || !anySuccessOnDomain) {
                lastError = newError
            }
        }

        // 0. Declarative POST search rule (when configured in /sites/sites/<id>.json or /sites/community/<id>.json)
        if (rule != null && rule.searchMethod.equals("POST", ignoreCase = true)) {
            val actionUrl = ScraperUtils.buildSearchUrl(cleanDomain, rule.searchPathTemplate, queriesToTry.first())
            val paramName = rule.searchFormParam.ifBlank { "s" }
            val postSearchDoc = runCatching {
                val formBody = FormBody.Builder()
                    .add(paramName, queriesToTry.first())
                    .build()
                val postReq = Request.Builder()
                    .url(actionUrl)
                    .header("Referer", "https://$cleanDomain/")
                    .header("Origin", "https://$cleanDomain")
                    .post(formBody)
                    .build()
                client.newCall(postReq).execute().use { res ->
                    if (!res.isSuccessful) return@use null
                    val body = res.body?.string().orEmpty()
                    if (body.isBlank()) return@use null
                    Jsoup.parse(body, res.request.url.toString()) to res.request.url.toString()
                }
            }.getOrNull()
            if (postSearchDoc != null) {
                anyHttpResponseOnDomain = true
                anySuccessOnDomain = true
                val (postOutcome, postErr) = resolveContentFromListingDoc(
                    listingDoc = postSearchDoc.first,
                    listingFinalUrl = postSearchDoc.second,
                    target = target,
                    cleanDomain = cleanDomain,
                    displayTitle = displayTitle,
                    matchTitles = matchTitles,
                    episodeLabel = episodeLabel,
                    allowWebViewFallback = allowWebViewFallback,
                    jsRenderBudget = jsRenderBudget,
                    visitedContentUrls = visitedContentUrls,
                    rule = rule
                )
                if (postOutcome != null) {
                    return DomainAttemptOutcome(outcome = postOutcome, responded = true)
                }
                updateDomainError(postErr, isFromSuccessPage = true)
            }
        }

        // 1. Try search templates (with path-safe encoding + dynamic template fallback)
        outer@ for (queryText in queriesToTry) {
            for (template in fallbackSearchTemplates.take(5)) {
                triedTemplates.add(template)
                val searchUrl = ScraperUtils.buildSearchUrl(cleanDomain, template, queryText)
                if (!testedUrls.add(ScraperUtils.normalizeUrlKey(searchUrl))) continue

                when (val searchFetch = fetchHtml(searchUrl, allowWebViewFallback = allowWebViewFallback)) {
                    is FetchOutcome.CloudflareRequired -> {
                        logDebug("${target.id}: CF required at $searchUrl")
                        return DomainAttemptOutcome(
                            responded = true,
                            cfTask = CloudflareChallengeTask(
                                targetId = target.id,
                                targetName = target.name,
                                domain = cleanDomain,
                                challengeUrl = searchFetch.url,
                                sourceGroup = target.sourceGroup
                            )
                        )
                    }
                    is FetchOutcome.Failure -> {
                        logDebug("${target.id}: Search failed $searchUrl -> ${searchFetch.reason}")
                        if (searchFetch.reason.startsWith("HTTP 404") ||
                            searchFetch.reason.startsWith("HTTP 405") ||
                            searchFetch.reason.startsWith("HTTP 400")
                        ) {
                            anyHttpResponseOnDomain = true
                            if (!anySuccessOnDomain) lastError = searchFetch.reason
                            continue
                        } else {
                            domainNetworkFailed = true
                            lastError = searchFetch.reason
                            break@outer
                        }
                    }
                    is FetchOutcome.Success -> {
                        anyHttpResponseOnDomain = true
                        anySuccessOnDomain = true

                        if (!wpProbedForDomain && CommentHtmlParser.hasWordPressSignals(searchFetch.document)) {
                            wpProbedForDomain = true
                            val wpComments = portalScrapers.fetchWordPressJsonComments(
                                cleanDomain, target.name, target.sourceGroup, queryText, episodeLabel
                            )
                            if (wpComments.isNotEmpty()) {
                                logDebug("${target.id}: detected WP-JSON hit ${wpComments.size} on $cleanDomain")
                                return DomainAttemptOutcome(
                                    outcome = SingleTargetOutcome(
                                        comments = wpComments.map { it.copy(mediaTitle = displayTitle) },
                                        resolvedDomain = cleanDomain
                                    ),
                                    responded = true
                                )
                            }
                        }

                        val (resolvedOutcome, resolutionErr) = resolveContentFromListingDoc(
                            listingDoc = searchFetch.document,
                            listingFinalUrl = searchFetch.finalUrl,
                            target = target,
                            cleanDomain = cleanDomain,
                            displayTitle = displayTitle,
                            matchTitles = matchTitles,
                            episodeLabel = episodeLabel,
                            allowWebViewFallback = allowWebViewFallback,
                            jsRenderBudget = jsRenderBudget,
                            visitedContentUrls = visitedContentUrls,
                            rule = rule
                        )
                        if (resolvedOutcome != null) {
                            return DomainAttemptOutcome(outcome = resolvedOutcome, responded = true)
                        }
                        updateDomainError(resolutionErr, isFromSuccessPage = true)
                        if (resolutionErr == "0 comments on page") break@outer
                    }
                }
            }
        }

        // 2. Live homepage inspection fallback when search paths returned 404 or no match
        if (!domainNetworkFailed && target.sourceGroup == SourceGroups.STREAMING) {
            val homeUrl = "https://$cleanDomain/"
            if (testedUrls.add(ScraperUtils.normalizeUrlKey(homeUrl))) {
                when (val homeFetch = fetchHtml(homeUrl, allowWebViewFallback = allowWebViewFallback)) {
                    is FetchOutcome.CloudflareRequired -> {
                        return DomainAttemptOutcome(
                            responded = true,
                            cfTask = CloudflareChallengeTask(
                                targetId = target.id,
                                targetName = target.name,
                                domain = cleanDomain,
                                challengeUrl = homeFetch.url,
                                sourceGroup = target.sourceGroup
                            )
                        )
                    }
                    is FetchOutcome.Success -> {
                        anyHttpResponseOnDomain = true
                        anySuccessOnDomain = true
                        if (lastError == null || lastError!!.startsWith("HTTP 40")) {
                            lastError = "No matching title"
                        }

                        if (!wpProbedForDomain && CommentHtmlParser.hasWordPressSignals(homeFetch.document)) {
                            wpProbedForDomain = true
                            val wpComments = portalScrapers.fetchWordPressJsonComments(
                                cleanDomain, target.name, target.sourceGroup, queriesToTry.first(), episodeLabel
                            )
                            if (wpComments.isNotEmpty()) {
                                return DomainAttemptOutcome(
                                    outcome = SingleTargetOutcome(
                                        comments = wpComments.map { it.copy(mediaTitle = displayTitle) },
                                        resolvedDomain = cleanDomain
                                    ),
                                    responded = true
                                )
                            }
                        }

                        val (homeMatched, homeErr) = resolveContentFromListingDoc(
                            listingDoc = homeFetch.document,
                            listingFinalUrl = homeFetch.finalUrl,
                            target = target,
                            cleanDomain = cleanDomain,
                            displayTitle = displayTitle,
                            matchTitles = matchTitles,
                            episodeLabel = episodeLabel,
                            allowWebViewFallback = allowWebViewFallback,
                            jsRenderBudget = jsRenderBudget,
                            visitedContentUrls = visitedContentUrls,
                            rule = rule
                        )
                        if (homeMatched != null) {
                            return DomainAttemptOutcome(outcome = homeMatched, responded = true)
                        }
                        if (homeErr == "0 comments on page") lastError = homeErr

                        val postForm = SiteDiscoveryScanner.inferPostSearchForm(
                            doc = homeFetch.document,
                            baseUrl = homeFetch.finalUrl
                        )
                        if (postForm != null) {
                            val postOutcome = runCatching {
                                val formBody = FormBody.Builder()
                                    .add(postForm.queryParam, queriesToTry.first())
                                    .build()
                                val postReq = Request.Builder()
                                    .url(postForm.actionUrl)
                                    .header("Referer", homeFetch.finalUrl)
                                    .header("Origin", "https://$cleanDomain")
                                    .post(formBody)
                                    .build()
                                client.newCall(postReq).execute().use { res ->
                                    if (!res.isSuccessful) return@use null
                                    val body = res.body?.string().orEmpty()
                                    if (body.isBlank()) return@use null
                                    Jsoup.parse(body, res.request.url.toString()) to res.request.url.toString()
                                }
                            }.getOrNull()
                            if (postOutcome != null) {
                                val (postMatched, postErr) = resolveContentFromListingDoc(
                                    listingDoc = postOutcome.first,
                                    listingFinalUrl = postOutcome.second,
                                    target = target,
                                    cleanDomain = cleanDomain,
                                    displayTitle = displayTitle,
                                    matchTitles = matchTitles,
                                    episodeLabel = episodeLabel,
                                    allowWebViewFallback = allowWebViewFallback,
                                    jsRenderBudget = jsRenderBudget,
                                    visitedContentUrls = visitedContentUrls,
                                    rule = rule
                                )
                                if (postMatched != null) {
                                    return DomainAttemptOutcome(outcome = postMatched, responded = true)
                                }
                                if (postErr == "0 comments on page") lastError = postErr
                            }
                        }

                        val inferredTemplate = SiteDiscoveryScanner.inferSearchPathTemplate(
                            doc = homeFetch.document,
                            rawHtml = homeFetch.document.outerHtml()
                        )
                        if (inferredTemplate !in triedTemplates) {
                            val inferredUrl = ScraperUtils.buildSearchUrl(
                                cleanDomain = cleanDomain,
                                template = inferredTemplate,
                                queryText = queriesToTry.first()
                            )
                            if (testedUrls.add(ScraperUtils.normalizeUrlKey(inferredUrl))) {
                                when (val inferredFetch = fetchHtml(inferredUrl, allowWebViewFallback = allowWebViewFallback)) {
                                    is FetchOutcome.CloudflareRequired -> {
                                        return DomainAttemptOutcome(
                                            responded = true,
                                            cfTask = CloudflareChallengeTask(
                                                targetId = target.id,
                                                targetName = target.name,
                                                domain = cleanDomain,
                                                challengeUrl = inferredFetch.url,
                                                sourceGroup = target.sourceGroup
                                            )
                                        )
                                    }
                                    is FetchOutcome.Success -> {
                                        val (inferredOutcome, inferredErr) = resolveContentFromListingDoc(
                                            listingDoc = inferredFetch.document,
                                            listingFinalUrl = inferredFetch.finalUrl,
                                            target = target,
                                            cleanDomain = cleanDomain,
                                            displayTitle = displayTitle,
                                            matchTitles = matchTitles,
                                            episodeLabel = episodeLabel,
                                            allowWebViewFallback = allowWebViewFallback,
                                            jsRenderBudget = jsRenderBudget,
                                            visitedContentUrls = visitedContentUrls,
                                            rule = rule
                                        )
                                        if (inferredOutcome != null) {
                                            return DomainAttemptOutcome(outcome = inferredOutcome, responded = true)
                                        }
                                        updateDomainError(inferredErr, isFromSuccessPage = true)
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    }
                    is FetchOutcome.Failure -> {
                        if (!anySuccessOnDomain && lastError == null) {
                            lastError = homeFetch.reason
                        }
                    }
                }
            }
        }

        // 3. Direct-slug fallback for Turkish streaming sites (e.g. /dizi/dexter, /film/inception-izle)
        if (!domainNetworkFailed && target.sourceGroup == SourceGroups.STREAMING) {
            val cats = target.categoriesCsv.lowercase()
            val directPaths = buildList {
                for (slug in slugsToTry.take(2)) {
                    if (cats.contains("dizi") || cats.isBlank()) {
                        add("/dizi/$slug")
                        add("/dizi/$slug-izle")
                        add("/diziler/$slug")
                        add("/series/$slug")
                    }
                    if (cats.contains("film") || cats.isBlank()) {
                        add("/film/$slug")
                        add("/film/$slug-izle")
                        add("/$slug-izle")
                    }
                    if (!cats.contains("dizi")) add("/dizi/$slug")
                }
            }.distinct().take(6)

            for (path in directPaths) {
                val directUrl = "https://$cleanDomain$path"
                val directUrlKey = ScraperUtils.normalizeUrlKey(directUrl)
                if (!testedUrls.add(directUrlKey)) continue
                if (directUrlKey in visitedContentUrls) continue
                when (val directFetch = fetchHtml(directUrl, allowWebViewFallback = allowWebViewFallback)) {
                    is FetchOutcome.CloudflareRequired -> {
                        return DomainAttemptOutcome(
                            responded = true,
                            cfTask = CloudflareChallengeTask(
                                targetId = target.id,
                                targetName = target.name,
                                domain = cleanDomain,
                                challengeUrl = directFetch.url,
                                sourceGroup = target.sourceGroup
                            )
                        )
                    }
                    is FetchOutcome.Success -> {
                        anyHttpResponseOnDomain = true
                        anySuccessOnDomain = true
                        val finalPath = runCatching { java.net.URI(directFetch.finalUrl).path.orEmpty().trimEnd('/') }
                            .getOrDefault("")
                        if (finalPath.isBlank() || finalPath == "/") {
                            if (lastError == null || lastError!!.startsWith("HTTP 40")) {
                                lastError = "No matching title"
                            }
                            continue
                        }
                        val finalPage = if (episodeLabel.isNotBlank() && !ScraperUtils.urlMatchesEpisode(directFetch.finalUrl, episodeLabel)) {
                            val epUrl = ScraperUtils.findEpisodeLink(
                                doc = directFetch.document,
                                episodeLabel = episodeLabel,
                                preferredEpisodeSelector = rule?.episodeLinkSelector.orEmpty()
                            )
                            if (epUrl != null && epUrl != directFetch.finalUrl) {
                                (fetchHtml(epUrl, allowWebViewFallback = allowWebViewFallback) as? FetchOutcome.Success)
                                    ?: directFetch
                            } else directFetch
                        } else directFetch
                        if (!visitedContentUrls.add(ScraperUtils.normalizeUrlKey(finalPage.finalUrl))) {
                            continue
                        }
                        val finalHost = runCatching { java.net.URI(finalPage.finalUrl).host ?: cleanDomain }
                            .getOrDefault(cleanDomain)
                        val comments = extractCommentsFromContentPage(
                            initialDoc = finalPage.document,
                            initialUrl = finalPage.finalUrl,
                            mediaTitle = displayTitle,
                            episodeLabel = episodeLabel.ifBlank { "Genel" },
                            sourceName = target.name,
                            sourceDomain = finalHost,
                            sourceGroup = target.sourceGroup,
                            siteId = target.id,
                            rule = rule,
                            allowCfWebView = allowWebViewFallback,
                            allowJsRenderWebView = true,
                            jsRenderBudget = jsRenderBudget
                        )
                        if (comments.isNotEmpty()) {
                            logDebug("${target.id}: Direct-slug hit ${comments.size} on ${finalPage.finalUrl}")
                            return DomainAttemptOutcome(
                                outcome = SingleTargetOutcome(comments = comments, resolvedDomain = finalHost),
                                responded = true
                            )
                        }
                        if (episodeLabel.isBlank()) {
                            val epFallback = tryEpisodeCommentsFallback(
                                seriesDoc = finalPage.document,
                                seriesUrl = finalPage.finalUrl,
                                target = target,
                                cleanDomain = finalHost,
                                displayTitle = displayTitle,
                                allowCfWebView = allowWebViewFallback,
                                jsRenderBudget = jsRenderBudget,
                                rule = rule
                            )
                            if (epFallback != null) {
                                return DomainAttemptOutcome(outcome = epFallback, responded = true)
                            }
                        }
                        lastError = "0 comments on page"
                    }
                    is FetchOutcome.Failure -> continue
                }
            }
        }

        return DomainAttemptOutcome(
            responded = anyHttpResponseOnDomain,
            lastError = lastError
        )
    }

    private suspend fun scrapeSingleTarget(
        target: ScrapingTargetEntity,
        displayTitle: String,
        localized: LocalizedTitlePair,
        episodeLabel: String,
        traktClientId: String,
        tmdbApiKey: String,
        imdbId: String?,
        allowWebViewFallback: Boolean = true,
        jsRenderBudget: AtomicInteger? = null
    ): SingleTargetOutcome {
        val globalQuery = localized.originalTitle.ifBlank { displayTitle }
        val turkishQuery = localized.turkishTitle.ifBlank { displayTitle }
        val isTurkish = isTurkishSite(target)
        var adapterError: String? = null

        when (target.id) {
            "reddit" -> {
                val reddit = communityScrapers.fetchRedditComments(globalQuery, episodeLabel)
                return if (reddit.isNotEmpty()) {
                    SingleTargetOutcome(comments = reddit.map { it.copy(mediaTitle = displayTitle) })
                } else {
                    SingleTargetOutcome(error = "No matching threads")
                }
            }
            "myanimelist" -> {
                val mal = communityScrapers.fetchJikanMalReviews(globalQuery, episodeLabel)
                return if (mal.isNotEmpty()) {
                    SingleTargetOutcome(comments = mal.map { it.copy(mediaTitle = displayTitle) })
                } else {
                    SingleTargetOutcome(error = "No MAL reviews")
                }
            }
            "anilist" -> {
                val ani = communityScrapers.fetchAniListReviews(globalQuery, episodeLabel)
                return if (ani.isNotEmpty()) {
                    SingleTargetOutcome(comments = ani.map { it.copy(mediaTitle = displayTitle) })
                } else {
                    SingleTargetOutcome(error = "No AniList reviews")
                }
            }
            "trakt" -> {
                val traktComments = if (traktClientId.isNotBlank()) {
                    portalScrapers.fetchTraktComments(globalQuery, imdbId, episodeLabel, traktClientId)
                } else emptyList()
                if (traktComments.isNotEmpty()) {
                    return SingleTargetOutcome(comments = traktComments.map { it.copy(mediaTitle = displayTitle) })
                }
                val webTrakt = portalScrapers.fetchTraktWebComments(target, globalQuery, episodeLabel)
                if (webTrakt.comments.isNotEmpty() || webTrakt.cfTask != null) {
                    return webTrakt.copy(comments = webTrakt.comments.map { it.copy(mediaTitle = displayTitle) })
                }
                adapterError = webTrakt.error ?: if (traktClientId.isBlank()) "No Trakt API key / 0 web comments" else "0 Trakt comments"
            }
            "imdb" -> {
                if (!imdbId.isNullOrBlank()) {
                    val imdbOutcome = communityScrapers.fetchImdbReviews(target, displayTitle, episodeLabel, imdbId)
                    if (imdbOutcome.comments.isNotEmpty() || imdbOutcome.cfTask != null) {
                        return imdbOutcome
                    }
                    adapterError = imdbOutcome.error ?: "0 IMDb reviews"
                } else {
                    adapterError = "IMDb ID not found"
                }
            }
            "letterboxd" -> {
                val lbOutcome = portalScrapers.fetchLetterboxdReviews(target, globalQuery, episodeLabel)
                if (lbOutcome.comments.isNotEmpty() || lbOutcome.cfTask != null) {
                    return lbOutcome.copy(comments = lbOutcome.comments.map { it.copy(mediaTitle = displayTitle) })
                }
                adapterError = lbOutcome.error ?: "0 Letterboxd reviews"
            }
            "tmdb" -> {
                val apiTmdb = if (tmdbApiKey.isNotBlank()) {
                    portalScrapers.fetchTmdbApiReviews(globalQuery, imdbId, episodeLabel, tmdbApiKey)
                } else emptyList()
                if (apiTmdb.isNotEmpty()) {
                    return SingleTargetOutcome(comments = apiTmdb.map { it.copy(mediaTitle = displayTitle) })
                }
                val tmdbOutcome = portalScrapers.fetchTmdbWebReviews(target, globalQuery, episodeLabel)
                if (tmdbOutcome.comments.isNotEmpty()) {
                    return tmdbOutcome.copy(comments = tmdbOutcome.comments.map { it.copy(mediaTitle = displayTitle) })
                }
                adapterError = tmdbOutcome.error ?: "0 TMDB reviews"
            }
            "beyazperde" -> {
                val bpOutcome = portalScrapers.fetchBeyazperdeReviews(target, turkishQuery, globalQuery, displayTitle, episodeLabel)
                if (bpOutcome.comments.isNotEmpty() || bpOutcome.cfTask != null) {
                    return bpOutcome
                }
                adapterError = bpOutcome.error ?: "0 Beyazperde reviews"
            }
            "rottentomatoes" -> {
                val rtOutcome = portalScrapers.fetchRottenTomatoesReviews(target, globalQuery, displayTitle, episodeLabel)
                if (rtOutcome.comments.isNotEmpty() || rtOutcome.cfTask != null) {
                    return rtOutcome
                }
                adapterError = rtOutcome.error ?: "0 RottenTomatoes reviews"
            }
            "metacritic" -> {
                val mcOutcome = portalScrapers.fetchMetacriticReviews(target, globalQuery, displayTitle, episodeLabel)
                if (mcOutcome.comments.isNotEmpty() || mcOutcome.cfTask != null) {
                    return mcOutcome
                }
                adapterError = mcOutcome.error ?: "0 Metacritic reviews"
            }
            "eksisozluk" -> {
                val eksiOutcome = portalScrapers.fetchEksiSozlukEntries(target, turkishQuery, globalQuery, displayTitle, episodeLabel)
                if (eksiOutcome.comments.isNotEmpty() || eksiOutcome.cfTask != null) {
                    return eksiOutcome
                }
                adapterError = eksiOutcome.error ?: "0 Ekşi entries"
            }
            "sinemalar" -> {
                val sinOutcome = portalScrapers.fetchSinemalarReviews(target, turkishQuery, globalQuery, displayTitle, episodeLabel)
                if (sinOutcome.comments.isNotEmpty() || sinOutcome.cfTask != null) {
                    return sinOutcome
                }
                adapterError = sinOutcome.error ?: "0 Sinemalar reviews"
            }
        }

        val queriesToTry = if (isTurkish) {
            listOf(turkishQuery, globalQuery).map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
        } else {
            listOf(globalQuery, displayTitle).map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
        }
        val matchTitles = listOf(turkishQuery, globalQuery, displayTitle)
            .map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
        val slugsToTry = queriesToTry.map(ScraperUtils::slugify).filter { it.length >= 2 }.distinct()

        val rule = SiteConfigRegistry.getRule(target.id, target.activeDomain, target.name)
        val domainsToTry = buildList {
            rule?.activeDomain?.takeIf { it.isNotBlank() }?.let { ruleDom ->
                if (!ruleDom.equals(target.activeDomain, ignoreCase = true) &&
                    target.status.equals("UNKNOWN", ignoreCase = true)
                ) {
                    add(ruleDom)
                }
            }
            add(target.activeDomain)
            rule?.candidateDomains.orEmpty().forEach { cand ->
                if (cand.isNotBlank() && !cand.equals(target.activeDomain, ignoreCase = true)) add(cand)
            }
            target.candidateDomainsCsv.split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() && it != target.activeDomain }
                .take(4)
                .forEach { add(it) }
        }.distinctBy { it.lowercase() }

        val wpEditorialIds = setOf(
            "filmloverss", "kayiprihtim", "22dakika", "altyazi", "episodedergi",
            "indiewire", "variety", "hollywoodreporter", "decider", "denofgeek",
            "tvline", "flickeringmyth"
        )

        val fallbackSearchTemplates = listOfNotNull(
            rule?.searchPathTemplate?.takeIf { it.isNotBlank() },
            target.searchPathTemplate,
            "/?s={query}",
            "/arama?q={query}",
            "/search?q={query}",
            "/arama/{query}",
            "/ara?q={query}"
        ).filter { it.isNotBlank() }.distinct()

        var lastError: String? = adapterError
        var firstCfTask: CloudflareChallengeTask? = null
        var anyDomainResponded = false
        var workingResolvedDomain: String? = null
        val visitedCleanHosts = HashSet<String>()

        for (rawDomain in domainsToTry) {
            val cleanDomain = DomainHealthChecker.cleanHost(rawDomain)
            if (cleanDomain.isBlank() || !visitedCleanHosts.add(cleanDomain)) continue
            val attempt = scrapeSingleDomain(
                target = target,
                cleanDomain = cleanDomain,
                displayTitle = displayTitle,
                episodeLabel = episodeLabel,
                queriesToTry = queriesToTry,
                matchTitles = matchTitles,
                slugsToTry = slugsToTry,
                fallbackSearchTemplates = fallbackSearchTemplates,
                wpEditorialIds = wpEditorialIds,
                allowWebViewFallback = allowWebViewFallback,
                jsRenderBudget = jsRenderBudget,
                rule = rule
            )
            attempt.outcome?.resolvedDomain?.let { resolved ->
                DomainHealthChecker.cleanHost(resolved).takeIf { it.isNotBlank() }?.let { visitedCleanHosts.add(it) }
            }
            if (attempt.outcome != null) return attempt.outcome
            if (attempt.cfTask != null) {
                firstCfTask = attempt.cfTask
                workingResolvedDomain = attempt.cfTask.domain
                break
            }
            if (attempt.responded) {
                anyDomainResponded = true
                if (workingResolvedDomain == null) workingResolvedDomain = cleanDomain
            }
            if (!attempt.lastError.isNullOrBlank()) {
                lastError = attempt.lastError
            }
        }

        // 4. Mirror auto-heal fallback when all known domains were unreachable/blocked
        if (!anyDomainResponded && firstCfTask == null && DomainHealthChecker.isRotatableTarget(target, target.activeDomain)) {
            val liveMirror = DomainHealthChecker.findLiveMirrorHost(
                client = client,
                target = target,
                excludeHosts = visitedCleanHosts
            )
            if (!liveMirror.isNullOrBlank() && visitedCleanHosts.add(DomainHealthChecker.cleanHost(liveMirror))) {
                logDebug("${target.id}: Found live mirror $liveMirror")
                val attempt = scrapeSingleDomain(
                    target = target,
                    cleanDomain = liveMirror,
                    displayTitle = displayTitle,
                    episodeLabel = episodeLabel,
                    queriesToTry = queriesToTry,
                    matchTitles = matchTitles,
                    slugsToTry = slugsToTry,
                    fallbackSearchTemplates = fallbackSearchTemplates,
                    wpEditorialIds = wpEditorialIds,
                    allowWebViewFallback = allowWebViewFallback,
                    jsRenderBudget = jsRenderBudget,
                    rule = rule
                )
                if (attempt.outcome != null) {
                    return attempt.outcome.copy(resolvedDomain = attempt.outcome.resolvedDomain ?: liveMirror)
                }
                if (attempt.cfTask != null) {
                    return SingleTargetOutcome(cfTask = attempt.cfTask, resolvedDomain = liveMirror)
                }
                if (attempt.responded) {
                    anyDomainResponded = true
                    workingResolvedDomain = liveMirror
                }
                if (!attempt.lastError.isNullOrBlank()) {
                    lastError = attempt.lastError
                }
            }
        }

        return if (firstCfTask != null) {
            SingleTargetOutcome(cfTask = firstCfTask, resolvedDomain = workingResolvedDomain)
        } else {
            val errorMsg = lastError ?: if (anyDomainResponded) "0 comments found" else "Unreachable"
            SingleTargetOutcome(error = errorMsg, resolvedDomain = workingResolvedDomain)
        }
    }

    private suspend fun fetchHtml(url: String, allowWebViewFallback: Boolean = true): FetchOutcome {
        val safeUrl = if (url.startsWith("http://", ignoreCase = true)) {
            "https://" + url.substring(7)
        } else {
            url
        }
        val okOutcome = try {
            val request = Request.Builder().url(safeUrl).get().build()
            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                val body = response.body?.string().orEmpty()
                when {
                    CloudflareCookieStore.isSeizedOrErrorPage(finalUrl, body) ->
                        FetchOutcome.Failure("Blocked/Seized")
                    CloudflareCookieStore.isCloudflareChallenge(response.code, response.headers, body) ->
                        FetchOutcome.CloudflareRequired(finalUrl)
                    response.code == 403 && !safeUrl.contains(".json", ignoreCase = true) ->
                        FetchOutcome.CloudflareRequired(finalUrl)
                    !response.isSuccessful ->
                        FetchOutcome.Failure("HTTP ${response.code}")
                    else ->
                        FetchOutcome.Success(Jsoup.parse(body, finalUrl), finalUrl)
                }
            }
        } catch (e: Exception) {
            FetchOutcome.Failure(e.localizedMessage ?: "Network error")
        }

        val allowedByContext = currentCoroutineContext()[HeadlessWebViewPolicy]?.allowed ?: true
        if (okOutcome is FetchOutcome.CloudflareRequired &&
            allowWebViewFallback &&
            allowedByContext &&
            WebViewHtmlFetcher.isAvailable()
        ) {
            when (val wv = WebViewHtmlFetcher.fetchHtml(okOutcome.url)) {
                is WebViewFetchResult.Success -> {
                    return FetchOutcome.Success(Jsoup.parse(wv.html, wv.finalUrl), wv.finalUrl)
                }
                is WebViewFetchResult.ChallengeRequired -> {
                    return FetchOutcome.CloudflareRequired(wv.url)
                }
                is WebViewFetchResult.Failure -> {
                    return FetchOutcome.Failure(wv.reason)
                }
                null -> Unit
            }
        }
        return okOutcome
    }

    private fun resolveLocalizedTitles(inputTitle: String, imdbId: String?): LocalizedTitlePair {
        val cleanInput = inputTitle.trim()
        if (cleanInput.isBlank()) return LocalizedTitlePair(cleanInput, cleanInput)

        var trTitle: String? = null
        var enTitle: String? = null

        runCatching {
            val qid = findWikidataQid(cleanInput, imdbId)
            if (!qid.isNullOrBlank()) {
                val entityUrl = "https://www.wikidata.org/w/api.php?action=wbgetentities&ids=$qid&props=labels&languages=tr|en&format=json"
                val req = Request.Builder()
                    .url(entityUrl)
                    .header("User-Agent", "YorumlarAndroid/1.0")
                    .build()
                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val labels = JSONObject(res.body?.string().orEmpty())
                            .optJSONObject("entities")
                            ?.optJSONObject(qid)
                            ?.optJSONObject("labels")
                        trTitle = labels?.optJSONObject("tr")?.optString("value")?.takeIf { it.isNotBlank() }
                        enTitle = labels?.optJSONObject("en")?.optString("value")?.takeIf { it.isNotBlank() }
                    }
                }
            }
        }

        if (trTitle.isNullOrBlank()) {
            runCatching {
                val encoded = URLEncoder.encode(enTitle ?: cleanInput, "UTF-8")
                val req = Request.Builder()
                    .url("https://itunes.apple.com/search?term=$encoded&country=tr&media=movie&entity=movie&limit=2")
                    .build()
                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("results")
                        val trackName = arr?.optJSONObject(0)?.optString("trackName")?.trim()
                        if (!trackName.isNullOrBlank() && trackName.length <= 80) {
                            trTitle = trackName
                        }
                    }
                }
            }
        }

        return LocalizedTitlePair(
            turkishTitle = trTitle ?: cleanInput,
            originalTitle = enTitle ?: cleanInput
        )
    }

    private fun findWikidataQid(title: String, imdbId: String?): String? {
        if (!imdbId.isNullOrBlank() && imdbId.startsWith("tt")) {
            val q = URLEncoder.encode("haswbstatement:P345=$imdbId", "UTF-8")
            val url = "https://www.wikidata.org/w/api.php?action=query&list=search&srsearch=$q&srlimit=1&format=json"
            runCatching {
                val req = Request.Builder().url(url).header("User-Agent", "YorumlarAndroid/1.0").build()
                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val first = JSONObject(res.body?.string().orEmpty())
                            .optJSONObject("query")
                            ?.optJSONArray("search")
                            ?.optJSONObject(0)
                        val qid = first?.optString("title")
                        if (!qid.isNullOrBlank() && qid.startsWith("Q")) return qid
                    }
                }
            }
        }

        for (lang in listOf("tr", "en")) {
            val encoded = URLEncoder.encode(title, "UTF-8")
            val url = "https://www.wikidata.org/w/api.php?action=wbsearchentities&search=$encoded&language=$lang&limit=5&format=json"
            runCatching {
                val req = Request.Builder().url(url).header("User-Agent", "YorumlarAndroid/1.0").build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val list = JSONObject(res.body?.string().orEmpty()).optJSONArray("search") ?: return@use
                    for (i in 0 until list.length()) {
                        val item = list.optJSONObject(i) ?: continue
                        val desc = item.optString("description", "").lowercase()
                        if (desc.contains("film") || desc.contains("movie") || desc.contains("dizi") ||
                            desc.contains("series") || desc.contains("television") || desc.contains("anime") ||
                            desc.contains("show")
                        ) {
                            val id = item.optString("id")
                            if (id.startsWith("Q")) return id
                        }
                    }
                }
            }
        }
        return null
    }

    private fun resolveImdbIdQuick(title: String): String? = runCatching {
        val clean = title.lowercase().replace(Regex("[^a-z0-9 ]"), "").trim()
        if (clean.isEmpty()) return@runCatching null
        val firstChar = clean.first()
        val encoded = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
        val req = Request.Builder()
            .url("https://v3.sg.media-imdb.com/suggestion/$firstChar/$encoded.json")
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@use null
            val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("d") ?: return@use null
            for (i in 0 until arr.length()) {
                val id = arr.optJSONObject(i)?.optString("id").orEmpty()
                if (id.startsWith("tt")) return@use id
            }
            null
        }
    }.getOrNull()

    companion object {
        fun isTargetCompatibleWithMediaType(
            target: ScrapingTargetEntity,
            mediaType: String?
        ): Boolean {
            val normalizedType = mediaType?.trim()?.uppercase().orEmpty()
            if (normalizedType.isBlank() || target.sourceGroup != SourceGroups.STREAMING) return true
            val cats = target.categoriesCsv.lowercase()
            if (cats.isBlank()) return true
            val hasFilm = cats.contains("film")
            val hasDizi = cats.contains("dizi")
            return when (normalizedType) {
                "MOVIE", "FILM" -> hasFilm || !hasDizi
                "TV", "SERIES", "DIZI", "SHOW" -> hasDizi || !hasFilm
                else -> true
            }
        }

        fun isSpoilerPlaceholderOnly(rawText: String): Boolean =
            CommentHtmlParser.isSpoilerPlaceholderOnly(rawText)

        fun isNoiseOrBoilerplateComment(rawText: String): Boolean =
            CommentHtmlParser.isNoiseOrBoilerplateComment(rawText)

        fun commentFingerprint(comment: AggregatedCommentEntity): String =
            ScraperUtils.commentFingerprint(comment)
    }
}
