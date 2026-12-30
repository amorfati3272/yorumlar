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
    version = 5,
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

        // Explicitly remove scam/clone/shut-down/non-comment targets
        val removedScamTargetIds: List<String> = listOf(
            "dizipal",
            "dizimore",
            "turkanime",
            "myanimelist",
            "anilist",
            "diziwatch",
            "dizigong",
            "justwatch",
            "sinewix",
            "filmizlesene",
            "sinemaizle",
            "filmkovasi"
        )

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE aggregated_comments ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE aggregated_comments ADD COLUMN isSeenInFeed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE aggregated_comments ADD COLUMN translatedContentTr TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE aggregated_comments ADD COLUMN siteId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE aggregated_comments ADD COLUMN rawDateText TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE aggregated_comments ADD COLUMN likesCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE aggregated_comments ADD COLUMN repliesCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE aggregated_comments ADD COLUMN userRating REAL")
                db.execSQL("ALTER TABLE aggregated_comments ADD COLUMN siteMetaJson TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE aggregated_comments ADD COLUMN episodeKey TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE aggregated_comments ADD COLUMN fingerprint TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE aggregated_comments ADD COLUMN languageCode TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): YorumlarDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    YorumlarDatabase::class.java,
                    "yorumlar_db"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        fun defaultTargets(): List<ScrapingTargetEntity> =
            defaultStreamingTargets() + defaultCommunityTargets() + defaultGlobalCommunityTargets()
    }
}
