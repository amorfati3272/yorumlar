package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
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
import com.example.data.network.CloudflareChallengeTask
import com.example.data.network.CommentScraperEngine
import com.example.data.network.DomainCheckSummary
import com.example.data.network.DomainHealthChecker
import com.example.data.network.EpisodeInfo
import com.example.data.network.MetadataApiService
import com.example.i18n.AppLanguage
import com.example.worker.CommentMonitorWorker
import com.example.worker.NotificationHelper
import kotlinx.coroutines.CancellationException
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

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _episodeQuery = MutableStateFlow("")
    val episodeQuery: StateFlow<String> = _episodeQuery.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _isCheckingDomains = MutableStateFlow(false)
    val isCheckingDomains: StateFlow<Boolean> = _isCheckingDomains.asStateFlow()

    private val _domainSummary = MutableStateFlow<DomainCheckSummary?>(null)
    val domainSummary: StateFlow<DomainCheckSummary?> = _domainSummary.asStateFlow()

    private val _aiState = MutableStateFlow<AiAnalysisUiState>(AiAnalysisUiState.Idle)
    val aiState: StateFlow<AiAnalysisUiState> = _aiState.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _activeCloudflareTask = MutableStateFlow<CloudflareChallengeTask?>(null)
    val activeCloudflareTask: StateFlow<CloudflareChallengeTask?> = _activeCloudflareTask.asStateFlow()

    private val _pendingCloudflareQueue = MutableStateFlow<List<CloudflareChallengeTask>>(emptyList())

    private val _metadataSearchResults = MutableStateFlow<List<MediaItemEntity>>(emptyList())
    val metadataSearchResults: StateFlow<List<MediaItemEntity>> = _metadataSearchResults.asStateFlow()

    private val _isSearchingMetadata = MutableStateFlow(false)
    val isSearchingMetadata: StateFlow<Boolean> = _isSearchingMetadata.asStateFlow()

    private val _selectedMediaEpisodes = MutableStateFlow<List<EpisodeInfo>>(emptyList())
    val selectedMediaEpisodes: StateFlow<List<EpisodeInfo>> = _selectedMediaEpisodes.asStateFlow()

    private var lastScanImdbId: String? = null

    init {
        viewModelScope.launch {
            targetDao.insertAllIgnore(YorumlarDatabase.defaultTargets())
            val prefs = prefsRepo.preferences.first()
            CommentMonitorWorker.schedule(getApplication(), prefs.checkIntervalHours)
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateEpisodeQuery(episode: String) {
        _episodeQuery.value = episode
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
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
            try {
                val enabled = targetDao.getEnabledOnce()
                val prefs = prefsRepo.preferences.first()
                val result = scraperEngine.scanTargetsForMedia(
                    title = title,
                    episodeLabel = episode,
                    targets = enabled,
                    traktClientId = prefs.traktClientId,
                    imdbId = imdbId
                )

                if (result.comments.isNotEmpty()) {
                    commentDao.insertIgnore(result.comments)
                    runSentimentForBatch(result.comments, title, episode.ifBlank { "Genel" })
                }

                if (result.cloudflareTasks.isNotEmpty()) {
                    val queue = result.cloudflareTasks
                    _activeCloudflareTask.value = queue.first()
                    _pendingCloudflareQueue.value = queue.drop(1)
                }

                val isTr = prefs.language == AppLanguage.TR
                _statusMessage.value = if (isTr) {
                    "${result.sourcesScanned} kaynak tarandı • ${result.comments.size} yorum bulundu"
                } else {
                    "Scanned ${result.sourcesScanned} sources • ${result.comments.size} comments found"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Scan failed", e)
                _statusMessage.value = e.localizedMessage
            } finally {
                _isScanning.value = false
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
                    sourceName = host
                )

                if (result.comments.isNotEmpty()) {
                    commentDao.insertIgnore(result.comments)
                    runSentimentForBatch(result.comments, resolvedTitle, episode.ifBlank { "Genel" })
                }

                if (result.cloudflareTasks.isNotEmpty()) {
                    _activeCloudflareTask.value = result.cloudflareTasks.first()
                    _pendingCloudflareQueue.value = result.cloudflareTasks.drop(1)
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini sentiment failed", e)
            _aiState.value = AiAnalysisUiState.Error(
                e.localizedMessage ?: "Sentiment analysis failed"
            )
        }
    }

    fun checkAllDomains() {
        viewModelScope.launch {
            _isCheckingDomains.value = true
            try {
                val summary = domainChecker.checkAndAutoUpdateAll()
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
            targetDao.setEnabled(id, enabled)
        }
    }

    fun addCustomTarget(name: String, domain: String, searchPath: String, category: String) {
        val cleanDomain = domain.trim().removePrefix("https://").removePrefix("http://").trimEnd('/')
        if (cleanDomain.isBlank()) return
        viewModelScope.launch {
            val entity = ScrapingTargetEntity(
                id = "custom_${cleanDomain.hashCode()}",
                name = name.ifBlank { cleanDomain },
                activeDomain = cleanDomain,
                candidateDomainsCsv = cleanDomain,
                searchPathTemplate = searchPath.ifBlank { "/?s={query}" },
                categoriesCsv = category.ifBlank { "Özel" },
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true,
                isCustom = true
            )
            targetDao.upsert(entity)
            domainChecker.probeSingleTarget(entity)
        }
    }

    fun deleteTarget(id: String) {
        viewModelScope.launch { targetDao.deleteById(id) }
    }

    fun openCloudflareForTarget(target: ScrapingTargetEntity) {
        val cleanDomain = target.activeDomain.removePrefix("https://").removePrefix("http://")
        _activeCloudflareTask.value = CloudflareChallengeTask(
            targetId = target.id,
            targetName = target.name,
            domain = cleanDomain,
            challengeUrl = "https://$cleanDomain"
        )
    }

    fun onCloudflareChallengeCleared(task: CloudflareChallengeTask) {
        viewModelScope.launch {
            val all = targetDao.getAllOnce()
            val match = all.find { it.id == task.targetId }
            if (match != null) {
                targetDao.upsert(
                    match.copy(
                        hasValidCfCookie = true,
                        status = "ACTIVE",
                        lastCheckedAt = System.currentTimeMillis()
                    )
                )
            }

            // Advance queue or rescan target immediately
            val nextQueue = _pendingCloudflareQueue.value
            if (nextQueue.isNotEmpty()) {
                _activeCloudflareTask.value = nextQueue.first()
                _pendingCloudflareQueue.value = nextQueue.drop(1)
            } else {
                _activeCloudflareTask.value = null
            }

            // Re-run scrape on the cleared URL/target
            if (_searchQuery.value.isNotBlank() && match != null) {
                val prefs = prefsRepo.preferences.first()
                val res = scraperEngine.scanTargetsForMedia(
                    title = _searchQuery.value,
                    episodeLabel = _episodeQuery.value,
                    targets = listOf(match.copy(isEnabled = true)),
                    traktClientId = prefs.traktClientId,
                    imdbId = lastScanImdbId
                )
                if (res.comments.isNotEmpty()) {
                    commentDao.insertIgnore(res.comments)
                    runSentimentForBatch(res.comments, _searchQuery.value, _episodeQuery.value.ifBlank { "Genel" })
                }
            } else if (task.challengeUrl.isNotBlank()) {
                val res = scraperEngine.scrapeCustomUrl(
                    url = task.challengeUrl,
                    mediaTitle = _searchQuery.value.ifBlank { task.targetName },
                    episodeLabel = _episodeQuery.value.ifBlank { "Genel" },
                    sourceName = task.targetName
                )
                if (res.comments.isNotEmpty()) {
                    commentDao.insertIgnore(res.comments)
                }
            }
        }
    }

    fun dismissCloudflareSheet() {
        _activeCloudflareTask.value = null
        _pendingCloudflareQueue.value = emptyList()
    }

    fun searchMetadata(query: String) {
        if (query.isBlank()) {
            _metadataSearchResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isSearchingMetadata.value = true
            try {
                val omdbKey = prefsRepo.preferences.first().omdbApiKey
                _metadataSearchResults.value = metadataApi.searchMedia(query, omdbKey)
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

    fun updateSelectedEpisodeForMedia(media: MediaItemEntity, episodeCode: String) {
        viewModelScope.launch {
            mediaDao.upsert(media.copy(lastEpisodeLabel = episodeCode))
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { prefsRepo.setLanguage(language) }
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
