package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.SentimentAnalyzerService
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.MediaItemEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.ScrapingTargetEntity
import com.example.data.local.SentimentSnapshotEntity
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferences
import com.example.data.local.YorumlarDatabase
import com.example.data.network.AiringTodayItem
import com.example.data.network.CloudflareChallengeTask
import com.example.data.network.CloudflareCookieStore
import com.example.data.network.CommentScraperEngine
import com.example.data.network.CreditPerson
import com.example.data.network.DiscoverCatalog
import com.example.data.network.DiscoveredSiteCandidate
import com.example.data.network.DiscoveryScope
import com.example.data.network.DiscoveryUiState
import com.example.data.network.DomainCheckSummary
import com.example.data.network.DomainHealthChecker
import com.example.data.network.EpisodeInfo
import com.example.data.network.MetadataApiService
import com.example.data.network.SeriesDetailData
import com.example.data.network.SiteConfigRegistry
import com.example.data.network.SiteRegistryUiState
import com.example.data.network.SourceScanReport
import com.example.i18n.AppLanguage
import com.example.worker.CommentMonitorWorker
import com.example.worker.NotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val sourceController = SourceSettingsController(
        scope = viewModelScope,
        targetDao = targetDao,
        domainChecker = domainChecker,
        preferences = preferences,
        setStatusMessage = { _statusMessage.value = it }
    )

    private lateinit var aiController: AiDecisionController
    private lateinit var syncController: CommentSyncController
    private lateinit var mediaController: MediaDetailController
    private lateinit var cloudSyncController: CloudSyncController

    init {
        CloudflareCookieStore.init(application.applicationContext)
        SiteConfigRegistry.init(application.applicationContext)
        mediaController = MediaDetailController(
            appContext = application.applicationContext,
            scope = viewModelScope,
            mediaDao = mediaDao,
            commentDao = commentDao,
            prefsRepo = prefsRepo,
            metadataApi = metadataApi,
            sentimentAnalyzer = sentimentAnalyzer,
            preferences = preferences,
            mediaLibrary = mediaLibrary,
            isFetchingRandom = { ::syncController.isInitialized && syncController.isFetchingRandom.value },
            triggerAutoSeedRandom = { syncController.discoverRandomFeedComments(isAutoSeed = true) },
            syncMediaContext = { title, orig, ep ->
                _statusMessage.value = null
                syncController.clearPendingContext()
                aiController.syncSnapshotForMedia(title, orig, ep)
            },
            setStatusMessage = { _statusMessage.value = it }
        )

        aiController = AiDecisionController(
            appContext = application.applicationContext,
            scope = viewModelScope,
            commentDao = commentDao,
            snapshotDao = snapshotDao,
            metadataApi = metadataApi,
            sentimentAnalyzer = sentimentAnalyzer,
            preferences = preferences,
            allComments = allComments,
            mediaLibrary = mediaLibrary,
            discoverCatalog = mediaController.discoverCatalog,
            sentimentSnapshots = sentimentSnapshots,
            setStatusMessage = { _statusMessage.value = it }
        )

        cloudSyncController = CloudSyncController(
            appContext = application.applicationContext,
            scope = viewModelScope,
            commentDao = commentDao,
            mediaLibrary = mediaLibrary,
            preferences = preferences,
            setStatusMessage = { _statusMessage.value = it }
        )

        syncController = CommentSyncController(
            scope = viewModelScope,
            targetDao = targetDao,
            commentDao = commentDao,
            prefsRepo = prefsRepo,
            scraperEngine = scraperEngine,
            sentimentAnalyzer = sentimentAnalyzer,
            preferences = preferences,
            mediaLibrary = mediaLibrary,
            discoverCatalog = mediaController.discoverCatalog,
            runSentimentForBatch = aiController::runSentimentForBatch,
            setStatusMessage = { _statusMessage.value = it },
            onPullSharedComments = { title, imdbId ->
                cloudSyncController.pullSharedCommentsForMedia(title, imdbId)
            },
            onUploadScrapedComments = { batch, imdbId ->
                cloudSyncController.uploadBatchIfEnabled(batch, imdbId)
            }
        )

        viewModelScope.launch {
            try {
                mediaController.preloadCachedDiscover()
                aiController.preloadCachedMoodRec()
                val applyCommunityDefaultsOnce = prefsRepo.consumeCommunityTraktLbOnlyV2Needed()
                sourceController.bootstrapTargets(applyCommunityDefaultsOnce = applyCommunityDefaultsOnce)
                val lastRuleSync = SiteConfigRegistry.state.value.lastSyncedAt
                if (lastRuleSync == 0L || System.currentTimeMillis() - lastRuleSync > 3 * 3600_000L) {
                    sourceController.syncSiteConfigsFromGitHub(silent = true)
                }
                val noisyIds = commentDao.getAllOnce()
                    .filter {
                        CommentScraperEngine.isNoiseOrBoilerplateComment(it.content) ||
                            (it.translatedContentTr.isNotBlank() &&
                                CommentScraperEngine.isSpoilerPlaceholderOnly(it.translatedContentTr))
                    }
                    .map { it.id }
                if (noisyIds.isNotEmpty()) commentDao.deleteByIds(noisyIds)

                val prefs = prefsRepo.preferences.first()
                metadataApi.updateApiKeys(prefs.tmdbApiKey, prefs.tvdbApiKey, prefs.traktClientId)
                CommentMonitorWorker.schedule(getApplication(), prefs.checkIntervalHours)
                if (prefs.language == AppLanguage.TR) {
                    val untranslated = commentDao.getAllOnce()
                        .filter { it.translatedContentTr.isBlank() && !sentimentAnalyzer.looksTurkish(it.content) }
                        .take(16)
                    if (untranslated.isNotEmpty()) {
                        syncController.autoTranslateBatchToTurkish(untranslated)
                    }
                }
                mediaController.refreshDiscoverInternal(prefs.enabledDiscoverCatalogs, prefs.language == AppLanguage.TR)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("YorumlarViewModel", "Startup initialization failed", e)
            }
        }
    }

    // Exposed StateFlows delegated to focused controllers
    val discoverCatalog: StateFlow<DiscoverCatalog> get() = mediaController.discoverCatalog
    val isLoadingDiscover: StateFlow<Boolean> get() = mediaController.isLoadingDiscover
    val selectedDiscoverGenre: StateFlow<String> get() = mediaController.selectedDiscoverGenre
    val discoverGenreJumpNonce: StateFlow<Int> get() = mediaController.discoverGenreJumpNonce
    val genreCatalogItems: StateFlow<List<MediaItemEntity>> get() = mediaController.genreCatalogItems
    val isLoadingGenre: StateFlow<Boolean> get() = mediaController.isLoadingGenre
    val metadataSearchResults: StateFlow<List<MediaItemEntity>> get() = mediaController.metadataSearchResults
    val isSearchingMetadata: StateFlow<Boolean> get() = mediaController.isSearchingMetadata
    val selectedMediaEpisodes: StateFlow<List<EpisodeInfo>> get() = mediaController.selectedMediaEpisodes
    val activeSeriesDetail: StateFlow<SeriesDetailData?> get() = mediaController.activeSeriesDetail
    val isLoadingSeriesDetail: StateFlow<Boolean> get() = mediaController.isLoadingSeriesDetail
    val selectedSeasonNumber: StateFlow<Int> get() = mediaController.selectedSeasonNumber
    val selectedEpisode: StateFlow<EpisodeInfo?> get() = mediaController.selectedEpisode
    val similarTitles: StateFlow<List<MediaItemEntity>> get() = mediaController.similarTitles
    val isLoadingSimilar: StateFlow<Boolean> get() = mediaController.isLoadingSimilar
    val selectedPerson: StateFlow<CreditPerson?> get() = mediaController.selectedPerson
    val personFilmography: StateFlow<List<MediaItemEntity>> get() = mediaController.personFilmography
    val isLoadingPersonFilmography: StateFlow<Boolean> get() = mediaController.isLoadingPersonFilmography
    val hasPreviousSeriesDetail: StateFlow<Boolean> get() = mediaController.hasPreviousSeriesDetail

    val searchQuery: StateFlow<String> get() = syncController.searchQuery
    val episodeQuery: StateFlow<String> get() = syncController.episodeQuery
    val isScanning: StateFlow<Boolean> get() = syncController.isScanning
    val scanProgress: StateFlow<ScanProgress?> get() = syncController.scanProgress
    val isFetchingRandom: StateFlow<Boolean> get() = syncController.isFetchingRandom
    val isRefreshingDigest: StateFlow<Boolean> get() = syncController.isRefreshingDigest
    val translatingCommentIds: StateFlow<Set<String>> get() = syncController.translatingCommentIds
    val lastScanReports: StateFlow<List<SourceScanReport>> get() = syncController.lastScanReports
    val pendingCloudflareTasks: StateFlow<List<CloudflareChallengeTask>> get() = syncController.pendingCloudflareTasks
    val activeCloudflareTask: StateFlow<CloudflareChallengeTask?> get() = syncController.activeCloudflareTask
    val verificationQueue: StateFlow<VerificationQueueState> get() = syncController.verificationQueue

    val aiState: StateFlow<AiAnalysisUiState> get() = aiController.aiState
    val moodRecState: StateFlow<MoodRecUiState> get() = aiController.moodRecState
    val compareState: StateFlow<CompareUiState> get() = aiController.compareState
    val compareQueue: StateFlow<List<MediaItemEntity>> get() = aiController.compareQueue

    val isCheckingDomains: StateFlow<Boolean> get() = sourceController.isCheckingDomains
    val domainSummary: StateFlow<DomainCheckSummary?> get() = sourceController.domainSummary
    val discoveryState: StateFlow<DiscoveryUiState> get() = sourceController.discoveryState
    val siteRegistryState: StateFlow<SiteRegistryUiState> get() = sourceController.siteRegistryState
    val cloudSyncState: StateFlow<CloudSyncUiState> get() = cloudSyncController.uiState

    // Discover & Media Detail actions
    fun refreshDiscover() = mediaController.refreshDiscover()
    fun loadDiscoverGenre(genreKey: String, mediaScope: String) = mediaController.loadDiscoverGenre(genreKey, mediaScope)
    fun openDiscoverWithGenre(genreKey: String) =
        mediaController.selectDiscoverGenre(genreKey, mediaScope = "ALL", jumpToDiscover = true)
    fun searchMetadata(query: String) = mediaController.searchMetadata(query)
    fun quickAddMediaByTitle(title: String) = mediaController.quickAddMediaByTitle(title)
    fun loadEpisodesForMedia(media: MediaItemEntity) = mediaController.loadEpisodesForMedia(media)
    fun openSeries(media: MediaItemEntity) = mediaController.openSeries(media, pushCurrentToBackStack = false)
    fun openRelatedSeries(media: MediaItemEntity) = mediaController.openSeries(media, pushCurrentToBackStack = true)
    fun popSeriesDetail(): Boolean = mediaController.popSeriesDetail()
    fun explorePerson(person: CreditPerson) = mediaController.explorePerson(person)
    fun dismissPersonSheet() = mediaController.dismissPersonSheet()
    fun openSeriesByTitle(title: String) = mediaController.openSeriesByTitle(title)
    fun openAiringTodayEpisode(item: AiringTodayItem) = mediaController.openAiringTodayEpisode(item)
    fun selectSeason(seasonNumber: Int) = mediaController.selectSeason(seasonNumber)
    fun selectEpisode(episode: EpisodeInfo) = mediaController.selectEpisode(episode)

    // Comment Sync, Translation & Cloudflare actions
    fun updateSearchQuery(query: String) = syncController.updateSearchQuery(query)
    fun updateEpisodeQuery(episode: String) = syncController.updateEpisodeQuery(episode)
    fun scanComments(
        titleOverride: String? = null,
        episodeOverride: String? = null,
        imdbId: String? = null,
        mediaType: String? = null
    ) = syncController.scanComments(titleOverride, episodeOverride, imdbId, mediaType)
    fun scrapeCustomLink(url: String, title: String, episode: String, saveAsSource: Boolean) =
        syncController.scrapeCustomLink(url, title, episode, saveAsSource)
    fun discoverRandomFeedComments(isAutoSeed: Boolean = false, markVisibleSeenIds: List<String> = emptyList()) =
        syncController.discoverRandomFeedComments(isAutoSeed, markVisibleSeenIds)
    fun scanWeeklyLibraryDigest() = syncController.scanWeeklyLibraryDigest()
    fun autoTranslateBatchToTurkish(comments: List<AggregatedCommentEntity>) =
        syncController.autoTranslateBatchToTurkish(comments)
    fun translateCommentToTurkish(comment: AggregatedCommentEntity) =
        syncController.translateCommentToTurkish(comment)
    fun openCloudflareTask(task: CloudflareChallengeTask) = syncController.openCloudflareTask(task)
    fun openCloudflareForTarget(target: ScrapingTargetEntity) = syncController.openCloudflareForTarget(target)
    fun startVerificationTasks(targets: List<ScrapingTargetEntity>) = syncController.startVerificationTasks(targets)
    fun startVerificationTasksForPending(tasks: List<CloudflareChallengeTask>) =
        syncController.startVerificationTasksForPending(tasks)
    fun skipCurrentVerificationTask() = syncController.skipCurrentVerificationTask()
    fun markCurrentVerificationTaskDone() = syncController.markCurrentVerificationTaskDone()
    fun onCloudflareChallengeCleared(task: CloudflareChallengeTask, renderedHtml: String?, finalUrl: String?) =
        syncController.onCloudflareChallengeCleared(task, renderedHtml, finalUrl)
    fun dismissCloudflareSheet() = syncController.dismissCloudflareSheet()

    // AI Decision & Multi-Compare actions
    fun analyzePendingOrVisibleComments(commentsToAnalyze: List<AggregatedCommentEntity>) =
        aiController.analyzePendingOrVisibleComments(commentsToAnalyze)
    fun recommendByMood(
        moodKey: String,
        moodPromptLabel: String,
        formatFilter: String = "ALL",
        lengthFilter: String = "ANY",
        excludeLibrary: Boolean = false,
        customQuery: String = ""
    ) = aiController.recommendByMood(
        moodKey = moodKey,
        moodPromptLabel = moodPromptLabel,
        formatFilter = formatFilter,
        lengthFilter = lengthFilter,
        excludeLibrary = excludeLibrary,
        customQuery = customQuery
    )
    fun isInCompareQueue(media: MediaItemEntity): Boolean = aiController.isInCompareQueue(media)
    fun toggleCompareQueue(media: MediaItemEntity) = aiController.toggleCompareQueue(media)
    fun addToCompareQueue(media: MediaItemEntity) = aiController.addToCompareQueue(media)
    fun removeFromCompareQueue(mediaId: String) = aiController.removeFromCompareQueue(mediaId)
    fun clearCompareQueue() = aiController.clearCompareQueue()
    fun compareQueuedTitles() = aiController.compareQueuedTitles()
    fun compareTitles(items: List<MediaItemEntity>) = aiController.compareTitles(items)
    fun clearComparison() = aiController.clearComparison()

    // Source & Domain actions
    fun checkAllDomains() = sourceController.checkAllDomains()
    fun repairFailingDomains(siteNames: List<String>) = sourceController.repairTargetsByNames(siteNames)
    fun toggleTargetEnabled(id: String, enabled: Boolean) = sourceController.toggleTargetEnabled(id, enabled)
    fun setAllTargetsEnabled(targetIds: List<String>, enabled: Boolean) =
        sourceController.setAllTargetsEnabled(targetIds, enabled)
    fun addCustomTarget(name: String, domain: String, searchPath: String, sourceGroup: String) =
        sourceController.addCustomTarget(name, domain, searchPath, sourceGroup)
    fun updateTargetDomain(id: String, newDomain: String) = sourceController.updateTargetDomain(id, newDomain)
    fun deleteTarget(id: String) = sourceController.deleteTarget(id)
    fun discoverNewSites(scope: DiscoveryScope, seedTitle: String) = sourceController.discoverNewSites(scope, seedTitle)
    fun addDiscoveredSite(candidate: DiscoveredSiteCandidate) = sourceController.addDiscoveredSite(candidate)
    fun dismissDiscoveredSite(domain: String) = sourceController.dismissDiscoveredSite(domain)
    fun syncSiteConfigsFromGitHub() = sourceController.syncSiteConfigsFromGitHub(silent = false)
    fun syncSiteConfigsFromFirestore() = cloudSyncController.syncSiteConfigsFromFirestore(targetDao, silent = false)

    // Library, Game Stats & Preferences actions
    fun toggleFavoriteComment(comment: AggregatedCommentEntity) {
        viewModelScope.launch { commentDao.setFavorite(comment.id, !comment.isFavorite) }
    }

    fun saveToLibrary(item: MediaItemEntity) {
        viewModelScope.launch { mediaDao.upsert(item.copy(isTracked = true, addedAt = System.currentTimeMillis())) }
    }

    fun removeFromLibrary(id: String) {
        viewModelScope.launch { mediaDao.deleteById(id) }
    }

    fun recordGameAnswer(isCorrect: Boolean, currentStreak: Int) {
        viewModelScope.launch { prefsRepo.recordGameAnswer(isCorrect, currentStreak) }
    }

    fun recordHigherLowerStreak(currentStreak: Int) {
        viewModelScope.launch { prefsRepo.recordHigherLowerStreak(currentStreak) }
    }

    fun recordYearDuelStreak(currentStreak: Int) {
        viewModelScope.launch { prefsRepo.recordYearDuelStreak(currentStreak) }
    }

    fun recordClueLadderScore(score: Int) {
        viewModelScope.launch { prefsRepo.recordClueLadderScore(score) }
    }

    fun recordRatingGuesserScore(score: Int) {
        viewModelScope.launch { prefsRepo.recordRatingGuesserScore(score) }
    }

    fun saveDailyChallenge(dateKey: String, resultsCsv: String) {
        viewModelScope.launch { prefsRepo.saveDailyChallenge(dateKey, resultsCsv) }
    }

    fun hideMediaTitle(title: String) {
        val clean = title.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            prefsRepo.hideMediaTitle(clean)
            val isTr = preferences.value.language == AppLanguage.TR
            _statusMessage.value = if (isTr) "\"$clean\" akıştan gizlendi" else "Hidden \"$clean\" from Feed"
        }
    }

    fun clearHiddenMediaTitles() {
        viewModelScope.launch {
            prefsRepo.clearHiddenMediaTitles()
            val isTr = preferences.value.language == AppLanguage.TR
            _statusMessage.value = if (isTr) "Gizlenen tüm yapımlar geri getirildi" else "All hidden titles restored"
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
            mediaController.refreshDiscoverInternal(updated, prefs.language == AppLanguage.TR)
        }
    }

    fun setDiscoverCatalogs(catalogIds: Set<String>) {
        if (catalogIds.isEmpty()) return
        viewModelScope.launch {
            val prefs = prefsRepo.preferences.first()
            prefsRepo.setEnabledDiscoverCatalogs(catalogIds)
            mediaController.refreshDiscoverInternal(catalogIds, prefs.language == AppLanguage.TR)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            prefsRepo.setLanguage(language)
            val prefs = prefsRepo.preferences.first()
            mediaController.refreshDiscoverInternal(prefs.enabledDiscoverCatalogs, language == AppLanguage.TR)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setHeaderTitleOnRight(onRight: Boolean) {
        viewModelScope.launch { prefsRepo.setHeaderTitleOnRight(onRight) }
    }

    fun markHeaderCycleHintSeen() {
        if (preferences.value.hasSeenHeaderCycleHint) return
        viewModelScope.launch { prefsRepo.setHasSeenHeaderCycleHint(true) }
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

    fun saveApiKeys(tmdbApiKey: String, tvdbApiKey: String, omdbApiKey: String, traktClientId: String) {
        viewModelScope.launch {
            prefsRepo.setApiKeys(tmdbApiKey, tvdbApiKey, omdbApiKey, traktClientId)
            metadataApi.updateApiKeys(tmdbApiKey, tvdbApiKey, traktClientId)
            val prefs = prefsRepo.preferences.first()
            mediaController.refreshDiscoverInternal(prefs.enabledDiscoverCatalogs, prefs.language == AppLanguage.TR)
        }
    }

    fun clearFeed() {
        viewModelScope.launch {
            commentDao.deleteAll()
            snapshotDao.deleteAll()
            aiController.resetAiState()
            syncController.clearReportsAndTasks()
            val isTr = preferences.value.language == AppLanguage.TR
            _statusMessage.value = if (isTr) "Akış temizlendi" else "Feed cleared"
        }
    }

    fun setCloudAutoSyncEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setCloudAutoSyncEnabled(enabled) }
    }

    fun syncSharedCommentsNow() = cloudSyncController.syncLocalCommentsNow()
    fun onCloudAuthSuccess() = cloudSyncController.onCloudAuthSuccess()
    fun onCloudAuthError(message: String) = cloudSyncController.setAuthError(message)
    fun onCloudSignedOut() = cloudSyncController.onSignedOut()

    fun sendTestNotification() {
        val isTr = preferences.value.language == AppLanguage.TR
        NotificationHelper.sendCommentAlert(
            context = getApplication(),
            title = if (isTr) "Yorumlar • Yeni Yorum Uyarısı" else "Yorumlar • New Comment Alert",
            body = if (isTr) "Takip edilen diziler ve aktif alan adları arka planda izleniyor."
            else "Tracked shows and active domains are being monitored in the background."
        )
    }

    override fun onCleared() {
        if (::cloudSyncController.isInitialized) {
            cloudSyncController.detach()
        }
        super.onCleared()
    }
}
