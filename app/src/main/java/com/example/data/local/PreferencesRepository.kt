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
    val enabledDiscoverCatalogs: Set<String> = DiscoverCatalogRegistry.defaultEnabledIds,
    val gameBestStreak: Int = 0,
    val gameTotalCorrect: Int = 0,
    val higherLowerBestStreak: Int = 0,
    val dailyChallengeDate: String = "",
    val dailyChallengeResultsCsv: String = "",
    val hiddenMediaTitles: Set<String> = emptySet()
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val CHECK_INTERVAL_HOURS = intPreferencesKey("check_interval_hours")
        val TRAKT_CLIENT_ID = stringPreferencesKey("trakt_client_id")
        val OMDB_API_KEY = stringPreferencesKey("omdb_api_key")
        val ENABLED_DISCOVER_CATALOGS = stringSetPreferencesKey("enabled_discover_catalogs")
        val GAME_BEST_STREAK = intPreferencesKey("game_best_streak")
        val GAME_TOTAL_CORRECT = intPreferencesKey("game_total_correct")
        val HIGHER_LOWER_BEST_STREAK = intPreferencesKey("higher_lower_best_streak")
        val DAILY_CHALLENGE_DATE = stringPreferencesKey("daily_challenge_date")
        val DAILY_CHALLENGE_RESULTS = stringPreferencesKey("daily_challenge_results")
        val HIDDEN_MEDIA_TITLES = stringSetPreferencesKey("hidden_media_titles")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val langCode = prefs[Keys.LANGUAGE] ?: AppLanguage.TR.code
        val themeName = prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name
        val savedCatalogs = prefs[Keys.ENABLED_DISCOVER_CATALOGS]
        UserPreferences(
            language = if (langCode == AppLanguage.EN.code) AppLanguage.EN else AppLanguage.TR,
            themeMode = runCatching { ThemeMode.valueOf(themeName) }.getOrDefault(ThemeMode.DARK),
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            checkIntervalHours = prefs[Keys.CHECK_INTERVAL_HOURS] ?: 6,
            traktClientId = prefs[Keys.TRAKT_CLIENT_ID] ?: "",
            omdbApiKey = prefs[Keys.OMDB_API_KEY] ?: "",
            enabledDiscoverCatalogs = savedCatalogs ?: DiscoverCatalogRegistry.defaultEnabledIds,
            gameBestStreak = prefs[Keys.GAME_BEST_STREAK] ?: 0,
            gameTotalCorrect = prefs[Keys.GAME_TOTAL_CORRECT] ?: 0,
            higherLowerBestStreak = prefs[Keys.HIGHER_LOWER_BEST_STREAK] ?: 0,
            dailyChallengeDate = prefs[Keys.DAILY_CHALLENGE_DATE] ?: "",
            dailyChallengeResultsCsv = prefs[Keys.DAILY_CHALLENGE_RESULTS] ?: "",
            hiddenMediaTitles = prefs[Keys.HIDDEN_MEDIA_TITLES] ?: emptySet()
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

    suspend fun setApiKeys(traktClientId: String, omdbApiKey: String) {
        context.dataStore.edit {
            it[Keys.TRAKT_CLIENT_ID] = traktClientId.trim()
            it[Keys.OMDB_API_KEY] = omdbApiKey.trim()
        }
    }

    suspend fun setEnabledDiscoverCatalogs(catalogIds: Set<String>) {
        context.dataStore.edit {
            it[Keys.ENABLED_DISCOVER_CATALOGS] = catalogIds
        }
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
