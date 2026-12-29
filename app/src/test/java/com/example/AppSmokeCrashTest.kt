package com.example

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.MediaItemEntity
import com.example.data.local.YorumlarDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppSmokeCrashTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun navigateAllMainTabsAndInteractionsWithoutCrash() {
        val db = YorumlarDatabase.getInstance(composeRule.activity.applicationContext)
        runBlocking {
            db.mediaLibraryDao().upsert(
                MediaItemEntity(
                    id = "tt0903747",
                    title = "Breaking Bad",
                    originalTitle = "Breaking Bad",
                    mediaType = "TV",
                    year = "2008",
                    posterUrl = "https://example.com/bb.jpg",
                    imdbId = "tt0903747",
                    rating = 9.5,
                    genresCsv = "Drama,Crime",
                    summary = "A chemistry teacher turns to crime."
                )
            )
            db.commentDao().upsertAll(
                listOf(
                    AggregatedCommentEntity(
                        id = "c1",
                        mediaTitle = "Breaking Bad",
                        episodeLabel = "S01E01",
                        author = "viewer1",
                        content = "This is a long review about Breaking Bad and how amazing the pilot episode was with incredible acting, cinematography, pacing, and unforgettable writing from start to finish.",
                        sourceName = "IMDb Reviews",
                        sourceDomain = "imdb.com",
                        sourceGroup = "COMMUNITY",
                        commentUrl = "https://imdb.com/review/1",
                        commentTimestamp = System.currentTimeMillis(),
                        sentimentLabel = "POSITIVE",
                        sentimentScore = 0.9,
                        moodTag = "Sürükleyici",
                        hasSpoiler = false,
                        isFavorite = true
                    ),
                    AggregatedCommentEntity(
                        id = "c2",
                        mediaTitle = "Severance",
                        episodeLabel = "Genel",
                        author = "viewer2",
                        content = "Spoiler filled review about the season finale twist that shocked everyone watching.",
                        sourceName = "Reddit",
                        sourceDomain = "reddit.com",
                        sourceGroup = "COMMUNITY",
                        commentUrl = "https://reddit.com/r/severance/1",
                        commentTimestamp = System.currentTimeMillis() - 10000L,
                        sentimentLabel = "NEGATIVE",
                        sentimentScore = -0.4,
                        hasSpoiler = true
                    )
                )
            )
        }

        composeRule.waitForIdle()

        // Navigate to Discover and expand Decision Assistant + switch tabs
        composeRule.onNodeWithTag("nav_discover").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("decision_assistant_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("assistant_tab_compare").performClick()
        composeRule.waitForIdle()

        // Navigate to Library and switch through Media / Saved Comments / Stats
        composeRule.onNodeWithTag("nav_library").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_tab_saved_comments").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_tab_stats").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_tab_media").performClick()
        composeRule.waitForIdle()

        // Navigate to Game
        composeRule.onNodeWithTag("nav_game").performClick()
        composeRule.waitForIdle()

        // Navigate to Settings and switch Sites / General + toggle Light/Dark theme
        composeRule.onNodeWithTag("nav_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_tab_general").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("theme_chip_light"))
        composeRule.onNodeWithTag("theme_chip_light").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_chip_dark").performClick()
        composeRule.waitForIdle()

        // Back to Dashboard
        composeRule.onNodeWithTag("nav_dashboard").performClick()
        composeRule.waitForIdle()
    }
}
