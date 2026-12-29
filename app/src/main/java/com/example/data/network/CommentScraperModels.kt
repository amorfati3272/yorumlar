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

    fun findBestContentLink(
        doc: Document,
        targetId: String,
        allowedHost: String,
        titles: List<String>,
        episodeLabel: String
    ): String? {
        val titleTokenSets = titles
            .map { foldTurkish(it).split(Regex("[^a-z0-9]+")).filter { t -> t.length >= 2 } }
            .filter { it.isNotEmpty() }
        if (titleTokenSets.isEmpty()) return null

        val allowedRoot = rootDomainOf(allowedHost)
        val links = doc.select("a[href]")
        var bestUrl: String? = null
        var bestScore = 0

        for (el in links) {
            val href = el.absUrl("href")
            if (href.isBlank() || href.contains("#") || href.contains("javascript:")) continue
            if (href.contains("/arama") || href.contains("?s=") || href.contains("/kategori") || href.contains("/search?")) continue
            val linkHost = runCatching { java.net.URI(href).host.orEmpty() }.getOrDefault("")
            if (allowedRoot.isNotBlank() && linkHost.isNotBlank() && rootDomainOf(linkHost) != allowedRoot) {
                continue
            }
            val text = foldTurkish("${el.text()} ${el.attr("title")} $href")

            var bestVariantScore = 0
            var minRequired = Int.MAX_VALUE
            for (tokens in titleTokenSets) {
                var variantScore = 0
                tokens.forEach { token ->
                    if (text.contains(token)) variantScore += 3
                }
                if (variantScore > bestVariantScore) {
                    bestVariantScore = variantScore
                    minRequired = tokens.size * 2
                }
            }

            var score = bestVariantScore
            if (href.contains("/dizi/") || href.contains("/film/") || href.contains("/series/") ||
                href.contains("/izle") || href.contains("/title/tt") || href.contains("/shows/") ||
                href.contains("/movies/") || href.contains("/reviews") || href.contains("/filmler/") ||
                href.contains("/diziler/")
            ) {
                score += 2
            }
            if (targetId == "letterboxd" && href.contains("/film/")) score += 3
            if (targetId == "imdb" && href.contains("/title/tt")) score += 3
            if (episodeLabel.isNotBlank() && urlMatchesEpisode(text, episodeLabel)) {
                score += 4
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

    fun parseFlexibleTimestamp(raw: String): Long {
        val now = System.currentTimeMillis()
        val lower = raw.lowercase().trim()
        if (lower.isBlank()) return now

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

    fun parseIsoTimestamp(raw: String): Long {
        if (raw.isBlank()) return System.currentTimeMillis()
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss",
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

    fun hashId(domain: String, url: String, author: String, content: String): String {
        val raw = "$domain|$url|$author|${content.take(80)}"
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return bytes.take(12).joinToString("") { "%02x".format(it) }
    }
}
