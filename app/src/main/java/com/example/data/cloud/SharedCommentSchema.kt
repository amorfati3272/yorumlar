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

    private val TURKISH_SITE_IDS = setOf("eksisozluk", "beyazperde", "sinemalar")
    private val ENGLISH_SITE_IDS = setOf("rottentomatoes", "metacritic")
    private val EP_SE_REGEX = Regex("(?i)\\bs0*(\\d{1,2})\\s*e0*(\\d{1,3})\\b")
    private val EP_X_REGEX = Regex("(?i)\\b(\\d{1,2})\\s*x\\s*0*(\\d{1,3})\\b")
    private val EP_TR_REGEX = Regex("(?i)(\\d{1,2})\\s*\\.?\\s*sezon\\s*(\\d{1,3})\\s*\\.?\\s*b[oö]l[uü]m")
    private val SEASON_ONLY_REGEX = Regex("(?i)(?:\\bs0*(\\d{1,2})\\b|(\\d{1,2})\\s*\\.?\\s*sezon)")

    private fun foldForHash(raw: String): String =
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
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun normalizeEpisodeKey(rawLabel: String?): String {
        val trimmed = rawLabel?.trim().orEmpty()
        if (trimmed.isBlank()) return "all"
        val lower = trimmed.lowercase(Locale.forLanguageTag("tr-TR"))
        if (lower in setOf("genel", "general", "all", "tümü", "tumu", "series", "movie", "film")) {
            return "all"
        }
        EP_SE_REGEX.find(trimmed)?.let { m ->
            val s = m.groupValues[1].toIntOrNull() ?: return@let
            val e = m.groupValues[2].toIntOrNull() ?: return@let
            return String.format(Locale.US, "s%02de%02d", s, e)
        }
        EP_X_REGEX.find(trimmed)?.let { m ->
            val s = m.groupValues[1].toIntOrNull() ?: return@let
            val e = m.groupValues[2].toIntOrNull() ?: return@let
            return String.format(Locale.US, "s%02de%02d", s, e)
        }
        EP_TR_REGEX.find(trimmed)?.let { m ->
            val s = m.groupValues[1].toIntOrNull() ?: return@let
            val e = m.groupValues[2].toIntOrNull() ?: return@let
            return String.format(Locale.US, "s%02de%02d", s, e)
        }
        if (lower.startsWith("r/")) {
            return lower.replace(Regex("[^a-z0-9_/\\-]"), "").take(48).ifBlank { "all" }
        }
        SEASON_ONLY_REGEX.find(trimmed)?.let { m ->
            val s = (m.groupValues[1].ifBlank { m.groupValues[2] }).toIntOrNull() ?: return@let
            return String.format(Locale.US, "s%02d", s)
        }
        return foldForHash(trimmed).replace(' ', '-').take(48).ifBlank { "all" }
    }

    /**
     * Domain-agnostic SHA-256 fingerprint (16 hex chars) so comments deduplicate cleanly
     * even when streaming sites rotate mirror domains (.news -> .pro).
     */
    fun computeContentFingerprint(
        siteId: String,
        author: String,
        content: String
    ): String {
        val normSite = siteId.trim().lowercase(Locale.US).ifBlank { "generic" }
        val normAuthor = foldForHash(author).take(40)
        val normBody = foldForHash(content).take(160)
        val seed = "$normSite|$normAuthor|$normBody"
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray())
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    fun detectLanguageCode(
        content: String,
        explicitLang: String? = null,
        siteId: String? = null
    ): String {
        val cleanExplicit = explicitLang?.trim()?.lowercase(Locale.US).orEmpty()
        if (cleanExplicit.matches(Regex("^[a-z]{2}$"))) return cleanExplicit
        val normSite = siteId?.trim()?.lowercase(Locale.US).orEmpty()
        if (normSite in TURKISH_SITE_IDS) return "tr"
        if (normSite in ENGLISH_SITE_IDS) return "en"
        return if (com.example.data.ai.SentimentAnalyzerService.isLikelyTurkish(content)) "tr" else "en"
    }

    fun deterministicEntryId(siteId: String, comment: AggregatedCommentEntity): String {
        val existingId = comment.id.trim()
        if (existingId.matches(Regex("^[a-zA-Z0-9_\\-]{8,64}$"))) {
            return existingId
        }
        val fp = comment.fingerprint.takeIf { it.matches(Regex("^[a-f0-9]{12,32}$")) }
            ?: computeContentFingerprint(siteId, comment.author, comment.content)
        val seed = "$siteId|$fp"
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

/**
 * Populates canonical [AggregatedCommentEntity.episodeKey], [AggregatedCommentEntity.fingerprint],
 * and [AggregatedCommentEntity.languageCode] without overwriting already-populated values.
 */
fun AggregatedCommentEntity.withCanonicalFields(): AggregatedCommentEntity {
    val resolvedSiteId = SiteSchemaIds.normalizeSiteId(siteId, sourceDomain, sourceName)
    val meta = if (languageCode.isBlank()) SiteSchemaIds.parseMetaJson(siteMetaJson) else emptyMap()
    val resolvedEpKey = episodeKey.ifBlank { SiteSchemaIds.normalizeEpisodeKey(episodeLabel) }
    val resolvedFp = fingerprint.ifBlank {
        SiteSchemaIds.computeContentFingerprint(resolvedSiteId, author, content)
    }
    val resolvedLang = languageCode.ifBlank {
        SiteSchemaIds.detectLanguageCode(content, meta["lang"], resolvedSiteId)
    }
    return if (
        episodeKey == resolvedEpKey &&
        fingerprint == resolvedFp &&
        languageCode == resolvedLang &&
        siteId == resolvedSiteId
    ) {
        this
    } else {
        copy(
            siteId = resolvedSiteId,
            episodeKey = resolvedEpKey,
            fingerprint = resolvedFp,
            languageCode = resolvedLang
        )
    }
}

/**
 * Versioned per-title JSON envelope intended for Cloudflare R2 (`titles/{mediaKey}.json`).
 * Strictly excludes device-local fields (favorites, seen flags, TR translation cache, fetch time).
 */
data class SharedCommentSnapshotEnvelope(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val mediaKey: String,
    val imdbId: String? = null,
    val updatedAtMs: Long,
    val ttlHours: Int = 72,
    val comments: List<SharedCommentSnapshotItem>
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }

    fun toJsonString(): String = JSONObject().apply {
        put("schemaVersion", schemaVersion)
        put("mediaKey", mediaKey)
        if (!imdbId.isNullOrBlank()) put("imdbId", imdbId)
        put("updatedAt", updatedAtMs)
        put("ttlHours", ttlHours)
        val arr = org.json.JSONArray()
        comments.forEach { arr.put(it.toJsonObject()) }
        put("comments", arr)
    }.toString()
}

data class SharedCommentSnapshotItem(
    val id: String,
    val fingerprint: String,
    val siteId: String,
    val sourceName: String,
    val sourceDomain: String,
    val sourceGroup: String,
    val mediaTitle: String,
    val episodeKey: String,
    val episodeLabel: String,
    val author: String,
    val content: String,
    val lang: String,
    val commentUrl: String,
    val rawDateText: String,
    val commentTimestampMs: Long,
    val likesCount: Long,
    val repliesCount: Long,
    val userRating: Double? = null,
    val hasSpoiler: Boolean = false,
    val sentimentLabel: String = "UNANALYZED",
    val moodTag: String = "",
    val siteSpecificFields: Map<String, String> = emptyMap()
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("id", id)
        put("fp", fingerprint)
        put("siteId", siteId)
        put("sourceName", sourceName)
        put("sourceDomain", sourceDomain)
        put("sourceGroup", sourceGroup)
        put("mediaTitle", mediaTitle)
        put("epKey", episodeKey)
        put("episodeLabel", episodeLabel)
        put("author", author)
        put("content", content)
        put("lang", lang)
        put("commentUrl", commentUrl)
        put("rawDateText", rawDateText)
        put("ts", commentTimestampMs)
        put("likes", likesCount)
        put("replies", repliesCount)
        if (userRating != null) put("rating", userRating)
        put("spoiler", hasSpoiler)
        put("sentiment", sentimentLabel)
        if (moodTag.isNotBlank()) put("moodTag", moodTag)
        if (siteSpecificFields.isNotEmpty()) {
            val meta = JSONObject()
            siteSpecificFields.forEach { (k, v) -> meta.put(k, v) }
            put("meta", meta)
        }
    }

    fun toLocalEntity(): AggregatedCommentEntity = AggregatedCommentEntity(
        id = id,
        mediaTitle = mediaTitle,
        episodeLabel = episodeLabel.ifBlank { if (episodeKey == "all") "Genel" else episodeKey.uppercase(Locale.US) },
        author = author,
        content = content,
        sourceName = sourceName,
        sourceDomain = sourceDomain,
        sourceGroup = sourceGroup,
        commentUrl = commentUrl,
        commentTimestamp = commentTimestampMs,
        sentimentLabel = sentimentLabel,
        moodTag = moodTag,
        hasSpoiler = hasSpoiler,
        siteId = siteId,
        rawDateText = rawDateText,
        likesCount = likesCount,
        repliesCount = repliesCount,
        userRating = userRating,
        siteMetaJson = SiteSchemaIds.encodeMetaJson(siteSpecificFields),
        episodeKey = episodeKey,
        fingerprint = fingerprint,
        languageCode = lang
    )
}

fun AggregatedCommentEntity.toSharedSnapshotItem(): SharedCommentSnapshotItem {
    val c = withCanonicalFields()
    val extras = SiteSchemaIds.sanitizeSiteExtras(SiteSchemaIds.parseMetaJson(c.siteMetaJson))
    return SharedCommentSnapshotItem(
        id = SiteSchemaIds.deterministicEntryId(c.siteId, c),
        fingerprint = c.fingerprint,
        siteId = c.siteId,
        sourceName = c.sourceName.ifBlank { c.siteId }.take(80),
        sourceDomain = c.sourceDomain.ifBlank { c.siteId }.take(120),
        sourceGroup = if (c.sourceGroup in VALID_SOURCE_GROUPS) c.sourceGroup else SourceGroups.COMMUNITY,
        mediaTitle = c.mediaTitle.ifBlank { "Untitled" }.take(160),
        episodeKey = c.episodeKey,
        episodeLabel = c.episodeLabel.ifBlank { "Genel" }.take(80),
        author = c.author.ifBlank { "Anonim" }.take(80),
        content = c.content.take(2000),
        lang = c.languageCode,
        commentUrl = c.commentUrl.take(600),
        rawDateText = c.rawDateText.take(80),
        commentTimestampMs = c.commentTimestamp.coerceAtLeast(0L),
        likesCount = c.likesCount.coerceIn(0L, 100_000_000L),
        repliesCount = c.repliesCount.coerceIn(0L, 100_000_000L),
        userRating = c.userRating?.takeIf { !it.isNaN() && !it.isInfinite() }?.coerceIn(0.0, 10.0),
        hasSpoiler = c.hasSpoiler,
        sentimentLabel = if (c.sentimentLabel in VALID_SENTIMENTS) c.sentimentLabel else "UNANALYZED",
        moodTag = c.moodTag.take(60),
        siteSpecificFields = extras
    )
}

fun AggregatedCommentEntity.toSiteCommentCreateMap(
    contributorUid: String,
    imdbId: String? = null
): Pair<Pair<String, String>, Map<String, Any>> {
    val canonical = withCanonicalFields()
    val resolvedSiteId = canonical.siteId
    val entryId = SiteSchemaIds.deterministicEntryId(resolvedSiteId, canonical)
    val resolvedMediaKey = SiteSchemaIds.normalizeMediaKey(canonical.mediaTitle, imdbId)
    val safeGroup = if (canonical.sourceGroup in VALID_SOURCE_GROUPS) canonical.sourceGroup else SourceGroups.COMMUNITY
    val safeSentiment = if (canonical.sentimentLabel in VALID_SENTIMENTS) canonical.sentimentLabel else "UNANALYZED"
    val safeRating = canonical.userRating?.takeIf { !it.isNaN() && !it.isInfinite() }?.coerceIn(0.0, 10.0)
    // Keep canonical epKey, fp, and lang inside siteSpecificFields so current firestore.rules allowlists remain valid
    val rawExtras = LinkedHashMap(SiteSchemaIds.parseMetaJson(canonical.siteMetaJson)).apply {
        putIfAbsent("epKey", canonical.episodeKey)
        putIfAbsent("fp", canonical.fingerprint)
        putIfAbsent("lang", canonical.languageCode)
    }
    val extras = SiteSchemaIds.sanitizeSiteExtras(rawExtras)
    val cleanImdb = imdbId?.trim().orEmpty().take(32)

    val payload = linkedMapOf<String, Any?>(
        "siteId" to resolvedSiteId,
        "sourceName" to canonical.sourceName.ifBlank { resolvedSiteId }.take(80),
        "sourceDomain" to canonical.sourceDomain.ifBlank { resolvedSiteId }.take(120),
        "sourceGroup" to safeGroup,
        "contributorUid" to contributorUid,
        "visibility" to "shared",
        "mediaKey" to resolvedMediaKey,
        "mediaTitle" to canonical.mediaTitle.ifBlank { "Untitled" }.take(160),
        "imdbId" to cleanImdb.takeIf { it.isNotBlank() },
        "episodeLabel" to canonical.episodeLabel.ifBlank { "Genel" }.take(80),
        "commentUrl" to canonical.commentUrl.take(600),
        "bodyText" to canonical.content.ifBlank { "(empty)" }.take(2000),
        "rawUsername" to canonical.author.ifBlank { "Anonim" }.take(80),
        "rawDateText" to canonical.rawDateText.take(80),
        "commentTimestampMs" to canonical.commentTimestamp.coerceAtLeast(0L),
        "likesCount" to canonical.likesCount.coerceIn(0L, 100_000_000L),
        "repliesCount" to canonical.repliesCount.coerceIn(0L, 100_000_000L),
        "userRating" to safeRating,
        "spoilerFlag" to canonical.hasSpoiler,
        "sentimentLabel" to safeSentiment,
        "moodTag" to canonical.moodTag.take(60),
        "siteSpecificFields" to extras.takeIf { it.isNotEmpty() },
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    @Suppress("UNCHECKED_CAST")
    val filtered = payload.filterValues { it != null } as Map<String, Any>
    return (resolvedSiteId to entryId) to filtered
}
