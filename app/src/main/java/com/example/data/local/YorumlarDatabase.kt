package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ScrapingTargetEntity::class,
        MediaItemEntity::class,
        AggregatedCommentEntity::class,
        SentimentSnapshotEntity::class
    ],
    version = 1,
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

        fun getInstance(context: Context): YorumlarDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    YorumlarDatabase::class.java,
                    "yorumlar_db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        fun defaultTargets(): List<ScrapingTargetEntity> = listOf(
            ScrapingTargetEntity(
                id = "yabancidizi",
                name = "YabancıDizi",
                activeDomain = "yabancidizi.news",
                candidateDomainsCsv = "yabancidizi.news,yabancidizi.io,yabancidizi.pro,yabancidizi.tv,yabancidizi.pw",
                searchPathTemplate = "/arama?q={query}",
                categoriesCsv = "Dizi,Yabancı",
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "hdfilmcehennemi",
                name = "HDFilmCehennemi",
                activeDomain = "hdfilmcehennemi.cx",
                candidateDomainsCsv = "hdfilmcehennemi.cx,hdfilmcehennemi.com,hdfilmcehennemi.nl,hdfilmcehennemi.sh,hdfilmcehennemi.life",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Film,Dizi",
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "dizibox",
                name = "Dizibox",
                activeDomain = "dizibox.so",
                candidateDomainsCsv = "dizibox.so,dizibox.tv,dizibox.de,dizibox.pw",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Dizi,Yabancı",
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "dizilla",
                name = "Dizilla",
                activeDomain = "dizilla.club",
                candidateDomainsCsv = "dizilla.club,dizilla.nl,dizilla.gg,dizilla.org",
                searchPathTemplate = "/arama?q={query}",
                categoriesCsv = "Dizi,Yabancı",
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "filmmodu",
                name = "FilmModu",
                activeDomain = "filmmodu17.com",
                candidateDomainsCsv = "filmmodu17.com,filmmodu18.com,filmmodu.nl,filmmodu.org",
                searchPathTemplate = "/film-ara?term={query}",
                categoriesCsv = "Film",
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "sinefy",
                name = "Sinefy",
                activeDomain = "sinefy.com",
                candidateDomainsCsv = "sinefy.com,sinefy1.com,sinefy.net",
                searchPathTemplate = "/search?q={query}",
                categoriesCsv = "Film,Dizi",
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "beyazperde",
                name = "Beyazperde",
                activeDomain = "www.beyazperde.com",
                candidateDomainsCsv = "www.beyazperde.com",
                searchPathTemplate = "/aramalar/?q={query}",
                categoriesCsv = "Film,Dizi,Eleştiri",
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "trakt",
                name = "Trakt.tv",
                activeDomain = "trakt.tv",
                candidateDomainsCsv = "trakt.tv,api.trakt.tv",
                searchPathTemplate = "/search?query={query}",
                categoriesCsv = "Global,Dizi,Film",
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            )
        )
    }
}
