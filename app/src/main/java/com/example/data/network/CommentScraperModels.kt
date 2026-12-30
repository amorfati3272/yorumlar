package com.example.data.network

import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.SourceGroups
import org.jsoup.nodes.Document
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale

data class CloudflareChallengeTask(
    val targetId: String,
    val targetName: String,
    val domain: String,
    val challengeUrl: String,
    val sourceGroup: String = SourceGroups.STREAMING
)

data class SourceScanReport(
    val targetId: String,
    val sourceName: String,
    val sourceGroup: String,
    val commentCount: Int,
    val needsCloudflare: Boolean = false,
    val error: String? = null,
    val resolvedDomain: String? = null,
    val newCommentCount: Int = commentCount
)

data class LocalizedTitlePair(
    val turkishTitle: String,
    val originalTitle: String
)

data class ScrapeBatchResult(
    val comments: List<AggregatedCommentEntity>,
    val cloudflareTasks: List<CloudflareChallengeTask>,
    val sourcesScanned: Int,
    val reports: List<SourceScanReport>,
    val errors: List<String>,
    val turkishTitle: String = "",
    val originalTitle: String = "",
    val newCommentsCount: Int = comments.size
)

internal data class SingleTargetOutcome(
    val comments: List<AggregatedCommentEntity> = emptyList(),
    val cfTask: CloudflareChallengeTask? = null,
    val error: String? = null,
    val resolvedDomain: String? = null
)

internal sealed interface FetchOutcome {
    data class Success(val document: Document, val finalUrl: String) : FetchOutcome
    data class CloudflareRequired(val url: String) : FetchOutcome
    data class Failure(val reason: String) : FetchOutcome
}

internal object ScraperUtils {
    fun foldTurkish(raw: String): String =
        raw.lowercase(Locale.forLanguageTag("tr-TR"))
            .replace('ç', 'c')
            .replace('ğ', 'g')
            .replace('ı', 'i')
            .replace('ö', 'o')
            .replace('ş', 's')
            .replace('ü', 'u')
            .replace('î', 'i')
            .replace('â', 'a')
            .replace('û', 'u')

    private val TWO_LEVEL_PUBLIC_SUFFIXES = setOf(
        "com.tr", "net.tr", "org.tr", "gen.tr", "biz.tr", "info.tr", "web.tr", "tv.tr",
        "co.uk", "org.uk", "me.uk", "net.uk",
        "com.au", "net.au", "com.br", "co.jp", "co.kr"
    )

    fun rootDomainOf(host: String): String {
        val clean = host.lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore("?")
            .removePrefix("www.")
            .removePrefix("m.")
            .trim()
        val parts = clean.split(".").filter { it.isNotBlank() }
        if (parts.size < 2) return clean
        val lastTwo = "${parts[parts.size - 2]}.${parts.last()}"
        return if (parts.size >= 3 && lastTwo in TWO_LEVEL_PUBLIC_SUFFIXES) {
            "${parts[parts.size - 3]}.$lastTwo"
        } else {
            lastTwo
        }
    }

    fun buildSearchUrl(cleanDomain: String, template: String, queryText: String): String {
        val normalizedTemplate = if (template.startsWith("/")) template else "/$template"
        val placeholderIdx = normalizedTemplate.indexOf("{query}")
        if (placeholderIdx < 0) {
            return "https://$cleanDomain$normalizedTemplate"
        }
        val queryStartIdx = normalizedTemplate.indexOf('?')
        val inPath = queryStartIdx < 0 || placeholderIdx < queryStartIdx
        val encoded = if (inPath) {
            java.net.URLEncoder.encode(queryText, "UTF-8").replace("+", "%20")
        } else {
            java.net.URLEncoder.encode(queryText, "UTF-8")
        }
        return "https://$cleanDomain${normalizedTemplate.replace("{query}", encoded)}"
    }

    fun slugify(raw: String): String =
        foldTurkish(raw)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')

    private fun hasWordToken(foldedText: String, token: String): Boolean {
        if (token.isBlank()) return false
        return Regex("(?<![a-z0-9])${Regex.escape(token)}(?![a-z0-9])").containsMatchIn(foldedText)
    }

    private val NON_CONTENT_PATH_PARTS = listOf(
        "/arama", "?s=", "/kategori", "/search?", "/etiket/", "/tag/",
        "/oyuncu/", "/oyuncular/", "/cast/", "/actor/", "/yonetmen/", "/director/",
        "/tur/", "/yil/", "/login", "/giris", "/kayit", "/register",
        "/profil", "/user/", "/liste/", "/haber/", "/news/", "/galeri/",
        "/iletisim", "/hakkimizda", "/gizlilik", "/kvkk", "/dmca"
    )

    private val EPISODE_URL_REGEX = Regex("(?i)(s\\d{1,2}e\\d{1,2}|\\d{1,2}[.-]?sezon[/-]\\d{1,2}[.-]?bolum|\\d{1,2}-sezon-\\d{1,2}-bolum|sezon-\\d{1,2}-bolum-\\d{1,2}|sezon-\\d{1,2}/bolum-\\d{1,2}|/bolum-\\d+)")
    private val WATCH_SLUG_SUFFIX_REGEX = Regex("(-turkce-dublaj|-altyazili|-full-hd|-hd-izle|-full-izle|-izle)(-[0-9]+)?$")
    private val EXTRACT_SEASON_EP_PATH_REGEX = Regex("(?i)(?:s(\\d{1,2})e(\\d{1,2})|(\\d{1,2})[.-]sezon[/-](\\d{1,2})[.-]bolum|sezon[/-](\\d{1,2})[/-]bolum[/-](\\d{1,2})|(\\d{1,2})x(\\d{1,2}))")

    fun findBestContentLink(
        doc: Document,
        targetId: String,
        allowedHost: String,
        titles: List<String>,
        episodeLabel: String,
        preferredResultSelector: String = ""
    ): String? {
        val foldedVariants = titles
            .map { foldTurkish(it).trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val titleTokenSets = foldedVariants
            .map { it.split(Regex("[^a-z0-9]+")).filter { t -> t.length >= 2 } }
            .filter { it.isNotEmpty() }
        val variantSlugs = foldedVariants.map(::slugify).filter { it.length >= 2 }
        if (titleTokenSets.isEmpty()) return null

        val allowedRoot = rootDomainOf(allowedHost)
        val priorityElements = if (preferredResultSelector.isNotBlank()) {
            runCatching { doc.select(preferredResultSelector).toHashSet() }.getOrDefault(hashSetOf())
        } else {
            emptySet()
        }
        val anchorCandidates = doc.select("a[href]").mapNotNull { el ->
            val href = el.absUrl("href")
            if (href.isBlank() || href.contains("#") || href.startsWith("javascript:", ignoreCase = true)) {
                null
            } else {
                val imgText = el.select("img[alt], img[title]").joinToString(" ") { img ->
                    "${img.attr("alt")} ${img.attr("title")}"
                }
                val ownTitle = "${el.text()} ${el.attr("title")} ${el.attr("aria-label")} ${el.attr("data-title")}".trim()
                val nearbyTitle = if (ownTitle.isBlank() && imgText.isBlank()) {
                    el.parent()?.selectFirst("h1, h2, h3, h4, .title, .name, .film-name, .dizi-name, .poster-title")?.text().orEmpty()
                } else ""
                Triple(href, "$ownTitle $imgText $nearbyTitle", el)
            }
        }
        val dataAttrCandidates = doc.select("[data-href], [data-url]").mapNotNull { el ->
            val raw = el.attr("data-href").ifBlank { el.attr("data-url") }.trim()
            if (raw.isBlank() || raw.startsWith("#") || raw.startsWith("javascript:", ignoreCase = true)) return@mapNotNull null
            val baseUri = runCatching { java.net.URI(doc.baseUri().ifBlank { "https://$allowedHost/" }) }.getOrNull()
            val resolved = runCatching {
                when {
                    raw.startsWith("http://") || raw.startsWith("https://") -> raw
                    baseUri != null -> baseUri.resolve(raw).toString()
                    else -> "https://$allowedHost/${raw.trimStart('/')}"
                }
            }.getOrNull() ?: return@mapNotNull null
            val text = "${el.text()} ${el.attr("title")} ${el.attr("data-title")} ${el.selectFirst("h1,h2,h3,h4,.title,.name")?.text().orEmpty()} ${el.selectFirst("img[alt]")?.attr("alt").orEmpty()}"
            Triple(resolved, text, el)
        }

        val links = anchorCandidates + dataAttrCandidates
        var bestUrl: String? = null
        var bestScore = 0

        for ((href, rawLabelText, el) in links) {
            val lowerHref = href.lowercase(Locale.US)
            if (NON_CONTENT_PATH_PARTS.any { lowerHref.contains(it) }) continue

            val uri = runCatching { java.net.URI(href) }.getOrNull() ?: continue
            val linkHost = uri.host.orEmpty()
            val path = uri.path.orEmpty().trimEnd('/')
            if (path.isBlank() || path == "/") continue
            if (allowedRoot.isNotBlank() && linkHost.isNotBlank() && rootDomainOf(linkHost) != allowedRoot) {
                continue
            }

            val lastSegment = foldTurkish(path.substringAfterLast('/')).trim()
            val normalizedSlug = lastSegment.replace(WATCH_SLUG_SUFFIX_REGEX, "").trim('-')
            val anchorText = foldTurkish(rawLabelText).trim()
            val pathText = foldTurkish(path.replace('-', ' ').replace('_', ' ').replace('/', ' '))
            val combinedText = "$anchorText $pathText"

            var bestVariantScore = 0
            var minRequired = Int.MAX_VALUE
            var matchedAllTokens = false
            for (tokens in titleTokenSets) {
                var variantScore = 0
                var matchedCount = 0
                for (token in tokens) {
                    val inAnchor = hasWordToken(anchorText, token)
                    val inPath = hasWordToken(pathText, token)
                    if (inAnchor || inPath) {
                        matchedCount++
                        variantScore += if (inAnchor && inPath) 5 else 3
                    }
                }
                if (variantScore > bestVariantScore) {
                    bestVariantScore = variantScore
                    minRequired = if (tokens.size == 1) 3 else tokens.size * 3 - 1
                    matchedAllTokens = matchedCount == tokens.size
                }
            }
            if (bestVariantScore == 0) continue

            var score = bestVariantScore
            if (matchedAllTokens) score += 3

            // Strong preference for exact slug match (including "-izle" watch pages vs spinoffs)
            if (variantSlugs.any { lastSegment == it || normalizedSlug == it }) {
                score += 12
            } else if (variantSlugs.any { slug ->
                    lastSegment.startsWith("$slug-") || lastSegment.endsWith("-$slug")
                }
            ) {
                // Slightly penalize spinoffs/sequels when searching for the base title
                score -= 2
            }

            if (lowerHref.contains("/dizi/") || lowerHref.contains("/film/") || lowerHref.contains("/series/") ||
                lowerHref.contains("/izle") || lowerHref.contains("/title/tt") || lowerHref.contains("/shows/") ||
                lowerHref.contains("/movies/") || lowerHref.contains("/reviews") || lowerHref.contains("/filmler/") ||
                lowerHref.contains("/diziler/")
            ) {
                score += 3
            }
            if (targetId == "letterboxd" && lowerHref.contains("/film/")) score += 4
            if (targetId == "imdb" && lowerHref.contains("/title/tt")) score += 4

            val isEpisodeUrl = EPISODE_URL_REGEX.containsMatchIn(lowerHref)
            if (episodeLabel.isNotBlank()) {
                if (urlMatchesEpisode(combinedText, episodeLabel)) {
                    score += 8
                }
            } else if (isEpisodeUrl) {
                // When fetching general series comments, prefer the series root page over an episode
                score -= 6
            }

            if (el in priorityElements) score += 5

            if (score > bestScore && score >= minRequired) {
                bestScore = score
                bestUrl = href
            }
        }
        return bestUrl
    }

    fun findEpisodeLink(
        doc: Document,
        episodeLabel: String,
        preferredEpisodeSelector: String = ""
    ): String? {
        val (s, e) = parseSeasonEpisode(episodeLabel)
        if (s == null || e == null) return null
        val patterns = listOf(
            "s%02de%02d".format(s, e),
            "s${s}e$e",
            "${s}x%02d".format(e),
            "${s}x$e",
            "$s-sezon-$e-bolum",
            "$s-sezon/$e-bolum",
            "$s.sezon-$e.bolum",
            "sezon-$s-bolum-$e",
            "sezon-$s/bolum-$e",
            "$s.sezon $e.bolum",
            "$s. sezon $e. bolum",
            "$s-sezon-${e}-bolum"
        )
        if (preferredEpisodeSelector.isNotBlank()) {
            val scoped = runCatching { doc.select(preferredEpisodeSelector) }.getOrNull().orEmpty()
            for (el in scoped) {
                val abs = el.absUrl("href")
                if (abs.isBlank()) continue
                val combined = foldTurkish("$abs ${el.text()} ${el.attr("title")}")
                if (patterns.any { combined.contains(it) }) {
                    return abs
                }
            }
        }
        for (el in doc.select("a[href]")) {
            val abs = el.absUrl("href")
            if (abs.isBlank()) continue
            val combined = foldTurkish("$abs ${el.text()} ${el.attr("title")}")
            if (patterns.any { combined.contains(it) }) {
                return abs
            }
        }
        return null
    }

    fun findEpisodeCandidates(doc: Document, pageUrl: String, maxCount: Int = 2): List<Pair<String, String>> {
        val cleanPageUrl = pageUrl.substringBefore("#").trimEnd('/')
        val pageHost = runCatching { rootDomainOf(java.net.URI(pageUrl).host.orEmpty()) }.getOrDefault("")
        val found = linkedMapOf<String, String>()
        for (el in doc.select("a[href]")) {
            val abs = el.absUrl("href").substringBefore("#").trim()
            if (abs.isBlank() || abs.trimEnd('/') == cleanPageUrl || abs.startsWith("javascript:", true)) continue
            val linkHost = runCatching { rootDomainOf(java.net.URI(abs).host.orEmpty()) }.getOrDefault("")
            if (pageHost.isNotBlank() && linkHost.isNotBlank() && linkHost != pageHost) continue

            val combined = foldTurkish("$abs ${el.text()} ${el.attr("title")}")
            val m = EXTRACT_SEASON_EP_PATH_REGEX.find(combined) ?: continue
            val seasonStr = m.groupValues[1].ifBlank { m.groupValues[3] }.ifBlank { m.groupValues[5] }.ifBlank { m.groupValues[7] }
            val epStr = m.groupValues[2].ifBlank { m.groupValues[4] }.ifBlank { m.groupValues[6] }.ifBlank { m.groupValues[8] }
            val s = seasonStr.toIntOrNull() ?: continue
            val e = epStr.toIntOrNull() ?: continue
            val label = "S%02dE%02d".format(s, e)
            found.putIfAbsent(abs, label)
            if (found.size >= 24) break
        }
        if (found.isEmpty()) return emptyList()
        val entries = found.entries.map { it.key to it.value }
        val s1e1 = entries.firstOrNull { it.second == "S01E01" }
        val sorted = if (s1e1 != null) {
            listOf(s1e1) + entries.filterNot { it.first == s1e1.first }
        } else {
            entries
        }
        return sorted.take(maxCount)
    }

    fun urlMatchesEpisode(text: String, episodeLabel: String): Boolean {
        val (s, e) = parseSeasonEpisode(episodeLabel)
        if (s == null || e == null) return false
        val lower = foldTurkish(text)
        return lower.contains("s%02de%02d".format(s, e)) ||
            lower.contains("s${s}e$e") ||
            lower.contains("${s}x%02d".format(e)) ||
            lower.contains("$s-sezon-$e-bolum") ||
            lower.contains("$s-sezon/$e-bolum") ||
            lower.contains("$s.sezon-$e.bolum") ||
            lower.contains("sezon-$s-bolum-$e") ||
            lower.contains("sezon-$s/bolum-$e") ||
            lower.contains("$s.sezon $e.bolum") ||
            lower.contains("$s. sezon $e. bolum")
    }

    fun parseSeasonEpisode(label: String): Pair<Int?, Int?> {
        val match = Regex("(?i)s?(\\d{1,2})[ex.-]+(\\d{1,2})").find(label.trim())
            ?: Regex("(?i)(\\d{1,2})\\s*\\.?\\s*sezon\\s*(\\d{1,2})").find(label.trim())
        return if (match != null) {
            match.groupValues[1].toIntOrNull() to match.groupValues[2].toIntOrNull()
        } else {
            null to null
        }
    }

    fun deduplicateComments(comments: List<AggregatedCommentEntity>): List<AggregatedCommentEntity> {
        val seenIds = HashSet<String>()
        val seenFingerprints = HashSet<String>()
        val unique = ArrayList<AggregatedCommentEntity>(comments.size)
        for (c in comments) {
            if (!seenIds.add(c.id)) continue
            val fingerprint = foldTurkish(c.content)
                .replace(Regex("[^a-z0-9]"), "")
                .take(65)
            if (fingerprint.length >= 20 && !seenFingerprints.add(fingerprint)) continue
            unique.add(c)
        }
        return unique
    }

    private val JUST_NOW_RX = Regex("(?i)(az önce|just now|\\bsaniye\\b|\\bseconds?\\b|\\bsecs?\\b)")
    private val MINUTE_RX = Regex("(?i)\\b(?:(\\d+)\\s*)?(dakika|dk|minutes?|mins?)\\b")
    private val HOUR_RX = Regex("(?i)\\b(?:(\\d+)\\s*)?(saat|hours?|hrs?)\\b")
    private val YESTERDAY_RX = Regex("(?i)\\b(dün|dun|yesterday)\\b")
    private val DAY_RX = Regex("(?i)\\b(?:(\\d+)\\s*)?(gün|gun|days?)\\b")
    private val WEEK_RX = Regex("(?i)\\b(?:(\\d+)\\s*)?(hafta|weeks?|wks?)\\b")
    private val MONTH_RX = Regex("(?i)\\b(?:(\\d+)\\s*)?(ay|months?|mos?)\\b")
    private val YEAR_RX = Regex("(?i)\\b(?:(\\d+)\\s*)?(yıl|yil|sene|years?|yrs?)\\b")

    fun parseFlexibleTimestamp(raw: String): Long {
        val now = System.currentTimeMillis()
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return now

        // Try strict structured/date formats first so "12 May 2024" isn't confused with relative text
        tryParseIsoTimestamp(trimmed)?.let { return it }

        val folded = foldTurkish(trimmed)
        if (JUST_NOW_RX.containsMatchIn(trimmed) || JUST_NOW_RX.containsMatchIn(folded)) return now
        MINUTE_RX.find(folded)?.let { m ->
            val n = m.groupValues[1].toLongOrNull() ?: 1L
            return now - n * 60_000L
        }
        HOUR_RX.find(folded)?.let { m ->
            val n = m.groupValues[1].toLongOrNull() ?: 1L
            return now - n * 3_600_000L
        }
        if (YESTERDAY_RX.containsMatchIn(folded)) {
            return now - 86_400_000L
        }
        DAY_RX.find(folded)?.let { m ->
            val n = m.groupValues[1].toLongOrNull() ?: 1L
            return now - n * 86_400_000L
        }
        WEEK_RX.find(folded)?.let { m ->
            val n = m.groupValues[1].toLongOrNull() ?: 1L
            return now - n * 7L * 86_400_000L
        }
        MONTH_RX.find(folded)?.let { m ->
            val n = m.groupValues[1].toLongOrNull() ?: 1L
            return now - n * 30L * 86_400_000L
        }
        YEAR_RX.find(folded)?.let { m ->
            val n = m.groupValues[1].toLongOrNull() ?: 1L
            return now - n * 365L * 86_400_000L
        }

        return now
    }

    private fun tryParseIsoTimestamp(raw: String): Long? {
        if (raw.isBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd",
            "dd.MM.yyyy HH:mm",
            "dd.MM.yyyy",
            "dd/MM/yyyy HH:mm",
            "dd/MM/yyyy",
            "d MMMM yyyy HH:mm",
            "d MMMM yyyy",
            "d MMM yyyy HH:mm",
            "dd MMM yyyy",
            "d MMM yyyy"
        )
        val locales = listOf(Locale.US, Locale.forLanguageTag("tr-TR"))
        for (pattern in patterns) {
            for (loc in locales) {
                if (!pattern.contains("MMM") && loc != Locale.US) continue
                runCatching {
                    val sdf = SimpleDateFormat(pattern, loc)
                    sdf.isLenient = false
                    sdf.parse(raw.trim())?.time
                }.getOrNull()?.let { return it }
            }
        }
        return null
    }

    fun parseIsoTimestamp(raw: String): Long =
        tryParseIsoTimestamp(raw) ?: System.currentTimeMillis()

    fun hashId(domain: String, url: String, author: String, content: String): String {
        val raw = "$domain|$url|$author|${content.take(80)}"
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return bytes.take(12).joinToString("") { "%02x".format(it) }
    }

    fun normalizeUrlKey(url: String): String =
        url.substringBefore("#").trimEnd('/').lowercase()

    fun commentFingerprint(comment: AggregatedCommentEntity): String {
        val normalizedSource = comment.sourceName.trim().lowercase()
        val normalizedBody = foldTurkish(comment.content)
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(120)
        return "$normalizedSource|$normalizedBody"
    }
}
