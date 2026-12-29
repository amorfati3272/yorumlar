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

                val tmdbResult = fetchTmdbMovieDetails(media, preferTurkish)
                if (tmdbResult != null) {
                    tmdbId = tmdbResult.tmdbId
                    if (tmdbResult.backdropUrl.isNotBlank()) {
                        backdropUrl = tmdbResult.backdropUrl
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

                if (backdropUrl.isBlank()) {
                    val cinemeta = fetchCinemetaMetaBackdrop(
                        type = "movie",
                        imdbId = enrichedMedia.imdbId,
                        title = enrichedMedia.originalTitle.ifBlank { enrichedMedia.title }
                    )
                    if (cinemeta != null) {
                        if (enrichedMedia.imdbId.isNullOrBlank() && !cinemeta.first.isNullOrBlank()) {
                            enrichedMedia = enrichedMedia.copy(imdbId = cinemeta.first)
                        }
                        if (cinemeta.second.isNotBlank()) {
                            backdropUrl = cinemeta.second
                        }
                    }
                }

                if (backdropUrl.isBlank()) {
                    backdropUrl = resolveMetahubBackdropUrl(enrichedMedia.imdbId)
                }

                SeriesDetailData(
                    media = enrichedMedia,
                    tmdbId = tmdbId,
                    backdropUrl = backdropUrl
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

                if (resolvedBackdropUrl.isBlank()) {
                    val cinemeta = fetchCinemetaMetaBackdrop(
                        type = "series",
                        imdbId = enrichedMedia.imdbId,
                        title = enrichedMedia.originalTitle.ifBlank { enrichedMedia.title }
                    )
                    if (cinemeta != null) {
                        if (enrichedMedia.imdbId.isNullOrBlank() && !cinemeta.first.isNullOrBlank()) {
                            enrichedMedia = enrichedMedia.copy(imdbId = cinemeta.first)
                        }
                        resolvedBackdropUrl = cinemeta.second.ifBlank {
                            resolveMetahubBackdropUrl(enrichedMedia.imdbId)
                        }
                    }
                }

                base.copy(
                    media = enrichedMedia,
                    seasons = enrichedSeasons,
                    episodes = enrichedEpisodes,
                    tmdbId = resolvedTmdbId,
                    backdropUrl = resolvedBackdropUrl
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

        val details = fetchTmdbJson("/tv/$tmdbId?language=$lang") ?: return null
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
        return TmdbShowLocalization(
            tmdbId = tmdbId,
            title = title,
            overview = overview,
            seasonOverviews = seasonMap,
            backdropUrl = backdropUrl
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
        val imdbId: String?
    )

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

        val details = fetchTmdbJson("/movie/$tmdbId?language=$lang") ?: return null
        val title = details.optString("title", "").trim()
        val overview = details.optString("overview", "").trim()
        val backdropPath = details.optString("backdrop_path", "")
            .takeIf { it.isNotBlank() && it != "null" }
        val backdropUrl = backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" }.orEmpty()
        val imdbId = details.optString("imdb_id", "")
            .takeIf { it.startsWith("tt", ignoreCase = true) }
        return TmdbMovieDetailsResult(
            tmdbId = tmdbId,
            title = title,
            overview = overview,
            backdropUrl = backdropUrl,
            imdbId = imdbId
        )
    }

    /**
     * Zero-key fallback using Cinemeta public metadata to resolve IMDb ID & widescreen background
     * for movies and series that lack a TMDB key or IMDb ID.
     */
    private fun fetchCinemetaMetaBackdrop(
        type: String,
        imdbId: String?,
        title: String
    ): Pair<String?, String>? = runCatching {
        var resolvedImdb = imdbId?.takeIf { it.startsWith("tt", ignoreCase = true) }
        var background = ""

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
                background = first.optString("background", "")
                    .takeIf { it.startsWith("http") }.orEmpty()
            }
        }

        if (background.isBlank() && resolvedImdb != null) {
            val metaReq = Request.Builder()
                .url("https://v3-cinemeta.strem.io/meta/$type/$resolvedImdb.json")
                .build()
            client.newCall(metaReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val meta = JSONObject(resp.body?.string().orEmpty()).optJSONObject("meta")
                background = meta?.optString("background", "")
                    ?.takeIf { it.startsWith("http") }.orEmpty()
            }
        }

        if (resolvedImdb != null || background.isNotBlank()) {
            resolvedImdb to background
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
        media.tvmazeId?.let { id ->
            fetchJsonObject("https://api.tvmaze.com/shows/$id?embed[]=seasons&embed[]=episodes")
                ?.let { return it }
        }
        media.imdbId?.takeIf { it.startsWith("tt") }?.let { imdb ->
            val lookup = fetchJsonObject("https://api.tvmaze.com/lookup/shows?imdb=$imdb")
            val resolvedId = lookup?.optInt("id", 0) ?: 0
            if (resolvedId > 0) {
                fetchJsonObject("https://api.tvmaze.com/shows/$resolvedId?embed[]=seasons&embed[]=episodes")
                    ?.let { return it }
            }
        }
        val queryTitle = media.originalTitle.ifBlank { media.title }
        val encoded = URLEncoder.encode(queryTitle, "UTF-8")
        return fetchJsonObject("https://api.tvmaze.com/singlesearch/shows?q=$encoded&embed[]=seasons&embed[]=episodes")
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
            episodes = episodes
        )
    }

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
