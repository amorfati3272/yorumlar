package com.example.data.network

import com.example.data.local.MediaItemEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URLEncoder

internal class MetadataLocalizationHelper(
    private val client: OkHttpClient,
    private val activeTmdbKey: () -> String?,
    private val fetchTmdbJson: (String) -> JSONObject?,
    private val activeTvdbKey: () -> String?,
    private val fetchTvdbJson: (String) -> JSONObject?
) {
    suspend fun fetchEpisodes(tvmazeId: Int): List<EpisodeInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("https://api.tvmaze.com/shows/$tvmazeId/episodes")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val body = response.body?.string().orEmpty()
                parseEpisodesArray(JSONArray(body))
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchMovieTurkishDetail(media: MediaItemEntity, preferTurkish: Boolean = true): MediaItemEntity =
        fetchMovieDetails(media, preferTurkish).media

    suspend fun fetchMovieDetails(media: MediaItemEntity, preferTurkish: Boolean = true): SeriesDetailData =
        withContext(Dispatchers.IO) {
            runCatching {
                var enrichedMedia = media
                var tmdbId: Int? = extractTmdbIdFromEntity(media)
                var backdropUrl = ""
                var directors: List<CreditPerson> = emptyList()
                var cast: List<CreditPerson> = emptyList()

                val tmdbResult = fetchTmdbMovieDetails(media, preferTurkish)
                if (tmdbResult != null) {
                    tmdbId = tmdbResult.tmdbId
                    if (tmdbResult.backdropUrl.isNotBlank()) {
                        backdropUrl = tmdbResult.backdropUrl
                    }
                    if (tmdbResult.directors.isNotEmpty()) {
                        directors = tmdbResult.directors
                    }
                    if (tmdbResult.cast.isNotEmpty()) {
                        cast = tmdbResult.cast
                    }
                    if (!tmdbResult.imdbId.isNullOrBlank() && enrichedMedia.imdbId.isNullOrBlank()) {
                        enrichedMedia = enrichedMedia.copy(imdbId = tmdbResult.imdbId)
                    }
                    if (preferTurkish) {
                        enrichedMedia = enrichedMedia.copy(
                            title = tmdbResult.title.ifBlank { enrichedMedia.title },
                            summary = tmdbResult.overview.ifBlank { enrichedMedia.summary }
                        )
                    } else if (enrichedMedia.summary.isBlank() && tmdbResult.overview.isNotBlank()) {
                        enrichedMedia = enrichedMedia.copy(summary = tmdbResult.overview)
                    }
                }

                if (preferTurkish && (tmdbResult == null || tmdbResult.overview.isBlank())) {
                    val wikiTr = fetchTurkishWikipediaSummary(
                        enrichedMedia.originalTitle.ifBlank { enrichedMedia.title },
                        enrichedMedia.imdbId
                    )
                    if (!wikiTr.isNullOrBlank()) {
                        enrichedMedia = enrichedMedia.copy(summary = wikiTr)
                    }
                }

                if (backdropUrl.isBlank() || cast.isEmpty() || directors.isEmpty()) {
                    val cinemeta = fetchCinemetaMetaEnrichment(
                        type = "movie",
                        imdbId = enrichedMedia.imdbId,
                        title = enrichedMedia.originalTitle.ifBlank { enrichedMedia.title }
                    )
                    if (cinemeta != null) {
                        if (enrichedMedia.imdbId.isNullOrBlank() && !cinemeta.imdbId.isNullOrBlank()) {
                            enrichedMedia = enrichedMedia.copy(imdbId = cinemeta.imdbId)
                        }
                        if (backdropUrl.isBlank() && cinemeta.backdropUrl.isNotBlank()) {
                            backdropUrl = cinemeta.backdropUrl
                        }
                        if (directors.isEmpty() && cinemeta.directors.isNotEmpty()) {
                            directors = cinemeta.directors
                        }
                        if (cast.isEmpty() && cinemeta.cast.isNotEmpty()) {
                            cast = cinemeta.cast
                        }
                    }
                }

                if (backdropUrl.isBlank()) {
                    backdropUrl = resolveMetahubBackdropUrl(enrichedMedia.imdbId)
                }

                SeriesDetailData(
                    media = enrichedMedia,
                    tmdbId = tmdbId,
                    backdropUrl = backdropUrl,
                    directors = directors,
                    cast = cast
                )
            }.getOrDefault(
                SeriesDetailData(
                    media = media,
                    backdropUrl = resolveMetahubBackdropUrl(media.imdbId)
                )
            )
        }

    suspend fun fetchSeriesDetails(
        media: MediaItemEntity,
        preferTurkish: Boolean = true
    ): SeriesDetailData = withContext(Dispatchers.IO) {
        runCatching {
            coroutineScope {
                val tvMazeDeferred = async { fetchTvMazeEmbeddedShow(media) }
                val tmdbDeferred = async {
                    if (activeTmdbKey() != null) fetchTmdbShowLocalization(media, preferTurkish) else null
                }

                val showJson = tvMazeDeferred.await()
                val base = if (showJson != null) {
                    parseSeriesDetailJson(showJson, media)
                } else {
                    SeriesDetailData(media = media)
                }

                val tmdbLoc = tmdbDeferred.await()
                var enrichedMedia = base.media
                var enrichedSeasons = base.seasons
                var enrichedEpisodes = base.episodes
                val resolvedTmdbId = tmdbLoc?.tmdbId ?: extractTmdbIdFromEntity(media)

                if (tmdbLoc != null) {
                    if (tmdbLoc.overview.isNotBlank()) {
                        enrichedMedia = enrichedMedia.copy(summary = tmdbLoc.overview)
                    }
                    if (preferTurkish && tmdbLoc.title.isNotBlank()) {
                        enrichedMedia = enrichedMedia.copy(title = tmdbLoc.title)
                    }
                    if (tmdbLoc.seasonOverviews.isNotEmpty()) {
                        enrichedSeasons = enrichedSeasons.map { season ->
                            val trSeason = tmdbLoc.seasonOverviews[season.number]
                            if (trSeason != null) {
                                season.copy(
                                    name = trSeason.first.ifBlank { season.name },
                                    summary = trSeason.second.ifBlank { season.summary }
                                )
                            } else season
                        }
                    }
                    val firstSeasonNum = enrichedSeasons.firstOrNull()?.number
                    if (firstSeasonNum != null && preferTurkish) {
                        val trEps = fetchTmdbSeasonEpisodes(tmdbLoc.tmdbId, firstSeasonNum, true)
                        if (trEps.isNotEmpty()) {
                            enrichedEpisodes = mergeTmdbSeasonEpisodes(enrichedEpisodes, firstSeasonNum, trEps)
                        }
                    }
                }

                if (preferTurkish && (tmdbLoc == null || tmdbLoc.overview.isBlank()) && activeTvdbKey() != null) {
                    val tvdbTr = fetchTvdbTurkishOverview(enrichedMedia)
                    if (tvdbTr != null) {
                        enrichedMedia = enrichedMedia.copy(
                            title = tvdbTr.first.ifBlank { enrichedMedia.title },
                            summary = tvdbTr.second.ifBlank { enrichedMedia.summary }
                        )
                    }
                }

                if (preferTurkish && (tmdbLoc == null || tmdbLoc.overview.isBlank()) && enrichedMedia.summary == base.media.summary) {
                    val wikiTr = fetchTurkishWikipediaSummary(
                        title = enrichedMedia.originalTitle.ifBlank { enrichedMedia.title },
                        imdbId = enrichedMedia.imdbId
                    )
                    if (!wikiTr.isNullOrBlank()) {
                        enrichedMedia = enrichedMedia.copy(summary = wikiTr)
                    }
                }

                var resolvedBackdropUrl = tmdbLoc?.backdropUrl?.takeIf { it.isNotBlank() }
                    ?: enrichedMedia.tvmazeId?.let { fetchTvMazeBackgroundImage(it) }
                    ?: resolveMetahubBackdropUrl(enrichedMedia.imdbId)

                var directors = (tmdbLoc?.directors.orEmpty().ifEmpty { base.directors })
                var cast = mergeCastCredits(tmdbLoc?.cast.orEmpty(), base.cast)

                if (resolvedBackdropUrl.isBlank() || cast.isEmpty() || directors.isEmpty()) {
                    val cinemeta = fetchCinemetaMetaEnrichment(
                        type = "series",
                        imdbId = enrichedMedia.imdbId,
                        title = enrichedMedia.originalTitle.ifBlank { enrichedMedia.title }
                    )
                    if (cinemeta != null) {
                        if (enrichedMedia.imdbId.isNullOrBlank() && !cinemeta.imdbId.isNullOrBlank()) {
                            enrichedMedia = enrichedMedia.copy(imdbId = cinemeta.imdbId)
                        }
                        if (resolvedBackdropUrl.isBlank()) {
                            resolvedBackdropUrl = cinemeta.backdropUrl.ifBlank {
                                resolveMetahubBackdropUrl(enrichedMedia.imdbId)
                            }
                        }
                        if (directors.isEmpty() && cinemeta.directors.isNotEmpty()) {
                            directors = cinemeta.directors
                        }
                        if (cast.isEmpty() && cinemeta.cast.isNotEmpty()) {
                            cast = cinemeta.cast
                        }
                    }
                }

                base.copy(
                    media = enrichedMedia,
                    seasons = enrichedSeasons,
                    episodes = enrichedEpisodes,
                    tmdbId = resolvedTmdbId,
                    backdropUrl = resolvedBackdropUrl,
                    directors = directors,
                    cast = cast
                )
            }
        }.getOrDefault(
            SeriesDetailData(
                media = media,
                backdropUrl = resolveMetahubBackdropUrl(media.imdbId)
            )
        )
    }

    suspend fun fetchTmdbSeasonEpisodes(
        tmdbShowId: Int,
        seasonNumber: Int,
        preferTurkish: Boolean = true
    ): List<TmdbEpisodeLocalization> = withContext(Dispatchers.IO) {
        if (activeTmdbKey() == null || tmdbShowId <= 0 || seasonNumber <= 0) return@withContext emptyList()
        val lang = if (preferTurkish) "tr-TR" else "en-US"
        val json = fetchTmdbJson("/tv/$tmdbShowId/season/$seasonNumber?language=$lang")
            ?: return@withContext emptyList()
        val episodes = json.optJSONArray("episodes") ?: return@withContext emptyList()
        (0 until episodes.length()).mapNotNull { i ->
            val ep = episodes.optJSONObject(i) ?: return@mapNotNull null
            val num = ep.optInt("episode_number", 0)
            if (num <= 0) return@mapNotNull null
            TmdbEpisodeLocalization(
                number = num,
                name = ep.optString("name", "").trim(),
                overview = ep.optString("overview", "").trim()
            )
        }
    }

    fun mergeTmdbSeasonEpisodes(
        episodes: List<EpisodeInfo>,
        seasonNumber: Int,
        localizations: List<TmdbEpisodeLocalization>
    ): List<EpisodeInfo> {
        if (localizations.isEmpty()) return episodes
        val byNumber = localizations.associateBy { it.number }
        return episodes.map { ep ->
            if (ep.season == seasonNumber) {
                val loc = byNumber[ep.number]
                if (loc != null) {
                    ep.copy(
                        name = loc.name.ifBlank { ep.name },
                        summary = loc.overview.ifBlank { ep.summary }
                    )
                } else ep
            } else ep
        }
    }

    suspend fun fetchTurkishWikipediaSummary(title: String, imdbId: String?): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val trWikiTitle = resolveTrWikiTitleFromWikidata(title, imdbId) ?: return@runCatching null
                val encodedSlug = URLEncoder.encode(trWikiTitle.replace(" ", "_"), "UTF-8").replace("+", "%20")
                val req = Request.Builder()
                    .url("https://tr.wikipedia.org/api/rest_v1/page/summary/$encodedSlug")
                    .header("User-Agent", "YorumlarAndroid/1.0 (https://yorumlar.app)")
                    .header("Accept", "application/json")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val extract = json.optString("extract", "").trim()
                    extract.takeIf { it.length >= 40 }
                }
            }.getOrNull()
        }

    private fun extractTmdbIdFromEntity(media: MediaItemEntity): Int? {
        return when {
            media.id.startsWith("tmdb_tv_") -> media.id.removePrefix("tmdb_tv_").toIntOrNull()
            media.id.startsWith("tmdb_movie_") -> media.id.removePrefix("tmdb_movie_").toIntOrNull()
            else -> null
        }
    }

    private fun fetchTvdbTurkishOverview(media: MediaItemEntity): Pair<String, String>? {
        if (activeTvdbKey() == null) return null
        val tvdbNumericId = media.tvdbId?.filter { it.isDigit() }?.takeIf { it.isNotBlank() } ?: return null
        val endpoint = if (media.mediaType.equals("MOVIE", ignoreCase = true)) {
            "/movies/$tvdbNumericId/translations/tur"
        } else {
            "/series/$tvdbNumericId/translations/tur"
        }
        val data = fetchTvdbJson(endpoint)?.optJSONObject("data") ?: return null
        val name = data.optString("name", "").trim()
        val overview = data.optString("overview", "").trim()
        return if (overview.isNotBlank() || name.isNotBlank()) name to overview else null
    }

    private fun fetchTmdbShowLocalization(
        media: MediaItemEntity,
        preferTurkish: Boolean
    ): TmdbShowLocalization? {
        if (activeTmdbKey() == null) return null
        val lang = if (preferTurkish) "tr-TR" else "en-US"

        var tmdbId = extractTmdbIdFromEntity(media)
        if (tmdbId == null && !media.imdbId.isNullOrBlank()) {
            val found = fetchTmdbJson("/find/${media.imdbId}?external_source=imdb_id&language=$lang")
            val tvResults = found?.optJSONArray("tv_results")
            if (tvResults != null && tvResults.length() > 0) {
                tmdbId = tvResults.optJSONObject(0)?.optInt("id", 0)?.takeIf { it > 0 }
            }
        }
        if (tmdbId == null) {
            val q = URLEncoder.encode(media.originalTitle.ifBlank { media.title }, "UTF-8")
            val searched = fetchTmdbJson("/search/tv?query=$q&language=$lang")
            val results = searched?.optJSONArray("results")
            if (results != null && results.length() > 0) {
                tmdbId = results.optJSONObject(0)?.optInt("id", 0)?.takeIf { it > 0 }
            }
        }
        if (tmdbId == null) return null

        val details = fetchTmdbJson("/tv/$tmdbId?language=$lang&append_to_response=credits") ?: return null
        val title = details.optString("name", "").trim()
        val overview = details.optString("overview", "").trim()
        val seasonsArr = details.optJSONArray("seasons")
        val seasonMap = HashMap<Int, Pair<String, String>>()
        if (seasonsArr != null) {
            for (i in 0 until seasonsArr.length()) {
                val s = seasonsArr.optJSONObject(i) ?: continue
                val num = s.optInt("season_number", 0)
                if (num > 0) {
                    seasonMap[num] = s.optString("name", "").trim() to s.optString("overview", "").trim()
                }
            }
        }
        val backdropPath = details.optString("backdrop_path", "")
            .takeIf { it.isNotBlank() && it != "null" }
        val backdropUrl = backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" }.orEmpty()
        val creators = parseTmdbCreators(details.optJSONArray("created_by"))
        val (crewDirectors, castList) = parseTmdbCredits(details.optJSONObject("credits"))
        val directors = (creators + crewDirectors).distinctBy { it.name.lowercase() }.take(4)
        return TmdbShowLocalization(
            tmdbId = tmdbId,
            title = title,
            overview = overview,
            seasonOverviews = seasonMap,
            backdropUrl = backdropUrl,
            directors = directors,
            cast = castList
        )
    }

    private fun fetchTvMazeBackgroundImage(tvmazeId: Int): String? = runCatching {
        val req = Request.Builder()
            .url("https://api.tvmaze.com/shows/$tvmazeId/images")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val arr = JSONArray(resp.body?.string().orEmpty())
            var fallback: String? = null
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (!obj.optString("type").equals("background", ignoreCase = true)) continue
                val res = obj.optJSONObject("resolutions")
                val url = res?.optJSONObject("original")?.optString("url")
                    ?.takeIf { it.isNotBlank() && it != "null" }
                    ?: res?.optJSONObject("medium")?.optString("url")
                        ?.takeIf { it.isNotBlank() && it != "null" }
                if (!url.isNullOrBlank()) {
                    if (obj.optBoolean("main", false)) return@use url
                    if (fallback == null) fallback = url
                }
            }
            fallback
        }
    }.getOrNull()

    private data class TmdbMovieDetailsResult(
        val tmdbId: Int,
        val title: String,
        val overview: String,
        val backdropUrl: String,
        val imdbId: String?,
        val directors: List<CreditPerson> = emptyList(),
        val cast: List<CreditPerson> = emptyList()
    )

    private data class CinemetaMetaEnrichment(
        val imdbId: String?,
        val backdropUrl: String,
        val directors: List<CreditPerson>,
        val cast: List<CreditPerson>
    )

    private fun parseTmdbCreators(arr: JSONArray?): List<CreditPerson> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = obj.optString("name", "").trim()
            if (name.isBlank()) return@mapNotNull null
            val profile = obj.optString("profile_path", "").takeIf { it.isNotBlank() && it != "null" }
            CreditPerson(
                name = name,
                role = "Creator",
                isDirector = true,
                imageUrl = profile?.let { "https://image.tmdb.org/t/p/w185$it" }.orEmpty()
            )
        }
    }

    private fun parseTmdbCredits(credits: JSONObject?): Pair<List<CreditPerson>, List<CreditPerson>> {
        if (credits == null) return emptyList<CreditPerson>() to emptyList()
        val crewArr = credits.optJSONArray("crew")
        val directors = if (crewArr != null) {
            (0 until crewArr.length()).mapNotNull { i ->
                val obj = crewArr.optJSONObject(i) ?: return@mapNotNull null
                val job = obj.optString("job", "")
                if (!job.equals("Director", ignoreCase = true)) return@mapNotNull null
                val name = obj.optString("name", "").trim()
                if (name.isBlank()) return@mapNotNull null
                val profile = obj.optString("profile_path", "").takeIf { it.isNotBlank() && it != "null" }
                CreditPerson(
                    name = name,
                    role = "Director",
                    isDirector = true,
                    imageUrl = profile?.let { "https://image.tmdb.org/t/p/w185$it" }.orEmpty()
                )
            }.distinctBy { it.name.lowercase() }.take(4)
        } else emptyList()

        val castArr = credits.optJSONArray("cast")
        val cast = if (castArr != null) {
            (0 until castArr.length().coerceAtMost(14)).mapNotNull { i ->
                val obj = castArr.optJSONObject(i) ?: return@mapNotNull null
                val name = obj.optString("name", "").trim()
                if (name.isBlank()) return@mapNotNull null
                val character = obj.optString("character", "").trim()
                val profile = obj.optString("profile_path", "").takeIf { it.isNotBlank() && it != "null" }
                CreditPerson(
                    name = name,
                    role = character,
                    isDirector = false,
                    imageUrl = profile?.let { "https://image.tmdb.org/t/p/w185$it" }.orEmpty()
                )
            }.distinctBy { it.name.lowercase() }
        } else emptyList()

        return directors to cast
    }

    private fun mergeCastCredits(primary: List<CreditPerson>, secondary: List<CreditPerson>): List<CreditPerson> {
        val byName = LinkedHashMap<String, CreditPerson>()
        (primary + secondary).forEach { person ->
            val key = person.name.trim().lowercase()
            if (key.isBlank()) return@forEach
            val existing = byName[key]
            if (existing == null) {
                byName[key] = person
            } else {
                byName[key] = existing.copy(
                    role = existing.role.ifBlank { person.role },
                    imageUrl = existing.imageUrl.ifBlank { person.imageUrl }
                )
            }
        }
        return byName.values.take(14)
    }

    private fun fetchTmdbMovieDetails(
        media: MediaItemEntity,
        preferTurkish: Boolean
    ): TmdbMovieDetailsResult? {
        if (activeTmdbKey() == null) return null
        val lang = if (preferTurkish) "tr-TR" else "en-US"
        var tmdbId = extractTmdbIdFromEntity(media)
        if (tmdbId == null && !media.imdbId.isNullOrBlank()) {
            val found = fetchTmdbJson("/find/${media.imdbId}?external_source=imdb_id&language=$lang")
            val movieResults = found?.optJSONArray("movie_results")
            if (movieResults != null && movieResults.length() > 0) {
                tmdbId = movieResults.optJSONObject(0)?.optInt("id", 0)?.takeIf { it > 0 }
            }
        }
        if (tmdbId == null) {
            val q = URLEncoder.encode(media.originalTitle.ifBlank { media.title }, "UTF-8")
            val searched = fetchTmdbJson("/search/movie?query=$q&language=$lang")
            val results = searched?.optJSONArray("results")
            if (results != null && results.length() > 0) {
                tmdbId = results.optJSONObject(0)?.optInt("id", 0)?.takeIf { it > 0 }
            }
        }
        if (tmdbId == null) return null

        val details = fetchTmdbJson("/movie/$tmdbId?language=$lang&append_to_response=credits") ?: return null
        val title = details.optString("title", "").trim()
        val overview = details.optString("overview", "").trim()
        val backdropPath = details.optString("backdrop_path", "")
            .takeIf { it.isNotBlank() && it != "null" }
        val backdropUrl = backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" }.orEmpty()
        val imdbId = details.optString("imdb_id", "")
            .takeIf { it.startsWith("tt", ignoreCase = true) }
        val (directors, cast) = parseTmdbCredits(details.optJSONObject("credits"))
        return TmdbMovieDetailsResult(
            tmdbId = tmdbId,
            title = title,
            overview = overview,
            backdropUrl = backdropUrl,
            imdbId = imdbId,
            directors = directors,
            cast = cast
        )
    }

    /**
     * Zero-key fallback using Cinemeta public metadata to resolve IMDb ID, widescreen background,
     * directors, and cast for movies and series without requiring a TMDB API key.
     */
    private fun fetchCinemetaMetaEnrichment(
        type: String,
        imdbId: String?,
        title: String
    ): CinemetaMetaEnrichment? = runCatching {
        var resolvedImdb = imdbId?.takeIf { it.startsWith("tt", ignoreCase = true) }
        var background = ""
        val directors = mutableListOf<CreditPerson>()
        val cast = mutableListOf<CreditPerson>()

        fun extractCreditsFromMeta(meta: JSONObject?) {
            if (meta == null) return
            if (background.isBlank()) {
                background = meta.optString("background", "")
                    .takeIf { it.startsWith("http") }.orEmpty()
            }
            if (directors.isEmpty()) {
                val dirArr = meta.optJSONArray("director")
                if (dirArr != null) {
                    for (i in 0 until dirArr.length().coerceAtMost(4)) {
                        val n = dirArr.optString(i, "").trim()
                        if (n.isNotBlank()) {
                            directors.add(CreditPerson(name = n, role = "Director", isDirector = true))
                        }
                    }
                }
                if (directors.isEmpty()) {
                    val writerArr = meta.optJSONArray("writer")
                    if (writerArr != null) {
                        for (i in 0 until writerArr.length().coerceAtMost(2)) {
                            val n = writerArr.optString(i, "").trim()
                            if (n.isNotBlank()) {
                                directors.add(CreditPerson(name = n, role = "Creator", isDirector = true))
                            }
                        }
                    }
                }
            }
            if (cast.isEmpty()) {
                val castArr = meta.optJSONArray("cast")
                if (castArr != null) {
                    for (i in 0 until castArr.length().coerceAtMost(12)) {
                        val n = castArr.optString(i, "").trim()
                        if (n.isNotBlank()) {
                            cast.add(CreditPerson(name = n, role = "", isDirector = false))
                        }
                    }
                }
            }
        }

        if (resolvedImdb == null && title.isNotBlank()) {
            val encoded = URLEncoder.encode(title.trim(), "UTF-8").replace("+", "%20")
            val searchReq = Request.Builder()
                .url("https://v3-cinemeta.strem.io/catalog/$type/top/search=$encoded.json")
                .build()
            client.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val metas = JSONObject(resp.body?.string().orEmpty()).optJSONArray("metas")
                val first = metas?.optJSONObject(0) ?: return@use
                resolvedImdb = first.optString("imdb_id", "").ifBlank { first.optString("id", "") }
                    .takeIf { it.startsWith("tt", ignoreCase = true) }
                extractCreditsFromMeta(first)
            }
        }

        if (resolvedImdb != null && (background.isBlank() || cast.isEmpty() || directors.isEmpty())) {
            val metaReq = Request.Builder()
                .url("https://v3-cinemeta.strem.io/meta/$type/$resolvedImdb.json")
                .build()
            client.newCall(metaReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val meta = JSONObject(resp.body?.string().orEmpty()).optJSONObject("meta")
                extractCreditsFromMeta(meta)
            }
        }

        if (resolvedImdb != null || background.isNotBlank() || cast.isNotEmpty() || directors.isNotEmpty()) {
            CinemetaMetaEnrichment(
                imdbId = resolvedImdb,
                backdropUrl = background,
                directors = directors.distinctBy { it.name.lowercase() },
                cast = cast.distinctBy { it.name.lowercase() }
            )
        } else {
            null
        }
    }.getOrNull()

    private fun resolveTrWikiTitleFromWikidata(title: String, imdbId: String?): String? {
        var qId: String? = null
        if (!imdbId.isNullOrBlank() && imdbId.startsWith("tt")) {
            val sparql = URLEncoder.encode(
                "SELECT ?item WHERE { ?item wdt:P345 \"$imdbId\". } LIMIT 1",
                "UTF-8"
            )
            val req = Request.Builder()
                .url("https://query.wikidata.org/sparql?format=json&query=$sparql")
                .header("User-Agent", "YorumlarAndroid/1.0 (https://yorumlar.app)")
                .header("Accept", "application/sparql-results+json")
                .build()
            qId = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val bindings = JSONObject(resp.body?.string().orEmpty())
                        .optJSONObject("results")?.optJSONArray("bindings")
                    val uri = bindings?.optJSONObject(0)?.optJSONObject("item")?.optString("value").orEmpty()
                    uri.substringAfterLast("/").takeIf { it.startsWith("Q") }
                }
            }.getOrNull()
        }

        if (qId == null && title.isNotBlank()) {
            val encoded = URLEncoder.encode(title, "UTF-8")
            val req = Request.Builder()
                .url("https://www.wikidata.org/w/api.php?action=wbsearchentities&search=$encoded&language=en&limit=5&format=json")
                .header("User-Agent", "YorumlarAndroid/1.0 (https://yorumlar.app)")
                .header("Accept", "application/json")
                .build()
            qId = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val results = JSONObject(resp.body?.string().orEmpty()).optJSONArray("search")
                        ?: return@use null
                    for (i in 0 until results.length()) {
                        val item = results.optJSONObject(i) ?: continue
                        val desc = item.optString("description", "").lowercase()
                        if (desc.contains("series") || desc.contains("film") || desc.contains("movie") ||
                            desc.contains("television") || desc.contains("dizi") || desc.contains("anime")
                        ) {
                            return@use item.optString("id").takeIf { it.startsWith("Q") }
                        }
                    }
                    null
                }
            }.getOrNull()
        }

        if (qId == null) return null

        val entityReq = Request.Builder()
            .url("https://www.wikidata.org/w/api.php?action=wbgetentities&ids=$qId&props=sitelinks&sitefilter=trwiki&format=json")
            .header("User-Agent", "YorumlarAndroid/1.0 (https://yorumlar.app)")
            .header("Accept", "application/json")
            .build()
        return runCatching {
            client.newCall(entityReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val entity = JSONObject(resp.body?.string().orEmpty())
                    .optJSONObject("entities")?.optJSONObject(qId)
                entity?.optJSONObject("sitelinks")?.optJSONObject("trwiki")
                    ?.optString("title")?.takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    private fun fetchTvMazeEmbeddedShow(media: MediaItemEntity): JSONObject? {
        val embed = "embed[]=seasons&embed[]=episodes&embed[]=cast&embed[]=crew"
        media.tvmazeId?.let { id ->
            fetchJsonObject("https://api.tvmaze.com/shows/$id?$embed")
                ?.let { return it }
        }
        media.imdbId?.takeIf { it.startsWith("tt") }?.let { imdb ->
            val lookup = fetchJsonObject("https://api.tvmaze.com/lookup/shows?imdb=$imdb")
            val resolvedId = lookup?.optInt("id", 0) ?: 0
            if (resolvedId > 0) {
                fetchJsonObject("https://api.tvmaze.com/shows/$resolvedId?$embed")
                    ?.let { return it }
            }
        }
        val queryTitle = media.originalTitle.ifBlank { media.title }
        val encoded = URLEncoder.encode(queryTitle, "UTF-8")
        return fetchJsonObject("https://api.tvmaze.com/singlesearch/shows?q=$encoded&$embed")
    }

    private fun fetchJsonObject(url: String): JSONObject? = runCatching {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) null else JSONObject(body)
        }
    }.getOrNull()

    private fun parseSeriesDetailJson(show: JSONObject, fallbackMedia: MediaItemEntity): SeriesDetailData {
        val showId = show.optInt("id", fallbackMedia.tvmazeId ?: 0).takeIf { it > 0 }
        val name = show.optString("name", "").ifBlank { fallbackMedia.title }
        val premiered = show.optString("premiered", "")
        val year = if (premiered.length >= 4) premiered.substring(0, 4) else fallbackMedia.year
        val externals = show.optJSONObject("externals")
        val imdbId = externals?.optString("imdb")?.takeIf { it.isNotBlank() && it != "null" }
            ?: fallbackMedia.imdbId
        val tvdbId = externals?.optInt("thetvdb", 0)?.takeIf { it > 0 }?.toString()
            ?: fallbackMedia.tvdbId
        val image = show.optJSONObject("image")
        val poster = image?.optString("original")?.takeIf { it.isNotBlank() && it != "null" }
            ?: image?.optString("medium")?.takeIf { it.isNotBlank() && it != "null" }
            ?: fallbackMedia.posterUrl
        val rating = show.optJSONObject("rating")?.optDouble("average")?.takeIf { !it.isNaN() }
            ?: fallbackMedia.rating
        val genresArr = show.optJSONArray("genres")
        val genres = if (genresArr != null && genresArr.length() > 0) {
            (0 until genresArr.length()).map { genresArr.getString(it) }.joinToString(", ")
        } else fallbackMedia.genresCsv
        val rawSummary = show.optString("summary", "")
        val cleanSummary = fallbackMedia.summary.ifBlank {
            if (rawSummary.isNotBlank()) Jsoup.parse(rawSummary).text() else ""
        }
        val network = show.optJSONObject("network")?.optString("name")
            ?.takeIf { it.isNotBlank() && it != "null" }
            ?: show.optJSONObject("webChannel")?.optString("name")
                ?.takeIf { it.isNotBlank() && it != "null" }
            ?: ""
        val status = show.optString("status", "")

        val embedded = show.optJSONObject("_embedded")
        val episodes = embedded?.optJSONArray("episodes")?.let { parseEpisodesArray(it) } ?: emptyList()
        val rawSeasons = embedded?.optJSONArray("seasons")?.let { parseSeasonsArray(it) } ?: emptyList()
        val tvMazeCast = embedded?.optJSONArray("cast")?.let { parseTvMazeCastArray(it) } ?: emptyList()
        val tvMazeDirectors = embedded?.optJSONArray("crew")?.let { parseTvMazeCrewDirectors(it) } ?: emptyList()

        val episodeCountBySeason = episodes.groupingBy { it.season }.eachCount()
        val seasons = if (rawSeasons.isNotEmpty()) {
            rawSeasons.map { s ->
                val actualCount = episodeCountBySeason[s.number] ?: s.episodeCount
                val fallbackImg = s.imageUrl.ifBlank {
                    episodes.firstOrNull { it.season == s.number && it.imageUrl.isNotBlank() }?.imageUrl.orEmpty()
                }
                s.copy(episodeCount = actualCount, imageUrl = fallbackImg)
            }.sortedBy { it.number }
        } else {
            episodeCountBySeason.keys.sorted().map { num ->
                val seasonEps = episodes.filter { it.season == num }
                SeasonInfo(
                    id = num,
                    number = num,
                    episodeCount = seasonEps.size,
                    premiereDate = seasonEps.firstOrNull()?.airdate.orEmpty(),
                    endDate = seasonEps.lastOrNull()?.airdate.orEmpty(),
                    imageUrl = seasonEps.firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl.orEmpty()
                )
            }
        }

        val enrichedMedia = fallbackMedia.copy(
            title = fallbackMedia.title.ifBlank { name },
            originalTitle = name,
            year = year,
            posterUrl = poster,
            imdbId = imdbId,
            tvdbId = tvdbId,
            tvmazeId = showId ?: fallbackMedia.tvmazeId,
            rating = rating,
            genresCsv = fallbackMedia.genresCsv.ifBlank { genres },
            summary = cleanSummary,
            lastEpisodeLabel = episodes.lastOrNull()?.code ?: fallbackMedia.lastEpisodeLabel
        )

        return SeriesDetailData(
            media = enrichedMedia,
            networkName = network,
            status = status,
            seasons = seasons,
            episodes = episodes,
            directors = tvMazeDirectors,
            cast = tvMazeCast
        )
    }

    private fun parseTvMazeCastArray(arr: JSONArray): List<CreditPerson> =
        (0 until arr.length().coerceAtMost(14)).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            val person = obj.optJSONObject("person") ?: return@mapNotNull null
            val name = person.optString("name", "").trim()
            if (name.isBlank()) return@mapNotNull null
            val charName = obj.optJSONObject("character")?.optString("name", "").orEmpty().trim()
            val img = person.optJSONObject("image")
            val photo = img?.optString("medium")?.takeIf { it.startsWith("http") }
                ?: img?.optString("original")?.takeIf { it.startsWith("http") }
                ?: ""
            CreditPerson(
                name = name,
                role = charName,
                isDirector = false,
                imageUrl = photo
            )
        }.distinctBy { it.name.lowercase() }

    private fun parseTvMazeCrewDirectors(arr: JSONArray): List<CreditPerson> =
        (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            val roleType = obj.optString("type", "").trim()
            if (!roleType.equals("Creator", ignoreCase = true) &&
                !roleType.equals("Director", ignoreCase = true) &&
                !roleType.equals("Showrunner", ignoreCase = true)
            ) return@mapNotNull null
            val person = obj.optJSONObject("person") ?: return@mapNotNull null
            val name = person.optString("name", "").trim()
            if (name.isBlank()) return@mapNotNull null
            val img = person.optJSONObject("image")
            val photo = img?.optString("medium")?.takeIf { it.startsWith("http") }
                ?: img?.optString("original")?.takeIf { it.startsWith("http") }
                ?: ""
            CreditPerson(
                name = name,
                role = roleType,
                isDirector = true,
                imageUrl = photo
            )
        }.distinctBy { it.name.lowercase() }.take(4)

    private fun parseSeasonsArray(arr: JSONArray): List<SeasonInfo> =
        (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            val number = obj.optInt("number", 0)
            if (number <= 0) return@mapNotNull null
            val img = obj.optJSONObject("image")
            val imageUrl = img?.optString("original")?.takeIf { it.isNotBlank() && it != "null" }
                ?: img?.optString("medium")?.takeIf { it.isNotBlank() && it != "null" }
                ?: ""
            val rawSummary = obj.optString("summary", "")
            val cleanSummary = if (rawSummary.isNotBlank() && rawSummary != "null") {
                Jsoup.parse(rawSummary).text()
            } else ""
            SeasonInfo(
                id = obj.optInt("id", number),
                number = number,
                name = obj.optString("name", "").takeIf { it != "null" }.orEmpty(),
                episodeCount = obj.optInt("episodeOrder", 0),
                premiereDate = obj.optString("premiereDate", "").takeIf { it != "null" }.orEmpty(),
                endDate = obj.optString("endDate", "").takeIf { it != "null" }.orEmpty(),
                imageUrl = imageUrl,
                summary = cleanSummary
            )
        }

    private fun parseEpisodesArray(arr: JSONArray): List<EpisodeInfo> =
        (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            val season = obj.optInt("season", 0)
            val number = obj.optInt("number", 0)
            if (season <= 0 || number <= 0) return@mapNotNull null
            val img = obj.optJSONObject("image")
            val imageUrl = img?.optString("original")?.takeIf { it.isNotBlank() && it != "null" }
                ?: img?.optString("medium")?.takeIf { it.isNotBlank() && it != "null" }
                ?: ""
            val rawSummary = obj.optString("summary", "")
            val cleanSummary = if (rawSummary.isNotBlank() && rawSummary != "null") {
                Jsoup.parse(rawSummary).text()
            } else ""
            val runtime = obj.optInt("runtime", 0).takeIf { it > 0 }
            val rating = obj.optJSONObject("rating")?.optDouble("average")?.takeIf { !it.isNaN() }
            EpisodeInfo(
                id = obj.optInt("id", i),
                season = season,
                number = number,
                name = obj.optString("name", ""),
                airdate = obj.optString("airdate", "").takeIf { it != "null" }.orEmpty(),
                imageUrl = imageUrl,
                summary = cleanSummary,
                runtime = runtime,
                rating = rating
            )
        }
}
