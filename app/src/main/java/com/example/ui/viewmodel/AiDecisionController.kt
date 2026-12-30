package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import com.example.data.ai.CompareTitleInput
import com.example.data.ai.MoodRecommendation
import com.example.data.ai.SentimentAnalyzerService
import com.example.data.ai.TitleComparisonResult
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.CommentDao
import com.example.data.local.MediaItemEntity
import com.example.data.local.MoodRecCache
import com.example.data.local.SentimentSnapshotDao
import com.example.data.local.SentimentSnapshotEntity
import com.example.data.local.UserPreferences
import com.example.data.network.DiscoverCatalog
import com.example.data.network.MetadataApiService
import com.example.i18n.AppLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val AI_TAG = "AiDecisionController"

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
    data class Loading(val titles: List<String>) : CompareUiState
    data class Success(val result: TitleComparisonResult) : CompareUiState
    data class Error(val message: String) : CompareUiState
}

internal class AiDecisionController(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val commentDao: CommentDao,
    private val snapshotDao: SentimentSnapshotDao,
    private val metadataApi: MetadataApiService,
    private val sentimentAnalyzer: SentimentAnalyzerService,
    private val preferences: StateFlow<UserPreferences>,
    private val allComments: StateFlow<List<AggregatedCommentEntity>>,
    private val mediaLibrary: StateFlow<List<MediaItemEntity>>,
    private val discoverCatalog: StateFlow<DiscoverCatalog>,
    private val sentimentSnapshots: StateFlow<List<SentimentSnapshotEntity>>,
    private val setStatusMessage: (String?) -> Unit
) {
    private val _aiState = MutableStateFlow<AiAnalysisUiState>(AiAnalysisUiState.Idle)
    val aiState: StateFlow<AiAnalysisUiState> = _aiState.asStateFlow()

    private val _moodRecState = MutableStateFlow<MoodRecUiState>(MoodRecUiState.Idle)
    val moodRecState: StateFlow<MoodRecUiState> = _moodRecState.asStateFlow()

    suspend fun preloadCachedMoodRec() {
        val cached = withContext(Dispatchers.IO) { MoodRecCache.load(appContext) } ?: return
        if (_moodRecState.value is MoodRecUiState.Idle) {
            _moodRecState.value = MoodRecUiState.Success(cached.moodKey, cached.items)
        }
    }

    private val _compareState = MutableStateFlow<CompareUiState>(CompareUiState.Idle)
    val compareState: StateFlow<CompareUiState> = _compareState.asStateFlow()

    private val _compareQueue = MutableStateFlow<List<MediaItemEntity>>(emptyList())
    val compareQueue: StateFlow<List<MediaItemEntity>> = _compareQueue.asStateFlow()

    fun resetAiState() {
        _aiState.value = AiAnalysisUiState.Idle
    }

    fun syncSnapshotForMedia(title: String, originalTitle: String, episodeCode: String? = null) {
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

    fun analyzePendingOrVisibleComments(commentsToAnalyze: List<AggregatedCommentEntity>) {
        if (commentsToAnalyze.isEmpty()) return
        val title = commentsToAnalyze.first().mediaTitle
        val episode = commentsToAnalyze.first().episodeLabel
        scope.launch {
            runSentimentForBatch(commentsToAnalyze, title, episode)
        }
    }

    suspend fun runSentimentForBatch(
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
            Log.e(AI_TAG, "Gemini sentiment failed", e)
            _aiState.value = AiAnalysisUiState.Error(
                e.localizedMessage ?: "Sentiment analysis failed"
            )
        }
    }

    fun recommendByMood(
        moodKey: String,
        moodPromptLabel: String,
        formatFilter: String = "ALL",
        lengthFilter: String = "ANY",
        excludeLibrary: Boolean = false,
        customQuery: String = ""
    ) {
        scope.launch {
            _moodRecState.value = MoodRecUiState.Loading(moodKey)
            try {
                val prefs = preferences.value
                val lang = prefs.language
                val libraryTitlesLower = if (excludeLibrary) {
                    mediaLibrary.value
                        .flatMap { listOf(it.title, it.originalTitle) }
                        .map { it.trim().lowercase() }
                        .filter { it.isNotBlank() }
                        .toSet()
                } else {
                    emptySet()
                }
                val knownItems = mediaLibrary.value + discoverCatalog.value.rows.flatMap { it.items }
                val catalogTitles = knownItems.map { it.title }.distinct()
                val rawPicks = sentimentAnalyzer.recommendByMood(
                    moodLabel = moodPromptLabel,
                    comments = allComments.value,
                    catalogTitles = catalogTitles,
                    language = lang,
                    formatFilter = formatFilter,
                    lengthFilter = lengthFilter,
                    excludeTitles = libraryTitlesLower,
                    customQuery = customQuery
                )
                if (rawPicks.isNotEmpty()) {
                    val knownByTitle = HashMap<String, MediaItemEntity>().apply {
                        knownItems.forEach { m ->
                            val k1 = m.title.trim().lowercase()
                            val k2 = m.originalTitle.trim().lowercase()
                            if (k1.isNotBlank() && k1 !in this) put(k1, m)
                            if (k2.isNotBlank() && k2 !in this) put(k2, m)
                        }
                    }
                    val enrichedPicks = coroutineScope {
                        rawPicks.map { rec ->
                            async {
                                val local = knownByTitle[rec.title.trim().lowercase()]
                                val fetched = if (local != null && local.posterUrl.isNotBlank()) {
                                    local
                                } else {
                                    withTimeoutOrNull(4500L) {
                                        val results = metadataApi.searchMedia(
                                            query = rec.title,
                                            omdbApiKey = prefs.omdbApiKey,
                                            preferTurkish = lang == AppLanguage.TR
                                        )
                                        results.firstOrNull {
                                            it.mediaType.equals(rec.mediaType, ignoreCase = true)
                                        } ?: results.firstOrNull()
                                    } ?: local
                                }
                                if (fetched != null) {
                                    rec.copy(
                                        posterUrl = fetched.posterUrl.ifBlank { rec.posterUrl },
                                        year = fetched.year.ifBlank { rec.year },
                                        rating = fetched.rating ?: rec.rating,
                                        imdbId = fetched.imdbId ?: rec.imdbId,
                                        genresCsv = fetched.genresCsv.ifBlank { rec.genresCsv },
                                        summary = fetched.summary.ifBlank { rec.summary }
                                    )
                                } else {
                                    rec
                                }
                            }
                        }.awaitAll()
                    }
                    _moodRecState.value = MoodRecUiState.Success(moodKey, enrichedPicks)
                    withContext(Dispatchers.IO) {
                        MoodRecCache.save(appContext, moodKey, enrichedPicks)
                    }
                } else {
                    _moodRecState.value = MoodRecUiState.Error(
                        moodKey,
                        if (lang == AppLanguage.TR) "Öneri oluşturulamadı, tekrar dene." else "Could not generate picks, try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Mood recommendation failed", e)
                _moodRecState.value = MoodRecUiState.Error(
                    moodKey,
                    e.localizedMessage ?: "Mood recommendation failed"
                )
            }
        }
    }

    private fun compareIdentityKey(media: MediaItemEntity): String =
        media.imdbId?.lowercase()?.takeIf { it.isNotBlank() }
            ?: "${media.title.trim().lowercase()}_${media.mediaType.lowercase()}"

    fun isInCompareQueue(media: MediaItemEntity): Boolean {
        val key = compareIdentityKey(media)
        return _compareQueue.value.any { compareIdentityKey(it) == key || it.id == media.id }
    }

    fun toggleCompareQueue(media: MediaItemEntity) {
        val key = compareIdentityKey(media)
        val current = _compareQueue.value
        val existingIdx = current.indexOfFirst { compareIdentityKey(it) == key || it.id == media.id }
        if (existingIdx >= 0) {
            _compareQueue.value = current.toMutableList().apply { removeAt(existingIdx) }
            _compareState.value = CompareUiState.Idle
        } else {
            if (current.size >= 5) {
                val isTr = preferences.value.language == AppLanguage.TR
                setStatusMessage(
                    if (isTr) "En fazla 5 yapım karşılaştırılabilir"
                    else "Up to 5 titles can be compared at once"
                )
                return
            }
            _compareQueue.value = current + media
            _compareState.value = CompareUiState.Idle
        }
    }

    fun addToCompareQueue(media: MediaItemEntity) {
        val key = compareIdentityKey(media)
        val current = _compareQueue.value
        if (current.any { compareIdentityKey(it) == key || it.id == media.id }) return
        if (current.size >= 5) return
        _compareQueue.value = current + media
        _compareState.value = CompareUiState.Idle
    }

    fun removeFromCompareQueue(mediaId: String) {
        _compareQueue.value = _compareQueue.value.filterNot { it.id == mediaId }
        _compareState.value = CompareUiState.Idle
    }

    fun clearCompareQueue() {
        _compareQueue.value = emptyList()
        _compareState.value = CompareUiState.Idle
    }

    fun compareQueuedTitles() {
        val items = _compareQueue.value.take(5)
        if (items.size < 2) return
        compareTitles(items)
    }

    fun compareTitles(items: List<MediaItemEntity>) {
        val candidates = items.take(5)
        if (candidates.size < 2) return
        scope.launch {
            _compareState.value = CompareUiState.Loading(candidates.map { it.title })
            try {
                val lang = preferences.value.language
                val comments = allComments.value
                fun matchComments(media: MediaItemEntity): List<AggregatedCommentEntity> {
                    val titles = listOf(media.title, media.originalTitle)
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                    return comments.filter { c ->
                        titles.any { t ->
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

                val inputs = candidates.map { media ->
                    CompareTitleInput(
                        title = media.title,
                        meta = formatMeta(media),
                        comments = matchComments(media)
                    )
                }

                val result = sentimentAnalyzer.compareTitles(
                    items = inputs,
                    language = lang
                )
                _compareState.value = CompareUiState.Success(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Title comparison failed", e)
                _compareState.value = CompareUiState.Error(
                    e.localizedMessage ?: "Comparison failed"
                )
            }
        }
    }

    fun clearComparison() {
        _compareState.value = CompareUiState.Idle
    }
}
