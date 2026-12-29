package com.example.data.cloud

import androidx.annotation.Keep
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.SourceGroups
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale

private val VALID_SENTIMENTS = setOf("POSITIVE", "NEUTRAL", "NEGATIVE", "UNANALYZED")
private val VALID_SOURCE_GROUPS = setOf(SourceGroups.STREAMING, SourceGroups.COMMUNITY, SourceGroups.CUSTOM)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val contributorHandle: String = "",
    val totalSharedCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Firestore document stored under `/site_comments/{siteId}/entries/{entryId}`.
 * Preserves each site's raw username, date text, counters, rating, and layout-specific extras
 * inside [siteSpecificFields] so [SiteCommentReader] can parse each site cleanly without forcing
 * a single rigid schema.
 */
@Keep
@IgnoreExtraProperties
data class SiteCommentRecord(
    @DocumentId val id: String = "",
    val siteId: String = "",
    val sourceName: String = "",
    val sourceDomain: String = "",
    val sourceGroup: String = SourceGroups.COMMUNITY,
    val contributorUid: String = "",
    val visibility: String = "shared",
    val mediaKey: String = "",
    val mediaTitle: String = "",
    val imdbId: String = "",
    val episodeLabel: String = "Genel",
    val commentUrl: String = "",
    val bodyText: String = "",
    val rawUsername: String = "",
    val rawDateText: String = "",
    val commentTimestampMs: Long = 0L,
    val likesCount: Long = 0L,
    val repliesCount: Long = 0L,
    val userRating: Double? = null,
    val spoilerFlag: Boolean = false,
    val sentimentLabel: String = "UNANALYZED",
    val moodTag: String = "",
    val siteSpecificFields: Map<String, String> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object SiteSchemaIds {
    val KNOWN_SITE_IDS: List<String> = listOf(
        "trakt",
        "letterboxd",
        "imdb",
        "reddit",
        "eksisozluk",
        "beyazperde",
        "rottentomatoes",
        "metacritic",
        "sinemalar",
        "tmdb"
    )

    fun normalizeSiteId(rawSiteId: String, sourceDomain: String, sourceName: String): String {
        val candidate = rawSiteId.trim().lowercase(Locale.US)
        if (candidate.isNotBlank() && candidate.matches(Regex("^[a-z0-9_\\-]{1,48}$"))) {
            return candidate
        }
        val domain = sourceDomain.lowercase(Locale.US)
        return when {
            "trakt" in domain -> "trakt"
            "letterboxd" in domain -> "letterboxd"
            "imdb" in domain -> "imdb"
            "reddit" in domain -> "reddit"
            "eksisozluk" in domain -> "eksisozluk"
            "beyazperde" in domain -> "beyazperde"
            "rottentomatoes" in domain -> "rottentomatoes"
            "metacritic" in domain -> "metacritic"
            "sinemalar" in domain -> "sinemalar"
            "themoviedb" in domain || "tmdb" in domain -> "tmdb"
            else -> {
                val base = domain
                    .removePrefix("https://")
                    .removePrefix("http://")
                    .removePrefix("www.")
                    .removePrefix("m.")
                    .substringBefore("/")
                    .substringBefore(".")
                    .ifBlank { sourceName.lowercase(Locale.US) }
                base.replace(Regex("[^a-z0-9_\\-]"), "_")
                    .trim('_')
                    .take(48)
                    .ifBlank { "generic_site" }
            }
        }
    }

    fun normalizeMediaKey(mediaTitle: String, imdbId: String? = null): String {
        val cleanImdb = imdbId?.trim()?.lowercase(Locale.US).orEmpty()
        if (cleanImdb.startsWith("tt") && cleanImdb.matches(Regex("^tt\\d{5,12}$"))) {
            return cleanImdb
        }
        val folded = mediaTitle.lowercase(Locale.forLanguageTag("tr-TR"))
            .replace('ç', 'c')
            .replace('ğ', 'g')
            .replace('ı', 'i')
            .replace('ö', 'o')
            .replace('ş', 's')
            .replace('ü', 'u')
            .replace('î', 'i')
            .replace('â', 'a')
            .replace('û', 'u')
        return folded.replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(120)
            .ifBlank { "unknown-title" }
    }

    fun deterministicEntryId(siteId: String, comment: AggregatedCommentEntity): String {
        val existingId = comment.id.trim()
        if (existingId.matches(Regex("^[a-zA-Z0-9_\\-]{8,64}$"))) {
            return existingId
        }
        val seed = "$siteId|${comment.commentUrl}|${comment.author}|${comment.content.take(100)}"
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray())
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    fun sanitizeSiteExtras(raw: Map<String, String>): Map<String, String> =
        raw.entries
            .filter { (k, v) -> k.isNotBlank() && v.isNotBlank() }
            .take(24)
            .associate { (k, v) ->
                k.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(40) to v.trim().take(300)
            }

    fun parseMetaJson(metaJson: String): Map<String, String> {
        if (metaJson.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(metaJson)
            val result = linkedMapOf<String, String>()
            val keys = obj.keys()
            while (keys.hasNext() && result.size < 24) {
                val k = keys.next()
                val v = obj.optString(k, "").trim()
                if (k.isNotBlank() && v.isNotBlank()) {
                    result[k.take(40)] = v.take(300)
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun encodeMetaJson(extras: Map<String, String>): String {
        if (extras.isEmpty()) return ""
        val sanitized = sanitizeSiteExtras(extras)
        if (sanitized.isEmpty()) return ""
        return JSONObject().apply {
            sanitized.forEach { (k, v) -> put(k, v) }
        }.toString()
    }
}

fun AggregatedCommentEntity.toSiteCommentCreateMap(
    contributorUid: String,
    imdbId: String? = null
): Pair<Pair<String, String>, Map<String, Any>> {
    val resolvedSiteId = SiteSchemaIds.normalizeSiteId(siteId, sourceDomain, sourceName)
    val entryId = SiteSchemaIds.deterministicEntryId(resolvedSiteId, this)
    val resolvedMediaKey = SiteSchemaIds.normalizeMediaKey(mediaTitle, imdbId)
    val safeGroup = if (sourceGroup in VALID_SOURCE_GROUPS) sourceGroup else SourceGroups.COMMUNITY
    val safeSentiment = if (sentimentLabel in VALID_SENTIMENTS) sentimentLabel else "UNANALYZED"
    val safeRating = userRating?.takeIf { !it.isNaN() && !it.isInfinite() }?.coerceIn(0.0, 10.0)
    val extras = SiteSchemaIds.sanitizeSiteExtras(SiteSchemaIds.parseMetaJson(siteMetaJson))
    val cleanImdb = imdbId?.trim().orEmpty().take(32)

    val payload = linkedMapOf<String, Any?>(
        "siteId" to resolvedSiteId,
        "sourceName" to sourceName.ifBlank { resolvedSiteId }.take(80),
        "sourceDomain" to sourceDomain.ifBlank { resolvedSiteId }.take(120),
        "sourceGroup" to safeGroup,
        "contributorUid" to contributorUid,
        "visibility" to "shared",
        "mediaKey" to resolvedMediaKey,
        "mediaTitle" to mediaTitle.ifBlank { "Untitled" }.take(160),
        "imdbId" to cleanImdb.takeIf { it.isNotBlank() },
        "episodeLabel" to episodeLabel.ifBlank { "Genel" }.take(80),
        "commentUrl" to commentUrl.take(600),
        "bodyText" to content.ifBlank { "(empty)" }.take(2000),
        "rawUsername" to author.ifBlank { "Anonim" }.take(80),
        "rawDateText" to rawDateText.take(80),
        "commentTimestampMs" to commentTimestamp.coerceAtLeast(0L),
        "likesCount" to likesCount.coerceIn(0L, 100_000_000L),
        "repliesCount" to repliesCount.coerceIn(0L, 100_000_000L),
        "userRating" to safeRating,
        "spoilerFlag" to hasSpoiler,
        "sentimentLabel" to safeSentiment,
        "moodTag" to moodTag.take(60),
        "siteSpecificFields" to extras.takeIf { it.isNotEmpty() },
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    @Suppress("UNCHECKED_CAST")
    val filtered = payload.filterValues { it != null } as Map<String, Any>
    return (resolvedSiteId to entryId) to filtered
}
