package com.example.ui.viewmodel

import android.util.Log
import com.example.data.ai.SentimentAnalyzerService
import com.example.data.cloud.withCanonicalFields
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.CommentDao
import com.example.data.local.MediaItemEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.ScrapingTargetDao
import com.example.data.local.ScrapingTargetEntity
import com.example.data.local.SourceGroups
import com.example.data.local.UserPreferences
import com.example.data.network.CloudflareChallengeTask
import com.example.data.network.CloudflareCookieStore
import com.example.data.network.CommentScraperEngine
import com.example.data.network.DiscoverCatalog
import com.example.data.network.DomainHealthChecker
import com.example.data.network.SourceScanReport
import com.example.i18n.AppLanguage
import com.example.ui.components.isActualDomainFailure
import com.example.ui.components.requiresCloudflareVerification
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val SYNC_TAG = "CommentSyncController"

data class ScanProgress(
    val completed: Int = 0,
    val total: Int = 0,
    val foundComments: Int = 0,
    val title: String = ""
)

data class VerificationQueueState(
    val tasks: List<CloudflareChallengeTask> = emptyList(),
    val currentIndex: Int = 0,
    val completedCount: Int = 0,
    val skippedCount: Int = 0
) {
    val isActive: Boolean get() = tasks.isNotEmpty() && currentIndex in tasks.indices
    val totalCount: Int get() = tasks.size
    val displayPosition: Int get() = (currentIndex + 1).coerceAtMost(tasks.size.coerceAtLeast(1))
}

private data class RandomSeedTitle(
    val title: String,
    val imdbId: String? = null
)

internal class CommentSyncController(
    private val scope: CoroutineScope,
    private val targetDao: ScrapingTargetDao,
    private val commentDao: CommentDao,
    private val prefsRepo: PreferencesRepository,
    private val scraperEngine: CommentScraperEngine,
    private val sentimentAnalyzer: SentimentAnalyzerService,
    private val preferences: StateFlow<UserPreferences>,
    private val mediaLibrary: StateFlow<List<MediaItemEntity>>,
    private val discoverCatalog: StateFlow<DiscoverCatalog>,
    private val runSentimentForBatch: suspend (List<AggregatedCommentEntity>, String, String) -> Unit,
    private val setStatusMessage: (String?) -> Unit,
    private val onPullSharedComments: suspend (title: String, imdbId: String?) -> List<AggregatedCommentEntity> = { _, _ -> emptyList() },
    private val onUploadScrapedComments: (List<AggregatedCommentEntity>, String?) -> Unit = { _, _ -> }
) {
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

    private val _lastScanReports = MutableStateFlow<List<SourceScanReport>>(emptyList())
    val lastScanReports: StateFlow<List<SourceScanReport>> = _lastScanReports.asStateFlow()

    private val _pendingCloudflareTasks = MutableStateFlow<List<CloudflareChallengeTask>>(emptyList())
    val pendingCloudflareTasks: StateFlow<List<CloudflareChallengeTask>> = _pendingCloudflareTasks.asStateFlow()

    private val _activeCloudflareTask = MutableStateFlow<CloudflareChallengeTask?>(null)
    val activeCloudflareTask: StateFlow<CloudflareChallengeTask?> = _activeCloudflareTask.asStateFlow()

    private val _verificationQueue = MutableStateFlow(VerificationQueueState())
    val verificationQueue: StateFlow<VerificationQueueState> = _verificationQueue.asStateFlow()

    private var lastScanImdbId: String? = null
    private val scannedTargetsByQuery = mutableMapOf<String, MutableSet<String>>()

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

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateEpisodeQuery(episode: String) {
        _episodeQuery.value = episode
    }

    fun clearPendingContext() {
        _pendingCloudflareTasks.value = emptyList()
    }

    fun clearReportsAndTasks() {
        _lastScanReports.value = emptyList()
        _pendingCloudflareTasks.value = emptyList()
        scannedTargetsByQuery.clear()
    }

    fun discoverRandomFeedComments(
        isAutoSeed: Boolean = false,
        markVisibleSeenIds: List<String> = emptyList()
    ) {
        if (_isFetchingRandom.value) return
        scope.launch {
            _isFetchingRandom.value = true
            try {
                if (!isAutoSeed && markVisibleSeenIds.isNotEmpty()) {
                    commentDao.markSeenInFeed(markVisibleSeenIds)
                }

                val catalogSeeds = discoverCatalog.value.rows
                    .flatMap { it.items }
                    .map { RandomSeedTitle(it.title, it.imdbId) }
                val airingSeeds = discoverCatalog.value.airingToday
                    .map { RandomSeedTitle(it.showTitle, it.imdbId) }
                val combinedPool = (catalogSeeds + airingSeeds + curatedRandomSeeds)
                    .filter { it.title.isNotBlank() }
                    .distinctBy { it.title.lowercase() }
                if (combinedPool.isEmpty()) return@launch

                val prefs = prefsRepo.preferences.first()
                val hiddenLower = prefs.hiddenMediaTitles
                val allExisting = commentDao.getAllOnce()
                val existingIds = allExisting.map { it.id }.toSet()
                val existingFingerprints = allExisting.map { CommentScraperEngine.commentFingerprint(it) }.toSet()
                val existingSourcesByTitle = allExisting
                    .groupBy { it.mediaTitle.trim().lowercase() }
                    .mapValues { (_, list) -> list.map { it.sourceName.trim().lowercase() }.toSet() }
                val recentlyUsedTitles = allExisting.map { it.mediaTitle.lowercase() }.toSet()

                val visiblePool = combinedPool.filterNot { it.title.lowercase() in hiddenLower }
                if (visiblePool.isEmpty()) return@launch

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
                    "trakt", "rottentomatoes", "metacritic", "sinemalar", "eksisozluk"
                )
                val chosenTargets = (
                    readyTargets.filter { it.id in fastPriorityIds } +
                        readyTargets.filterNot { it.id in fastPriorityIds }.shuffled()
                    ).distinctBy { it.id }.take(10)
                if (chosenTargets.isEmpty()) return@launch

                val collected = coroutineScope {
                    chosenMedia.map { seed ->
                        async {
                            runCatching {
                                val alreadyHasSources = existingSourcesByTitle[seed.title.trim().lowercase()].orEmpty()
                                val seedTargets = chosenTargets.filterNot { it.name.trim().lowercase() in alreadyHasSources }
                                if (seedTargets.isEmpty()) return@async emptyList()
                                val res = scraperEngine.scanTargetsForMedia(
                                    title = seed.title,
                                    episodeLabel = "",
                                    targets = seedTargets,
                                    traktClientId = prefs.traktClientId,
                                    tmdbApiKey = prefs.tmdbApiKey,
                                    imdbId = seed.imdbId,
                                    existingCommentIds = existingIds,
                                    existingCommentFingerprints = existingFingerprints,
                                    allowHeadlessWebView = !isAutoSeed
                                )
                                res.comments
                                    .filterNot { c ->
                                        c.id in existingIds ||
                                            CommentScraperEngine.commentFingerprint(c) in existingFingerprints
                                    }
                                    .filterNot { CommentScraperEngine.isNoiseOrBoilerplateComment(it.content) }
                                    .shuffled()
                                    .take(2)
                            }.getOrDefault(emptyList())
                        }
                    }.awaitAll().flatten()
                }

                if (collected.isNotEmpty()) {
                    val shuffled = collected.shuffled().map { it.withCanonicalFields() }
                    commentDao.insertIgnore(shuffled)
                    onUploadScrapedComments(shuffled, null)
                    if (prefs.language == AppLanguage.TR) {
                        autoTranslateBatchToTurkish(shuffled)
                    }
                    if (!isAutoSeed) {
                        val isTr = prefs.language == AppLanguage.TR
                        val distinctShows = collected.map { it.mediaTitle }.distinct().size
                        setStatusMessage(
                            if (isTr) "$distinctShows farklı yapımdan ${collected.size} yeni yorum getirildi"
                            else "Fetched ${collected.size} fresh reviews across $distinctShows titles"
                        )
                    }
                } else if (!isAutoSeed) {
                    val isTr = prefs.language == AppLanguage.TR
                    setStatusMessage(
                        if (isTr) "Yeni rastgele yorum bulunamadı, tekrar dokunun"
                        else "No new random reviews found, tap again"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(SYNC_TAG, "Random feed discovery failed", e)
            } finally {
                _isFetchingRandom.value = false
            }
        }
    }

    fun scanWeeklyLibraryDigest() {
        if (_isRefreshingDigest.value) return
        val tracked = mediaLibrary.value.take(4)
        if (tracked.isEmpty()) return
        scope.launch {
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
                                    tmdbApiKey = prefs.tmdbApiKey,
                                    imdbId = media.imdbId
                                )
                                res.comments
                                    .filterNot { CommentScraperEngine.isNoiseOrBoilerplateComment(it.content) }
                                    .take(4)
                            }.getOrDefault(emptyList())
                        }
                    }.awaitAll().flatten()
                }
                val isTr = prefs.language == AppLanguage.TR
                if (collected.isNotEmpty()) {
                    val canonicalCollected = collected.map { it.withCanonicalFields() }
                    commentDao.insertIgnore(canonicalCollected)
                    if (isTr) autoTranslateBatchToTurkish(canonicalCollected)
                    setStatusMessage(
                        if (isTr) "Kitaplığından ${collected.size} yeni yorum getirildi"
                        else "Fetched ${collected.size} fresh reviews for your Library"
                    )
                } else {
                    setStatusMessage(
                        if (isTr) "Kitaplığındaki yapımlar için yeni yorum bulunamadı"
                        else "No new reviews found for your tracked titles"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(SYNC_TAG, "Weekly library digest refresh failed", e)
            } finally {
                _isRefreshingDigest.value = false
            }
        }
    }

    fun autoTranslateBatchToTurkish(comments: List<AggregatedCommentEntity>) {
        if (preferences.value.language != AppLanguage.TR) return
        val pending = comments
            .filter {
                val isAlreadyTurkish = if (it.languageCode.isNotBlank()) {
                    it.languageCode.equals("tr", ignoreCase = true)
                } else {
                    sentimentAnalyzer.looksTurkish(it.content)
                }
                it.translatedContentTr.isBlank() &&
                    it.id !in _translatingCommentIds.value &&
                    !isAlreadyTurkish
            }
            .distinctBy { it.id }
            .take(16)
        if (pending.isEmpty()) return

        scope.launch {
            val ids = pending.map { it.id }.toSet()
            _translatingCommentIds.value = _translatingCommentIds.value + ids
            try {
                val translatedMap = sentimentAnalyzer.translateTextsToTurkish(
                    pending.associate { it.id to it.content }
                )
                translatedMap.forEach { (id, tr) ->
                    if (tr.isNotBlank()) commentDao.updateTranslation(id, tr)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(SYNC_TAG, "Batch Turkish translation failed", e)
            } finally {
                _translatingCommentIds.value = _translatingCommentIds.value - ids
            }
        }
    }

    fun translateCommentToTurkish(comment: AggregatedCommentEntity) {
        if (comment.translatedContentTr.isNotBlank()) return
        if (comment.id in _translatingCommentIds.value) return
        scope.launch {
            _translatingCommentIds.value = _translatingCommentIds.value + comment.id
            try {
                val map = sentimentAnalyzer.translateTextsToTurkish(mapOf(comment.id to comment.content))
                map[comment.id]?.takeIf { it.isNotBlank() }?.let {
                    commentDao.updateTranslation(comment.id, it)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(SYNC_TAG, "Comment translation failed", e)
            } finally {
                _translatingCommentIds.value = _translatingCommentIds.value - comment.id
            }
        }
    }

    fun scanComments(
        titleOverride: String? = null,
        episodeOverride: String? = null,
        imdbId: String? = null,
        mediaType: String? = null
    ) {
        val title = (titleOverride ?: _searchQuery.value).trim()
        if (title.isBlank()) return
        val episode = (episodeOverride ?: _episodeQuery.value).trim()
        _searchQuery.value = title
        _episodeQuery.value = episode
        lastScanImdbId = imdbId

        scope.launch {
            _isScanning.value = true
            setStatusMessage(null)
            _lastScanReports.value = emptyList()
            _pendingCloudflareTasks.value = emptyList()
            try {
                val allEnabled = targetDao.getEnabledOnce()
                    .filter { CommentScraperEngine.isTargetCompatibleWithMediaType(it, mediaType) }
                val prefs = prefsRepo.preferences.first()
                val isTr = prefs.language == AppLanguage.TR
                val allExisting = commentDao.getAllOnce()
                val existingIds = allExisting.map { it.id }.toSet()
                val existingFingerprints = allExisting.map { CommentScraperEngine.commentFingerprint(it) }.toSet()

                val normalizedEpisode = episode.ifBlank { "Genel" }
                val queryKey = "${title.lowercase()}|${normalizedEpisode.lowercase()}"
                val alreadyScannedIds = scannedTargetsByQuery[queryKey].orEmpty()
                val alreadySavedSourceNames = allExisting
                    .filter { c ->
                        val titleMatches = c.mediaTitle.equals(title, ignoreCase = true)
                        val epMatches = if (episode.isBlank()) {
                            c.episodeLabel.isBlank() || c.episodeLabel.equals("Genel", ignoreCase = true)
                        } else {
                            c.episodeLabel.equals(episode, ignoreCase = true) ||
                                c.episodeLabel.contains(episode, ignoreCase = true)
                        }
                        titleMatches && epMatches
                    }
                    .map { it.sourceName.trim().lowercase() }
                    .toSet()

                val targetsToScan = allEnabled.filterNot { target ->
                    target.id in alreadyScannedIds || target.name.trim().lowercase() in alreadySavedSourceNames
                }

                if (targetsToScan.isEmpty()) {
                    _isScanning.value = false
                    _scanProgress.value = null
                    setStatusMessage(
                        if (isTr) "$title için uygun kaynaklar zaten tarandı • Yeni yorum yok"
                        else "All eligible sources already scanned for $title • No new comments"
                    )
                    return@launch
                }

                _scanProgress.value = ScanProgress(0, targetsToScan.size, 0, title)
                val result = scraperEngine.scanTargetsForMedia(
                    title = title,
                    episodeLabel = episode,
                    targets = targetsToScan,
                    traktClientId = prefs.traktClientId,
                    tmdbApiKey = prefs.tmdbApiKey,
                    imdbId = imdbId,
                    mediaType = mediaType,
                    existingCommentIds = existingIds,
                    existingCommentFingerprints = existingFingerprints,
                    onSourceCompleted = { done, total, found ->
                        _scanProgress.value = ScanProgress(done, total, found, title)
                    }
                )

                val mergedCfTasks = result.cloudflareTasks.distinctBy { it.targetId }
                val mergedReports = result.reports.distinctBy { it.targetId }
                _lastScanReports.value = mergedReports
                _pendingCloudflareTasks.value = mergedCfTasks

                val coveredTargetIds = scannedTargetsByQuery.getOrPut(queryKey) { mutableSetOf() }
                mergedReports.forEach { report ->
                    if (!report.needsCloudflare && (report.commentCount > 0 || !isActualDomainFailure(report.error))) {
                        coveredTargetIds.add(report.targetId)
                    }
                }

                val now = System.currentTimeMillis()
                result.reports.forEach { report ->
                    val existing = allEnabled.find { it.id == report.targetId } ?: return@forEach
                    val cleanResolved = DomainHealthChecker.cleanHost(report.resolvedDomain.orEmpty())
                        .ifBlank { existing.activeDomain }
                    val domainChanged = cleanResolved.isNotBlank() &&
                        !cleanResolved.equals(existing.activeDomain, ignoreCase = true)
                    val hasCfCookieNow = CloudflareCookieStore.hasClearanceCookie(cleanResolved)

                    when {
                        report.needsCloudflare -> {
                            targetDao.upsert(
                                existing.copy(
                                    activeDomain = cleanResolved,
                                    protectionType = "CLOUDFLARE",
                                    status = "CLOUDFLARE",
                                    hasValidCfCookie = hasCfCookieNow,
                                    lastCheckedAt = now
                                )
                            )
                        }
                        report.commentCount > 0 || !isActualDomainFailure(report.error) -> {
                            val wasBlockedOrShifted = domainChanged ||
                                existing.status == "CLOUDFLARE" ||
                                existing.status == "OFFLINE" ||
                                existing.status == "UNKNOWN"
                            if (wasBlockedOrShifted || report.commentCount > 0) {
                                val nextStatus = if (domainChanged) "REDIRECTED" else "ACTIVE"
                                targetDao.upsert(
                                    existing.copy(
                                        activeDomain = cleanResolved,
                                        status = nextStatus,
                                        hasValidCfCookie = existing.hasValidCfCookie ||
                                            existing.protectionType.equals("CLOUDFLARE", ignoreCase = true) ||
                                            hasCfCookieNow,
                                        lastCheckedAt = now
                                    )
                                )
                            }
                        }
                        else -> {
                            val lowerErr = report.error.orEmpty().lowercase()
                            if (lowerErr.contains("unable to resolve") ||
                                lowerErr.contains("unknownhost") ||
                                lowerErr.contains("blocked/seized") ||
                                lowerErr.contains("unreachable")
                            ) {
                                targetDao.upsert(
                                    existing.copy(
                                        activeDomain = cleanResolved,
                                        status = "OFFLINE",
                                        lastCheckedAt = now
                                    )
                                )
                            }
                        }
                    }
                }

                val newComments = result.comments.filter { comment ->
                    comment.id !in existingIds &&
                        CommentScraperEngine.commentFingerprint(comment) !in existingFingerprints
                }

                // End scanning progress UI immediately before AI analysis & background cloud sync
                _isScanning.value = false
                _scanProgress.value = null

                val cfCount = mergedCfTasks.size
                val failedCount = result.reports.count {
                    !it.needsCloudflare && it.commentCount == 0 && isActualDomainFailure(it.error)
                }
                val localizedNote = if (result.turkishTitle.isNotBlank() &&
                    result.originalTitle.isNotBlank() &&
                    !result.turkishTitle.equals(result.originalTitle, ignoreCase = true)
                ) {
                    "TR: ${result.turkishTitle} / Global: ${result.originalTitle} • "
                } else ""

                setStatusMessage(
                    if (isTr) {
                        buildString {
                            append(localizedNote)
                            append("${result.sourcesScanned} kaynak tarandı • ")
                            if (newComments.isNotEmpty()) {
                                append("${newComments.size} yeni yorum bulundu")
                            } else {
                                append("Yeni yorum bulunamadı")
                            }
                            if (failedCount > 0) append(" • $failedCount kaynakta bağlantı hatası")
                            if (cfCount > 0) append(" • $cfCount Cloudflare doğrulaması bekliyor")
                        }
                    } else {
                        buildString {
                            append(localizedNote)
                            append("Scanned ${result.sourcesScanned} sources • ")
                            if (newComments.isNotEmpty()) {
                                append("${newComments.size} new comments found")
                            } else {
                                append("No new comments found")
                            }
                            if (failedCount > 0) append(" • $failedCount domain errors")
                            if (cfCount > 0) append(" • $cfCount awaiting Cloudflare verification")
                        }
                    }
                )

                val sharedPulled = onPullSharedComments(title, imdbId)
                if (sharedPulled.isNotEmpty() && prefs.language == AppLanguage.TR) {
                    autoTranslateBatchToTurkish(sharedPulled)
                }

                if (newComments.isNotEmpty()) {
                    val canonicalNew = newComments.map { it.withCanonicalFields() }
                    commentDao.insertIgnore(canonicalNew)
                    onUploadScrapedComments(canonicalNew, imdbId)
                    if (prefs.language == AppLanguage.TR) autoTranslateBatchToTurkish(canonicalNew)
                    runSentimentForBatch(canonicalNew, title, normalizedEpisode)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(SYNC_TAG, "Scan failed", e)
                setStatusMessage(e.localizedMessage)
            } finally {
                _isScanning.value = false
                _scanProgress.value = null
            }
        }
    }

    fun scrapeCustomLink(url: String, title: String, episode: String, saveAsSource: Boolean) {
        if (url.isBlank()) return
        scope.launch {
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
                    val canonicalCustom = result.comments.map { it.withCanonicalFields() }
                    commentDao.insertIgnore(canonicalCustom)
                    onUploadScrapedComments(canonicalCustom, null)
                    if (preferences.value.language == AppLanguage.TR) autoTranslateBatchToTurkish(canonicalCustom)
                    runSentimentForBatch(canonicalCustom, resolvedTitle, episode.ifBlank { "Genel" })
                }
                if (result.cloudflareTasks.isNotEmpty()) {
                    _pendingCloudflareTasks.value = result.cloudflareTasks
                }
                val isTr = preferences.value.language == AppLanguage.TR
                setStatusMessage(
                    if (isTr) "$host bağlantısından ${result.comments.size} yorum alındı"
                    else "Parsed ${result.comments.size} comments from $host"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(SYNC_TAG, "Custom link failed", e)
                setStatusMessage(e.localizedMessage)
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun openCloudflareTask(task: CloudflareChallengeTask) {
        _verificationQueue.value = VerificationQueueState()
        _activeCloudflareTask.value = task
    }

    fun openCloudflareForTarget(target: ScrapingTargetEntity) {
        _verificationQueue.value = VerificationQueueState()
        _activeCloudflareTask.value = targetToVerificationTask(target)
    }

    fun startVerificationTasksForPending(tasks: List<CloudflareChallengeTask>) {
        val cleanTasks = tasks.distinctBy { it.targetId }
        if (cleanTasks.isEmpty()) return
        _verificationQueue.value = VerificationQueueState(
            tasks = cleanTasks,
            currentIndex = 0,
            completedCount = 0,
            skippedCount = 0
        )
        _activeCloudflareTask.value = cleanTasks.first()
    }

    fun startVerificationTasks(targets: List<ScrapingTargetEntity>) {
        val orderedTargets = targets
            .filter { it.isEnabled }
            .sortedWith(
                compareByDescending<ScrapingTargetEntity> { it.requiresCloudflareVerification() }
                    .thenBy { it.sourceGroup != SourceGroups.COMMUNITY }
                    .thenBy { it.name.lowercase() }
            )
        val tasks = orderedTargets.map(::targetToVerificationTask)
        if (tasks.isEmpty()) {
            val isTr = preferences.value.language == AppLanguage.TR
            setStatusMessage(
                if (isTr) "Doğrulanacak aktif site bulunamadı"
                else "No active sites available to verify"
            )
            return
        }
        _verificationQueue.value = VerificationQueueState(
            tasks = tasks,
            currentIndex = 0,
            completedCount = 0,
            skippedCount = 0
        )
        _activeCloudflareTask.value = tasks.first()
    }

    fun skipCurrentVerificationTask() {
        val q = _verificationQueue.value
        if (!q.isActive) {
            _activeCloudflareTask.value = null
            return
        }
        advanceVerificationQueue(completed = false)
    }

    fun markCurrentVerificationTaskDone() {
        val current = _activeCloudflareTask.value ?: return
        onCloudflareChallengeCleared(current, null, current.challengeUrl)
    }

    private fun targetToVerificationTask(target: ScrapingTargetEntity): CloudflareChallengeTask {
        val cleanDomain = target.activeDomain.removePrefix("https://").removePrefix("http://").trimEnd('/')
        return CloudflareChallengeTask(
            targetId = target.id,
            targetName = target.name,
            domain = cleanDomain,
            challengeUrl = "https://$cleanDomain",
            sourceGroup = target.sourceGroup
        )
    }

    private fun advanceVerificationQueue(completed: Boolean) {
        val q = _verificationQueue.value
        if (!q.isActive) {
            _verificationQueue.value = VerificationQueueState()
            _activeCloudflareTask.value = null
            return
        }
        val newCompleted = q.completedCount + if (completed) 1 else 0
        val newSkipped = q.skippedCount + if (completed) 0 else 1
        val nextIdx = q.currentIndex + 1
        if (nextIdx < q.tasks.size) {
            val updated = q.copy(
                currentIndex = nextIdx,
                completedCount = newCompleted,
                skippedCount = newSkipped
            )
            _verificationQueue.value = updated
            _activeCloudflareTask.value = q.tasks[nextIdx]
        } else {
            _verificationQueue.value = VerificationQueueState()
            _activeCloudflareTask.value = null
            val isTr = preferences.value.language == AppLanguage.TR
            setStatusMessage(
                if (isTr) "Doğrulama görevleri tamamlandı: $newCompleted site doğrulandı${if (newSkipped > 0) ", $newSkipped atlandı" else ""}"
                else "Verification tasks finished: $newCompleted verified${if (newSkipped > 0) ", $newSkipped skipped" else ""}"
            )
        }
    }

    fun onCloudflareChallengeCleared(
        task: CloudflareChallengeTask,
        renderedHtml: String?,
        finalUrl: String?
    ) {
        scope.launch {
            val wasInQueue = _verificationQueue.value.isActive &&
                _verificationQueue.value.tasks.getOrNull(_verificationQueue.value.currentIndex)?.targetId == task.targetId

            if (wasInQueue) {
                advanceVerificationQueue(completed = true)
            } else {
                _activeCloudflareTask.value = null
            }

            _pendingCloudflareTasks.value = _pendingCloudflareTasks.value.filterNot { it.targetId == task.targetId }

            val match = targetDao.getAllOnce().find { it.id == task.targetId }
            val isSeizedOrError = CloudflareCookieStore.isSeizedOrErrorPage(
                url = finalUrl ?: task.challengeUrl,
                body = renderedHtml.orEmpty()
            )
            if (match != null) {
                if (isSeizedOrError) {
                    targetDao.upsert(
                        match.copy(
                            hasValidCfCookie = false,
                            status = "OFFLINE",
                            lastCheckedAt = System.currentTimeMillis()
                        )
                    )
                    return@launch
                }
                val finalHost = DomainHealthChecker.cleanHost(
                    runCatching { java.net.URI(finalUrl ?: task.challengeUrl).host.orEmpty() }.getOrDefault("")
                )
                val useFinalHost = finalHost.isNotBlank() &&
                    !finalHost.equals(match.activeDomain, ignoreCase = true) &&
                    DomainHealthChecker.matchesBrandStem(match.activeDomain, match.name, finalHost, renderedHtml.orEmpty())
                val updatedDomain = if (useFinalHost) finalHost else match.activeDomain
                val hasCookieNow = CloudflareCookieStore.hasClearanceCookie(updatedDomain) ||
                    CloudflareCookieStore.hasClearanceCookie(match.activeDomain)
                val looksRealAutoLoad = renderedHtml != null && renderedHtml.length >= 1_200
                val isVerifiedNow = hasCookieNow || looksRealAutoLoad || renderedHtml == null || wasInQueue
                targetDao.upsert(
                    match.copy(
                        activeDomain = updatedDomain,
                        hasValidCfCookie = hasCookieNow || isVerifiedNow,
                        status = when {
                            !isVerifiedNow -> "CLOUDFLARE"
                            useFinalHost -> "REDIRECTED"
                            else -> "ACTIVE"
                        },
                        isEnabled = true,
                        lastCheckedAt = System.currentTimeMillis()
                    )
                )
            }

            if (wasInQueue) {
                // During Settings guided verification queue, skip heavy comment scraping per site so moving between sites stays instant
                return@launch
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
                val canonicalDirect = directComments.map { it.withCanonicalFields() }
                commentDao.insertIgnore(canonicalDirect)
                runSentimentForBatch(canonicalDirect, mediaTitle, epLabel)
                val isTr = preferences.value.language == AppLanguage.TR
                setStatusMessage(
                    if (isTr) "${task.targetName} doğrulandı ve etkinleştirildi • ${canonicalDirect.size} yorum alındı"
                    else "${task.targetName} verified & enabled • ${canonicalDirect.size} comments captured"
                )
            } else if (_searchQuery.value.isNotBlank() && match != null) {
                val prefs = prefsRepo.preferences.first()
                val res = scraperEngine.scanTargetsForMedia(
                    title = _searchQuery.value,
                    episodeLabel = _episodeQuery.value,
                    targets = listOf(match.copy(isEnabled = true, hasValidCfCookie = true)),
                    traktClientId = prefs.traktClientId,
                    tmdbApiKey = prefs.tmdbApiKey,
                    imdbId = lastScanImdbId
                )
                if (res.comments.isNotEmpty()) {
                    val canonicalRes = res.comments.map { it.withCanonicalFields() }
                    commentDao.insertIgnore(canonicalRes)
                    runSentimentForBatch(canonicalRes, _searchQuery.value, epLabel)
                }
            }
        }
    }

    fun dismissCloudflareSheet() {
        _verificationQueue.value = VerificationQueueState()
        _activeCloudflareTask.value = null
    }
}
