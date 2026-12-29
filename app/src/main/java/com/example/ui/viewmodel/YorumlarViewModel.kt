package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.MoodRecommendation
import com.example.data.ai.SentimentAnalyzerService
import com.example.data.ai.TitleComparisonResult
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.MediaItemEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.ScrapingTargetEntity
import com.example.data.local.SentimentSnapshotEntity
import com.example.data.local.SourceGroups
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferences
import com.example.data.local.YorumlarDatabase
import com.example.data.network.AiringTodayItem
import com.example.data.network.CloudflareChallengeTask
import com.example.data.network.CommentScraperEngine
import com.example.data.network.DiscoverCatalog
import com.example.data.network.DomainCheckSummary
import com.example.data.network.DomainHealthChecker
import com.example.data.network.EpisodeInfo
import com.example.data.network.MetadataApiService
import com.example.data.network.SeriesDetailData
import com.example.data.network.SourceScanReport
import com.example.i18n.AppLanguage
import com.example.ui.components.requiresCloudflareVerification
import com.example.worker.CommentMonitorWorker
import com.example.worker.NotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "YorumlarViewModel"

sealed interface AiAnalysisUiState {
    data object Idle : AiAnalysisUiState
    data object Loading : AiAnalysisUiState
    data class Success(val summary: String) : AiAnalysisUiState
    data class Error(val message: String) : AiAnalysisUiState
}

sealed interface MoodRecUiState {
    data object Idle : MoodRecUiState
    data class Loading(val moodKey: String) : MoodRecUiState
    data class Success(val moodKey: String, val items: List<MoodRecommendation>) : MoodRecUiState
    data class Error(val moodKey: String, val message: String) : MoodRecUiState
}

sealed interface CompareUiState {
    data object Idle : CompareUiState
    data class Loading(val titleA: String, val titleB: String) : CompareUiState
    data class Success(val result: TitleComparisonResult) : CompareUiState
    data class Error(val message: String) : CompareUiState
}

data class ScanProgress(
    val completed: Int = 0,
    val total: Int = 0,
    val foundComments: Int = 0,
    val title: String = ""
)

class YorumlarViewModel(application: Application) : AndroidViewModel(application) {
    private val db = YorumlarDatabase.getInstance(application)
    private val targetDao = db.scrapingTargetDao()
    private val mediaDao = db.mediaLibraryDao()
    private val commentDao = db.commentDao()
    private val snapshotDao = db.sentimentSnapshotDao()

    private val prefsRepo = PreferencesRepository(application)
    private val metadataApi = MetadataApiService()
    private val domainChecker = DomainHealthChecker(targetDao)
    private val scraperEngine = CommentScraperEngine()
    private val sentimentAnalyzer = SentimentAnalyzerService()

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    val targets: StateFlow<List<ScrapingTargetEntity>> = targetDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mediaLibrary: StateFlow<List<MediaItemEntity>> = mediaDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allComments: StateFlow<List<AggregatedCommentEntity>> = commentDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sentimentSnapshots: StateFlow<List<SentimentSnapshotEntity>> = snapshotDao.observeAllAsc()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val latestSnapshot: StateFlow<SentimentSnapshotEntity?> = snapshotDao.observeLatest()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _discoverCatalog = MutableStateFlow(DiscoverCatalog())
    val discoverCatalog: StateFlow<DiscoverCatalog> = _discoverCatalog.asStateFlow()

    private val _isLoadingDiscover = MutableStateFlow(false)
    val isLoadingDiscover: StateFlow<Boolean> = _isLoadingDiscover.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _episodeQuery = MutableStateFlow("")
    val episodeQuery: StateFlow<String> = _episodeQuery.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanProgress = MutableStateFlow<ScanProgress?>(null)
    val scanProgress: StateFlow<ScanProgress?> = _scanProgress.asStateFlow()

    private val _isFetchingRandom = MutableStateFlow(false)
    val isFetchingRandom: StateFlow<Boolean> = _isFetchingRandom.asStateFlow()

    private val _isRefreshingDigest = MutableStateFlow(false)
    val isRefreshingDigest: StateFlow<Boolean> = _isRefreshingDigest.asStateFlow()

    private val _translatingCommentIds = MutableStateFlow<Set<String>>(emptySet())
    val translatingCommentIds: StateFlow<Set<String>> = _translatingCommentIds.asStateFlow()

    private val _isCheckingDomains = MutableStateFlow(false)
    val isCheckingDomains: StateFlow<Boolean> = _isCheckingDomains.asStateFlow()

    private val _domainSummary = MutableStateFlow<DomainCheckSummary?>(null)
    val domainSummary: StateFlow<DomainCheckSummary?> = _domainSummary.asStateFlow()

    private val _aiState = MutableStateFlow<AiAnalysisUiState>(AiAnalysisUiState.Idle)
    val aiState: StateFlow<AiAnalysisUiState> = _aiState.asStateFlow()

    private val _moodRecState = MutableStateFlow<MoodRecUiState>(MoodRecUiState.Idle)
    val moodRecState: StateFlow<MoodRecUiState> = _moodRecState.asStateFlow()

    private val _compareState = MutableStateFlow<CompareUiState>(CompareUiState.Idle)
    val compareState: StateFlow<CompareUiState> = _compareState.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _lastScanReports = MutableStateFlow<List<SourceScanReport>>(emptyList())
    val lastScanReports: StateFlow<List<SourceScanReport>> = _lastScanReports.asStateFlow()

    private val _pendingCloudflareTasks = MutableStateFlow<List<CloudflareChallengeTask>>(emptyList())
    val pendingCloudflareTasks: StateFlow<List<CloudflareChallengeTask>> = _pendingCloudflareTasks.asStateFlow()

    private val _activeCloudflareTask = MutableStateFlow<CloudflareChallengeTask?>(null)
    val activeCloudflareTask: StateFlow<CloudflareChallengeTask?> = _activeCloudflareTask.asStateFlow()

    private val _metadataSearchResults = MutableStateFlow<List<MediaItemEntity>>(emptyList())
    val metadataSearchResults: StateFlow<List<MediaItemEntity>> = _metadataSearchResults.asStateFlow()

    private val _isSearchingMetadata = MutableStateFlow(false)
    val isSearchingMetadata: StateFlow<Boolean> = _isSearchingMetadata.asStateFlow()

    private val _selectedMediaEpisodes = MutableStateFlow<List<EpisodeInfo>>(emptyList())
    val selectedMediaEpisodes: StateFlow<List<EpisodeInfo>> = _selectedMediaEpisodes.asStateFlow()

    private val _activeSeriesDetail = MutableStateFlow<SeriesDetailData?>(null)
    val activeSeriesDetail: StateFlow<SeriesDetailData?> = _activeSeriesDetail.asStateFlow()

    private val _isLoadingSeriesDetail = MutableStateFlow(false)
    val isLoadingSeriesDetail: StateFlow<Boolean> = _isLoadingSeriesDetail.asStateFlow()

    private val _selectedSeasonNumber = MutableStateFlow(1)
    val selectedSeasonNumber: StateFlow<Int> = _selectedSeasonNumber.asStateFlow()

    private val _selectedEpisode = MutableStateFlow<EpisodeInfo?>(null)
    val selectedEpisode: StateFlow<EpisodeInfo?> = _selectedEpisode.asStateFlow()

    private var lastScanImdbId: String? = null
    private var localizationJob: Job? = null

    init {
        viewModelScope.launch {
            targetDao.deleteByIds(YorumlarDatabase.removedScamTargetIds)
            targetDao.insertAllIgnore(YorumlarDatabase.defaultTargets())
            // Ensure Turkish community review portals sit in COMMUNITY and sezonlukdizi avoids flagged .com clones
            val communityIds = setOf(
                "beyazperde", "sinemalar", "sinematurk", "eksisozluk", "boxofficeturkiye",
                "filmloverss", "kayiprihtim", "22dakika", "raninitv", "altyazi", "episodedergi"
            )
            targetDao.getAllOnce().forEach { t ->
                if (t.id in communityIds && t.sourceGroup != SourceGroups.COMMUNITY) {
                    targetDao.upsert(t.copy(sourceGroup = SourceGroups.COMMUNITY))
                } else if (t.id == "sezonlukdizi" && (t.activeDomain.contains("sezonlukdizi6") || t.activeDomain.contains("sezonlukdizi7"))) {
                    targetDao.upsert(
                        t.copy(
                            activeDomain = "sezonlukdizi.cc",
                            candidateDomainsCsv = "sezonlukdizi.cc,sezonlukdizi.vip",
                            status = "UNKNOWN"
                        )
                    )
                }
            }
            targetDao.disableUnverifiedCloudflare()
            // Prune any previously cached form/cookie/bot-wall/empty-spoiler-placeholder noise from local Room storage
            val noisyIds = commentDao.getAllOnce()
                .filter {
                    CommentScraperEngine.isNoiseOrBoilerplateComment(it.content) ||
                        (it.translatedContentTr.isNotBlank() &&
                            CommentScraperEngine.isSpoilerPlaceholderOnly(it.translatedContentTr))
                }
                .map { it.id }
            if (noisyIds.isNotEmpty()) {
                commentDao.deleteByIds(noisyIds)
            }
            val prefs = prefsRepo.preferences.first()
            CommentMonitorWorker.schedule(getApplication(), prefs.checkIntervalHours)
            if (prefs.language == AppLanguage.TR) {
                val untranslated = commentDao.getAllOnce()
                    .filter { it.translatedContentTr.isBlank() && !sentimentAnalyzer.looksTurkish(it.content) }
                    .take(16)
                if (untranslated.isNotEmpty()) {
                    autoTranslateBatchToTurkish(untranslated)
                }
            }
            refreshDiscoverInternal(prefs.enabledDiscoverCatalogs, prefs.language == AppLanguage.TR)
        }
    }

    fun refreshDiscover() {
        viewModelScope.launch {
            val prefs = prefsRepo.preferences.first()
            refreshDiscoverInternal(prefs.enabledDiscoverCatalogs, prefs.language == AppLanguage.TR)
        }
    }

    private suspend fun refreshDiscoverInternal(enabledCatalogs: Set<String>, preferTurkish: Boolean) {
        _isLoadingDiscover.value = true
        try {
            val catalog = metadataApi.fetchDiscoverCatalog(
                enabledCatalogIds = enabledCatalogs,
                preferTurkish = preferTurkish
            )
            _discoverCatalog.value = catalog
            if (preferTurkish) {
                localizeDiscoverHeroIfNeeded(catalog)
            }
            if (commentDao.countAll() < 6 && !_isFetchingRandom.value) {
                discoverRandomFeedComments(isAutoSeed = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Discover fetch failed", e)
        } finally {
            _isLoadingDiscover.value = false
        }
    }

    private data class RandomSeedTitle(
        val title: String,
        val imdbId: String? = null
    )

    private val curatedRandomSeeds = listOf(
        RandomSeedTitle("Severance", "tt11280740"),
        RandomSeedTitle("Breaking Bad", "tt0903747"),
        RandomSeedTitle("Dark", "tt5753856"),
        RandomSeedTitle("Succession", "tt7660850"),
        RandomSeedTitle("The Bear", "tt14452776"),
        RandomSeedTitle("The Last of Us", "tt3581920"),
        RandomSeedTitle("Shogun", "tt2788316"),
        RandomSeedTitle("Fallout", "tt12637874"),
        RandomSeedTitle("True Detective", "tt2356777"),
        RandomSeedTitle("Chernobyl", "tt7366338"),
        RandomSeedTitle("Better Call Saul", "tt3032476"),
        RandomSeedTitle("The Sopranos", "tt0141842"),
        RandomSeedTitle("Interstellar", "tt0816692"),
        RandomSeedTitle("Parasite", "tt6751668"),
        RandomSeedTitle("Oppenheimer", "tt15398776"),
        RandomSeedTitle("Dune: Part Two", "tt15239678"),
        RandomSeedTitle("Inception", "tt1375666"),
        RandomSeedTitle("The Prestige", "tt0482571"),
        RandomSeedTitle("Whiplash", "tt2582802"),
        RandomSeedTitle("Shutter Island", "tt1130884"),
        RandomSeedTitle("Gibi", "tt13675832"),
        RandomSeedTitle("Şahsiyet", "tt7920978"),
        RandomSeedTitle("Behzat Ç.", "tt1795096"),
        RandomSeedTitle("Leyla ile Mecnun", "tt1831164"),
        RandomSeedTitle("Prens", "tt16409644"),
        RandomSeedTitle("Kış Uykusu", "tt2758880"),
        RandomSeedTitle("Ahlat Ağacı", "tt6628102"),
        RandomSeedTitle("Bir Zamanlar Anadolu'da", "tt1827487"),
        RandomSeedTitle("The White Lotus", "tt13406094"),
        RandomSeedTitle("Andor", "tt9253284"),
        RandomSeedTitle("Silo", "tt14688458"),
        RandomSeedTitle("Black Mirror", "tt2085059")
    )

    fun discoverRandomFeedComments(
        isAutoSeed: Boolean = false,
        markVisibleSeenIds: List<String> = emptyList()
    ) {
        if (_isFetchingRandom.value) return
        viewModelScope.launch {
            _isFetchingRandom.value = true
            try {
                // Mark previously displayed feed comments as seen so they rotate out for fresh discoveries
                if (!isAutoSeed && markVisibleSeenIds.isNotEmpty()) {
                    commentDao.markSeenInFeed(markVisibleSeenIds)
                }

                val catalogSeeds = _discoverCatalog.value.rows
                    .flatMap { it.items }
                    .map { RandomSeedTitle(it.title, it.imdbId) }
                val airingSeeds = _discoverCatalog.value.airingToday
                    .map { RandomSeedTitle(it.showTitle, it.imdbId) }
                val combinedPool = (catalogSeeds + airingSeeds + curatedRandomSeeds)
                    .filter { it.title.isNotBlank() }
                    .distinctBy { it.title.lowercase() }
                if (combinedPool.isEmpty()) return@launch

                val prefs = prefsRepo.preferences.first()
                val hiddenLower = prefs.hiddenMediaTitles
                val allExisting = commentDao.getAllOnce()
                val existingIds = allExisting.map { it.id }.toSet()
                val recentlyUsedTitles = allExisting.map { it.mediaTitle.lowercase() }.toSet()

                val visiblePool = combinedPool.filterNot { it.title.lowercase() in hiddenLower }
                if (visiblePool.isEmpty()) return@launch

                // Heavily prefer titles never seen yet; mix in a couple of new-comment candidates if needed
                val brandNewPool = visiblePool.filter { it.title.lowercase() !in recentlyUsedTitles }.shuffled()
                val fallbackPool = visiblePool.filter { it.title.lowercase() in recentlyUsedTitles }.shuffled()
                val chosenMedia = (brandNewPool.take(5) + fallbackPool.take(1))
                    .distinctBy { it.title.lowercase() }
                    .shuffled()
                    .take(6)
                if (chosenMedia.isEmpty()) return@launch

                val readyTargets = targetDao.getEnabledOnce()
                    .filterNot { it.requiresCloudflareVerification() }
                val fastPriorityIds = listOf(
                    "imdb", "reddit", "beyazperde", "tmdb", "letterboxd",
                    "trakt", "rottentomatoes", "sinemalar", "eksisozluk"
                )
                val chosenTargets = (
                    readyTargets.filter { it.id in fastPriorityIds } +
                        readyTargets.filterNot { it.id in fastPriorityIds }.shuffled()
                    ).distinctBy { it.id }.take(9)
                if (chosenTargets.isEmpty()) return@launch
                val collected = coroutineScope {
                    chosenMedia.map { seed ->
                        async {
                            runCatching {
                                val res = scraperEngine.scanTargetsForMedia(
                                    title = seed.title,
                                    episodeLabel = "",
                                    targets = chosenTargets,
                                    traktClientId = prefs.traktClientId,
                                    imdbId = seed.imdbId
                                )
                                res.comments
                                    .filterNot { it.id in existingIds }
                                    .filterNot { CommentScraperEngine.isNoiseOrBoilerplateComment(it.content) }
                                    .shuffled()
                                    .take(2)
                            }.getOrDefault(emptyList())
                        }
                    }.awaitAll().flatten()
                }

                if (collected.isNotEmpty()) {
                    val shuffled = collected.shuffled()
                    commentDao.insertIgnore(shuffled)
                    if (prefs.language == AppLanguage.TR) {
                        autoTranslateBatchToTurkish(shuffled)
                    }
                    if (!isAutoSeed) {
                        val isTr = prefs.language == AppLanguage.TR
                        val distinctShows = collected.map { it.mediaTitle }.distinct().size
                        _statusMessage.value = if (isTr) {
                            "$distinctShows farklı yapımdan ${collected.size} yeni yorum getirildi"
                        } else {
                            "Fetched ${collected.size} fresh reviews across $distinctShows titles"
                        }
                    }
                } else if (!isAutoSeed) {
                    val isTr = prefs.language == AppLanguage.TR
                    _statusMessage.value = if (isTr) {
                        "Yeni rastgele yorum bulunamadı, tekrar dokunun"
                    } else {
                        "No new random reviews found, tap again"
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Random feed discovery failed", e)
            } finally {
                _isFetchingRandom.value = false
            }
        }
    }

    fun toggleFavoriteComment(comment: AggregatedCommentEntity) {
        viewModelScope.launch {
            commentDao.setFavorite(comment.id, !comment.isFavorite)
        }
    }

    fun autoTranslateBatchToTurkish(comments: List<AggregatedCommentEntity>) {
        if (preferences.value.language != AppLanguage.TR) return
        val pending = comments
            .filter {
                it.translatedContentTr.isBlank() &&
                    it.id !in _translatingCommentIds.value &&
                    !sentimentAnalyzer.looksTurkish(it.content)
            }
            .distinctBy { it.id }
            .take(16)
        if (pending.isEmpty()) return

        viewModelScope.launch {
            val ids = pending.map { it.id }.toSet()
            _translatingCommentIds.value = _translatingCommentIds.value + ids
            try {
                val translatedMap = sentimentAnalyzer.translateTextsToTurkish(
                    pending.associate { it.id to it.content }
                )
                translatedMap.forEach { (id, tr) ->
                    if (tr.isNotBlank()) {
                        commentDao.updateTranslation(id, tr)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Batch Turkish translation failed", e)
            } finally {
                _translatingCommentIds.value = _translatingCommentIds.value - ids
            }
        }
    }

    fun translateCommentToTurkish(comment: AggregatedCommentEntity) {
        if (comment.translatedContentTr.isNotBlank()) return
        if (comment.id in _translatingCommentIds.value) return
        viewModelScope.launch {
            _translatingCommentIds.value = _translatingCommentIds.value + comment.id
            try {
                val map = sentimentAnalyzer.translateTextsToTurkish(mapOf(comment.id to comment.content))
                val translated = map[comment.id]
                if (!translated.isNullOrBlank()) {
                    commentDao.updateTranslation(comment.id, translated)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Comment translation failed", e)
            } finally {
                _translatingCommentIds.value = _translatingCommentIds.value - comment.id
            }
        }
    }

    fun recordGameAnswer(isCorrect: Boolean, currentStreak: Int) {
        viewModelScope.launch {
            prefsRepo.recordGameAnswer(isCorrect, currentStreak)
        }
    }

    fun recordHigherLowerStreak(currentStreak: Int) {
        viewModelScope.launch {
            prefsRepo.recordHigherLowerStreak(currentStreak)
        }
    }

    fun saveDailyChallenge(dateKey: String, resultsCsv: String) {
        viewModelScope.launch {
            prefsRepo.saveDailyChallenge(dateKey, resultsCsv)
        }
    }

    fun recommendByMood(moodKey: String, moodPromptLabel: String) {
        viewModelScope.launch {
            _moodRecState.value = MoodRecUiState.Loading(moodKey)
            try {
                val lang = preferences.value.language
                val catalogTitles = (
                    mediaLibrary.value.map { it.title } +
                        _discoverCatalog.value.rows.flatMap { r -> r.items.map { it.title } }
                    ).distinct()
                val picks = sentimentAnalyzer.recommendByMood(
                    moodLabel = moodPromptLabel,
                    comments = allComments.value,
                    catalogTitles = catalogTitles,
                    language = lang
                )
                if (picks.isNotEmpty()) {
                    _moodRecState.value = MoodRecUiState.Success(moodKey, picks)
                } else {
                    _moodRecState.value = MoodRecUiState.Error(
                        moodKey,
                        if (lang == AppLanguage.TR) "Öneri oluşturulamadı, tekrar dene." else "Could not generate picks, try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Mood recommendation failed", e)
                _moodRecState.value = MoodRecUiState.Error(
                    moodKey,
                    e.localizedMessage ?: "Mood recommendation failed"
                )
            }
        }
    }

    fun scanWeeklyLibraryDigest() {
        if (_isRefreshingDigest.value) return
        val tracked = mediaLibrary.value.take(4)
        if (tracked.isEmpty()) return
        viewModelScope.launch {
            _isRefreshingDigest.value = true
            try {
                val readyTargets = targetDao.getEnabledOnce()
                    .filterNot { it.requiresCloudflareVerification() }
                    .take(6)
                if (readyTargets.isEmpty()) return@launch
                val prefs = prefsRepo.preferences.first()
                val collected = coroutineScope {
                    tracked.map { media ->
                        async {
                            runCatching {
                                val res = scraperEngine.scanTargetsForMedia(
                                    title = media.title,
                                    episodeLabel = media.lastEpisodeLabel.orEmpty(),
                                    targets = readyTargets,
                                    traktClientId = prefs.traktClientId,
                                    imdbId = media.imdbId
                                )
                                res.comments
                                    .filterNot { CommentScraperEngine.isNoiseOrBoilerplateComment(it.content) }
                                    .take(4)
                            }.getOrDefault(emptyList())
                        }
                    }.awaitAll().flatten()
                }
                if (collected.isNotEmpty()) {
                    commentDao.insertIgnore(collected)
                    if (prefs.language == AppLanguage.TR) {
                        autoTranslateBatchToTurkish(collected)
                    }
                    val isTr = prefs.language == AppLanguage.TR
                    _statusMessage.value = if (isTr) {
                        "Kitaplığından ${collected.size} yeni yorum getirildi"
                    } else {
                        "Fetched ${collected.size} fresh reviews for your Library"
                    }
                } else {
                    val isTr = prefs.language == AppLanguage.TR
                    _statusMessage.value = if (isTr) {
                        "Kitaplığındaki yapımlar için yeni yorum bulunamadı"
                    } else {
                        "No new reviews found for your tracked titles"
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Weekly library digest refresh failed", e)
            } finally {
                _isRefreshingDigest.value = false
            }
        }
    }

    fun hideMediaTitle(title: String) {
        val clean = title.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            prefsRepo.hideMediaTitle(clean)
            val isTr = preferences.value.language == AppLanguage.TR
            _statusMessage.value = if (isTr) {
                "\"$clean\" akıştan gizlendi"
            } else {
                "Hidden \"$clean\" from Feed"
            }
        }
    }

    fun clearHiddenMediaTitles() {
        viewModelScope.launch {
            prefsRepo.clearHiddenMediaTitles()
            val isTr = preferences.value.language == AppLanguage.TR
            _statusMessage.value = if (isTr) {
                "Gizlenen tüm yapımlar geri getirildi"
            } else {
                "All hidden titles restored"
            }
        }
    }

    fun quickAddMediaByTitle(title: String) {
        val clean = title.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            val isTr = preferences.value.language == AppLanguage.TR
            val alreadyTracked = mediaLibrary.value.any {
                it.title.equals(clean, ignoreCase = true) ||
                    it.originalTitle.equals(clean, ignoreCase = true)
            }
            if (alreadyTracked) {
                _statusMessage.value = if (isTr) "\"$clean\" zaten kitaplığında" else "\"$clean\" is already in Library"
                return@launch
            }
            val catalogHit = _discoverCatalog.value.rows
                .flatMap { it.items }
                .firstOrNull {
                    it.title.equals(clean, ignoreCase = true) ||
                        it.originalTitle.equals(clean, ignoreCase = true)
                }
            val resolved = catalogHit ?: runCatching {
                val prefs = prefsRepo.preferences.first()
                metadataApi.searchMedia(
                    query = clean,
                    omdbApiKey = prefs.omdbApiKey,
                    preferTurkish = isTr
                ).firstOrNull()
            }.getOrNull() ?: MediaItemEntity(
                id = "manual_${clean.lowercase().replace(Regex("[^a-z0-9]+"), "_")}",
                title = clean,
                originalTitle = clean,
                mediaType = "TV",
                year = "",
                posterUrl = "",
                isTracked = true,
                addedAt = System.currentTimeMillis()
            )

            mediaDao.upsert(resolved.copy(isTracked = true, addedAt = System.currentTimeMillis()))
            _statusMessage.value = if (isTr) {
                "\"${resolved.title}\" kitaplığa eklendi"
            } else {
                "Added \"${resolved.title}\" to Library"
            }
        }
    }

    private fun localizeDiscoverHeroIfNeeded(catalog: DiscoverCatalog) {
        val pending = LinkedHashMap<String, String>()
        for (idx in 0 until 4) {
            for (row in catalog.rows) {
                val item = row.items.getOrNull(idx) ?: continue
                if (item.id !in pending && item.summary.isNotBlank() && !sentimentAnalyzer.looksTurkish(item.summary)) {
                    pending[item.id] = item.summary
                }
                if (pending.size >= 6) break
            }
            if (pending.size >= 6) break
        }
        if (pending.isEmpty()) return
        viewModelScope.launch {
            val translated = sentimentAnalyzer.translateTextsToTurkish(pending)
            if (translated.isEmpty()) return@launch
            val current = _discoverCatalog.value
            _discoverCatalog.value = current.copy(
                rows = current.rows.map { row ->
                    row.copy(
                        items = row.items.map { item ->
                            val tr = translated[item.id]
                            if (tr != null) item.copy(summary = tr) else item
                        }
                    )
                }
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateEpisodeQuery(episode: String) {
        _episodeQuery.value = episode
    }

    fun scanComments(
        titleOverride: String? = null,
        episodeOverride: String? = null,
        imdbId: String? = null
    ) {
        val title = (titleOverride ?: _searchQuery.value).trim()
        if (title.isBlank()) return
        val episode = (episodeOverride ?: _episodeQuery.value).trim()
        _searchQuery.value = title
        _episodeQuery.value = episode
        lastScanImdbId = imdbId

        viewModelScope.launch {
            _isScanning.value = true
            _statusMessage.value = null
            _lastScanReports.value = emptyList()
            _pendingCloudflareTasks.value = emptyList()
            try {
                val enabled = targetDao.getEnabledOnce().filterNot { it.requiresCloudflareVerification() }
                val prefs = prefsRepo.preferences.first()
                _scanProgress.value = ScanProgress(
                    completed = 0,
                    total = enabled.size,
                    foundComments = 0,
                    title = title
                )
                val result = scraperEngine.scanTargetsForMedia(
                    title = title,
                    episodeLabel = episode,
                    targets = enabled,
                    traktClientId = prefs.traktClientId,
                    imdbId = imdbId,
                    onSourceCompleted = { done, total, found ->
                        _scanProgress.value = ScanProgress(
                            completed = done,
                            total = total,
                            foundComments = found,
                            title = title
                        )
                    }
                )

                _lastScanReports.value = result.reports
                _pendingCloudflareTasks.value = result.cloudflareTasks

                val now = System.currentTimeMillis()
                result.reports.forEach { report ->
                    val existing = enabled.find { it.id == report.targetId } ?: return@forEach
                    val newDomain = report.resolvedDomain
                    if (!newDomain.isNullOrBlank() && newDomain != existing.activeDomain) {
                        targetDao.upsert(
                            existing.copy(
                                activeDomain = newDomain,
                                status = "REDIRECTED",
                                lastCheckedAt = now
                            )
                        )
                    } else if (report.needsCloudflare) {
                        targetDao.upsert(
                            existing.copy(
                                status = "CLOUDFLARE",
                                isEnabled = if (existing.hasValidCfCookie) existing.isEnabled else false,
                                lastCheckedAt = now
                            )
                        )
                    } else if (report.commentCount > 0) {
                        targetDao.upsert(existing.copy(status = "ACTIVE", lastCheckedAt = now))
                    }
                }

                if (result.comments.isNotEmpty()) {
                    commentDao.insertIgnore(result.comments)
                    if (prefs.language == AppLanguage.TR) {
                        autoTranslateBatchToTurkish(result.comments)
                    }
                    runSentimentForBatch(result.comments, title, episode.ifBlank { "Genel" })
                }

                val isTr = prefs.language == AppLanguage.TR
                val cfCount = result.cloudflareTasks.size
                val localizedNote = if (result.turkishTitle.isNotBlank() &&
                    result.originalTitle.isNotBlank() &&
                    !result.turkishTitle.equals(result.originalTitle, ignoreCase = true)
                ) {
                    "TR: ${result.turkishTitle} / Global: ${result.originalTitle} • "
                } else ""

                _statusMessage.value = if (isTr) {
                    buildString {
                        append(localizedNote)
                        append("${result.sourcesScanned} kaynak tarandı • ${result.comments.size} yorum bulundu")
                        if (cfCount > 0) append(" • $cfCount Cloudflare doğrulaması bekliyor")
                    }
                } else {
                    buildString {
                        append(localizedNote)
                        append("Scanned ${result.sourcesScanned} sources • ${result.comments.size} comments found")
                        if (cfCount > 0) append(" • $cfCount awaiting Cloudflare verification")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Scan failed", e)
                _statusMessage.value = e.localizedMessage
            } finally {
                _isScanning.value = false
                _scanProgress.value = null
            }
        }
    }

    fun scrapeCustomLink(
        url: String,
        title: String,
        episode: String,
        saveAsSource: Boolean
    ) {
        if (url.isBlank()) return
        viewModelScope.launch {
            _isScanning.value = true
            try {
                val normalized = if (url.startsWith("http")) url.trim() else "https://${url.trim()}"
                val host = runCatching { java.net.URI(normalized).host ?: "custom" }.getOrDefault("custom")

                if (saveAsSource) {
                    targetDao.upsert(
                        ScrapingTargetEntity(
                            id = "custom_${host.hashCode()}",
                            name = title.ifBlank { host },
                            activeDomain = host,
                            candidateDomainsCsv = host,
                            searchPathTemplate = "/?s={query}",
                            categoriesCsv = "Özel",
                            sourceGroup = SourceGroups.CUSTOM,
                            protectionType = "NONE",
                            status = "ACTIVE",
                            isEnabled = true,
                            isCustom = true,
                            lastCheckedAt = System.currentTimeMillis()
                        )
                    )
                }

                val resolvedTitle = title.ifBlank { host }
                _searchQuery.value = resolvedTitle
                _episodeQuery.value = episode

                val result = scraperEngine.scrapeCustomUrl(
                    url = normalized,
                    mediaTitle = resolvedTitle,
                    episodeLabel = episode.ifBlank { "Genel" },
                    sourceName = host,
                    sourceGroup = SourceGroups.CUSTOM
                )

                if (result.comments.isNotEmpty()) {
                    commentDao.insertIgnore(result.comments)
                    if (preferences.value.language == AppLanguage.TR) {
                        autoTranslateBatchToTurkish(result.comments)
                    }
                    runSentimentForBatch(result.comments, resolvedTitle, episode.ifBlank { "Genel" })
                }

                if (result.cloudflareTasks.isNotEmpty()) {
                    _pendingCloudflareTasks.value = result.cloudflareTasks
                }

                val isTr = preferences.value.language == AppLanguage.TR
                _statusMessage.value = if (isTr) {
                    "$host bağlantısından ${result.comments.size} yorum alındı"
                } else {
                    "Parsed ${result.comments.size} comments from $host"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Custom link failed", e)
                _statusMessage.value = e.localizedMessage
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun analyzePendingOrVisibleComments(commentsToAnalyze: List<AggregatedCommentEntity>) {
        if (commentsToAnalyze.isEmpty()) return
        val title = commentsToAnalyze.first().mediaTitle
        val episode = commentsToAnalyze.first().episodeLabel
        viewModelScope.launch {
            runSentimentForBatch(commentsToAnalyze, title, episode)
        }
    }

    private suspend fun runSentimentForBatch(
        comments: List<AggregatedCommentEntity>,
        title: String,
        episodeLabel: String
    ) {
        _aiState.value = AiAnalysisUiState.Loading
        try {
            val lang = preferences.value.language
            val result = sentimentAnalyzer.analyzeComments(
                comments = comments,
                mediaTitle = title,
                episodeLabel = episodeLabel,
                language = lang
            )
            if (result.rejectedCommentIds.isNotEmpty()) {
                commentDao.deleteByIds(result.rejectedCommentIds)
            }
            if (result.updatedComments.isNotEmpty()) {
                commentDao.upsertAll(result.updatedComments)
                snapshotDao.insert(
                    SentimentSnapshotEntity(
                        mediaTitle = title,
                        episodeLabel = episodeLabel,
                        timestamp = System.currentTimeMillis(),
                        totalComments = result.updatedComments.size,
                        positiveCount = result.positiveCount,
                        neutralCount = result.neutralCount,
                        negativeCount = result.negativeCount,
                        avgScore = result.avgScore,
                        consensusSummary = result.consensusSummary
                    )
                )
                _aiState.value = AiAnalysisUiState.Success(result.consensusSummary)
            } else {
                _aiState.value = AiAnalysisUiState.Idle
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini sentiment failed", e)
            _aiState.value = AiAnalysisUiState.Error(
                e.localizedMessage ?: "Sentiment analysis failed"
            )
        }
    }

    fun compareTitles(mediaA: MediaItemEntity, mediaB: MediaItemEntity) {
        viewModelScope.launch {
            _compareState.value = CompareUiState.Loading(mediaA.title, mediaB.title)
            try {
                val lang = preferences.value.language
                val comments = allComments.value
                fun matchComments(media: MediaItemEntity): List<AggregatedCommentEntity> {
                    val candidates = listOf(media.title, media.originalTitle)
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                    return comments.filter { c ->
                        candidates.any { t ->
                            c.mediaTitle.equals(t, ignoreCase = true) ||
                                c.mediaTitle.contains(t, ignoreCase = true) ||
                                t.contains(c.mediaTitle, ignoreCase = true)
                        }
                    }
                }
                fun formatMeta(m: MediaItemEntity): String = listOfNotNull(
                    m.mediaType,
                    m.year.takeIf { it.isNotBlank() },
                    m.rating?.let { "IMDb %.1f".format(it) },
                    m.genresCsv.takeIf { it.isNotBlank() }
                ).joinToString(" • ")

                val result = sentimentAnalyzer.compareTwoTitles(
                    titleA = mediaA.title,
                    metaA = formatMeta(mediaA),
                    commentsA = matchComments(mediaA),
                    titleB = mediaB.title,
                    metaB = formatMeta(mediaB),
                    commentsB = matchComments(mediaB),
                    language = lang
                )
                _compareState.value = CompareUiState.Success(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Title comparison failed", e)
                _compareState.value = CompareUiState.Error(
                    e.localizedMessage ?: "Comparison failed"
                )
            }
        }
    }

    fun clearComparison() {
        _compareState.value = CompareUiState.Idle
    }

    fun checkAllDomains() {
        viewModelScope.launch {
            _isCheckingDomains.value = true
            try {
                val summary = domainChecker.checkAndAutoUpdateAll()
                targetDao.disableUnverifiedCloudflare()
                _domainSummary.value = summary
                val isTr = preferences.value.language == AppLanguage.TR
                _statusMessage.value = if (isTr) {
                    "Alan adları denetlendi: ${summary.activeCount} aktif, ${summary.cloudflareCount} Cloudflare, ${summary.updatedDomainsCount} güncellendi"
                } else {
                    "Checked domains: ${summary.activeCount} active, ${summary.cloudflareCount} Cloudflare, ${summary.updatedDomainsCount} updated"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Domain check failed", e)
                _statusMessage.value = e.localizedMessage
            } finally {
                _isCheckingDomains.value = false
            }
        }
    }

    fun toggleTargetEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                val target = targetDao.getAllOnce().find { it.id == id }
                if (target != null && target.requiresCloudflareVerification()) {
                    val isTr = preferences.value.language == AppLanguage.TR
                    _statusMessage.value = if (isTr) {
                        "${target.name} için önce Cloudflare doğrulaması yapın"
                    } else {
                        "Verify Cloudflare for ${target.name} first to enable it"
                    }
                    return@launch
                }
            }
            targetDao.setEnabled(id, enabled)
        }
    }

    fun setAllTargetsEnabled(targetIds: List<String>, enabled: Boolean) {
        if (targetIds.isEmpty()) return
        viewModelScope.launch {
            if (!enabled) {
                targetDao.setEnabledForIds(targetIds, false)
            } else {
                val all = targetDao.getAllOnce().associateBy { it.id }
                val readyIds = targetIds.filter { id ->
                    val t = all[id]
                    t != null && !t.requiresCloudflareVerification()
                }
                if (readyIds.isNotEmpty()) {
                    targetDao.setEnabledForIds(readyIds, true)
                }
                val skipped = targetIds.size - readyIds.size
                if (skipped > 0) {
                    val isTr = preferences.value.language == AppLanguage.TR
                    _statusMessage.value = if (isTr) {
                        "${readyIds.size} kaynak seçildi ($skipped site doğrulama bekliyor)"
                    } else {
                        "${readyIds.size} sources enabled ($skipped require verification)"
                    }
                }
            }
        }
    }

    fun addCustomTarget(name: String, domain: String, searchPath: String, sourceGroup: String) {
        val cleanDomain = domain.trim().removePrefix("https://").removePrefix("http://").trimEnd('/')
        if (cleanDomain.isBlank()) return
        viewModelScope.launch {
            val entity = ScrapingTargetEntity(
                id = "custom_${cleanDomain.hashCode()}",
                name = name.ifBlank { cleanDomain },
                activeDomain = cleanDomain,
                candidateDomainsCsv = cleanDomain,
                searchPathTemplate = searchPath.ifBlank { "/?s={query}" },
                categoriesCsv = if (sourceGroup == SourceGroups.COMMUNITY) "Topluluk,Özel" else "Özel",
                sourceGroup = sourceGroup,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true,
                isCustom = true
            )
            targetDao.upsert(entity)
            domainChecker.probeSingleTarget(entity)
            targetDao.disableUnverifiedCloudflare()
        }
    }

    fun updateTargetDomain(id: String, newDomain: String) {
        val cleanDomain = newDomain.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('/')
        if (cleanDomain.isBlank()) return
        viewModelScope.launch {
            targetDao.updateDomain(id, cleanDomain)
            val updated = targetDao.getAllOnce().find { it.id == id }
            if (updated != null) {
                domainChecker.probeSingleTarget(updated)
                targetDao.disableUnverifiedCloudflare()
            }
        }
    }

    fun deleteTarget(id: String) {
        viewModelScope.launch { targetDao.deleteById(id) }
    }

    fun openCloudflareTask(task: CloudflareChallengeTask) {
        _activeCloudflareTask.value = task
    }

    fun openCloudflareForTarget(target: ScrapingTargetEntity) {
        val cleanDomain = target.activeDomain.removePrefix("https://").removePrefix("http://")
        _activeCloudflareTask.value = CloudflareChallengeTask(
            targetId = target.id,
            targetName = target.name,
            domain = cleanDomain,
            challengeUrl = "https://$cleanDomain",
            sourceGroup = target.sourceGroup
        )
    }

    fun onCloudflareChallengeCleared(
        task: CloudflareChallengeTask,
        renderedHtml: String?,
        finalUrl: String?
    ) {
        viewModelScope.launch {
            _activeCloudflareTask.value = null
            _pendingCloudflareTasks.value = _pendingCloudflareTasks.value.filterNot { it.targetId == task.targetId }

            val all = targetDao.getAllOnce()
            val match = all.find { it.id == task.targetId }
            if (match != null) {
                targetDao.upsert(
                    match.copy(
                        hasValidCfCookie = true,
                        status = "ACTIVE",
                        isEnabled = true,
                        lastCheckedAt = System.currentTimeMillis()
                    )
                )
            }

            val mediaTitle = _searchQuery.value.ifBlank { task.targetName }
            val epLabel = _episodeQuery.value.ifBlank { "Genel" }
            val directComments = if (!renderedHtml.isNullOrBlank()) {
                scraperEngine.parseHtmlDirectly(
                    html = renderedHtml,
                    pageUrl = finalUrl ?: task.challengeUrl,
                    mediaTitle = mediaTitle,
                    episodeLabel = epLabel,
                    sourceName = task.targetName,
                    sourceDomain = task.domain,
                    sourceGroup = task.sourceGroup
                )
            } else emptyList()

            if (directComments.isNotEmpty()) {
                commentDao.insertIgnore(directComments)
                runSentimentForBatch(directComments, mediaTitle, epLabel)
                val isTr = preferences.value.language == AppLanguage.TR
                _statusMessage.value = if (isTr) {
                    "${task.targetName} doğrulandı ve etkinleştirildi • ${directComments.size} yorum alındı"
                } else {
                    "${task.targetName} verified & enabled • ${directComments.size} comments captured"
                }
            } else if (_searchQuery.value.isNotBlank() && match != null) {
                val prefs = prefsRepo.preferences.first()
                val res = scraperEngine.scanTargetsForMedia(
                    title = _searchQuery.value,
                    episodeLabel = _episodeQuery.value,
                    targets = listOf(match.copy(isEnabled = true, hasValidCfCookie = true)),
                    traktClientId = prefs.traktClientId,
                    imdbId = lastScanImdbId
                )
                if (res.comments.isNotEmpty()) {
                    commentDao.insertIgnore(res.comments)
                    runSentimentForBatch(res.comments, _searchQuery.value, epLabel)
                }
            }
        }
    }

    fun dismissCloudflareSheet() {
        _activeCloudflareTask.value = null
    }

    fun searchMetadata(query: String) {
        if (query.isBlank()) {
            _metadataSearchResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isSearchingMetadata.value = true
            try {
                val prefs = prefsRepo.preferences.first()
                _metadataSearchResults.value = metadataApi.searchMedia(
                    query = query,
                    omdbApiKey = prefs.omdbApiKey,
                    preferTurkish = prefs.language == AppLanguage.TR
                )
            } finally {
                _isSearchingMetadata.value = false
            }
        }
    }

    fun saveToLibrary(item: MediaItemEntity) {
        viewModelScope.launch {
            mediaDao.upsert(item.copy(isTracked = true, addedAt = System.currentTimeMillis()))
        }
    }

    fun removeFromLibrary(id: String) {
        viewModelScope.launch {
            mediaDao.deleteById(id)
        }
    }

    fun loadEpisodesForMedia(media: MediaItemEntity) {
        val tvMazeId = media.tvmazeId ?: run {
            _selectedMediaEpisodes.value = emptyList()
            return
        }
        viewModelScope.launch {
            _selectedMediaEpisodes.value = metadataApi.fetchEpisodes(tvMazeId)
        }
    }

    private fun syncContextForMedia(title: String, originalTitle: String, episodeCode: String? = null) {
        _statusMessage.value = null
        _pendingCloudflareTasks.value = emptyList()
        val titles = listOf(title, originalTitle).map { it.trim() }.filter { it.isNotBlank() }
        val matchingSnapshot = sentimentSnapshots.value
            .asReversed()
            .firstOrNull { snap ->
                val titleMatch = titles.any { t ->
                    snap.mediaTitle.equals(t, ignoreCase = true) ||
                        snap.mediaTitle.contains(t, ignoreCase = true) ||
                        t.contains(snap.mediaTitle, ignoreCase = true)
                }
                val epMatch = if (episodeCode.isNullOrBlank()) {
                    snap.episodeLabel.isBlank() || snap.episodeLabel.equals("Genel", ignoreCase = true)
                } else {
                    snap.episodeLabel.equals(episodeCode, ignoreCase = true) ||
                        snap.episodeLabel.contains(episodeCode, ignoreCase = true)
                }
                titleMatch && epMatch && snap.consensusSummary.isNotBlank()
            }
        _aiState.value = if (matchingSnapshot != null) {
            AiAnalysisUiState.Success(matchingSnapshot.consensusSummary)
        } else {
            AiAnalysisUiState.Idle
        }
    }

    fun openSeries(media: MediaItemEntity) {
        syncContextForMedia(media.title, media.originalTitle)
        _activeSeriesDetail.value = SeriesDetailData(media = media)
        _selectedSeasonNumber.value = 1
        _selectedEpisode.value = null
        val preferTr = preferences.value.language == AppLanguage.TR
        viewModelScope.launch {
            _isLoadingSeriesDetail.value = true
            try {
                val detail = if (media.mediaType.equals("MOVIE", ignoreCase = true)) {
                    val localizedMovie = metadataApi.fetchMovieTurkishDetail(media, preferTr)
                    SeriesDetailData(media = localizedMovie)
                } else {
                    metadataApi.fetchSeriesDetails(media, preferTr)
                }
                _activeSeriesDetail.value = detail
                val initialSeason = detail.seasons.firstOrNull()?.number ?: 1
                _selectedSeasonNumber.value = initialSeason
                if (preferTr) {
                    localizeSeriesDetailIfNeeded(detail, initialSeason)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load series details", e)
            } finally {
                _isLoadingSeriesDetail.value = false
            }
        }
    }

    fun openSeriesByTitle(title: String) {
        val clean = title.trim()
        if (clean.isBlank()) return
        val knownMatch = (mediaLibrary.value + _discoverCatalog.value.rows.flatMap { it.items })
            .firstOrNull { item ->
                item.title.equals(clean, ignoreCase = true) ||
                    item.originalTitle.equals(clean, ignoreCase = true)
            }
        if (knownMatch != null) {
            openSeries(knownMatch)
            return
        }
        val placeholder = MediaItemEntity(
            id = "search_${clean.lowercase().hashCode()}",
            title = clean,
            originalTitle = clean,
            mediaType = "TV",
            year = "",
            posterUrl = "",
            genresCsv = "",
            summary = "",
            isTracked = false
        )
        openSeries(placeholder)
    }

    fun openAiringTodayEpisode(item: AiringTodayItem) {
        syncContextForMedia(item.showTitle, item.showTitle, item.episodeCode)
        val initialMedia = MediaItemEntity(
            id = item.tvmazeId?.let { "tvmaze_$it" } ?: item.id,
            title = item.showTitle,
            originalTitle = item.showTitle,
            mediaType = "TV",
            year = "",
            posterUrl = item.posterUrl,
            imdbId = item.imdbId,
            tvmazeId = item.tvmazeId,
            lastEpisodeLabel = item.episodeCode,
            isTracked = false
        )
        val initialEpisode = EpisodeInfo(
            id = item.id.hashCode(),
            season = item.season,
            number = item.number,
            name = item.episodeTitle,
            airdate = "",
            imageUrl = item.posterUrl
        )
        _activeSeriesDetail.value = SeriesDetailData(
            media = initialMedia,
            networkName = item.networkName,
            episodes = listOf(initialEpisode)
        )
        _selectedSeasonNumber.value = item.season
        _selectedEpisode.value = initialEpisode

        val preferTr = preferences.value.language == AppLanguage.TR
        viewModelScope.launch {
            _isLoadingSeriesDetail.value = true
            try {
                val detail = metadataApi.fetchSeriesDetails(initialMedia, preferTr)
                _activeSeriesDetail.value = detail
                val exact = detail.episodes.find { it.season == item.season && it.number == item.number }
                if (exact != null) {
                    _selectedEpisode.value = exact
                    _selectedSeasonNumber.value = exact.season
                }
                if (preferTr) {
                    localizeSeriesDetailIfNeeded(detail, item.season)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load airing episode series", e)
            } finally {
                _isLoadingSeriesDetail.value = false
            }
        }
    }

    fun selectSeason(seasonNumber: Int) {
        _selectedSeasonNumber.value = seasonNumber
        val current = _activeSeriesDetail.value ?: return
        if (preferences.value.language == AppLanguage.TR) {
            localizeSeriesDetailIfNeeded(current, seasonNumber)
        }
    }

    fun selectEpisode(episode: EpisodeInfo) {
        _selectedSeasonNumber.value = episode.season
        _selectedEpisode.value = episode
        _activeSeriesDetail.value?.media?.let { m ->
            syncContextForMedia(m.title, m.originalTitle, episode.code)
        }
    }

    private fun localizeSeriesDetailIfNeeded(detail: SeriesDetailData, seasonNumber: Int) {
        localizationJob?.cancel()
        localizationJob = viewModelScope.launch {
            var working = _activeSeriesDetail.value ?: detail
            if (working.media.id != detail.media.id) return@launch

            // 1. Try TMDB tr-TR season episodes first when TMDB ID is available
            val tmdbId = working.tmdbId
            if (tmdbId != null && seasonNumber > 0) {
                val trSeasonEps = metadataApi.fetchTmdbSeasonEpisodes(tmdbId, seasonNumber, true)
                if (trSeasonEps.isNotEmpty()) {
                    val merged = metadataApi.mergeTmdbSeasonEpisodes(working.episodes, seasonNumber, trSeasonEps)
                    working = working.copy(episodes = merged)
                    _activeSeriesDetail.value = working
                    _selectedEpisode.value?.let { sel ->
                        merged.find { it.id == sel.id }?.let { _selectedEpisode.value = it }
                    }
                }
            }

            // 2. Translate any remaining English show/season/episode descriptions via fast Gemini flash-lite
            val toTranslate = LinkedHashMap<String, String>()
            if (working.media.summary.isNotBlank() && !sentimentAnalyzer.looksTurkish(working.media.summary)) {
                toTranslate["media_summary"] = working.media.summary
            }
            working.seasons.forEach { s ->
                if (s.summary.isNotBlank() && !sentimentAnalyzer.looksTurkish(s.summary)) {
                    toTranslate["season_${s.number}"] = s.summary
                }
            }
            working.episodes
                .filter { it.season == seasonNumber && it.summary.isNotBlank() && !sentimentAnalyzer.looksTurkish(it.summary) }
                .take(12)
                .forEach { ep ->
                    toTranslate["ep_${ep.id}"] = ep.summary
                }

            if (toTranslate.isEmpty()) return@launch
            val translated = sentimentAnalyzer.translateTextsToTurkish(toTranslate)
            if (translated.isEmpty()) return@launch

            val latest = _activeSeriesDetail.value ?: return@launch
            if (latest.media.id != detail.media.id) return@launch

            val updatedMedia = translated["media_summary"]?.let { latest.media.copy(summary = it) } ?: latest.media
            val updatedSeasons = latest.seasons.map { s ->
                translated["season_${s.number}"]?.let { s.copy(summary = it) } ?: s
            }
            val updatedEpisodes = latest.episodes.map { ep ->
                translated["ep_${ep.id}"]?.let { ep.copy(summary = it) } ?: ep
            }

            _activeSeriesDetail.value = latest.copy(
                media = updatedMedia,
                seasons = updatedSeasons,
                episodes = updatedEpisodes
            )
            _selectedEpisode.value?.let { sel ->
                updatedEpisodes.find { it.id == sel.id }?.let { _selectedEpisode.value = it }
            }
        }
    }

    fun toggleDiscoverCatalog(catalogId: String) {
        viewModelScope.launch {
            val prefs = prefsRepo.preferences.first()
            val current = prefs.enabledDiscoverCatalogs
            val updated = if (catalogId in current) {
                if (current.size <= 1) current else current - catalogId
            } else {
                current + catalogId
            }
            prefsRepo.setEnabledDiscoverCatalogs(updated)
            refreshDiscoverInternal(updated, prefs.language == AppLanguage.TR)
        }
    }

    fun setDiscoverCatalogs(catalogIds: Set<String>) {
        if (catalogIds.isEmpty()) return
        viewModelScope.launch {
            val prefs = prefsRepo.preferences.first()
            prefsRepo.setEnabledDiscoverCatalogs(catalogIds)
            refreshDiscoverInternal(catalogIds, prefs.language == AppLanguage.TR)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            prefsRepo.setLanguage(language)
            val prefs = prefsRepo.preferences.first()
            refreshDiscoverInternal(prefs.enabledDiscoverCatalogs, language == AppLanguage.TR)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setNotificationsEnabled(enabled) }
    }

    fun setCheckIntervalHours(hours: Int) {
        viewModelScope.launch {
            prefsRepo.setCheckIntervalHours(hours)
            CommentMonitorWorker.schedule(getApplication(), hours)
        }
    }

    fun saveApiKeys(traktClientId: String, omdbApiKey: String) {
        viewModelScope.launch {
            prefsRepo.setApiKeys(traktClientId, omdbApiKey)
        }
    }

    fun clearFeed() {
        viewModelScope.launch {
            commentDao.deleteAll()
            snapshotDao.deleteAll()
            _aiState.value = AiAnalysisUiState.Idle
            _lastScanReports.value = emptyList()
            _pendingCloudflareTasks.value = emptyList()
            val isTr = preferences.value.language == AppLanguage.TR
            _statusMessage.value = if (isTr) "Akış temizlendi" else "Feed cleared"
        }
    }

    fun sendTestNotification() {
        val isTr = preferences.value.language == AppLanguage.TR
        NotificationHelper.sendCommentAlert(
            context = getApplication(),
            title = if (isTr) "Yorumlar • Yeni Yorum Uyarısı" else "Yorumlar • New Comment Alert",
            body = if (isTr) {
                "Takip edilen diziler ve aktif alan adları arka planda izleniyor."
            } else {
                "Tracked shows and active domains are being monitored in the background."
            }
        )
    }
}
