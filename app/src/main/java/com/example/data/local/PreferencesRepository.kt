package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.i18n.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "yorumlar_prefs")

enum class ThemeMode { DARK, LIGHT, SYSTEM }

data class UserPreferences(
    val language: AppLanguage = AppLanguage.TR,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val notificationsEnabled: Boolean = true,
    val checkIntervalHours: Int = 6,
    val traktClientId: String = "",
    val omdbApiKey: String = "",
    val tmdbApiKey: String = "",
    val tvdbApiKey: String = "",
    val enabledDiscoverCatalogs: Set<String> = DiscoverCatalogRegistry.defaultEnabledIds,
    val gameBestStreak: Int = 0,
    val gameTotalCorrect: Int = 0,
    val higherLowerBestStreak: Int = 0,
    val yearDuelBestStreak: Int = 0,
    val clueLadderBestScore: Int = 0,
    val ratingGuesserBestScore: Int = 0,
    val dailyChallengeDate: String = "",
    val dailyChallengeResultsCsv: String = "",
    val hiddenMediaTitles: Set<String> = emptySet(),
    val cloudAutoSyncEnabled: Boolean = true,
    val headerTitleOnRight: Boolean = true,
    val hasSeenHeaderCycleHint: Boolean = false
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val CHECK_INTERVAL_HOURS = intPreferencesKey("check_interval_hours")
        val TRAKT_CLIENT_ID = stringPreferencesKey("trakt_client_id")
        val OMDB_API_KEY = stringPreferencesKey("omdb_api_key")
        val TMDB_API_KEY = stringPreferencesKey("tmdb_api_key")
        val TVDB_API_KEY = stringPreferencesKey("tvdb_api_key")
        val ENABLED_DISCOVER_CATALOGS = stringSetPreferencesKey("enabled_discover_catalogs")
        val GAME_BEST_STREAK = intPreferencesKey("game_best_streak")
        val GAME_TOTAL_CORRECT = intPreferencesKey("game_total_correct")
        val HIGHER_LOWER_BEST_STREAK = intPreferencesKey("higher_lower_best_streak")
        val YEAR_DUEL_BEST_STREAK = intPreferencesKey("year_duel_best_streak")
        val CLUE_LADDER_BEST_SCORE = intPreferencesKey("clue_ladder_best_score")
        val RATING_GUESSER_BEST_SCORE = intPreferencesKey("rating_guesser_best_score")
        val DAILY_CHALLENGE_DATE = stringPreferencesKey("daily_challenge_date")
        val DAILY_CHALLENGE_RESULTS = stringPreferencesKey("daily_challenge_results")
        val HIDDEN_MEDIA_TITLES = stringSetPreferencesKey("hidden_media_titles")
        val ALL_SOURCES_ACTIVATED_V1 = booleanPreferencesKey("all_sources_activated_v1")
        val CATALOGS_TRAKT_LB_V1 = booleanPreferencesKey("catalogs_trakt_lb_v1")
        val CATALOGS_UNIFIED_V3 = booleanPreferencesKey("catalogs_unified_v3")
        val COMMUNITY_TRAKT_LB_ONLY_V2 = booleanPreferencesKey("community_trakt_lb_only_v2")
        val CLOUD_AUTO_SYNC_ENABLED = booleanPreferencesKey("cloud_auto_sync_enabled")
        val HEADER_TITLE_ON_RIGHT = booleanPreferencesKey("header_title_on_right")
        val HEADER_CYCLE_HINT_SEEN = booleanPreferencesKey("header_cycle_hint_seen")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val langCode = prefs[Keys.LANGUAGE] ?: AppLanguage.TR.code
        val themeName = prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name
        val migratedUnifiedV3 = prefs[Keys.CATALOGS_UNIFIED_V3] ?: false
        val savedCatalogs = if (migratedUnifiedV3) {
            prefs[Keys.ENABLED_DISCOVER_CATALOGS]?.filter { it in DiscoverCatalogRegistry.validIds }?.toSet()
                ?.takeIf { it.isNotEmpty() }
        } else null
        UserPreferences(
            language = if (langCode == AppLanguage.EN.code) AppLanguage.EN else AppLanguage.TR,
            themeMode = runCatching { ThemeMode.valueOf(themeName) }.getOrDefault(ThemeMode.DARK),
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            checkIntervalHours = prefs[Keys.CHECK_INTERVAL_HOURS] ?: 6,
            traktClientId = prefs[Keys.TRAKT_CLIENT_ID] ?: "",
            omdbApiKey = prefs[Keys.OMDB_API_KEY] ?: "",
            tmdbApiKey = prefs[Keys.TMDB_API_KEY] ?: "",
            tvdbApiKey = prefs[Keys.TVDB_API_KEY] ?: "",
            enabledDiscoverCatalogs = savedCatalogs ?: DiscoverCatalogRegistry.defaultEnabledIds,
            gameBestStreak = prefs[Keys.GAME_BEST_STREAK] ?: 0,
            gameTotalCorrect = prefs[Keys.GAME_TOTAL_CORRECT] ?: 0,
            higherLowerBestStreak = prefs[Keys.HIGHER_LOWER_BEST_STREAK] ?: 0,
            yearDuelBestStreak = prefs[Keys.YEAR_DUEL_BEST_STREAK] ?: 0,
            clueLadderBestScore = prefs[Keys.CLUE_LADDER_BEST_SCORE] ?: 0,
            ratingGuesserBestScore = prefs[Keys.RATING_GUESSER_BEST_SCORE] ?: 0,
            dailyChallengeDate = prefs[Keys.DAILY_CHALLENGE_DATE] ?: "",
            dailyChallengeResultsCsv = prefs[Keys.DAILY_CHALLENGE_RESULTS] ?: "",
            hiddenMediaTitles = prefs[Keys.HIDDEN_MEDIA_TITLES] ?: emptySet(),
            cloudAutoSyncEnabled = prefs[Keys.CLOUD_AUTO_SYNC_ENABLED] ?: true,
            headerTitleOnRight = prefs[Keys.HEADER_TITLE_ON_RIGHT] ?: true,
            hasSeenHeaderCycleHint = prefs[Keys.HEADER_CYCLE_HINT_SEEN] ?: false
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setCheckIntervalHours(hours: Int) {
        context.dataStore.edit { it[Keys.CHECK_INTERVAL_HOURS] = hours }
    }

    suspend fun setCloudAutoSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CLOUD_AUTO_SYNC_ENABLED] = enabled }
    }

    suspend fun setHeaderTitleOnRight(onRight: Boolean) {
        context.dataStore.edit { it[Keys.HEADER_TITLE_ON_RIGHT] = onRight }
    }

    suspend fun setHasSeenHeaderCycleHint(seen: Boolean) {
        context.dataStore.edit { it[Keys.HEADER_CYCLE_HINT_SEEN] = seen }
    }

    suspend fun setApiKeys(
        tmdbApiKey: String,
        tvdbApiKey: String,
        omdbApiKey: String,
        traktClientId: String
    ) {
        context.dataStore.edit {
            it[Keys.TMDB_API_KEY] = tmdbApiKey.trim()
            it[Keys.TVDB_API_KEY] = tvdbApiKey.trim()
            it[Keys.OMDB_API_KEY] = omdbApiKey.trim()
            it[Keys.TRAKT_CLIENT_ID] = traktClientId.trim()
        }
    }

    suspend fun setEnabledDiscoverCatalogs(catalogIds: Set<String>) {
        context.dataStore.edit {
            it[Keys.ENABLED_DISCOVER_CATALOGS] = catalogIds
            it[Keys.CATALOGS_UNIFIED_V3] = true
        }
    }

    suspend fun consumeCommunityTraktLbOnlyV2Needed(): Boolean {
        var needed = false
        context.dataStore.edit { prefs ->
            if (prefs[Keys.COMMUNITY_TRAKT_LB_ONLY_V2] != true) {
                needed = true
                prefs[Keys.COMMUNITY_TRAKT_LB_ONLY_V2] = true
                prefs[Keys.ALL_SOURCES_ACTIVATED_V1] = true
            }
        }
        return needed
    }

    suspend fun recordGameAnswer(isCorrect: Boolean, currentStreak: Int) {
        context.dataStore.edit { prefs ->
            if (isCorrect) {
                val prevTotal = prefs[Keys.GAME_TOTAL_CORRECT] ?: 0
                val prevBest = prefs[Keys.GAME_BEST_STREAK] ?: 0
                prefs[Keys.GAME_TOTAL_CORRECT] = prevTotal + 1
                if (currentStreak > prevBest) {
                    prefs[Keys.GAME_BEST_STREAK] = currentStreak
                }
            }
        }
    }

    suspend fun recordHigherLowerStreak(currentStreak: Int) {
        context.dataStore.edit { prefs ->
            val prevBest = prefs[Keys.HIGHER_LOWER_BEST_STREAK] ?: 0
            if (currentStreak > prevBest) {
                prefs[Keys.HIGHER_LOWER_BEST_STREAK] = currentStreak
            }
        }
    }

    suspend fun recordYearDuelStreak(currentStreak: Int) {
        context.dataStore.edit { prefs ->
            val prevBest = prefs[Keys.YEAR_DUEL_BEST_STREAK] ?: 0
            if (currentStreak > prevBest) {
                prefs[Keys.YEAR_DUEL_BEST_STREAK] = currentStreak
            }
        }
    }

    suspend fun recordClueLadderScore(score: Int) {
        context.dataStore.edit { prefs ->
            val prevBest = prefs[Keys.CLUE_LADDER_BEST_SCORE] ?: 0
            if (score > prevBest) {
                prefs[Keys.CLUE_LADDER_BEST_SCORE] = score
            }
        }
    }

    suspend fun recordRatingGuesserScore(score: Int) {
        context.dataStore.edit { prefs ->
            val prevBest = prefs[Keys.RATING_GUESSER_BEST_SCORE] ?: 0
            if (score > prevBest) {
                prefs[Keys.RATING_GUESSER_BEST_SCORE] = score
            }
        }
    }

    suspend fun saveDailyChallenge(dateKey: String, resultsCsv: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DAILY_CHALLENGE_DATE] = dateKey
            prefs[Keys.DAILY_CHALLENGE_RESULTS] = resultsCsv
        }
    }

    suspend fun hideMediaTitle(title: String) {
        val clean = title.trim().lowercase()
        if (clean.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.HIDDEN_MEDIA_TITLES] ?: emptySet()
            prefs[Keys.HIDDEN_MEDIA_TITLES] = current + clean
        }
    }

    suspend fun unhideMediaTitle(title: String) {
        val clean = title.trim().lowercase()
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.HIDDEN_MEDIA_TITLES] ?: emptySet()
            prefs[Keys.HIDDEN_MEDIA_TITLES] = current - clean
        }
    }

    suspend fun clearHiddenMediaTitles() {
        context.dataStore.edit { prefs ->
            prefs[Keys.HIDDEN_MEDIA_TITLES] = emptySet()
        }
    }
}
