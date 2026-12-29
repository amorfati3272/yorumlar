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

        fun defaultTargets(): List<ScrapingTargetEntity> = listOf(
            // === İZLEME SİTELERİ (17 kaynak — sahte dizipal.org/dizimore.com/sezonlukdizi7.com hariç) ===
            ScrapingTargetEntity(
                id = "yabancidizi",
                name = "YabancıDizi",
                activeDomain = "yabancidizi.news",
                candidateDomainsCsv = "yabancidizi.news,yabancidizi.io,yabancidizi.pro,yabancidizi.tv,yabancidizi.pw,yabancidizi.so",
                searchPathTemplate = "/arama?q={query}",
                categoriesCsv = "Dizi,Yabancı",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "hdfilmcehennemi",
                name = "HDFilmCehennemi",
                activeDomain = "www.hdfilmcehennemi.is",
                candidateDomainsCsv = "www.hdfilmcehennemi.is,hdfilmcehennemi.cx,hdfilmcehennemi.nl,hdfilmcehennemi.sh,hdfilmcehennemi.life,hdfilmcehennemi.de",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Film,Dizi",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "dizibox",
                name = "Dizibox",
                activeDomain = "dizibox.so",
                candidateDomainsCsv = "dizibox.so,dizibox.tv,dizibox.de,dizibox.pw,dizibox.plus",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Dizi,Yabancı",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "dizilla",
                name = "Dizilla",
                activeDomain = "dizilla.club",
                candidateDomainsCsv = "dizilla.club,dizilla.nl,dizilla.gg,dizilla.org,dizilla.pe",
                searchPathTemplate = "/arama?q={query}",
                categoriesCsv = "Dizi,Yabancı",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "sezonlukdizi",
                name = "SezonlukDizi",
                activeDomain = "sezonlukdizi.cc",
                candidateDomainsCsv = "sezonlukdizi.cc,sezonlukdizi.vip",
                searchPathTemplate = "/diziler.asp?adi={query}",
                categoriesCsv = "Dizi,Yabancı",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "filmmodu",
                name = "FilmModu",
                activeDomain = "filmmodu.nl",
                candidateDomainsCsv = "filmmodu.nl,filmmodu.org",
                searchPathTemplate = "/film-ara?term={query}",
                categoriesCsv = "Film",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "sinefy",
                name = "Sinefy",
                activeDomain = "sinefy.com",
                candidateDomainsCsv = "sinefy.com,sinefy.net,sinefy.tv",
                searchPathTemplate = "/search?q={query}",
                categoriesCsv = "Film,Dizi",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "diziwatch",
                name = "Diziwatch",
                activeDomain = "diziwatch.net",
                candidateDomainsCsv = "diziwatch.net,diziwatch.tv,diziwatch.org",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Dizi,Yabancı",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "dizigom",
                name = "Dizigom",
                activeDomain = "dizigom1.com",
                candidateDomainsCsv = "dizigom1.com,dizigom.tv,dizigom.org,dizigom.co",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Dizi,Yabancı",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "fullhdfilmizlesene",
                name = "FullHDFilmİzlesene",
                activeDomain = "www.fullhdfilmizlesene.de",
                candidateDomainsCsv = "www.fullhdfilmizlesene.de,www.fullhdfilmizlesene.pw,www.fullhdfilmizlesene.so",
                searchPathTemplate = "/arama/{query}",
                categoriesCsv = "Film",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "webteizle",
                name = "Webteizle",
                activeDomain = "webteizle.info",
                candidateDomainsCsv = "webteizle.info,webteizle.xyz,webteizle.org",
                searchPathTemplate = "/arama?q={query}",
                categoriesCsv = "Film",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "jetfilmizle",
                name = "JetFilmİzle",
                activeDomain = "jetfilmizle.de",
                candidateDomainsCsv = "jetfilmizle.de,jetfilmizle.cx,jetfilmizle.net",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Film",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "dizipub",
                name = "DiziPUB",
                activeDomain = "dizipub.plus",
                candidateDomainsCsv = "dizipub.plus,dizipub.org,dizipub.tv",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Dizi,Yabancı",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "yabancidizibox",
                name = "YabancıDiziBox",
                activeDomain = "yabancidizibox.com",
                candidateDomainsCsv = "yabancidizibox.com,yabancidizibox.tv,yabancidizibox.org",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Dizi,Yabancı",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "filmkovasi",
                name = "FilmKovası",
                activeDomain = "filmkovasi.org",
                candidateDomainsCsv = "filmkovasi.org,filmkovasi.tv,filmkovasi.net",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Film",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "hdfilmizle",
                name = "HDFilmİzle",
                activeDomain = "hdfilmizle.to",
                candidateDomainsCsv = "hdfilmizle.to,hdfilmizle.life,hdfilmizle.pro",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Film,Dizi",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "justwatch",
                name = "JustWatch Türkiye",
                activeDomain = "www.justwatch.com",
                candidateDomainsCsv = "www.justwatch.com",
                searchPathTemplate = "/tr/arama?q={query}",
                categoriesCsv = "Global,Film,Dizi",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "diziyou",
                name = "DiziYOU",
                activeDomain = "www.diziyou.co",
                candidateDomainsCsv = "www.diziyou.co,diziyou.tv,diziyou.org",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Dizi,Yabancı",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "roketdizi",
                name = "RoketDizi",
                activeDomain = "roketdizi.live",
                candidateDomainsCsv = "roketdizi.live,roketdizi.net,roketdizi.tv",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Dizi,Yabancı",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "dizigong",
                name = "Dizigong",
                activeDomain = "dizigong.org",
                candidateDomainsCsv = "dizigong.org,dizigong.com",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Dizi,Yabancı",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "dizifun",
                name = "DiziFun",
                activeDomain = "dizifun.com",
                candidateDomainsCsv = "dizifun.com,dizifun.net",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Dizi,Yabancı",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "dizikorea",
                name = "DiziKorea",
                activeDomain = "dizikorea.com",
                candidateDomainsCsv = "dizikorea.com,dizikorea.net,dizikorea.org",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Dizi,Asya",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "asyafanatikleri",
                name = "AsyaFanatikleri",
                activeDomain = "asyafanatikleri.com",
                candidateDomainsCsv = "asyafanatikleri.com,asyafanatikleri.net",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Dizi,Film,Asya",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "hdfilmgecesi",
                name = "HDFilmGecesi",
                activeDomain = "hdfilmgecesi.org",
                candidateDomainsCsv = "hdfilmgecesi.org,hdfilmgecesi.net",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Film",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "sinemaizle",
                name = "Sinemaİzle",
                activeDomain = "sinemaizle.org",
                candidateDomainsCsv = "sinemaizle.org,sinemaizle.net",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Film",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "filmizlesene",
                name = "Filmİzlesene",
                activeDomain = "www.filmizlesene.com.tr",
                candidateDomainsCsv = "www.filmizlesene.com.tr,filmizlesene.com.tr",
                searchPathTemplate = "/arama?q={query}",
                categoriesCsv = "Film",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "bicaps",
                name = "Bicaps",
                activeDomain = "bicaps.net",
                candidateDomainsCsv = "bicaps.net,bicaps.org",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Film",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "720pizle",
                name = "720pİzle",
                activeDomain = "720pizle.org",
                candidateDomainsCsv = "720pizle.org,720pizle.vip,720pizle.co",
                searchPathTemplate = "/arama?q={query}",
                categoriesCsv = "Film",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "sinewix",
                name = "Sinewix",
                activeDomain = "sinewix.com",
                candidateDomainsCsv = "sinewix.com,sinewix.net",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Film,Dizi",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "setfilmizle",
                name = "SetFilmİzle",
                activeDomain = "setfilmizle.de",
                candidateDomainsCsv = "setfilmizle.de,setfilmizle.net,setfilmizle.org",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Film,Dizi",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "selcukflix",
                name = "SelçukFlix",
                activeDomain = "selcukflix.com",
                candidateDomainsCsv = "selcukflix.com,selcukflix.net",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Film,Dizi",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "dizimag",
                name = "DiziMag",
                activeDomain = "dizimag.co",
                candidateDomainsCsv = "dizimag.co,dizimag.tv",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Dizi,Yabancı",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),

            // === TOPLULUK & İNCELEME PLATFORMLARI (30 Türkçe + Global kaynak) ===
            ScrapingTargetEntity(
                id = "reddit",
                name = "Reddit",
                activeDomain = "www.reddit.com",
                candidateDomainsCsv = "www.reddit.com,old.reddit.com",
                searchPathTemplate = "/search.json?q={query}&sort=relevance&limit=8",
                categoriesCsv = "Global,Topluluk,Tartışma",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "ACTIVE",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "imdb",
                name = "IMDb Reviews",
                activeDomain = "www.imdb.com",
                candidateDomainsCsv = "www.imdb.com,m.imdb.com",
                searchPathTemplate = "/find/?q={query}",
                categoriesCsv = "Global,Film,Dizi,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "ACTIVE",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "letterboxd",
                name = "Letterboxd",
                activeDomain = "letterboxd.com",
                candidateDomainsCsv = "letterboxd.com",
                searchPathTemplate = "/search/{query}/",
                categoriesCsv = "Global,Film,Topluluk,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "trakt",
                name = "Trakt.tv",
                activeDomain = "trakt.tv",
                candidateDomainsCsv = "trakt.tv,api.trakt.tv",
                searchPathTemplate = "/search?query={query}",
                categoriesCsv = "Global,Dizi,Film,Topluluk",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "ACTIVE",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "tmdb",
                name = "TMDB Community",
                activeDomain = "www.themoviedb.org",
                candidateDomainsCsv = "www.themoviedb.org",
                searchPathTemplate = "/search?query={query}",
                categoriesCsv = "Global,Film,Dizi,Topluluk",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "ACTIVE",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "beyazperde",
                name = "Beyazperde",
                activeDomain = "www.beyazperde.com",
                candidateDomainsCsv = "www.beyazperde.com",
                searchPathTemplate = "/aramalar/?q={query}",
                categoriesCsv = "Film,Dizi,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "ACTIVE",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "sinemalar",
                name = "Sinemalar.com",
                activeDomain = "www.sinemalar.com",
                candidateDomainsCsv = "www.sinemalar.com",
                searchPathTemplate = "/arama?q={query}",
                categoriesCsv = "Film,Dizi,Topluluk",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "ACTIVE",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "sinematurk",
                name = "SinemaTürk",
                activeDomain = "www.sinematurk.com",
                candidateDomainsCsv = "www.sinematurk.com",
                searchPathTemplate = "/arama/?q={query}",
                categoriesCsv = "Film,Dizi,Topluluk",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "eksisozluk",
                name = "Ekşi Sözlük",
                activeDomain = "eksisozluk.com",
                candidateDomainsCsv = "eksisozluk.com",
                searchPathTemplate = "/?q={query}",
                categoriesCsv = "Topluluk,Tartışma",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "boxofficeturkiye",
                name = "Box Office Türkiye",
                activeDomain = "boxofficeturkiye.com",
                candidateDomainsCsv = "boxofficeturkiye.com",
                searchPathTemplate = "/arama?q={query}",
                categoriesCsv = "Film,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "filmloverss",
                name = "Filmloverss",
                activeDomain = "filmloverss.com",
                candidateDomainsCsv = "filmloverss.com",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Film,Dizi,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "kayiprihtim",
                name = "Kayıp Rıhtım",
                activeDomain = "kayiprihtim.com",
                candidateDomainsCsv = "kayiprihtim.com",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Dizi,Film,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "22dakika",
                name = "22 Dakika",
                activeDomain = "22dakika.org",
                candidateDomainsCsv = "22dakika.org",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Dizi,Topluluk,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "raninitv",
                name = "Ranini.tv",
                activeDomain = "ranini.tv",
                candidateDomainsCsv = "ranini.tv",
                searchPathTemplate = "/arama?q={query}",
                categoriesCsv = "Dizi,Film,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "altyazi",
                name = "Altyazı Sinema",
                activeDomain = "altyazi.net",
                candidateDomainsCsv = "altyazi.net",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Film,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "episodedergi",
                name = "Episode Dergi",
                activeDomain = "episodedergi.com",
                candidateDomainsCsv = "episodedergi.com",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Dizi,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "mubi",
                name = "MUBI",
                activeDomain = "mubi.com",
                candidateDomainsCsv = "mubi.com",
                searchPathTemplate = "/en/search/films?query={query}",
                categoriesCsv = "Global,Film,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "moviechat",
                name = "MovieChat",
                activeDomain = "moviechat.org",
                candidateDomainsCsv = "moviechat.org",
                searchPathTemplate = "/search?q={query}",
                categoriesCsv = "Global,Film,Dizi,Tartışma",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "filmaffinity",
                name = "FilmAffinity",
                activeDomain = "www.filmaffinity.com",
                candidateDomainsCsv = "www.filmaffinity.com",
                searchPathTemplate = "/en/search.php?stext={query}",
                categoriesCsv = "Global,Film,Dizi,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "rottentomatoes",
                name = "Rotten Tomatoes",
                activeDomain = "www.rottentomatoes.com",
                candidateDomainsCsv = "www.rottentomatoes.com",
                searchPathTemplate = "/search?search={query}",
                categoriesCsv = "Global,Film,Dizi,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "metacritic",
                name = "Metacritic",
                activeDomain = "www.metacritic.com",
                candidateDomainsCsv = "www.metacritic.com",
                searchPathTemplate = "/search/{query}/",
                categoriesCsv = "Global,Film,Dizi,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "rogerebert",
                name = "RogerEbert.com",
                activeDomain = "www.rogerebert.com",
                candidateDomainsCsv = "www.rogerebert.com",
                searchPathTemplate = "/reviews?query={query}",
                categoriesCsv = "Global,Film,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "avclub",
                name = "The A.V. Club",
                activeDomain = "www.avclub.com",
                candidateDomainsCsv = "www.avclub.com",
                searchPathTemplate = "/search?q={query}",
                categoriesCsv = "Global,Dizi,Film,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "tvmaze_community",
                name = "TVMaze",
                activeDomain = "www.tvmaze.com",
                candidateDomainsCsv = "www.tvmaze.com",
                searchPathTemplate = "/search?q={query}",
                categoriesCsv = "Global,Dizi,Topluluk",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true
            ),
            ScrapingTargetEntity(
                id = "serializd",
                name = "Serializd",
                activeDomain = "www.serializd.com",
                candidateDomainsCsv = "www.serializd.com",
                searchPathTemplate = "/search?q={query}",
                categoriesCsv = "Global,Dizi,Topluluk",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "tvtime",
                name = "TV Time",
                activeDomain = "www.tvtime.com",
                candidateDomainsCsv = "www.tvtime.com",
                searchPathTemplate = "/en/search?q={query}",
                categoriesCsv = "Global,Dizi,Topluluk",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "simkl",
                name = "Simkl",
                activeDomain = "simkl.com",
                candidateDomainsCsv = "simkl.com",
                searchPathTemplate = "/search/?type=tv&q={query}",
                categoriesCsv = "Global,Dizi,Film",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "ign",
                name = "IGN Reviews",
                activeDomain = "www.ign.com",
                candidateDomainsCsv = "www.ign.com",
                searchPathTemplate = "/search?q={query}",
                categoriesCsv = "Global,Dizi,Film,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "criticker",
                name = "Criticker",
                activeDomain = "www.criticker.com",
                candidateDomainsCsv = "www.criticker.com",
                searchPathTemplate = "/search/?q={query}",
                categoriesCsv = "Global,Film,Dizi,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "mydramalist",
                name = "MyDramaList",
                activeDomain = "mydramalist.com",
                candidateDomainsCsv = "mydramalist.com",
                searchPathTemplate = "/search?q={query}",
                categoriesCsv = "Global,Dizi,Topluluk",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "CLOUDFLARE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "collider",
                name = "Collider",
                activeDomain = "collider.com",
                candidateDomainsCsv = "collider.com",
                searchPathTemplate = "/search/?q={query}",
                categoriesCsv = "Global,Film,Dizi,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "screenrant",
                name = "Screen Rant",
                activeDomain = "screenrant.com",
                candidateDomainsCsv = "screenrant.com",
                searchPathTemplate = "/search/?q={query}",
                categoriesCsv = "Global,Film,Dizi,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "indiewire",
                name = "IndieWire",
                activeDomain = "www.indiewire.com",
                candidateDomainsCsv = "www.indiewire.com",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Global,Film,Dizi,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "variety",
                name = "Variety",
                activeDomain = "variety.com",
                candidateDomainsCsv = "variety.com",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Global,Film,Dizi,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "hollywoodreporter",
                name = "The Hollywood Reporter",
                activeDomain = "www.hollywoodreporter.com",
                candidateDomainsCsv = "www.hollywoodreporter.com",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Global,Film,Dizi,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "empireonline",
                name = "Empire Online",
                activeDomain = "www.empireonline.com",
                candidateDomainsCsv = "www.empireonline.com",
                searchPathTemplate = "/search/?q={query}",
                categoriesCsv = "Global,Film,Dizi,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "vulture",
                name = "Vulture",
                activeDomain = "www.vulture.com",
                candidateDomainsCsv = "www.vulture.com",
                searchPathTemplate = "/search.html?q={query}",
                categoriesCsv = "Global,Dizi,Film,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "decider",
                name = "Decider",
                activeDomain = "decider.com",
                candidateDomainsCsv = "decider.com",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Global,Dizi,Film,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "denofgeek",
                name = "Den of Geek",
                activeDomain = "www.denofgeek.com",
                candidateDomainsCsv = "www.denofgeek.com",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Global,Dizi,Film,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "tvline",
                name = "TVLine",
                activeDomain = "tvline.com",
                candidateDomainsCsv = "tvline.com",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Global,Dizi,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "tvguide",
                name = "TV Guide",
                activeDomain = "www.tvguide.com",
                candidateDomainsCsv = "www.tvguide.com",
                searchPathTemplate = "/search/?keyword={query}",
                categoriesCsv = "Global,Dizi,Film",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "flickeringmyth",
                name = "Flickering Myth",
                activeDomain = "www.flickeringmyth.com",
                candidateDomainsCsv = "www.flickeringmyth.com",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Global,Film,Dizi,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "tasteio",
                name = "Taste.io",
                activeDomain = "www.taste.io",
                candidateDomainsCsv = "www.taste.io",
                searchPathTemplate = "/search?q={query}",
                categoriesCsv = "Global,Film,Topluluk",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "bluraycom",
                name = "Blu-ray.com",
                activeDomain = "www.blu-ray.com",
                candidateDomainsCsv = "www.blu-ray.com",
                searchPathTemplate = "/search/?quicksearch=1&quicksearch_keyword={query}",
                categoriesCsv = "Global,Film,Topluluk,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "senscritique",
                name = "SensCritique",
                activeDomain = "www.senscritique.com",
                candidateDomainsCsv = "www.senscritique.com",
                searchPathTemplate = "/search?q={query}",
                categoriesCsv = "Global,Film,Dizi,Topluluk",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "allocine",
                name = "AlloCiné",
                activeDomain = "www.allocine.fr",
                candidateDomainsCsv = "www.allocine.fr",
                searchPathTemplate = "/rechercher/?q={query}",
                categoriesCsv = "Global,Film,Dizi,Topluluk",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "filmstarts",
                name = "Filmstarts",
                activeDomain = "www.filmstarts.de",
                candidateDomainsCsv = "www.filmstarts.de",
                searchPathTemplate = "/suche/?q={query}",
                categoriesCsv = "Global,Film,Dizi,Eleştiri",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            ),
            ScrapingTargetEntity(
                id = "moviepilot",
                name = "Moviepilot",
                activeDomain = "www.moviepilot.de",
                candidateDomainsCsv = "www.moviepilot.de",
                searchPathTemplate = "/suche?q={query}",
                categoriesCsv = "Global,Film,Dizi,Topluluk",
                sourceGroup = SourceGroups.COMMUNITY,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = false
            )
        )
    }
}
