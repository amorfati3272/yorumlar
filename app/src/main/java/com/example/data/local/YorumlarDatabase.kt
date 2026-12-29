package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ScrapingTargetEntity::class,
        MediaItemEntity::class,
        AggregatedCommentEntity::class,
        SentimentSnapshotEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class YorumlarDatabase : RoomDatabase() {
    abstract fun scrapingTargetDao(): ScrapingTargetDao
    abstract fun mediaLibraryDao(): MediaLibraryDao
    abstract fun commentDao(): CommentDao
    abstract fun sentimentSnapshotDao(): SentimentSnapshotDao

    companion object {
        @Volatile
        private var INSTANCE: YorumlarDatabase? = null

        // Explicitly remove scam/clone domains flagged by user
        val removedScamTargetIds: List<String> = listOf(
            "dizipal",
            "dizimore",
            "turkanime",
            "myanimelist",
            "anilist"
        )

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE aggregated_comments ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE aggregated_comments ADD COLUMN isSeenInFeed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE aggregated_comments ADD COLUMN translatedContentTr TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): YorumlarDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    YorumlarDatabase::class.java,
                    "yorumlar_db"
                )
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        fun defaultTargets(): List<ScrapingTargetEntity> =
            defaultStreamingTargets() + defaultCommunityTargets() + defaultGlobalCommunityTargets()
    }
}
