package com.example

import com.example.data.cloud.SiteCommentReader
import com.example.data.cloud.SiteCommentRecord
import com.example.data.cloud.SiteSchemaIds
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
}
