package com.example.data.network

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
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

enum class DiscoveryScope {
    SERIES,
    MOVIES,
    FORUMS
}

data class DiscoveredSiteCandidate(
    val domain: String,
    val suggestedName: String,
    val samplePageUrl: String,
    val searchPathTemplate: String,
    val sourceGroup: String,
    val categoriesCsv: String,
    val protectionType: String,
    val parsedCommentCount: Int,
    val commentSignal: String,
    val score: Int
)

data class DiscoveryRunResult(
    val candidates: List<DiscoveredSiteCandidate>,
    val queriesTried: Int,
    val totalDomainsChecked: Int,
    val searchBlocked: Boolean = false,
    val error: String? = null
)

data class DiscoveryUiState(
    val isScanning: Boolean = false,
    val scope: DiscoveryScope = DiscoveryScope.SERIES,
    val candidates: List<DiscoveredSiteCandidate> = emptyList(),
    val lastResultSummary: DiscoveryRunResult? = null,
    val errorMessage: String? = null
)

class SiteDiscoveryScanner(
    private val client: OkHttpClient = CloudflareCookieStore.okHttpClient
) {
    private val htmlParser = CommentHtmlParser(client)
    suspend fun discoverActiveSites(
        scope: DiscoveryScope,
        seedTitle: String,
        existingTargets: List<ScrapingTargetEntity>,
        maxCandidatesToProbe: Int = 12
    ): DiscoveryRunResult = withContext(Dispatchers.IO) {
        val cleanSeed = seedTitle.trim().ifBlank { defaultSeedForScope(scope) }
        val queries = buildDiscoveryQueries(scope, cleanSeed)
        val existingRoots = existingTargets
            .flatMap { t ->
                buildList {
                    add(t.activeDomain)
                    addAll(t.candidateDomainsCsv.split(","))
                }
            }
            .map { ScraperUtils.rootDomainOf(DomainHealthChecker.cleanHost(it)) }
            .filter { it.isNotBlank() }
            .toSet()

        val foundByRoot = LinkedHashMap<String, String>()
        var anySearchSucceeded = false
        for (query in queries) {
            val urls = fetchDuckDuckGoResultUrls(client, query, maxResults = 16)
            if (urls.isNotEmpty()) anySearchSucceeded = true
            for (url in urls) {
                val host = DomainHealthChecker.cleanHost(runCatching { URI(url).host.orEmpty() }.getOrDefault(""))
                if (host.isBlank() || isIgnoredDiscoveryHost(host)) continue
                val root = ScraperUtils.rootDomainOf(host)
                if (root.isBlank() || root in existingRoots) continue
                foundByRoot.putIfAbsent(root, url)
                if (foundByRoot.size >= maxCandidatesToProbe) break
            }
            if (foundByRoot.size >= maxCandidatesToProbe) break
        }

        if (foundByRoot.isEmpty()) {
            return@withContext DiscoveryRunResult(
                candidates = emptyList(),
                queriesTried = queries.size,
                totalDomainsChecked = 0,
                searchBlocked = !anySearchSucceeded
            )
        }

        val gate = Semaphore(permits = 4)
        val scoredCandidates = coroutineScope {
            foundByRoot.entries.map { (rootDomain, sampleUrl) ->
                async {
                    gate.withPermit {
                        withTimeoutOrNull(12_000L) {
                            probeAndScoreCandidate(rootDomain, sampleUrl, scope, cleanSeed)
                        }
                    }
                }
            }.awaitAll().filterNotNull()
        }.sortedWith(
            compareByDescending<DiscoveredSiteCandidate> { it.parsedCommentCount > 0 }
                .thenByDescending { it.score }
                .thenByDescending { it.parsedCommentCount }
        )

        DiscoveryRunResult(
            candidates = scoredCandidates,
            queriesTried = queries.size,
            totalDomainsChecked = foundByRoot.size,
            searchBlocked = false
        )
    }

    private fun probeAndScoreCandidate(
        rootDomain: String,
        sampleUrl: String,
        scope: DiscoveryScope,
        seedTitle: String
    ): DiscoveredSiteCandidate? {
        return runCatching {
            val request = Request.Builder().url(sampleUrl).get().build()
            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                val finalHost = DomainHealthChecker.cleanHost(response.request.url.host)
                val body = response.body?.string().orEmpty()
                if (finalHost.isBlank() || isIgnoredDiscoveryHost(finalHost)) return@use null
                if (CloudflareCookieStore.isSeizedOrErrorPage(finalUrl, body)) return@use null

                val isCf = CloudflareCookieStore.isCloudflareChallenge(response.code, response.headers, body)
                if (isCf) {
                    val stemName = prettifyDomainName(rootDomain)
                    return@use DiscoveredSiteCandidate(
                        domain = finalHost,
                        suggestedName = stemName,
                        samplePageUrl = finalUrl,
                        searchPathTemplate = "/?s={query}",
                        sourceGroup = if (scope == DiscoveryScope.FORUMS) SourceGroups.COMMUNITY else SourceGroups.STREAMING,
                        categoriesCsv = categoriesForScope(scope),
                        protectionType = "CLOUDFLARE",
                        parsedCommentCount = 0,
                        commentSignal = "CF_CHECK",
                        score = 18
                    )
                }

                if (!response.isSuccessful || body.length < 400) return@use null
                val doc = Jsoup.parse(body, finalUrl)
                val parsedComments = htmlParser.parseCommentsFromHtml(
                    doc = doc,
                    pageUrl = finalUrl,
                    mediaTitle = seedTitle,
                    episodeLabel = "Genel",
                    sourceName = prettifyDomainName(finalHost),
                    sourceDomain = finalHost,
                    sourceGroup = if (scope == DiscoveryScope.FORUMS) SourceGroups.COMMUNITY else SourceGroups.STREAMING
                )

                val signal = detectCommentSignals(doc, body, parsedComments.size)
                val searchTemplate = inferSearchPathTemplate(doc, body)
                val suggestedName = extractFriendlySiteName(doc, finalHost)
                val score = computeCandidateScore(
                    parsedCommentCount = parsedComments.size,
                    signal = signal,
                    isCloudflare = false,
                    hasSearchForm = searchTemplate != "/arama?q={query}"
                )

                DiscoveredSiteCandidate(
                    domain = finalHost,
                    suggestedName = suggestedName,
                    samplePageUrl = finalUrl,
                    searchPathTemplate = searchTemplate,
                    sourceGroup = if (scope == DiscoveryScope.FORUMS) SourceGroups.COMMUNITY else SourceGroups.STREAMING,
                    categoriesCsv = categoriesForScope(scope),
                    protectionType = "NONE",
                    parsedCommentCount = parsedComments.size,
                    commentSignal = signal,
                    score = score
                )
            }
        }.getOrNull()
    }

    companion object {
        private val IGNORED_HOST_FRAGMENTS = listOf(
            "youtube.com", "youtu.be", "instagram.com", "facebook.com", "twitter.com",
            "x.com", "tiktok.com", "pinterest.com", "linkedin.com", "reddit.com",
            "wikipedia.org", "wikidata.org", "t.me", "telegram.me", "discord.com",
            "netflix.com", "primevideo.com", "disneyplus.com", "hbomax.com", "max.com",
            "blutv.com", "exxen.com", "gain.tv", "mubi.com", "todtv.com.tr",
            "play.google.com", "apps.apple.com", "apple.com", "spotify.com",
            "duckduckgo.com", "google.com", "bing.com", "yandex.",
            "alliance4creativity.com", "btk.gov.tr", "tib.gov.tr",
            "sedoparking.com", "parkingcrew.net", "dan.com", "hugedomains.com"
        )

        private val DDG_LINK_REGEX = Regex("href=\"([^\"]+)\"")

        fun defaultSeedForScope(scope: DiscoveryScope): String = when (scope) {
            DiscoveryScope.SERIES -> "Dexter"
            DiscoveryScope.MOVIES -> "Inception"
            DiscoveryScope.FORUMS -> "Breaking Bad"
        }

        fun categoriesForScope(scope: DiscoveryScope): String = when (scope) {
            DiscoveryScope.SERIES -> "Dizi,Keşif"
            DiscoveryScope.MOVIES -> "Film,Keşif"
            DiscoveryScope.FORUMS -> "Topluluk,Eleştiri,Keşif"
        }

        fun buildDiscoveryQueries(scope: DiscoveryScope, seedTitle: String): List<String> {
            val clean = seedTitle.trim().ifBlank { defaultSeedForScope(scope) }
            return when (scope) {
                DiscoveryScope.SERIES -> listOf(
                    "\"$clean\" dizi izle yorumlar",
                    "\"$clean\" 1. sezon yorumları",
                    "\"Breaking Bad\" dizi izle yorumlar"
                ).distinct()
                DiscoveryScope.MOVIES -> listOf(
                    "\"$clean\" film izle yorumlar",
                    "\"$clean\" türkçe dublaj izle yorumlar",
                    "\"Interstellar\" film izle yorumlar"
                ).distinct()
                DiscoveryScope.FORUMS -> listOf(
                    "\"$clean\" dizi inceleme yorumlar",
                    "\"$clean\" forum yorum",
                    "\"$clean\" yorumları"
                ).distinct()
            }
        }

        fun isIgnoredDiscoveryHost(host: String): Boolean {
            val cleaned = DomainHealthChecker.cleanHost(host)
            if (cleaned.isBlank() || !cleaned.contains(".")) return true
            return IGNORED_HOST_FRAGMENTS.any { frag ->
                cleaned == frag || cleaned.endsWith(".$frag") || (frag.endsWith(".") && cleaned.contains(frag))
            }
        }

        fun fetchDuckDuckGoResultUrls(
            client: OkHttpClient,
            query: String,
            maxResults: Int = 14
        ): List<String> {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val endpoints = listOf(
                "https://html.duckduckgo.com/html/?q=$encoded&kl=tr-tr",
                "https://lite.duckduckgo.com/lite/?q=$encoded&kl=tr-tr"
            )
            for (endpoint in endpoints) {
                val urls = runCatching {
                    val req = Request.Builder()
                        .url(endpoint)
                        .header("User-Agent", CloudflareCookieStore.currentUserAgent)
                        .header("Accept-Language", "tr-TR,tr;q=0.9,en-US;q=0.8,en;q=0.7")
                        .build()
                    client.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) return@use emptyList()
                        val html = res.body?.string().orEmpty()
                        if (html.isBlank()) return@use emptyList()
                        extractDuckDuckGoUrls(html, maxResults)
                    }
                }.getOrDefault(emptyList())
                if (urls.isNotEmpty()) return urls
            }
            return emptyList()
        }

        fun extractDuckDuckGoUrls(html: String, maxResults: Int = 14): List<String> {
            val doc = Jsoup.parse(html)
            val result = linkedSetOf<String>()

            val anchors = doc.select("a.result__a[href], a.result-link[href], a[href*='uddg=']")
            for (a in anchors) {
                val rawHref = a.attr("href")
                val decoded = decodeDuckDuckGoRedirect(rawHref) ?: continue
                if (decoded.startsWith("http://") || decoded.startsWith("https://")) {
                    val host = DomainHealthChecker.cleanHost(runCatching { URI(decoded).host.orEmpty() }.getOrDefault(""))
                    if (host.isNotBlank() && !host.contains("duckduckgo.com")) {
                        result.add(decoded)
                        if (result.size >= maxResults) return result.toList()
                    }
                }
            }

            if (result.isEmpty()) {
                for (match in DDG_LINK_REGEX.findAll(html)) {
                    val decoded = decodeDuckDuckGoRedirect(match.groupValues[1]) ?: continue
                    if (decoded.startsWith("http")) {
                        val host = DomainHealthChecker.cleanHost(runCatching { URI(decoded).host.orEmpty() }.getOrDefault(""))
                        if (host.isNotBlank() && !host.contains("duckduckgo.com")) {
                            result.add(decoded)
                            if (result.size >= maxResults) break
                        }
                    }
                }
            }
            return result.toList()
        }

        fun decodeDuckDuckGoRedirect(rawHref: String): String? {
            if (rawHref.isBlank()) return null
            val unescaped = rawHref.replace("&amp;", "&")
            if (unescaped.contains("uddg=")) {
                val encodedTarget = unescaped.substringAfter("uddg=").substringBefore("&")
                return runCatching { URLDecoder.decode(encodedTarget, "UTF-8") }.getOrNull()
                    ?.takeIf { it.startsWith("http") }
            }
            if (unescaped.startsWith("http://") || unescaped.startsWith("https://")) {
                return unescaped
            }
            return null
        }

        data class PostSearchForm(val actionUrl: String, val queryParam: String)

        fun inferPostSearchForm(doc: Document, baseUrl: String): PostSearchForm? {
            val baseUri = runCatching { URI(baseUrl) }.getOrNull() ?: return null
            for (form in doc.select("form")) {
                if (!form.attr("method").equals("post", ignoreCase = true)) continue
                val input = form.selectFirst("input[type=search], input[name=s], input[name=q], input[name=query], input[name=kelime], input[name=arama], input[name=search], input[name=adi]")
                    ?: continue
                val paramName = input.attr("name").trim().ifBlank { continue }
                val actionRaw = form.attr("action").trim()
                val actionUrl = when {
                    actionRaw.isBlank() -> baseUrl
                    actionRaw.startsWith("http://") || actionRaw.startsWith("https://") -> actionRaw
                    else -> runCatching { baseUri.resolve(actionRaw).toString() }.getOrNull() ?: baseUrl
                }
                return PostSearchForm(actionUrl = actionUrl, queryParam = paramName)
            }
            return null
        }

        fun inferSearchPathTemplate(doc: Document, rawHtml: String): String {
            val forms = doc.select("form[action], form")
            for (form in forms) {
                if (form.attr("method").equals("post", ignoreCase = true)) continue
                val input = form.selectFirst("input[type=search], input[name=s], input[name=q], input[name=query], input[name=kelime], input[name=arama], input[name=search], input[name=term]")
                    ?: continue
                val paramName = input.attr("name").trim().ifBlank { "q" }
                val actionRaw = form.attr("action").trim()
                val actionPath = when {
                    actionRaw.isBlank() || actionRaw == "/" -> "/"
                    actionRaw.startsWith("http") -> runCatching { URI(actionRaw).path.ifBlank { "/" } }.getOrDefault("/")
                    actionRaw.startsWith("/") -> actionRaw.substringBefore("?")
                    else -> "/$actionRaw".substringBefore("?")
                }
                return "$actionPath?$paramName={query}"
            }
            return if (CommentHtmlParser.hasWordPressSignals(doc) || rawHtml.contains("/wp-content/", ignoreCase = true)) {
                "/?s={query}"
            } else {
                "/arama?q={query}"
            }
        }

        fun detectCommentSignals(doc: Document, rawHtml: String, parsedCount: Int): String {
            if (parsedCount > 0) return "HTML_PARSED"
            val lower = rawHtml.lowercase()
            if (lower.contains("disqus.com/embed.js") || lower.contains("id=\"disqus_thread\"") || lower.contains("id='disqus_thread'")) {
                return "DISQUS"
            }
            if (doc.selectFirst("form[action*=comment], #comments, .comments-list, .yorumlar, .yorum-listesi") != null) {
                return "AJAX_COMMENTS"
            }
            if (CommentHtmlParser.hasWordPressSignals(doc)) {
                return "WORDPRESS"
            }
            return "NONE"
        }

        fun computeCandidateScore(
            parsedCommentCount: Int,
            signal: String,
            isCloudflare: Boolean,
            hasSearchForm: Boolean
        ): Int {
            var score = (parsedCommentCount * 4).coerceAtMost(60)
            score += when (signal) {
                "HTML_PARSED" -> 20
                "AJAX_COMMENTS" -> 16
                "DISQUS" -> 12
                "WORDPRESS" -> 10
                else -> 0
            }
            if (!isCloudflare) score += 12
            if (hasSearchForm) score += 8
            return score.coerceIn(0, 100)
        }

        fun extractFriendlySiteName(doc: Document, host: String): String {
            val ogSite = doc.selectFirst("meta[property=og:site_name]")?.attr("content")?.trim().orEmpty()
            if (ogSite.length in 2..28) return ogSite
            val titleTail = doc.title()
                .split(" - ", " | ", " – ", " • ")
                .lastOrNull()
                ?.trim()
                .orEmpty()
            if (titleTail.length in 3..26 && !titleTail.contains("404")) {
                return titleTail
            }
            return prettifyDomainName(host)
        }

        private fun prettifyDomainName(host: String): String {
            val stem = DomainHealthChecker.cleanHost(host).substringBefore(".")
            return stem.replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
            }.ifBlank { host }
        }
    }
}
