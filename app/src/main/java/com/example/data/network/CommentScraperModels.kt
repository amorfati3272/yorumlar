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
    val resolvedDomain: String? = null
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
    val originalTitle: String = ""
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

    fun rootDomainOf(host: String): String {
        val clean = host.lowercase().removePrefix("www.").removePrefix("m.").trim()
        val parts = clean.split(".")
        return if (parts.size >= 2) "${parts[parts.size - 2]}.${parts.last()}" else clean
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

    private val EPISODE_URL_REGEX = Regex("(?i)(s\\d{1,2}e\\d{1,2}|\\d{1,2}-sezon-\\d{1,2}-bolum|sezon-\\d{1,2}-bolum-\\d{1,2}|sezon-\\d{1,2}/bolum-\\d{1,2}|/bolum-\\d+)")

    fun findBestContentLink(
        doc: Document,
        targetId: String,
        allowedHost: String,
        titles: List<String>,
        episodeLabel: String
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
        val links = doc.select("a[href]")
        var bestUrl: String? = null
        var bestScore = 0

        for (el in links) {
            val href = el.absUrl("href")
            if (href.isBlank() || href.contains("#") || href.startsWith("javascript:", ignoreCase = true)) continue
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
            val anchorText = foldTurkish("${el.text()} ${el.attr("title")}").trim()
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

            // Strong preference for exact slug match (e.g. /dizi/dexter vs /dizi/dexter-new-blood)
            if (variantSlugs.any { lastSegment == it }) {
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

            if (score > bestScore && score >= minRequired) {
                bestScore = score
                bestUrl = href
            }
        }
        return bestUrl
    }

    fun findEpisodeLink(doc: Document, episodeLabel: String): String? {
        val (s, e) = parseSeasonEpisode(episodeLabel)
        if (s == null || e == null) return null
        val patterns = listOf(
            "s%02de%02d".format(s, e),
            "${s}x%02d".format(e),
            "$s-sezon-$e-bolum",
            "sezon-$s-bolum-$e",
            "sezon-$s/bolum-$e",
            "$s.sezon $e.bolum",
            "$s. sezon $e. bolum"
        )
        for (el in doc.select("a[href]")) {
            val combined = foldTurkish("${el.absUrl("href")} ${el.text()} ${el.attr("title")}")
            if (patterns.any { combined.contains(it) }) {
                val abs = el.absUrl("href")
                if (abs.isNotBlank()) return abs
            }
        }
        return null
    }

    fun urlMatchesEpisode(text: String, episodeLabel: String): Boolean {
        val (s, e) = parseSeasonEpisode(episodeLabel)
        if (s == null || e == null) return false
        val lower = foldTurkish(text)
        return lower.contains("s%02de%02d".format(s, e)) ||
            lower.contains("$s-sezon-$e-bolum") ||
            lower.contains("sezon-$s-bolum-$e") ||
            lower.contains("sezon-$s/bolum-$e")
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
}
