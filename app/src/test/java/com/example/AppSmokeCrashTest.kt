package com.example

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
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

        // App starts on Discover (swapped with Feed), shows 1-time header hint pill until cycled, has no Settings shortcut, and search starts collapsed behind top button
        composeRule.onNodeWithTag("discover_catalogs_settings_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("discover_refresh_button").assertDoesNotExist()
        composeRule.onNodeWithTag("header_cycle_hint_pill").assertExists()
        composeRule.onNodeWithTag("discover_scope_cycle_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("header_cycle_hint_pill").assertDoesNotExist()
        composeRule.onNodeWithTag("discover_scope_cycle_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("discover_scope_cycle_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("discover_search_toggle_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("discover_search_input").assertExists()
        composeRule.onNodeWithTag("discover_search_toggle_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("discover_filter_NUVIO").assertDoesNotExist()
        composeRule.onNodeWithTag("discover_filter_TRAKT").assertDoesNotExist()
        composeRule.onNodeWithTag("discover_list")
            .performScrollToNode(hasTestTag("discover_filter_Drama"))
        composeRule.onNodeWithTag("discover_filter_Drama").assertExists()
        composeRule.onNodeWithTag("discover_filter_Drama").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("discover_filter_Drama").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("discover_list")
            .performScrollToNode(hasTestTag("decision_assistant_toggle"))
        composeRule.onNodeWithTag("decision_assistant_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("discover_list")
            .performScrollToNode(hasTestTag("mood_filters_row"))
        composeRule.onNodeWithTag("mood_format_MOVIE").performClick()
        composeRule.onNodeWithTag("mood_filters_row")
            .performScrollToNode(hasTestTag("mood_exclude_library_chip"))
        composeRule.onNodeWithTag("mood_exclude_library_chip").performClick()
        composeRule.onNodeWithTag("discover_list")
            .performScrollToNode(hasTestTag("mood_surprise_btn"))
        composeRule.onNodeWithTag("mood_custom_query_input").assertExists()
        composeRule.onNodeWithTag("mood_surprise_btn").assertExists()
        composeRule.waitForIdle()

        // Navigate to Feed (now 2nd tab), cycle modes, and test new Comments Search & Sort chips
        composeRule.onNodeWithTag("nav_dashboard").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_mode_cycle_btn").assertExists()
        composeRule.onNodeWithTag("dashboard_random_feed_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard_search_toggle_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_search_input").assertExists()
        composeRule.onNodeWithTag("dashboard_search_toggle_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_list")
            .performScrollToNode(hasTestTag("dashboard_sort_DETAILED"))
        composeRule.onNodeWithTag("dashboard_sort_DETAILED").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_sort_SENTIMENT").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_sort_NEWEST").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_mode_cycle_btn"))
        composeRule.onNodeWithTag("dashboard_mode_cycle_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_mode_cycle_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_mode_cycle_btn").performClick()
        composeRule.waitForIdle()

        // Navigate to Library, cycle sections via header title (no duplicate segmented bar), and test 2-option Add Menu -> Compare Dock
        composeRule.onNodeWithTag("nav_library").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_tab_media").assertDoesNotExist()
        composeRule.onNodeWithTag("library_title_cycle_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_title_cycle_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_title_cycle_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_media_grid")
            .performScrollToNode(hasTestTag("media_card_tt0903747"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("media_card_tt0903747").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_compare_select_bar").assertExists()
        composeRule.onNodeWithTag("library_compare_select_done_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_compare_select_bar").assertDoesNotExist()
        composeRule.onNodeWithTag("compare_dock_clear_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("media_card_menu_tt0903747").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_menu_toggle_compare").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("compare_dock_clear_btn").performClick()
        composeRule.waitForIdle()

        // Test Library search toggle button and open both TV show and Movie detail screens with hero banners + consensus card
        composeRule.onNodeWithTag("library_search_toggle_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_metadata_search_input").assertExists()
        composeRule.onNodeWithTag("library_search_toggle_btn").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("media_card_tt0903747").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("series_overview_list")
            .performScrollToNode(hasTestTag("series_tab_comments"))
        composeRule.onNodeWithTag("series_tab_comments").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("series_overview_list")
            .performScrollToNode(hasTestTag("series_consensus_card"))
        composeRule.onNodeWithTag("series_consensus_card").assertExists()
        composeRule.onNodeWithTag("series_consensus_tldr_btn").assertExists()
        composeRule.onNodeWithTag("series_overview_list").performScrollToIndex(0)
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

        // Navigate to Settings: lands on General & Catalog tab with visible General/Sources switcher
        composeRule.onNodeWithTag("nav_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_tab_general").assertExists()
        composeRule.onNodeWithTag("settings_tab_sources").assertExists()
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("theme_chip_light"))
        composeRule.onNodeWithTag("theme_chip_light").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_chip_dark").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("header_align_left_chip"))
        composeRule.onNodeWithTag("header_align_left_chip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("header_align_right_chip").performClick()
        composeRule.waitForIdle()

        // Verify unified Discover Catalog rows & collapsible TMDB key row
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("catalog_row_catalog_trending"))
        composeRule.onNodeWithTag("catalog_row_catalog_trending").assertExists()
        composeRule.onNodeWithTag("catalog_row_catalog_popular_series").assertExists()
        composeRule.onNodeWithTag("catalog_row_catalog_popular_movies").assertExists()
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_keys_expand_row"))
        composeRule.onNodeWithTag("settings_keys_expand_row").assertExists()

        // Switch to Sources tab and verify group chips + collapsible Source Tools
        composeRule.onNodeWithTag("settings_list").performScrollToIndex(0)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_tab_sources").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("source_group_chip_ALL").assertDoesNotExist()
        composeRule.onNodeWithTag("source_group_chip_STREAMING").assertExists()
        composeRule.onNodeWithTag("source_group_chip_COMMUNITY").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("sources_tools_toggle"))
        composeRule.onNodeWithTag("sources_tools_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("check_domains_button"))
        composeRule.onNodeWithTag("check_domains_button").assertExists()
        composeRule.onNodeWithTag("settings_verification_tasks_card").assertExists()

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
