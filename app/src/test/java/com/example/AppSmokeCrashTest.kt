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
            db.mediaLibraryDao().upsert(
                MediaItemEntity(
                    id = "tt1375666",
                    title = "Inception",
                    originalTitle = "Inception",
                    mediaType = "MOVIE",
                    year = "2010",
                    posterUrl = "https://example.com/inc.jpg",
                    imdbId = "tt1375666",
                    rating = 8.8,
                    genresCsv = "Sci-Fi,Action",
                    summary = "A thief enters dreams to plant an idea."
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

        // App starts on Discover (swapped with Feed), has no Settings shortcut, and search starts collapsed behind top button
        composeRule.onNodeWithTag("discover_catalogs_settings_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("discover_search_toggle_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("discover_search_input").assertExists()
        composeRule.onNodeWithTag("discover_search_toggle_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("decision_assistant_toggle").performClick()
        composeRule.waitForIdle()

        // Navigate to Feed (now 2nd tab) and verify Featured -> For You -> Random modes
        composeRule.onNodeWithTag("nav_dashboard").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("feed_mode_HIGHLIGHTS").assertExists()
        composeRule.onNodeWithTag("feed_mode_FOR_YOU").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("feed_mode_DISCOVER").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("feed_mode_HIGHLIGHTS").performClick()
        composeRule.waitForIdle()

        // Navigate to Library, switch tabs, and test 2-option Add Menu -> Compare Dock
        composeRule.onNodeWithTag("nav_library").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_tab_saved_comments").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_tab_stats").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_tab_media").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_media_grid")
            .performScrollToNode(hasTestTag("media_card_tt0903747"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("media_card_menu_tt0903747").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_menu_toggle_compare").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("compare_dock_clear_btn").performClick()
        composeRule.waitForIdle()

        // Test Library search toggle button and open both TV show and Movie detail screens with hero banners
        composeRule.onNodeWithTag("library_search_toggle_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_metadata_search_input").assertExists()
        composeRule.onNodeWithTag("library_search_toggle_btn").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("media_card_tt0903747").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("series_back_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("library_media_grid")
            .performScrollToNode(hasTestTag("media_card_tt1375666"))
        composeRule.onNodeWithTag("media_card_tt1375666").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("series_back_button").performClick()
        composeRule.waitForIdle()

        // Navigate to Game Hub, open each game tile, then navigate back to Hub
        composeRule.onNodeWithTag("nav_game").performClick()
        composeRule.waitForIdle()
        listOf(
            "game_hub_tile_HIGHER_LOWER",
            "game_hub_tile_DAILY_FIVE",
            "game_hub_tile_YEAR_DUEL",
            "game_hub_tile_CLUE_LADDER",
            "game_hub_tile_RATING_GUESSER"
        ).forEach { tileTag ->
            composeRule.onNodeWithTag("game_screen_list")
                .performScrollToNode(hasTestTag(tileTag))
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(tileTag).performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("game_back_to_hub_btn").performClick()
            composeRule.waitForIdle()
        }

        // Navigate to Settings: verify no "All" scraper chip (only Sites & Community), Verification Tasks card moved to General tab & Cinemeta is default active catalog
        composeRule.onNodeWithTag("nav_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("source_group_chip_ALL").assertDoesNotExist()
        composeRule.onNodeWithTag("source_group_chip_STREAMING").assertExists()
        composeRule.onNodeWithTag("source_group_chip_COMMUNITY").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_verification_tasks_card").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_tab_general").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_verification_tasks_card").assertExists()
        composeRule.onNodeWithTag("settings_start_verification_tasks_btn").assertExists()
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_active_catalogs_header"))
        composeRule.onNodeWithTag("settings_active_catalogs_header").assertExists()
        composeRule.onNodeWithTag("active_catalog_chip_cinemeta_top_series").assertExists()
        composeRule.onNodeWithTag("active_catalog_chip_cinemeta_top_movies").assertExists()
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("theme_chip_light"))
        composeRule.onNodeWithTag("theme_chip_light").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_chip_dark").performClick()
        composeRule.waitForIdle()

        // Verify community scraper defaults: only trakt & letterboxd enabled
        runBlocking {
            val communityTargets = db.scrapingTargetDao().getAllOnce()
                .filter { it.sourceGroup == "COMMUNITY" }
            val enabledCommunityIds = communityTargets.filter { it.isEnabled }.map { it.id }.toSet()
            assert(enabledCommunityIds == setOf("trakt", "letterboxd")) {
                "Expected only trakt & letterboxd enabled in COMMUNITY, got: $enabledCommunityIds"
            }
        }

        // Back to Discover
        composeRule.onNodeWithTag("nav_discover").performClick()
        composeRule.waitForIdle()
    }
}
