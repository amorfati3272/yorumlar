package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ScrapingTargetDao {
    @Query("SELECT * FROM scraping_targets ORDER BY isCustom ASC, name ASC")
    fun observeAll(): Flow<List<ScrapingTargetEntity>>

    @Query("SELECT * FROM scraping_targets")
    suspend fun getAllOnce(): List<ScrapingTargetEntity>

    @Query("SELECT * FROM scraping_targets WHERE isEnabled = 1")
    suspend fun getEnabledOnce(): List<ScrapingTargetEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(targets: List<ScrapingTargetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(target: ScrapingTargetEntity)

    @Update
    suspend fun update(target: ScrapingTargetEntity)

    @Query("UPDATE scraping_targets SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("UPDATE scraping_targets SET isEnabled = :enabled WHERE id IN (:ids)")
    suspend fun setEnabledForIds(ids: List<String>, enabled: Boolean)

    @Query("UPDATE scraping_targets SET isEnabled = 1")
    suspend fun enableAllTargets()

    @Query("UPDATE scraping_targets SET isEnabled = CASE WHEN sourceGroup = 'COMMUNITY' THEN CASE WHEN id IN ('trakt', 'letterboxd') THEN 1 ELSE 0 END ELSE 1 END WHERE isCustom = 0")
    suspend fun applyTraktLetterboxdCommunityDefaults()

    @Query("UPDATE scraping_targets SET isEnabled = 0 WHERE (protectionType = 'CLOUDFLARE' OR status = 'CLOUDFLARE') AND hasValidCfCookie = 0")
    suspend fun disableUnverifiedCloudflare()

    @Query("UPDATE scraping_targets SET activeDomain = :domain, candidateDomainsCsv = :domain, status = 'UNKNOWN', hasValidCfCookie = 0 WHERE id = :id")
    suspend fun updateDomain(id: String, domain: String)

    @Query("DELETE FROM scraping_targets WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM scraping_targets WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)
}

@Dao
interface MediaLibraryDao {
    @Query("SELECT * FROM media_library ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_library WHERE isTracked = 1 ORDER BY addedAt DESC")
    suspend fun getTrackedOnce(): List<MediaItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: MediaItemEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(items: List<MediaItemEntity>)

    @Query("DELETE FROM media_library WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface CommentDao {
    @Query("SELECT * FROM aggregated_comments ORDER BY commentTimestamp DESC")
    fun observeAll(): Flow<List<AggregatedCommentEntity>>

    @Query("SELECT * FROM aggregated_comments WHERE LOWER(mediaTitle) LIKE '%' || LOWER(:titleQuery) || '%' ORDER BY commentTimestamp DESC")
    fun observeForTitle(titleQuery: String): Flow<List<AggregatedCommentEntity>>

    @Query("SELECT * FROM aggregated_comments WHERE sentimentLabel = 'UNANALYZED' ORDER BY fetchedAt DESC LIMIT :limit")
    suspend fun getUnanalyzed(limit: Int = 30): List<AggregatedCommentEntity>

    @Query("SELECT * FROM aggregated_comments WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<AggregatedCommentEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(comments: List<AggregatedCommentEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(comments: List<AggregatedCommentEntity>)

    @Query("SELECT * FROM aggregated_comments")
    suspend fun getAllOnce(): List<AggregatedCommentEntity>

    @Query("SELECT COUNT(*) FROM aggregated_comments")
    suspend fun countAll(): Int

    @Query("UPDATE aggregated_comments SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: String, isFavorite: Boolean)

    @Query("UPDATE aggregated_comments SET isSeenInFeed = 1 WHERE id IN (:ids)")
    suspend fun markSeenInFeed(ids: List<String>)

    @Query("UPDATE aggregated_comments SET isSeenInFeed = 0")
    suspend fun resetAllSeenInFeed()

    @Query("UPDATE aggregated_comments SET translatedContentTr = :translatedTr WHERE id = :id")
    suspend fun updateTranslation(id: String, translatedTr: String)

    @Query("DELETE FROM aggregated_comments WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM aggregated_comments")
    suspend fun deleteAll()
}

@Dao
interface SentimentSnapshotDao {
    @Query("SELECT * FROM sentiment_snapshots ORDER BY timestamp ASC")
    fun observeAllAsc(): Flow<List<SentimentSnapshotEntity>>

    @Query("SELECT * FROM sentiment_snapshots ORDER BY timestamp DESC LIMIT 1")
    fun observeLatest(): Flow<SentimentSnapshotEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(snapshot: SentimentSnapshotEntity)

    @Query("SELECT COUNT(*) FROM sentiment_snapshots")
    suspend fun countAll(): Int

    @Query("DELETE FROM sentiment_snapshots")
    suspend fun deleteAll()
}
