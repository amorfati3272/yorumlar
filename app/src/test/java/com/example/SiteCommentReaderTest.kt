package com.example

import com.example.data.cloud.SharedCommentSnapshotEnvelope
import com.example.data.cloud.SiteCommentReader
import com.example.data.cloud.SiteCommentRecord
import com.example.data.cloud.SiteSchemaIds
import com.example.data.cloud.toSharedSnapshotItem
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.SourceGroups
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SiteCommentReaderTest {

    @Test
    fun readsTraktVipLikesRepliesAndRating() {
        val parsed = SiteCommentReader.read(
            SiteCommentRecord(
                id = "trakt_123",
                siteId = "trakt",
                sourceName = "Trakt.tv",
                sourceDomain = "trakt.tv",
                mediaTitle = "Severance",
                bodyText = "Incredible finale!",
                rawUsername = "cinephile",
                rawDateText = "2025-03-21T12:00:00Z",
                commentTimestampMs = 1742558400000L,
                likesCount = 12L,
                repliesCount = 4L,
                userRating = 9.0,
                siteSpecificFields = mapOf(
                    "username" to "cinephile",
                    "likes" to "19",
                    "replies" to "6",
                    "isVip" to "true",
                    "review" to "true"
                )
            )
        )
        assertEquals("trakt", parsed.siteId)
        assertEquals("cinephile ★", parsed.username)
        assertEquals(19L, parsed.likesCount)
        assertEquals(6L, parsed.repliesCount)
        assertEquals(9.0, parsed.normalizedRatingTen ?: 0.0, 0.01)
        assertEquals("9/10", parsed.rawRatingLabel)
        assertTrue(parsed.isVerifiedWatch)
        assertEquals("https://trakt.tv/users/cinephile", parsed.authorProfileUrl)
    }

    @Test
    fun readsLetterboxdHalfStarsAndRewatchBadge() {
        val parsed = SiteCommentReader.read(
            SiteCommentRecord(
                id = "lb_456",
                siteId = "letterboxd",
                sourceName = "Letterboxd",
                sourceDomain = "letterboxd.com",
                mediaTitle = "Dune: Part Two",
                bodyText = "Sound design shakes the theater.",
                rawUsername = "mert",
                likesCount = 44L,
                siteSpecificFields = mapOf(
                    "ratingText" to "★★★★½",
                    "rewatch" to "true",
                    "watchedDate" to "2025-02-10"
                )
            )
        )
        assertEquals("letterboxd", parsed.siteId)
        assertEquals(9.0, parsed.normalizedRatingTen ?: 0.0, 0.01)
        assertEquals("★★★★½", parsed.rawRatingLabel)
        assertTrue(parsed.isRewatch)
        assertEquals("2025-02-10", parsed.watchedDate)
        assertEquals(44L, parsed.likesCount)
    }

    @Test
    fun readsImdbHelpfulVotesHeadlineAndRating() {
        val parsed = SiteCommentReader.read(
            SiteCommentRecord(
                id = "imdb_789",
                siteId = "imdb",
                sourceName = "IMDb Reviews",
                sourceDomain = "imdb.com",
                mediaTitle = "Dark",
                bodyText = "Masterpiece of time travel — Every single season ties together.",
                rawUsername = "viewer99",
                userRating = 10.0,
                siteSpecificFields = mapOf(
                    "helpfulUp" to "230",
                    "helpfulDown" to "15",
                    "authorRating" to "10"
                )
            )
        )
        assertEquals("Masterpiece of time travel", parsed.reviewHeadline)
        assertEquals(230L, parsed.likesCount)
        assertEquals(15L, parsed.dislikesCount)
        assertEquals(245L, parsed.helpfulTotalCount)
        assertEquals("10/10", parsed.rawRatingLabel)
    }

    @Test
    fun readsRedditScoreAndSubredditFromRawFirestoreMap() {
        val parsed = SiteCommentReader.readRawMap(
            entryId = "rd_101",
            fallbackSiteId = "reddit",
            raw = mapOf(
                "sourceName" to "Reddit",
                "sourceDomain" to "reddit.com",
                "mediaTitle" to "Andor",
                "bodyText" to "Writing in episode 10 is peak television.",
                "rawUsername" to "u/cassian (r/television)",
                "likesCount" to 150, // Int coercion check
                "repliesCount" to 14L,
                "commentTimestampMs" to 1740000000000L,
                "siteSpecificFields" to mapOf("score" to "162")
            )
        )
        assertEquals("reddit", parsed.siteId)
        assertEquals("cassian", parsed.username)
        assertEquals("r/television", parsed.subredditOrCommunity)
        assertEquals(162L, parsed.likesCount)
        assertEquals(14L, parsed.repliesCount)
        assertEquals("https://www.reddit.com/user/cassian", parsed.authorProfileUrl)
    }

    @Test
    fun readsEksiFavoritesAndGeneratesEntryUrl() {
        val parsed = SiteCommentReader.read(
            SiteCommentRecord(
                id = "eksi_22",
                siteId = "eksisozluk",
                sourceName = "Ekşi Sözlük",
                sourceDomain = "eksisozluk.com",
                mediaTitle = "Gibi",
                bodyText = "Her bölüm ayrı bir absürt klasik.",
                rawUsername = "yazar12",
                siteSpecificFields = mapOf(
                    "entryId" to "164552001",
                    "favoriteCount" to "87"
                )
            )
        )
        assertEquals(87L, parsed.likesCount)
        assertEquals("tr", parsed.languageCode)
        assertEquals("https://eksisozluk.com/entry/164552001", parsed.commentUrl)
    }

    @Test
    fun readsMetacriticHundredPointScaleAndRoundTripsLocalEntity() {
        val entity = AggregatedCommentEntity(
            id = "mc_01",
            mediaTitle = "Shogun",
            episodeLabel = "Genel",
            author = "CriticOne",
            content = "Superb production values.",
            sourceName = "Metacritic",
            sourceDomain = "metacritic.com",
            sourceGroup = SourceGroups.COMMUNITY,
            commentUrl = "https://www.metacritic.com/tv/shogun/",
            commentTimestamp = 1738000000000L,
            siteId = "metacritic",
            rawDateText = "Jan 27, 2025",
            siteMetaJson = """{"score":"88"}"""
        )
        val parsed = SiteCommentReader.readLocal(entity)
        assertEquals(8.8, parsed.normalizedRatingTen ?: 0.0, 0.01)
        assertEquals("88/100", parsed.rawRatingLabel)
        assertEquals("Jan 27, 2025", parsed.rawDateText)

        val mediaKey = SiteSchemaIds.normalizeMediaKey("Şahsiyet", "tt7920978")
        assertEquals("tt7920978", mediaKey)
        assertEquals("sahsiyet", SiteSchemaIds.normalizeMediaKey("Şahsiyet", null))
        assertNotNull(parsed.toAggregatedCommentEntity())
    }

    @Test
    fun normalizesEpisodeKeysFingerprintsLanguageAndR2Snapshot() {
        assertEquals("all", SiteSchemaIds.normalizeEpisodeKey("Genel"))
        assertEquals("all", SiteSchemaIds.normalizeEpisodeKey(""))
        assertEquals("s01e02", SiteSchemaIds.normalizeEpisodeKey("S1 E2"))
        assertEquals("s01e03", SiteSchemaIds.normalizeEpisodeKey("1x03"))
        assertEquals("s02e04", SiteSchemaIds.normalizeEpisodeKey("2. Sezon 4. Bölüm"))
        assertEquals("s02", SiteSchemaIds.normalizeEpisodeKey("S02"))
        assertEquals("r/television", SiteSchemaIds.normalizeEpisodeKey("r/Television"))

        val fp1 = SiteSchemaIds.computeContentFingerprint(
            siteId = "yabancidizi",
            author = "Kaan",
            content = "Çok sürükleyici   bir dizi, finali efsaneydi!"
        )
        val fp2 = SiteSchemaIds.computeContentFingerprint(
            siteId = "yabancidizi",
            author = "kaan",
            content = "cok surukleyici bir dizi finali efsaneydi"
        )
        val fpOther = SiteSchemaIds.computeContentFingerprint(
            siteId = "sezonlukdizi",
            author = "Kaan",
            content = "Çok sürükleyici bir dizi, finali efsaneydi!"
        )
        assertEquals(fp1, fp2)
        assertTrue(fp1 != fpOther)

        assertEquals("tr", SiteSchemaIds.detectLanguageCode("Great show", null, "eksisozluk"))
        assertEquals("en", SiteSchemaIds.detectLanguageCode("Harika dizi", null, "rottentomatoes"))
        assertEquals("de", SiteSchemaIds.detectLanguageCode("Toller Film", "DE", "imdb"))

        val local = AggregatedCommentEntity(
            id = "id_legacy",
            mediaTitle = "Severance",
            episodeLabel = "2. Sezon 1. Bölüm",
            author = "Mert",
            content = "Inanılmaz bir başlangıç olmuş bu sezon!",
            sourceName = "Ekşi Sözlük",
            sourceDomain = "eksisozluk.com",
            sourceGroup = SourceGroups.COMMUNITY,
            commentUrl = "https://eksisozluk.com/entry/123",
            commentTimestamp = 1_740_000_000_000L,
            siteId = "eksisozluk",
            isFavorite = true,
            isSeenInFeed = true,
            translatedContentTr = "Local TR cache"
        )
        val item = local.toSharedSnapshotItem()
        val envelope = SharedCommentSnapshotEnvelope(
            mediaKey = "tt11280740",
            imdbId = "tt11280740",
            updatedAtMs = 1_740_000_000_000L,
            comments = listOf(item)
        )
        val json = envelope.toJsonString()
        assertTrue(json.contains(""""schemaVersion":1"""))
        assertTrue(json.contains(""""epKey":"s02e01""""))
        assertTrue(json.contains(""""lang":"tr""""))
        assertTrue(!json.contains("isFavorite"))
        assertTrue(!json.contains("translatedContentTr"))

        val restored = item.toLocalEntity()
        assertEquals("s02e01", restored.episodeKey)
        assertEquals("tr", restored.languageCode)
        assertEquals(fp1.length, restored.fingerprint.length)
        assertEquals(false, restored.isFavorite)
        assertEquals("", restored.translatedContentTr)
    }
}
