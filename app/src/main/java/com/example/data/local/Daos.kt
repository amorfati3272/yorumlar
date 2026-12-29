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

    @Query("DELETE FROM scraping_targets WHERE id = :id")
    suspend fun deleteById(id: String)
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

    @Query("SELECT COUNT(*) FROM aggregated_comments")
    suspend fun countAll(): Int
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
}
