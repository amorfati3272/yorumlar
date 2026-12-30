package com.example.data.cloud

import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.SourceGroups
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Normalized view of a comment read out of a per-site Firestore record (`/site_comments/{siteId}/entries/{entryId}`).
 * Produced exclusively by [SiteCommentReader] so every site's different layout/fields (likes, score,
 * favorites, helpful votes, replies, star ratings, rewatch badges, subreddit, etc.) are unified in one place.
 */
data class ParsedSiteComment(
    val id: String,
    val siteId: String,
    val siteDisplayName: String,
    val sourceDomain: String,
    val sourceGroup: String,
    val mediaKey: String,
    val mediaTitle: String,
    val imdbId: String?,
    val episodeLabel: String,
    val username: String,
    val authorProfileUrl: String?,
    val subredditOrCommunity: String?,
    val bodyText: String,
    val reviewHeadline: String?,
    val rawDateText: String,
    val timestampMs: Long,
    val formattedDate: String,
    val likesCount: Long,
    val dislikesCount: Long?,
    val helpfulTotalCount: Long?,
    val repliesCount: Long,
    val normalizedRatingTen: Double?,
    val rawRatingLabel: String?,
    val hasSpoiler: Boolean,
    val isRewatch: Boolean,
    val isVerifiedWatch: Boolean,
    val watchedDate: String?,
    val languageCode: String?,
    val sentimentLabel: String,
    val moodTag: String,
    val commentUrl: String,
    val extraMetadata: Map<String, String>,
    val episodeKey: String = "all",
    val fingerprint: String = ""
) {
    fun toAggregatedCommentEntity(): AggregatedCommentEntity {
        val mergedMeta = linkedMapOf<String, String>().apply {
            putAll(extraMetadata)
            authorProfileUrl?.let { put("authorUrl", it) }
            subredditOrCommunity?.let { put("community", it) }
            reviewHeadline?.let { put("headline", it) }
            dislikesCount?.let { put("dislikes", it.toString()) }
            helpfulTotalCount?.let { put("helpfulTotal", it.toString()) }
            rawRatingLabel?.let { put("ratingLabel", it) }
            if (isRewatch) put("rewatch", "true")
            if (isVerifiedWatch) put("verified", "true")
            watchedDate?.let { put("watchedDate", it) }
            languageCode?.let { put("lang", it) }
        }
        val displayAuthor = when {
            !subredditOrCommunity.isNullOrBlank() && !username.contains(subredditOrCommunity) ->
                "$username ($subredditOrCommunity)".take(40)
            else -> username.take(40)
        }
        return AggregatedCommentEntity(
            id = id,
            mediaTitle = mediaTitle,
            episodeLabel = episodeLabel.ifBlank { subredditOrCommunity ?: "Genel" },
            author = displayAuthor.ifBlank { "Anonim" },
            content = bodyText,
            sourceName = siteDisplayName,
            sourceDomain = sourceDomain,
            sourceGroup = sourceGroup,
            commentUrl = commentUrl,
            commentTimestamp = timestampMs,
            sentimentLabel = sentimentLabel,
            moodTag = moodTag,
            hasSpoiler = hasSpoiler,
            siteId = siteId,
            rawDateText = rawDateText,
            likesCount = likesCount,
            repliesCount = repliesCount,
            userRating = normalizedRatingTen,
            siteMetaJson = SiteSchemaIds.encodeMetaJson(mergedMeta),
            episodeKey = episodeKey.ifBlank { SiteSchemaIds.normalizeEpisodeKey(episodeLabel) },
            fingerprint = fingerprint.ifBlank {
                SiteSchemaIds.computeContentFingerprint(siteId, displayAuthor, bodyText)
            },
            languageCode = languageCode.orEmpty().ifBlank {
                SiteSchemaIds.detectLanguageCode(bodyText, mergedMeta["lang"], siteId)
            }
        )
    }
}

/**
 * Dedicated per-site reader & metadata extractor.
 * Reads raw Firestore snapshots / [SiteCommentRecord] documents for each site's distinct layout
 * and extracts normalized date, likes, replies, username, rating, spoiler, and site-specific fields.
 */
object SiteCommentReader {

    /** Safely reads a raw Firestore [DocumentSnapshot] with Long/Double coercion. */
    fun readSnapshot(snapshot: DocumentSnapshot): ParsedSiteComment? {
        val data = snapshot.data ?: return null
        val pathSiteId = snapshot.reference.parent.parent?.id.orEmpty()
        return readRawMap(
            entryId = snapshot.id,
            raw = data,
            fallbackSiteId = pathSiteId
        )
    }

    /** Safely reads a raw Firestore map (e.g., from cache, REST, or JSON snapshot) into [ParsedSiteComment]. */
    fun readRawMap(
        entryId: String,
        raw: Map<String, Any?>,
        fallbackSiteId: String = ""
    ): ParsedSiteComment {
        @Suppress("UNCHECKED_CAST")
        val rawExtras = (raw["siteSpecificFields"] as? Map<*, *>)
            ?.entries
            ?.mapNotNull { (k, v) ->
                val ks = k?.toString()?.trim().orEmpty()
                val vs = v?.toString()?.trim().orEmpty()
                if (ks.isNotBlank() && vs.isNotBlank()) ks to vs else null
            }
            ?.toMap()
            .orEmpty()

        val createdTs = raw["createdAt"] as? Timestamp
        val updatedTs = raw["updatedAt"] as? Timestamp

        val record = SiteCommentRecord(
            id = entryId,
            siteId = (raw["siteId"] as? String).orEmpty().ifBlank { fallbackSiteId },
            sourceName = (raw["sourceName"] as? String).orEmpty(),
            sourceDomain = (raw["sourceDomain"] as? String).orEmpty(),
            sourceGroup = (raw["sourceGroup"] as? String).orEmpty().ifBlank { SourceGroups.COMMUNITY },
            contributorUid = (raw["contributorUid"] as? String).orEmpty(),
            visibility = (raw["visibility"] as? String).orEmpty().ifBlank { "shared" },
            mediaKey = (raw["mediaKey"] as? String).orEmpty(),
            mediaTitle = (raw["mediaTitle"] as? String).orEmpty(),
            imdbId = (raw["imdbId"] as? String).orEmpty(),
            episodeLabel = (raw["episodeLabel"] as? String).orEmpty().ifBlank { "Genel" },
            commentUrl = (raw["commentUrl"] as? String).orEmpty(),
            bodyText = (raw["bodyText"] as? String).orEmpty(),
            rawUsername = (raw["rawUsername"] as? String).orEmpty(),
            rawDateText = (raw["rawDateText"] as? String).orEmpty(),
            commentTimestampMs = (raw["commentTimestampMs"] as? Number)?.toLong() ?: 0L,
            likesCount = (raw["likesCount"] as? Number)?.toLong() ?: 0L,
            repliesCount = (raw["repliesCount"] as? Number)?.toLong() ?: 0L,
            userRating = (raw["userRating"] as? Number)?.toDouble(),
            spoilerFlag = (raw["spoilerFlag"] as? Boolean) ?: false,
            sentimentLabel = (raw["sentimentLabel"] as? String).orEmpty().ifBlank { "UNANALYZED" },
            moodTag = (raw["moodTag"] as? String).orEmpty(),
            siteSpecificFields = rawExtras,
            createdAt = createdTs,
            updatedAt = updatedTs
        )
        return read(record)
    }

    /** Main dispatcher: selects the site-specific reader matching [SiteCommentRecord.siteId]. */
    fun read(record: SiteCommentRecord): ParsedSiteComment {
        val siteId = SiteSchemaIds.normalizeSiteId(record.siteId, record.sourceDomain, record.sourceName)
        return when (siteId) {
            "trakt" -> readTrakt(record, siteId)
            "letterboxd" -> readLetterboxd(record, siteId)
            "imdb" -> readImdb(record, siteId)
            "reddit" -> readReddit(record, siteId)
            "eksisozluk" -> readEksiSozluk(record, siteId)
            "beyazperde" -> readBeyazperde(record, siteId)
            "rottentomatoes" -> readRottenTomatoes(record, siteId)
            "metacritic" -> readMetacritic(record, siteId)
            "tmdb" -> readTmdb(record, siteId)
            "sinemalar" -> readSinemalar(record, siteId)
            else -> readGenericSite(record, siteId)
        }
    }

    /** Also parses a local [AggregatedCommentEntity] through the exact same reader rules. */
    fun readLocal(entity: AggregatedCommentEntity): ParsedSiteComment {
        val siteId = SiteSchemaIds.normalizeSiteId(entity.siteId, entity.sourceDomain, entity.sourceName)
        return read(
            SiteCommentRecord(
                id = entity.id,
                siteId = siteId,
                sourceName = entity.sourceName,
                sourceDomain = entity.sourceDomain,
                sourceGroup = entity.sourceGroup,
                mediaKey = SiteSchemaIds.normalizeMediaKey(entity.mediaTitle),
                mediaTitle = entity.mediaTitle,
                episodeLabel = entity.episodeLabel,
                commentUrl = entity.commentUrl,
                bodyText = entity.content,
                rawUsername = entity.author,
                rawDateText = entity.rawDateText,
                commentTimestampMs = entity.commentTimestamp,
                likesCount = entity.likesCount,
                repliesCount = entity.repliesCount,
                userRating = entity.userRating,
                spoilerFlag = entity.hasSpoiler,
                sentimentLabel = entity.sentimentLabel,
                moodTag = entity.moodTag,
                siteSpecificFields = SiteSchemaIds.parseMetaJson(entity.siteMetaJson)
            )
        )
    }

    private fun readTrakt(r: SiteCommentRecord, siteId: String): ParsedSiteComment {
        val extras = r.siteSpecificFields
        val likes = maxOf(r.likesCount, extras.longOrNull("likes") ?: 0L)
        val replies = maxOf(r.repliesCount, extras.longOrNull("replies") ?: 0L)
        val rating = r.userRating ?: extras.doubleOrNull("userRating")
        val ratingLabel = rating?.let { "${formatOneDecimal(it)}/10" }
        val vipSuffix = if (extras["isVip"] == "true") " ★" else ""
        val username = (extras["username"] ?: r.rawUsername).ifBlank { "TraktUser" } + vipSuffix
        return baseParsed(
            r = r,
            siteId = siteId,
            siteDisplayName = r.sourceName.ifBlank { "Trakt.tv" },
            username = username.trim(),
            authorProfileUrl = extras["authorUrl"] ?: r.rawUsername.takeIf { it.isNotBlank() }?.let { "https://trakt.tv/users/$it" },
            likesCount = likes,
            repliesCount = replies,
            normalizedRatingTen = rating,
            rawRatingLabel = ratingLabel,
            isVerifiedWatch = extras["review"] == "true"
        )
    }

    private fun readLetterboxd(r: SiteCommentRecord, siteId: String): ParsedSiteComment {
        val extras = r.siteSpecificFields
        val likes = maxOf(r.likesCount, extras.longOrNull("likes") ?: 0L)
        // Letterboxd encodes half-stars as 1..10 (rated-8 == 4 stars == 8.0/10)
        val rating = r.userRating ?: extras.doubleOrNull("ratedValue") ?: parseStarCountToTen(extras["ratingText"])
        val rawRatingLabel = extras["ratingText"]?.takeIf { it.isNotBlank() }
            ?: rating?.let { formatLetterboxdStars(it) }
        return baseParsed(
            r = r,
            siteId = siteId,
            siteDisplayName = r.sourceName.ifBlank { "Letterboxd" },
            username = (extras["username"] ?: r.rawUsername).ifBlank { "LetterboxdUser" },
            authorProfileUrl = extras["authorUrl"],
            likesCount = likes,
            normalizedRatingTen = rating,
            rawRatingLabel = rawRatingLabel,
            isRewatch = extras["rewatch"] == "true",
            watchedDate = extras["watchedDate"]
        )
    }

    private fun readImdb(r: SiteCommentRecord, siteId: String): ParsedSiteComment {
        val extras = r.siteSpecificFields
        val upVotes = maxOf(r.likesCount, extras.longOrNull("helpfulUp") ?: 0L)
        val downVotes = extras.longOrNull("helpfulDown")
        val helpfulTotal = extras.longOrNull("helpfulTotal") ?: downVotes?.let { upVotes + it }
        val rating = r.userRating ?: extras.doubleOrNull("authorRating")
        val parts = r.bodyText.split(" — ", limit = 2)
        val headline = extras["headline"] ?: if (parts.size == 2 && parts[0].length <= 120) parts[0] else null
        return baseParsed(
            r = r,
            siteId = siteId,
            siteDisplayName = r.sourceName.ifBlank { "IMDb Reviews" },
            username = r.rawUsername.ifBlank { "IMDbUser" },
            reviewHeadline = headline,
            likesCount = upVotes,
            dislikesCount = downVotes,
            helpfulTotalCount = helpfulTotal,
            normalizedRatingTen = rating,
            rawRatingLabel = rating?.let { "${formatOneDecimal(it)}/10" }
        )
    }

    private fun readReddit(r: SiteCommentRecord, siteId: String): ParsedSiteComment {
        val extras = r.siteSpecificFields
        val rawUser = r.rawUsername
        val subFromUser = Regex("\\((r/[^)]+)\\)").find(rawUser)?.groupValues?.get(1)
        val subreddit = extras["subreddit"] ?: subFromUser ?: r.episodeLabel.takeIf { it.startsWith("r/") }
        val cleanUser = rawUser
            .replace(Regex("\\s*\\(r/[^)]+\\)"), "")
            .removePrefix("/u/")
            .removePrefix("u/")
            .trim()
            .ifBlank { "redditor" }
        val score = maxOf(r.likesCount, extras.longOrNull("score") ?: extras.longOrNull("ups") ?: 0L)
        val replies = maxOf(r.repliesCount, extras.longOrNull("replies") ?: 0L)
        return baseParsed(
            r = r,
            siteId = siteId,
            siteDisplayName = r.sourceName.ifBlank { "Reddit" },
            username = cleanUser,
            authorProfileUrl = "https://www.reddit.com/user/$cleanUser",
            subredditOrCommunity = subreddit,
            likesCount = score,
            repliesCount = replies
        )
    }

    private fun readEksiSozluk(r: SiteCommentRecord, siteId: String): ParsedSiteComment {
        val extras = r.siteSpecificFields
        val favCount = maxOf(r.likesCount, extras.longOrNull("favoriteCount") ?: 0L)
        val entryId = extras["entryId"]
        return baseParsed(
            r = r,
            siteId = siteId,
            siteDisplayName = r.sourceName.ifBlank { "Ekşi Sözlük" },
            username = r.rawUsername.ifBlank { "ekşi yazarı" },
            authorProfileUrl = r.rawUsername.takeIf { it.isNotBlank() && it != "ekşi yazarı" }?.let {
                "https://eksisozluk.com/biri/${it.replace(" ", "-")}"
            },
            likesCount = favCount,
            languageCode = "tr",
            commentUrl = if (!entryId.isNullOrBlank() && r.commentUrl.isBlank()) {
                "https://eksisozluk.com/entry/$entryId"
            } else r.commentUrl
        )
    }

    private fun readBeyazperde(r: SiteCommentRecord, siteId: String): ParsedSiteComment {
        val extras = r.siteSpecificFields
        val rating = r.userRating ?: parseFlexibleRatingToTen(extras["ratingText"], defaultScale = 5.0)
        return baseParsed(
            r = r,
            siteId = siteId,
            siteDisplayName = r.sourceName.ifBlank { "Beyazperde" },
            username = r.rawUsername.ifBlank { "İzleyici" },
            likesCount = maxOf(r.likesCount, extras.longOrNull("likes") ?: 0L),
            normalizedRatingTen = rating,
            rawRatingLabel = extras["ratingText"] ?: rating?.let { "${formatOneDecimal(it / 2.0)}/5" },
            languageCode = "tr"
        )
    }

    private fun readRottenTomatoes(r: SiteCommentRecord, siteId: String): ParsedSiteComment {
        val extras = r.siteSpecificFields
        val rating = r.userRating ?: parseFlexibleRatingToTen(extras["ratingText"], defaultScale = 5.0)
        return baseParsed(
            r = r,
            siteId = siteId,
            siteDisplayName = r.sourceName.ifBlank { "Rotten Tomatoes" },
            username = r.rawUsername.ifBlank { "RTUser" },
            normalizedRatingTen = rating,
            rawRatingLabel = extras["ratingText"] ?: rating?.let { "${formatOneDecimal(it / 2.0)}/5" },
            isVerifiedWatch = extras["verified"] == "true",
            languageCode = "en"
        )
    }

    private fun readMetacritic(r: SiteCommentRecord, siteId: String): ParsedSiteComment {
        val extras = r.siteSpecificFields
        val rawScore = extras.doubleOrNull("score")
        val rating = r.userRating ?: rawScore?.let { if (it > 10.0) it / 10.0 else it }
        return baseParsed(
            r = r,
            siteId = siteId,
            siteDisplayName = r.sourceName.ifBlank { "Metacritic" },
            username = r.rawUsername.ifBlank { "Critic" },
            normalizedRatingTen = rating,
            rawRatingLabel = rawScore?.let { "${it.toInt()}/${if (it > 10.0) 100 else 10}" }
                ?: rating?.let { "${formatOneDecimal(it)}/10" },
            languageCode = "en"
        )
    }

    private fun readTmdb(r: SiteCommentRecord, siteId: String): ParsedSiteComment {
        val extras = r.siteSpecificFields
        val rating = r.userRating ?: extras.doubleOrNull("authorRating")
        return baseParsed(
            r = r,
            siteId = siteId,
            siteDisplayName = r.sourceName.ifBlank { "TMDB Community" },
            username = (extras["username"] ?: r.rawUsername).ifBlank { "TMDBUser" },
            normalizedRatingTen = rating,
            rawRatingLabel = rating?.let { "${formatOneDecimal(it)}/10" },
            languageCode = extras["lang"]
        )
    }

    private fun readSinemalar(r: SiteCommentRecord, siteId: String): ParsedSiteComment {
        val extras = r.siteSpecificFields
        val rating = r.userRating ?: parseFlexibleRatingToTen(extras["ratingText"], defaultScale = 10.0)
        return baseParsed(
            r = r,
            siteId = siteId,
            siteDisplayName = r.sourceName.ifBlank { "Sinemalar" },
            username = r.rawUsername.ifBlank { "İzleyici" },
            likesCount = maxOf(r.likesCount, extras.longOrNull("likes") ?: 0L),
            normalizedRatingTen = rating,
            rawRatingLabel = extras["ratingText"] ?: rating?.let { "${formatOneDecimal(it)}/10" },
            languageCode = "tr"
        )
    }

    private fun readGenericSite(r: SiteCommentRecord, siteId: String): ParsedSiteComment {
        val extras = r.siteSpecificFields
        val rating = r.userRating ?: parseFlexibleRatingToTen(extras["ratingText"], defaultScale = 10.0)
        return baseParsed(
            r = r,
            siteId = siteId,
            siteDisplayName = r.sourceName.ifBlank { r.sourceDomain.ifBlank { siteId } },
            username = r.rawUsername.ifBlank { "Anonim" },
            likesCount = maxOf(r.likesCount, extras.longOrNull("likes") ?: 0L),
            repliesCount = maxOf(r.repliesCount, extras.longOrNull("replies") ?: 0L),
            normalizedRatingTen = rating,
            rawRatingLabel = extras["ratingText"] ?: rating?.let { "${formatOneDecimal(it)}/10" },
            languageCode = extras["lang"]
        )
    }

    private fun baseParsed(
        r: SiteCommentRecord,
        siteId: String,
        siteDisplayName: String,
        username: String,
        authorProfileUrl: String? = r.siteSpecificFields["authorUrl"],
        subredditOrCommunity: String? = r.siteSpecificFields["community"],
        reviewHeadline: String? = r.siteSpecificFields["headline"],
        likesCount: Long = r.likesCount,
        dislikesCount: Long? = r.siteSpecificFields.longOrNull("dislikes"),
        helpfulTotalCount: Long? = r.siteSpecificFields.longOrNull("helpfulTotal"),
        repliesCount: Long = r.repliesCount,
        normalizedRatingTen: Double? = r.userRating,
        rawRatingLabel: String? = r.siteSpecificFields["ratingLabel"],
        isRewatch: Boolean = r.siteSpecificFields["rewatch"] == "true",
        isVerifiedWatch: Boolean = r.siteSpecificFields["verified"] == "true",
        watchedDate: String? = r.siteSpecificFields["watchedDate"],
        languageCode: String? = r.siteSpecificFields["lang"],
        commentUrl: String = r.commentUrl
    ): ParsedSiteComment {
        val effectiveTs = when {
            r.commentTimestampMs > 0L -> r.commentTimestampMs
            r.createdAt != null -> r.createdAt.toDate().time
            else -> System.currentTimeMillis()
        }
        val formattedDate = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(effectiveTs))
        val resolvedEpisodeLabel = r.episodeLabel.ifBlank { "Genel" }
        val resolvedEpisodeKey = r.siteSpecificFields["epKey"]?.takeIf { it.isNotBlank() }
            ?: SiteSchemaIds.normalizeEpisodeKey(resolvedEpisodeLabel)
        val resolvedLang = SiteSchemaIds.detectLanguageCode(
            content = r.bodyText,
            explicitLang = languageCode,
            siteId = siteId
        )
        val resolvedFp = r.siteSpecificFields["fp"]?.takeIf { it.isNotBlank() }
            ?: SiteSchemaIds.computeContentFingerprint(siteId, username, r.bodyText)
        return ParsedSiteComment(
            id = r.id,
            siteId = siteId,
            siteDisplayName = siteDisplayName,
            sourceDomain = r.sourceDomain,
            sourceGroup = r.sourceGroup,
            mediaKey = r.mediaKey,
            mediaTitle = r.mediaTitle,
            imdbId = r.imdbId.takeIf { it.isNotBlank() },
            episodeLabel = resolvedEpisodeLabel,
            username = username.ifBlank { "Anonim" },
            authorProfileUrl = authorProfileUrl?.takeIf { it.isNotBlank() },
            subredditOrCommunity = subredditOrCommunity?.takeIf { it.isNotBlank() },
            bodyText = r.bodyText,
            reviewHeadline = reviewHeadline?.takeIf { it.isNotBlank() },
            rawDateText = r.rawDateText,
            timestampMs = effectiveTs,
            formattedDate = formattedDate,
            likesCount = likesCount.coerceAtLeast(0L),
            dislikesCount = dislikesCount?.coerceAtLeast(0L),
            helpfulTotalCount = helpfulTotalCount?.coerceAtLeast(0L),
            repliesCount = repliesCount.coerceAtLeast(0L),
            normalizedRatingTen = normalizedRatingTen?.coerceIn(0.0, 10.0),
            rawRatingLabel = rawRatingLabel?.takeIf { it.isNotBlank() },
            hasSpoiler = r.spoilerFlag,
            isRewatch = isRewatch,
            isVerifiedWatch = isVerifiedWatch,
            watchedDate = watchedDate?.takeIf { it.isNotBlank() },
            languageCode = resolvedLang,
            sentimentLabel = r.sentimentLabel,
            moodTag = r.moodTag,
            commentUrl = commentUrl,
            extraMetadata = r.siteSpecificFields,
            episodeKey = resolvedEpisodeKey,
            fingerprint = resolvedFp
        )
    }

    private fun Map<String, String>.longOrNull(key: String): Long? =
        this[key]?.replace(",", "")?.replace(".", "")?.trim()?.toLongOrNull()

    private fun Map<String, String>.doubleOrNull(key: String): Double? =
        this[key]?.replace(",", ".")?.trim()?.toDoubleOrNull()

    private fun parseStarCountToTen(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val fullStars = raw.count { it == '★' }
        val halfStar = if (raw.contains('½')) 0.5 else 0.0
        val stars = fullStars + halfStar
        return if (stars > 0.0) (stars * 2.0).coerceIn(0.0, 10.0) else null
    }

    private fun parseFlexibleRatingToTen(raw: String?, defaultScale: Double): Double? {
        if (raw.isNullOrBlank()) return null
        val stars = parseStarCountToTen(raw)
        if (stars != null) return stars
        val normalized = raw.replace(",", ".")
        val ratio = Regex("(\\d+(?:\\.\\d+)?)\\s*/\\s*(\\d+(?:\\.\\d+)?)").find(normalized)
        if (ratio != null) {
            val value = ratio.groupValues[1].toDoubleOrNull() ?: return null
            val scale = ratio.groupValues[2].toDoubleOrNull()?.takeIf { it > 0.0 } ?: defaultScale
            return ((value / scale) * 10.0).coerceIn(0.0, 10.0)
        }
        val single = Regex("(\\d+(?:\\.\\d+)?)").find(normalized)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
        return when {
            single > 10.0 && single <= 100.0 -> single / 10.0
            defaultScale == 5.0 && single <= 5.0 -> single * 2.0
            else -> single.coerceIn(0.0, 10.0)
        }
    }

    private fun formatLetterboxdStars(ratingTen: Double): String {
        val fiveScale = (ratingTen / 2.0).coerceIn(0.5, 5.0)
        val full = fiveScale.toInt()
        val half = (fiveScale - full) >= 0.25
        return "★".repeat(full) + if (half) "½" else ""
    }

    private fun formatOneDecimal(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString()
        else String.format(Locale.US, "%.1f", value)
}
