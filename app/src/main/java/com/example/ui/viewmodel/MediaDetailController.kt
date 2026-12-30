package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import com.example.data.ai.SentimentAnalyzerService
import com.example.data.local.CommentDao
import com.example.data.local.DiscoverCatalogCache
import com.example.data.local.MediaItemEntity
import com.example.data.local.MediaLibraryDao
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferences
import com.example.data.network.AiringTodayItem
import com.example.data.network.CreditPerson
import com.example.data.network.DiscoverCatalog
import com.example.data.network.EpisodeInfo
import com.example.data.network.MetadataApiService
import com.example.data.network.SeriesDetailData
import com.example.i18n.AppLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val DETAIL_TAG = "MediaDetailController"

internal class MediaDetailController(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val mediaDao: MediaLibraryDao,
    private val commentDao: CommentDao,
    private val prefsRepo: PreferencesRepository,
    private val metadataApi: MetadataApiService,
    private val sentimentAnalyzer: SentimentAnalyzerService,
    private val preferences: StateFlow<UserPreferences>,
    private val mediaLibrary: StateFlow<List<MediaItemEntity>>,
    private val isFetchingRandom: () -> Boolean,
    private val triggerAutoSeedRandom: () -> Unit,
    private val syncMediaContext: (title: String, originalTitle: String, episodeCode: String?) -> Unit,
    private val setStatusMessage: (String?) -> Unit
) {
    private val _discoverCatalog = MutableStateFlow(DiscoverCatalog())
    val discoverCatalog: StateFlow<DiscoverCatalog> = _discoverCatalog.asStateFlow()

    private val _isLoadingDiscover = MutableStateFlow(false)
    val isLoadingDiscover: StateFlow<Boolean> = _isLoadingDiscover.asStateFlow()

    private val _selectedDiscoverGenre = MutableStateFlow("ALL")
    val selectedDiscoverGenre: StateFlow<String> = _selectedDiscoverGenre.asStateFlow()

    private val _discoverGenreJumpNonce = MutableStateFlow(0)
    val discoverGenreJumpNonce: StateFlow<Int> = _discoverGenreJumpNonce.asStateFlow()

    private val _genreCatalogItems = MutableStateFlow<List<MediaItemEntity>>(emptyList())
    val genreCatalogItems: StateFlow<List<MediaItemEntity>> = _genreCatalogItems.asStateFlow()

    private val _isLoadingGenre = MutableStateFlow(false)
    val isLoadingGenre: StateFlow<Boolean> = _isLoadingGenre.asStateFlow()

    private val genreCache = mutableMapOf<String, List<MediaItemEntity>>()
    private var genreFetchJob: Job? = null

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

    private val _similarTitles = MutableStateFlow<List<MediaItemEntity>>(emptyList())
    val similarTitles: StateFlow<List<MediaItemEntity>> = _similarTitles.asStateFlow()

    private val _isLoadingSimilar = MutableStateFlow(false)
    val isLoadingSimilar: StateFlow<Boolean> = _isLoadingSimilar.asStateFlow()

    private val _selectedPerson = MutableStateFlow<CreditPerson?>(null)
    val selectedPerson: StateFlow<CreditPerson?> = _selectedPerson.asStateFlow()

    private val _personFilmography = MutableStateFlow<List<MediaItemEntity>>(emptyList())
    val personFilmography: StateFlow<List<MediaItemEntity>> = _personFilmography.asStateFlow()

    private val _isLoadingPersonFilmography = MutableStateFlow(false)
    val isLoadingPersonFilmography: StateFlow<Boolean> = _isLoadingPersonFilmography.asStateFlow()

    private val _hasPreviousSeriesDetail = MutableStateFlow(false)
    val hasPreviousSeriesDetail: StateFlow<Boolean> = _hasPreviousSeriesDetail.asStateFlow()

    private val detailBackStack = ArrayDeque<SeriesDetailData>()
    private val similarCache = mutableMapOf<String, List<MediaItemEntity>>()
    private val personCache = mutableMapOf<String, List<MediaItemEntity>>()

    private var seriesDetailJob: Job? = null
    private var similarFetchJob: Job? = null
    private var personFetchJob: Job? = null
    private var localizationJob: Job? = null

    suspend fun preloadCachedDiscover() {
        if (_discoverCatalog.value.rows.isNotEmpty()) return
        val cached = DiscoverCatalogCache.load(appContext)
        if (cached != null && _discoverCatalog.value.rows.isEmpty()) {
            _discoverCatalog.value = cached
        }
    }

    fun selectDiscoverGenre(genreKey: String, mediaScope: String = "ALL", jumpToDiscover: Boolean = false) {
        val clean = genreKey.trim().ifBlank { "ALL" }
        _selectedDiscoverGenre.value = clean
        if (jumpToDiscover) {
            _discoverGenreJumpNonce.value = _discoverGenreJumpNonce.value + 1
        }
        loadDiscoverGenre(clean, mediaScope)
    }

    fun loadDiscoverGenre(genreKey: String, mediaScope: String) {
        genreFetchJob?.cancel()
        val normalized = genreKey.trim().ifBlank { "ALL" }
        _selectedDiscoverGenre.value = normalized
        if (normalized.equals("ALL", ignoreCase = true)) {
            _genreCatalogItems.value = emptyList()
            _isLoadingGenre.value = false
            return
        }
        val cacheKey = "${normalized.lowercase()}|${mediaScope.uppercase()}"
        val cached = genreCache[cacheKey]
        if (!cached.isNullOrEmpty()) {
            _genreCatalogItems.value = cached
            _isLoadingGenre.value = false
            return
        }
        genreFetchJob = scope.launch {
            _isLoadingGenre.value = true
            try {
                val preferTr = preferences.value.language == AppLanguage.TR
                val fetched = metadataApi.fetchGenreCatalog(
                    genreKey = genreKey,
                    mediaScope = mediaScope,
                    preferTurkish = preferTr
                )
                if (fetched.isNotEmpty()) {
                    genreCache[cacheKey] = fetched
                }
                _genreCatalogItems.value = fetched
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(DETAIL_TAG, "Genre catalog fetch failed", e)
            } finally {
                _isLoadingGenre.value = false
            }
        }
    }

    fun refreshDiscover() {
        scope.launch {
            val prefs = prefsRepo.preferences.first()
            refreshDiscoverInternal(prefs.enabledDiscoverCatalogs, prefs.language == AppLanguage.TR)
        }
    }

    suspend fun refreshDiscoverInternal(enabledCatalogs: Set<String>, preferTurkish: Boolean) {
        _isLoadingDiscover.value = true
        try {
            val catalog = metadataApi.fetchDiscoverCatalog(
                enabledCatalogIds = enabledCatalogs,
                preferTurkish = preferTurkish
            )
            if (catalog.rows.isNotEmpty() || catalog.airingToday.isNotEmpty() || _discoverCatalog.value.rows.isEmpty()) {
                _discoverCatalog.value = catalog
                DiscoverCatalogCache.save(appContext, catalog)
            }
            if (preferTurkish && catalog.rows.isNotEmpty()) {
                localizeDiscoverHeroIfNeeded(catalog)
            }
            if (commentDao.countAll() < 6 && !isFetchingRandom()) {
                triggerAutoSeedRandom()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(DETAIL_TAG, "Discover fetch failed", e)
        } finally {
            _isLoadingDiscover.value = false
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
        scope.launch {
            try {
                val translated = sentimentAnalyzer.translateTextsToTurkish(pending)
                if (translated.isEmpty()) return@launch
                val current = _discoverCatalog.value
                val updatedCatalog = current.copy(
                    rows = current.rows.map { row ->
                        row.copy(
                            items = row.items.map { item ->
                                val tr = translated[item.id]
                                if (tr != null) item.copy(summary = tr) else item
                            }
                        )
                    }
                )
                _discoverCatalog.value = updatedCatalog
                DiscoverCatalogCache.save(appContext, updatedCatalog)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(DETAIL_TAG, "Hero localization skipped", e)
            }
        }
    }

    fun searchMetadata(query: String) {
        if (query.isBlank()) {
            _metadataSearchResults.value = emptyList()
            return
        }
        scope.launch {
            _isSearchingMetadata.value = true
            try {
                val prefs = prefsRepo.preferences.first()
                _metadataSearchResults.value = metadataApi.searchMedia(
                    query = query,
                    omdbApiKey = prefs.omdbApiKey,
                    preferTurkish = prefs.language == AppLanguage.TR
                ).distinctBy { it.id }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(DETAIL_TAG, "Metadata search failed", e)
            } finally {
                _isSearchingMetadata.value = false
            }
        }
    }

    fun quickAddMediaByTitle(title: String) {
        val clean = title.trim()
        if (clean.isBlank()) return
        scope.launch {
            val isTr = preferences.value.language == AppLanguage.TR
            val alreadyTracked = mediaLibrary.value.any {
                it.title.equals(clean, ignoreCase = true) ||
                    it.originalTitle.equals(clean, ignoreCase = true)
            }
            if (alreadyTracked) {
                setStatusMessage(
                    if (isTr) "\"$clean\" zaten kitaplığında" else "\"$clean\" is already in Library"
                )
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
            setStatusMessage(
                if (isTr) "\"${resolved.title}\" kitaplığa eklendi"
                else "Added \"${resolved.title}\" to Library"
            )
        }
    }

    fun loadEpisodesForMedia(media: MediaItemEntity) {
        val tvMazeId = media.tvmazeId ?: run {
            _selectedMediaEpisodes.value = emptyList()
            return
        }
        scope.launch {
            _selectedMediaEpisodes.value = metadataApi.fetchEpisodes(tvMazeId)
        }
    }

    fun openSeries(media: MediaItemEntity, pushCurrentToBackStack: Boolean = false) {
        seriesDetailJob?.cancel()
        similarFetchJob?.cancel()
        localizationJob?.cancel()
        _selectedPerson.value = null

        val previous = _activeSeriesDetail.value
        if (pushCurrentToBackStack && previous != null && previous.media.id != media.id) {
            if (detailBackStack.size >= 8) detailBackStack.removeFirst()
            detailBackStack.addLast(previous)
        } else if (!pushCurrentToBackStack) {
            detailBackStack.clear()
        }
        _hasPreviousSeriesDetail.value = detailBackStack.isNotEmpty()

        syncMediaContext(media.title, media.originalTitle, null)
        val initialBackdrop = com.example.data.network.resolveMetahubBackdropUrl(media.imdbId)
        val initialDetail = SeriesDetailData(media = media, backdropUrl = initialBackdrop)
        _activeSeriesDetail.value = initialDetail
        _selectedSeasonNumber.value = 1
        _selectedEpisode.value = null
        _similarTitles.value = similarCache[similarCacheKey(media)] ?: emptyList()

        val preferTr = preferences.value.language == AppLanguage.TR
        seriesDetailJob = scope.launch {
            _isLoadingSeriesDetail.value = true
            try {
                val detail = if (media.mediaType.equals("MOVIE", ignoreCase = true)) {
                    metadataApi.fetchMovieDetails(media, preferTr)
                } else {
                    metadataApi.fetchSeriesDetails(media, preferTr)
                }
                _activeSeriesDetail.value = detail
                val initialSeason = detail.seasons.firstOrNull()?.number ?: 1
                _selectedSeasonNumber.value = initialSeason
                loadSimilarTitles(detail, preferTr)
                if (preferTr) {
                    localizeSeriesDetailIfNeeded(detail, initialSeason)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(DETAIL_TAG, "Failed to load series details", e)
                loadSimilarTitles(initialDetail, preferTr)
            } finally {
                _isLoadingSeriesDetail.value = false
            }
        }
    }

    fun popSeriesDetail(): Boolean {
        val previous = detailBackStack.removeLastOrNull() ?: return false
        _hasPreviousSeriesDetail.value = detailBackStack.isNotEmpty()
        seriesDetailJob?.cancel()
        similarFetchJob?.cancel()
        localizationJob?.cancel()
        _selectedPerson.value = null
        _isLoadingSeriesDetail.value = false
        _activeSeriesDetail.value = previous
        _selectedSeasonNumber.value = previous.seasons.firstOrNull()?.number ?: 1
        _selectedEpisode.value = null
        syncMediaContext(previous.media.title, previous.media.originalTitle, null)
        loadSimilarTitles(previous, preferences.value.language == AppLanguage.TR)
        return true
    }

    fun explorePerson(person: CreditPerson) {
        val cleanName = person.name.trim()
        if (cleanName.isBlank()) return
        _selectedPerson.value = person
        personFetchJob?.cancel()

        val preferTr = preferences.value.language == AppLanguage.TR
        val cacheKey = "${cleanName.lowercase()}|$preferTr"
        val cached = personCache[cacheKey]
        if (cached != null) {
            _personFilmography.value = cached
            _isLoadingPersonFilmography.value = false
            return
        }

        _personFilmography.value = emptyList()
        personFetchJob = scope.launch {
            _isLoadingPersonFilmography.value = true
            try {
                val results = metadataApi.fetchPersonFilmography(cleanName, preferTr)
                if (results.isNotEmpty()) {
                    personCache[cacheKey] = results
                }
                _personFilmography.value = results
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(DETAIL_TAG, "Person filmography fetch failed for $cleanName", e)
            } finally {
                _isLoadingPersonFilmography.value = false
            }
        }
    }

    fun dismissPersonSheet() {
        personFetchJob?.cancel()
        _selectedPerson.value = null
        _isLoadingPersonFilmography.value = false
    }

    private fun similarCacheKey(media: MediaItemEntity): String {
        val lang = preferences.value.language.name
        return "${media.imdbId?.lowercase() ?: media.id}|$lang"
    }

    private fun loadSimilarTitles(detail: SeriesDetailData, preferTr: Boolean) {
        similarFetchJob?.cancel()
        val cacheKey = similarCacheKey(detail.media)
        val cached = similarCache[cacheKey]
        if (!cached.isNullOrEmpty()) {
            _similarTitles.value = cached
            _isLoadingSimilar.value = false
            return
        }

        similarFetchJob = scope.launch {
            _isLoadingSimilar.value = true
            try {
                val localPool = mediaLibrary.value + _discoverCatalog.value.rows.flatMap { it.items }
                val fetched = metadataApi.fetchSimilarTitles(
                    detail = detail,
                    localPool = localPool,
                    preferTurkish = preferTr
                )
                if (_activeSeriesDetail.value?.media?.id == detail.media.id) {
                    if (fetched.isNotEmpty()) {
                        similarCache[cacheKey] = fetched
                    }
                    _similarTitles.value = fetched
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(DETAIL_TAG, "Similar titles fetch failed", e)
            } finally {
                if (_activeSeriesDetail.value?.media?.id == detail.media.id) {
                    _isLoadingSimilar.value = false
                }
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
        openSeries(
            MediaItemEntity(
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
        )
    }

    fun openAiringTodayEpisode(item: AiringTodayItem) {
        seriesDetailJob?.cancel()
        similarFetchJob?.cancel()
        localizationJob?.cancel()
        detailBackStack.clear()
        _hasPreviousSeriesDetail.value = false
        _selectedPerson.value = null

        syncMediaContext(item.showTitle, item.showTitle, item.episodeCode)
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
        val initialDetail = SeriesDetailData(
            media = initialMedia,
            networkName = item.networkName,
            episodes = listOf(initialEpisode),
            backdropUrl = com.example.data.network.resolveMetahubBackdropUrl(item.imdbId)
        )
        _activeSeriesDetail.value = initialDetail
        _selectedSeasonNumber.value = item.season
        _selectedEpisode.value = initialEpisode
        _similarTitles.value = similarCache[similarCacheKey(initialMedia)] ?: emptyList()

        val preferTr = preferences.value.language == AppLanguage.TR
        seriesDetailJob = scope.launch {
            _isLoadingSeriesDetail.value = true
            try {
                val detail = metadataApi.fetchSeriesDetails(initialMedia, preferTr)
                _activeSeriesDetail.value = detail
                detail.episodes.find { it.season == item.season && it.number == item.number }?.let { exact ->
                    _selectedEpisode.value = exact
                    _selectedSeasonNumber.value = exact.season
                }
                loadSimilarTitles(detail, preferTr)
                if (preferTr) {
                    localizeSeriesDetailIfNeeded(detail, item.season)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(DETAIL_TAG, "Failed to load airing episode series", e)
                loadSimilarTitles(initialDetail, preferTr)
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
            syncMediaContext(m.title, m.originalTitle, episode.code)
        }
    }

    private fun localizeSeriesDetailIfNeeded(detail: SeriesDetailData, seasonNumber: Int) {
        localizationJob?.cancel()
        localizationJob = scope.launch {
            var working = _activeSeriesDetail.value ?: detail
            if (working.media.id != detail.media.id) return@launch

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
}
