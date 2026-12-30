package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

object SourceGroups {
    const val STREAMING = "STREAMING"
    const val COMMUNITY = "COMMUNITY"
    const val CUSTOM = "CUSTOM"
}

@Entity(tableName = "scraping_targets")
data class ScrapingTargetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val activeDomain: String,
    val candidateDomainsCsv: String,
    val searchPathTemplate: String,
    val categoriesCsv: String,
    val sourceGroup: String = SourceGroups.STREAMING, // "STREAMING", "COMMUNITY", "CUSTOM"
    val protectionType: String, // "CLOUDFLARE", "NONE"
    val status: String,         // "ACTIVE", "CLOUDFLARE", "REDIRECTED", "OFFLINE", "UNKNOWN"
    val isEnabled: Boolean = true,
    val isCustom: Boolean = false,
    val hasValidCfCookie: Boolean = false,
    val latencyMs: Long = 0L,
    val lastCheckedAt: Long = 0L
)

@Entity(tableName = "media_library")
data class MediaItemEntity(
    @PrimaryKey val id: String,
    val title: String,
    val originalTitle: String,
    val mediaType: String, // "TV", "MOVIE"
    val year: String,
    val posterUrl: String,
    val imdbId: String? = null,
    val tvdbId: String? = null,
    val tvmazeId: Int? = null,
    val traktSlug: String? = null,
    val rating: Double? = null,
    val genresCsv: String = "",
    val summary: String = "",
    val lastEpisodeLabel: String? = null,
    val isTracked: Boolean = true,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "aggregated_comments")
data class AggregatedCommentEntity(
    @PrimaryKey val id: String,
    val mediaTitle: String,
    val episodeLabel: String,
    val author: String,
    val content: String,
    val sourceName: String,
    val sourceDomain: String,
    val sourceGroup: String = SourceGroups.STREAMING,
    val commentUrl: String,
    val commentTimestamp: Long,
    val fetchedAt: Long = System.currentTimeMillis(),
    val sentimentLabel: String = "UNANALYZED", // "POSITIVE", "NEUTRAL", "NEGATIVE", "UNANALYZED"
    val sentimentScore: Double = 0.0,
    val moodTag: String = "",
    val hasSpoiler: Boolean = false,
    val aiSummaryNote: String = "",
    val isFavorite: Boolean = false,
    val isSeenInFeed: Boolean = false,
    val translatedContentTr: String = "",
    val siteId: String = "",
    val rawDateText: String = "",
    val likesCount: Long = 0L,
    val repliesCount: Long = 0L,
    val userRating: Double? = null,
    val siteMetaJson: String = "",
    val episodeKey: String = "",
    val fingerprint: String = "",
    val languageCode: String = ""
)

@Entity(tableName = "sentiment_snapshots")
data class SentimentSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaTitle: String,
    val episodeLabel: String,
    val timestamp: Long = System.currentTimeMillis(),
    val totalComments: Int,
    val positiveCount: Int,
    val neutralCount: Int,
    val negativeCount: Int,
    val avgScore: Double,
    val consensusSummary: String
)
