package com.example.data.network

import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.ScrapingTargetEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale

data class CloudflareChallengeTask(
    val targetId: String,
    val targetName: String,
    val domain: String,
    val challengeUrl: String
)

data class ScrapeBatchResult(
    val comments: List<AggregatedCommentEntity>,
    val cloudflareTasks: List<CloudflareChallengeTask>,
    val sourcesScanned: Int,
    val errors: List<String>
)

class CommentScraperEngine {
    private val client = CloudflareCookieStore.okHttpClient

    suspend fun scanTargetsForMedia(
        title: String,
        episodeLabel: String,
        targets: List<ScrapingTargetEntity>,
        traktClientId: String = "",
        imdbId: String? = null
    ): ScrapeBatchResult = withContext(Dispatchers.IO) {
        val enabledTargets = targets.filter { it.isEnabled }
        if (enabledTargets.isEmpty()) {
            return@withContext ScrapeBatchResult(emptyList(), emptyList(), 0, emptyList())
        }

        val allComments = mutableListOf<AggregatedCommentEntity>()
        val cfTasks = mutableListOf<CloudflareChallengeTask>()
        val errors = mutableListOf<String>()

        coroutineScope {
            val jobs = enabledTargets.map { target ->
                async {
                    scrapeSingleTarget(
                        target = target,
                        title = title,
                        episodeLabel = episodeLabel,
                        traktClientId = traktClientId,
                        imdbId = imdbId
                    )
                }
            }
            jobs.awaitAll().forEach { outcome ->
                allComments.addAll(outcome.comments)
                outcome.cfTask?.let { cfTasks.add(it) }
                outcome.error?.let { errors.add(it) }
            }
        }

        ScrapeBatchResult(
            comments = allComments.distinctBy { it.id },
            cloudflareTasks = cfTasks,
            sourcesScanned = enabledTargets.size,
            errors = errors
        )
    }

    suspend fun scrapeCustomUrl(
        url: String,
        mediaTitle: String,
        episodeLabel: String,
        sourceName: String = ""
    ): ScrapeBatchResult = withContext(Dispatchers.IO) {
        val normalizedUrl = if (url.startsWith("http")) url else "https://$url"
        val host = runCatching { java.net.URI(normalizedUrl).host ?: "custom" }.getOrDefault("custom")
        val label = sourceName.ifBlank { host }

        when (val fetch = fetchHtml(normalizedUrl)) {
            is FetchOutcome.CloudflareRequired -> {
                ScrapeBatchResult(
                    comments = emptyList(),
                    cloudflareTasks = listOf(
                        CloudflareChallengeTask(
                            targetId = "custom_${host.hashCode()}",
                            targetName = label,
                            domain = host,
                            challengeUrl = normalizedUrl
                        )
                    ),
                    sourcesScanned = 1,
                    errors = emptyList()
                )
            }
            is FetchOutcome.Success -> {
                val parsed = parseCommentsFromHtml(
                    doc = fetch.document,
                    pageUrl = fetch.finalUrl,
                    mediaTitle = mediaTitle.ifBlank { fetch.document.title().take(60) },
                    episodeLabel = episodeLabel,
                    sourceName = label,
                    sourceDomain = host
                )
                ScrapeBatchResult(
                    comments = parsed,
                    cloudflareTasks = emptyList(),
                    sourcesScanned = 1,
                    errors = emptyList()
                )
            }
            is FetchOutcome.Failure -> {
                ScrapeBatchResult(emptyList(), emptyList(), 1, listOf("${label}: ${fetch.reason}"))
            }
        }
    }

    private data class SingleTargetOutcome(
        val comments: List<AggregatedCommentEntity> = emptyList(),
        val cfTask: CloudflareChallengeTask? = null,
        val error: String? = null
    )

    private fun scrapeSingleTarget(
        target: ScrapingTargetEntity,
        title: String,
        episodeLabel: String,
        traktClientId: String,
        imdbId: String?
    ): SingleTargetOutcome {
        if (target.id == "trakt" && traktClientId.isNotBlank()) {
            val traktComments = fetchTraktComments(title, imdbId, episodeLabel, traktClientId)
            if (traktComments.isNotEmpty()) {
                return SingleTargetOutcome(comments = traktComments)
            }
        }

        val cleanDomain = target.activeDomain.removePrefix("https://").removePrefix("http://").trimEnd('/')
        val encodedQuery = URLEncoder.encode(title.trim(), "UTF-8")
        val searchUrl = "https://$cleanDomain${target.searchPathTemplate.replace("{query}", encodedQuery)}"

        return when (val searchFetch = fetchHtml(searchUrl)) {
            is FetchOutcome.CloudflareRequired -> {
                SingleTargetOutcome(
                    cfTask = CloudflareChallengeTask(
                        targetId = target.id,
                        targetName = target.name,
                        domain = cleanDomain,
                        challengeUrl = searchUrl
                    )
                )
            }
            is FetchOutcome.Failure -> {
                SingleTargetOutcome(error = "${target.name}: ${searchFetch.reason}")
            }
            is FetchOutcome.Success -> {
                val matchedUrl = findBestContentLink(
                    doc = searchFetch.document,
                    baseUrl = searchFetch.finalUrl,
                    title = title,
                    episodeLabel = episodeLabel
                ) ?: searchFetch.finalUrl

                val targetPage = if (matchedUrl != searchFetch.finalUrl) {
                    when (val pageFetch = fetchHtml(matchedUrl)) {
                        is FetchOutcome.CloudflareRequired -> {
                            return SingleTargetOutcome(
                                cfTask = CloudflareChallengeTask(
                                    targetId = target.id,
                                    targetName = target.name,
                                    domain = cleanDomain,
                                    challengeUrl = matchedUrl
                                )
                            )
                        }
                        is FetchOutcome.Success -> pageFetch
                        is FetchOutcome.Failure -> searchFetch
                    }
                } else {
                    searchFetch
                }

                // If episode specified and we landed on show root, try jumping to episode link
                val finalPage = if (episodeLabel.isNotBlank() && !urlMatchesEpisode(targetPage.finalUrl, episodeLabel)) {
                    val epUrl = findEpisodeLink(targetPage.document, targetPage.finalUrl, episodeLabel)
                    if (epUrl != null && epUrl != targetPage.finalUrl) {
                        when (val epFetch = fetchHtml(epUrl)) {
                            is FetchOutcome.Success -> epFetch
                            is FetchOutcome.CloudflareRequired -> {
                                return SingleTargetOutcome(
                                    cfTask = CloudflareChallengeTask(
                                        targetId = target.id,
                                        targetName = target.name,
                                        domain = cleanDomain,
                                        challengeUrl = epUrl
                                    )
                                )
                            }
                            is FetchOutcome.Failure -> targetPage
                        }
                    } else targetPage
                } else targetPage

                val comments = parseCommentsFromHtml(
                    doc = finalPage.document,
                    pageUrl = finalPage.finalUrl,
                    mediaTitle = title,
                    episodeLabel = episodeLabel.ifBlank { "Genel" },
                    sourceName = target.name,
                    sourceDomain = cleanDomain
                )
                SingleTargetOutcome(comments = comments)
            }
        }
    }

    private sealed interface FetchOutcome {
        data class Success(val document: Document, val finalUrl: String) : FetchOutcome
        data class CloudflareRequired(val url: String) : FetchOutcome
        data class Failure(val reason: String) : FetchOutcome
    }

    private fun fetchHtml(url: String): FetchOutcome {
        return try {
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                val body = response.body?.string().orEmpty()
                if (CloudflareCookieStore.isCloudflareChallenge(response.code, response.headers, body)) {
                    FetchOutcome.CloudflareRequired(finalUrl)
                } else if (!response.isSuccessful) {
                    FetchOutcome.Failure("HTTP ${response.code}")
                } else {
                    FetchOutcome.Success(Jsoup.parse(body, finalUrl), finalUrl)
                }
            }
        } catch (e: Exception) {
            FetchOutcome.Failure(e.localizedMessage ?: "Network error")
        }
    }

    private fun fetchTraktComments(
        title: String,
        imdbId: String?,
        episodeLabel: String,
        clientId: String
    ): List<AggregatedCommentEntity> = runCatching {
        val lookupId = imdbId ?: title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val (season, episode) = parseSeasonEpisode(episodeLabel)
        val endpoint = if (season != null && episode != null) {
            "https://api.trakt.tv/shows/$lookupId/seasons/$season/episodes/$episode/comments?limit=15"
        } else {
            "https://api.trakt.tv/shows/$lookupId/comments?limit=15"
        }
        val req = Request.Builder()
            .url(endpoint)
            .header("Content-Type", "application/json")
            .header("trakt-api-version", "2")
            .header("trakt-api-key", clientId)
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@use emptyList()
            val arr = JSONArray(res.body?.string().orEmpty())
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val comment = obj.optString("comment", "").trim()
                if (comment.length < 4) return@mapNotNull null
                val user = obj.optJSONObject("user")?.optString("username", "TraktUser") ?: "TraktUser"
                val createdAt = parseIsoTimestamp(obj.optString("created_at", ""))
                val spoiler = obj.optBoolean("spoiler", false)
                val id = obj.optLong("id", idx.toLong())
                val commentUrl = "https://trakt.tv/comments/$id"
                AggregatedCommentEntity(
                    id = hashId("trakt", commentUrl, user, comment),
                    mediaTitle = title,
                    episodeLabel = episodeLabel.ifBlank { "Genel" },
                    author = user,
                    content = comment,
                    sourceName = "Trakt.tv",
                    sourceDomain = "trakt.tv",
                    commentUrl = commentUrl,
                    commentTimestamp = createdAt,
                    hasSpoiler = spoiler
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun findBestContentLink(
        doc: Document,
        baseUrl: String,
        title: String,
        episodeLabel: String
    ): String? {
        val tokens = title.lowercase().split(Regex("\\s+")).filter { it.length >= 2 }
        if (tokens.isEmpty()) return null

        val links = doc.select("a[href]")
        var bestUrl: String? = null
        var bestScore = 0

        for (el in links) {
            val href = el.absUrl("href")
            if (href.isBlank() || href.contains("#") || href.contains("javascript:")) continue
            if (href.contains("/arama") || href.contains("?s=") || href.contains("/kategori")) continue
            val text = "${el.text()} ${el.attr("title")} $href".lowercase()
            var score = 0
            tokens.forEach { token ->
                if (text.contains(token)) score += 3
            }
            if (href.contains("/dizi/") || href.contains("/film/") || href.contains("/series/") || href.contains("/izle")) {
                score += 2
            }
            if (episodeLabel.isNotBlank() && urlMatchesEpisode(text, episodeLabel)) {
                score += 4
            }
            if (score > bestScore && score >= tokens.size * 2) {
                bestScore = score
                bestUrl = href
            }
        }
        return bestUrl
    }

    private fun findEpisodeLink(doc: Document, baseUrl: String, episodeLabel: String): String? {
        val (s, e) = parseSeasonEpisode(episodeLabel)
        if (s == null || e == null) return null
        val patterns = listOf(
            "s%02de%02d".format(s, e),
            "$s-sezon-$e-bolum",
            "sezon-$s/bolum-$e",
            "$s.sezon $e.bolum",
            "$s. sezon $e. bölüm"
        )
        for (el in doc.select("a[href]")) {
            val combined = "${el.absUrl("href")} ${el.text()} ${el.attr("title")}".lowercase()
            if (patterns.any { combined.contains(it) }) {
                val abs = el.absUrl("href")
                if (abs.isNotBlank()) return abs
            }
        }
        return null
    }

    private fun urlMatchesEpisode(text: String, episodeLabel: String): Boolean {
        val (s, e) = parseSeasonEpisode(episodeLabel) ?: return false
        if (s == null || e == null) return false
        val lower = text.lowercase()
        return lower.contains("s%02de%02d".format(s, e)) ||
            lower.contains("$s-sezon-$e-bolum") ||
            lower.contains("sezon-$s/bolum-$e")
    }

    private fun parseSeasonEpisode(label: String): Pair<Int?, Int?> {
        val match = Regex("(?i)s?(\\d{1,2})[ex.-]+(\\d{1,2})").find(label.trim())
            ?: Regex("(?i)(\\d{1,2})\\s*\\.?\\s*sezon\\s*(\\d{1,2})").find(label.trim())
        return if (match != null) {
            match.groupValues[1].toIntOrNull() to match.groupValues[2].toIntOrNull()
        } else {
            null to null
        }
    }

    private fun parseCommentsFromHtml(
        doc: Document,
        pageUrl: String,
        mediaTitle: String,
        episodeLabel: String,
        sourceName: String,
        sourceDomain: String
    ): List<AggregatedCommentEntity> {
        val selectors = listOf(
            "#comments .comment-list > li",
            "#comments .comment",
            ".yorum-listesi .yorum-item",
            ".yorum-listesi li",
            ".yorumlar .yorum",
            ".comment-body",
            "[itemprop=review]",
            ".review-card",
            ".user-comment",
            "article.comment"
        )

        val candidates = selectors.asSequence()
            .flatMap { doc.select(it).asSequence() }
            .distinct()
            .take(40)
            .toList()

        val results = mutableListOf<AggregatedCommentEntity>()
        for (el in candidates) {
            val author = el.selectFirst(".comment-author, .fn, .author, .username, .yorum-yazar, [itemprop=author], strong")
                ?.text()?.trim().orEmpty().ifBlank { "Anonim" }
            val text = el.selectFirst(".comment-content, .comment-text, .yorum-metin, .yorum-icerik, [itemprop=reviewBody], p")
                ?.text()?.trim().orEmpty()
                .ifBlank { el.ownText().trim() }

            if (text.length < 8) continue
            if (text.contains("yorum yap", ignoreCase = true) && text.length < 30) continue

            val timeText = el.selectFirst("time, .comment-date, .yorum-tarih, .date, [itemprop=datePublished]")
                ?.let { it.attr("datetime").ifBlank { it.text() } }.orEmpty()
            val timestamp = parseFlexibleTimestamp(timeText)
            val spoiler = text.contains("spoiler", ignoreCase = true) || el.hasClass("spoiler")

            results.add(
                AggregatedCommentEntity(
                    id = hashId(sourceDomain, pageUrl, author, text),
                    mediaTitle = mediaTitle,
                    episodeLabel = episodeLabel.ifBlank { "Genel" },
                    author = author.take(40),
                    content = text.take(800),
                    sourceName = sourceName,
                    sourceDomain = sourceDomain,
                    commentUrl = pageUrl,
                    commentTimestamp = timestamp,
                    hasSpoiler = spoiler
                )
            )
        }
        return results
    }

    private fun parseFlexibleTimestamp(raw: String): Long {
        val now = System.currentTimeMillis()
        val lower = raw.lowercase().trim()
        if (lower.isBlank()) return now

        // Relative Turkish & English patterns
        val numMatch = Regex("(\\d+)").find(lower)?.groupValues?.get(1)?.toLongOrNull() ?: 1L
        when {
            lower.contains("az önce") || lower.contains("just now") || lower.contains("saniye") -> return now
            lower.contains("dakika") || lower.contains("minute") || lower.contains("min") ->
                return now - numMatch * 60_000L
            lower.contains("saat") || lower.contains("hour") ->
                return now - numMatch * 3_600_000L
            lower.contains("dün") || lower.contains("yesterday") ->
                return now - 86_400_000L
            lower.contains("gün") || lower.contains("day") ->
                return now - numMatch * 86_400_000L
            lower.contains("hafta") || lower.contains("week") ->
                return now - numMatch * 7 * 86_400_000L
            lower.contains("ay") || lower.contains("month") ->
                return now - numMatch * 30 * 86_400_000L
        }

        val iso = parseIsoTimestamp(raw)
        if (iso > 0L) return iso
        return now
    }

    private fun parseIsoTimestamp(raw: String): Long {
        if (raw.isBlank()) return System.currentTimeMillis()
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd",
            "dd.MM.yyyy HH:mm",
            "dd.MM.yyyy"
        )
        for (pattern in formats) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                sdf.parse(raw.trim())?.time
            }.getOrNull()?.let { return it }
        }
        return System.currentTimeMillis()
    }

    private fun hashId(domain: String, url: String, author: String, content: String): String {
        val raw = "$domain|$url|$author|${content.take(80)}"
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return bytes.take(12).joinToString("") { "%02x".format(it) }
    }
}
