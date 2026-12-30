package com.example.data.network

import com.example.BuildConfig
import com.example.data.local.DiscoverCatalogRegistry
import com.example.data.local.MediaItemEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URLEncoder

class MetadataApiService {
    private val client = CloudflareCookieStore.okHttpClient

    @Volatile
    private var userTmdbApiKey: String = ""

    @Volatile
    private var userTvdbApiKey: String = ""

    @Volatile
    private var userTraktClientId: String = ""

    @Volatile
    private var cachedTvdbToken: String? = null

    @Volatile
    private var cachedTvdbTokenForKey: String = ""

    private val discoverFetcher = DiscoverCatalogFetcher(
        client = client,
        activeTmdbKey = ::activeTmdbKey,
        activeTraktClientId = ::activeTraktClientId,
        fetchTmdbJson = ::fetchTmdbJson,
        searchItunesMovies = ::searchItunesMovies
    )

    private val localizationHelper = MetadataLocalizationHelper(
        client = client,
        activeTmdbKey = ::activeTmdbKey,
        fetchTmdbJson = ::fetchTmdbJson,
        activeTvdbKey = ::activeTvdbKey,
        fetchTvdbJson = ::fetchTvdbJson
    )

    private val extrasFetcher = MetadataExtrasFetcher(
        client = client,
        activeTmdbKey = ::activeTmdbKey,
        fetchTmdbJson = ::fetchTmdbJson,
        fetchGenreCatalog = { genreKey, scope, tr -> discoverFetcher.fetchGenreCatalog(genreKey, scope, tr) }
    )

    fun updateApiKeys(tmdbApiKey: String, tvdbApiKey: String, traktClientId: String = "") {
        userTmdbApiKey = tmdbApiKey.trim()
        userTraktClientId = traktClientId.trim()
        val cleanTvdb = tvdbApiKey.trim()
        if (cleanTvdb != userTvdbApiKey) {
            userTvdbApiKey = cleanTvdb
            cachedTvdbToken = null
            cachedTvdbTokenForKey = ""
        }
    }

    private fun activeTmdbKey(): String? {
        val userKey = userTmdbApiKey.trim()
        if (userKey.isNotBlank()) return userKey
        val raw = runCatching { BuildConfig.TMDB_API_KEY }.getOrDefault("").trim()
        if (raw.isBlank() || raw == "TMDB_API_KEY_DEFAULT_VALUE" || raw.startsWith("YOUR_")) {
            return null
        }
        return raw
    }

    private fun activeTvdbKey(): String? = userTvdbApiKey.trim().takeIf { it.isNotBlank() }

    private fun activeTraktClientId(): String? = userTraktClientId.trim().takeIf { it.isNotBlank() }

    private fun fetchTvdbJwtToken(): String? {
        val key = activeTvdbKey() ?: return null
        val cached = cachedTvdbToken
        if (!cached.isNullOrBlank() && cachedTvdbTokenForKey == key) {
            return cached
        }
        return runCatching {
            val payload = JSONObject().put("apikey", key).toString()
            val mediaType = "application/json; charset=utf-8".toMediaType()
            val req = Request.Builder()
                .url("https://api4.thetvdb.com/v4/login")
                .post(payload.toRequestBody(mediaType))
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                val token = JSONObject(body).optJSONObject("data")?.optString("token", "")?.trim()
                if (!token.isNullOrBlank()) {
                    cachedTvdbToken = token
                    cachedTvdbTokenForKey = key
                    token
                } else null
            }
        }.getOrNull()
    }

    private fun fetchTvdbJson(pathWithQuery: String): JSONObject? {
        val token = fetchTvdbJwtToken() ?: return null
        return runCatching {
            val req = Request.Builder()
                .url("https://api4.thetvdb.com/v4$pathWithQuery")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $token")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 401) {
                    cachedTvdbToken = null
                    return@use null
                }
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) null else JSONObject(body)
            }
        }.getOrNull()
    }

    private fun fetchTmdbJson(pathWithQuery: String): JSONObject? {
        val key = activeTmdbKey() ?: return null
        val isBearer = key.length > 60 || key.startsWith("eyJ")
        val url = if (isBearer) {
            "https://api.themoviedb.org/3$pathWithQuery"
        } else {
            val sep = if (pathWithQuery.contains("?")) "&" else "?"
            "https://api.themoviedb.org/3$pathWithQuery${sep}api_key=${URLEncoder.encode(key, "UTF-8")}"
        }
        return runCatching {
            val builder = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
            if (isBearer) {
                builder.header("Authorization", "Bearer $key")
            }
            client.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) null else JSONObject(body)
            }
        }.getOrNull()
    }

    suspend fun fetchDiscoverCatalog(
        enabledCatalogIds: Set<String> = DiscoverCatalogRegistry.defaultEnabledIds,
        preferTurkish: Boolean = true
    ): DiscoverCatalog = discoverFetcher.fetchDiscoverCatalog(enabledCatalogIds, preferTurkish)

    suspend fun fetchGenreCatalog(
        genreKey: String,
        mediaScope: String,
        preferTurkish: Boolean = true
    ): List<MediaItemEntity> = discoverFetcher.fetchGenreCatalog(genreKey, mediaScope, preferTurkish)

    suspend fun fetchEpisodes(tvmazeId: Int): List<EpisodeInfo> =
        localizationHelper.fetchEpisodes(tvmazeId)

    suspend fun fetchMovieTurkishDetail(media: MediaItemEntity, preferTurkish: Boolean = true): MediaItemEntity =
        localizationHelper.fetchMovieTurkishDetail(media, preferTurkish)

    suspend fun fetchMovieDetails(media: MediaItemEntity, preferTurkish: Boolean = true): SeriesDetailData =
        localizationHelper.fetchMovieDetails(media, preferTurkish)

    suspend fun fetchSeriesDetails(media: MediaItemEntity, preferTurkish: Boolean = true): SeriesDetailData =
        localizationHelper.fetchSeriesDetails(media, preferTurkish)

    suspend fun fetchPersonFilmography(personName: String, preferTurkish: Boolean = true): List<MediaItemEntity> =
        extrasFetcher.fetchPersonFilmography(personName, preferTurkish)

    suspend fun fetchSimilarTitles(
        detail: SeriesDetailData,
        localPool: List<MediaItemEntity> = emptyList(),
        preferTurkish: Boolean = true
    ): List<MediaItemEntity> =
        extrasFetcher.fetchSimilarTitles(detail, localPool, preferTurkish)

    suspend fun fetchTmdbSeasonEpisodes(
        tmdbShowId: Int,
        seasonNumber: Int,
        preferTurkish: Boolean = true
    ): List<TmdbEpisodeLocalization> =
        localizationHelper.fetchTmdbSeasonEpisodes(tmdbShowId, seasonNumber, preferTurkish)

    fun mergeTmdbSeasonEpisodes(
        episodes: List<EpisodeInfo>,
        seasonNumber: Int,
        localizations: List<TmdbEpisodeLocalization>
    ): List<EpisodeInfo> =
        localizationHelper.mergeTmdbSeasonEpisodes(episodes, seasonNumber, localizations)

    suspend fun fetchTurkishWikipediaSummary(title: String, imdbId: String?): String? =
        localizationHelper.fetchTurkishWikipediaSummary(title, imdbId)

    suspend fun searchMedia(
        query: String,
        omdbApiKey: String = "",
        preferTurkish: Boolean = true
    ): List<MediaItemEntity> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()

        coroutineScope {
            val tmdbDeferred = async {
                if (activeTmdbKey() != null) searchTmdbMulti(trimmed, preferTurkish) else emptyList()
            }
            val tvdbDeferred = async {
                if (activeTvdbKey() != null) searchTvdb(trimmed, preferTurkish) else emptyList()
            }
            val tvMazeDeferred = async { searchTvMaze(trimmed) }
            val imdbDeferred = async { searchImdbSuggestions(trimmed) }
            val itunesDeferred = async { searchItunesMovies(trimmed) }
            val omdbDeferred = async {
                if (omdbApiKey.isNotBlank()) searchOmdb(trimmed, omdbApiKey) else emptyList()
            }

            val tmdb = tmdbDeferred.await()
            val tvdb = tvdbDeferred.await()
            val tvMaze = tvMazeDeferred.await()
            val imdb = imdbDeferred.await()
            val itunes = itunesDeferred.await()
            val omdb = omdbDeferred.await()

            val merged = LinkedHashMap<String, MediaItemEntity>()
            (tmdb + tvdb + tvMaze + omdb + imdb + itunes).forEach { item ->
                val dedupeKey = item.imdbId?.lowercase()
                    ?: "${item.originalTitle.ifBlank { item.title }.lowercase().trim()}_${item.mediaType}"
                val existing = merged[dedupeKey]
                if (existing == null) {
                    merged[dedupeKey] = item
                } else {
                    merged[dedupeKey] = existing.copy(
                        posterUrl = existing.posterUrl.ifBlank { item.posterUrl },
                        imdbId = existing.imdbId ?: item.imdbId,
                        tvdbId = existing.tvdbId ?: item.tvdbId,
                        tvmazeId = existing.tvmazeId ?: item.tvmazeId,
                        rating = existing.rating ?: item.rating,
                        summary = existing.summary.ifBlank { item.summary }
                    )
                }
            }
            merged.values.toList()
        }
    }

    private fun searchTvdb(query: String, preferTurkish: Boolean): List<MediaItemEntity> = runCatching {
        if (activeTvdbKey() == null) return@runCatching emptyList()
        val encoded = URLEncoder.encode(query, "UTF-8")
        val root = fetchTvdbJson("/search?query=$encoded&limit=8") ?: return@runCatching emptyList()
        val data = root.optJSONArray("data") ?: return@runCatching emptyList()
        (0 until minOf(data.length(), 8)).mapNotNull { i ->
            val obj = data.optJSONObject(i) ?: return@mapNotNull null
            val typeRaw = obj.optString("type", "").lowercase()
            if (typeRaw != "series" && typeRaw != "movie") return@mapNotNull null
            val isTv = typeRaw == "series"
            val tvdbId = obj.optString("tvdb_id", "").trim()
                .ifBlank { obj.optString("objectID", "").substringAfterLast("-") }
            val translations = obj.optJSONObject("translations")
            val overviews = obj.optJSONObject("overviews")
            val originalName = obj.optString("name", "").trim()
            val localizedTitle = if (preferTurkish) {
                translations?.optString("tur", "")?.takeIf { it.isNotBlank() } ?: originalName
            } else {
                translations?.optString("eng", "")?.takeIf { it.isNotBlank() } ?: originalName
            }
            if (localizedTitle.isBlank()) return@mapNotNull null
            val overview = if (preferTurkish) {
                overviews?.optString("tur", "")?.takeIf { it.isNotBlank() }
                    ?: obj.optString("overview", "").trim()
            } else {
                overviews?.optString("eng", "")?.takeIf { it.isNotBlank() }
                    ?: obj.optString("overview", "").trim()
            }
            val poster = obj.optString("image_url", "").takeIf { it.startsWith("http") } ?: ""
            val year = obj.optString("year", "").take(4)
            val slug = originalName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

            MediaItemEntity(
                id = "tvdb_${typeRaw}_${tvdbId.ifBlank { localizedTitle.hashCode() }}",
                title = localizedTitle,
                originalTitle = originalName.ifBlank { localizedTitle },
                mediaType = if (isTv) "TV" else "MOVIE",
                year = year,
                posterUrl = poster,
                tvdbId = tvdbId.takeIf { it.isNotBlank() },
                traktSlug = slug,
                genresCsv = if (isTv) "TV Series" else "Movie",
                summary = overview,
                lastEpisodeLabel = if (isTv) "S01E01" else null,
                isTracked = false
            )
        }
    }.getOrDefault(emptyList())

    private fun searchTmdbMulti(query: String, preferTurkish: Boolean): List<MediaItemEntity> = runCatching {
        val lang = if (preferTurkish) "tr-TR" else "en-US"
        val encoded = URLEncoder.encode(query, "UTF-8")
        val root = fetchTmdbJson("/search/multi?query=$encoded&language=$lang&include_adult=false")
            ?: return@runCatching emptyList()
        val results = root.optJSONArray("results") ?: return@runCatching emptyList()
        (0 until minOf(results.length(), 10)).mapNotNull { i ->
            val obj = results.optJSONObject(i) ?: return@mapNotNull null
            val mediaTypeRaw = obj.optString("media_type", "")
            if (mediaTypeRaw != "tv" && mediaTypeRaw != "movie") return@mapNotNull null
            val isTv = mediaTypeRaw == "tv"
            val tmdbId = obj.optInt("id", 0)
            val title = obj.optString(if (isTv) "name" else "title", "").trim()
            val original = obj.optString(if (isTv) "original_name" else "original_title", title).trim().ifBlank { title }
            if (tmdbId <= 0 || title.isBlank()) return@mapNotNull null
            val posterPath = obj.optString("poster_path", "").takeIf { it.isNotBlank() && it != "null" }
            val date = obj.optString(if (isTv) "first_air_date" else "release_date", "")
            val year = if (date.length >= 4) date.substring(0, 4) else ""
            val rating = obj.optDouble("vote_average", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
            val overview = obj.optString("overview", "").trim()
            val genres = mapTmdbGenreIds(obj.optJSONArray("genre_ids"), preferTurkish)

            MediaItemEntity(
                id = if (isTv) "tmdb_tv_$tmdbId" else "tmdb_movie_$tmdbId",
                title = title,
                originalTitle = original,
                mediaType = if (isTv) "TV" else "MOVIE",
                year = year,
                posterUrl = posterPath?.let { "https://image.tmdb.org/t/p/w500$it" } ?: "",
                traktSlug = original.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-'),
                rating = rating,
                genresCsv = genres,
                summary = overview,
                lastEpisodeLabel = if (isTv) "S01E01" else null,
                isTracked = false
            )
        }
    }.getOrDefault(emptyList())

    private fun searchTvMaze(query: String): List<MediaItemEntity> = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val request = Request.Builder()
            .url("https://api.tvmaze.com/search/shows?q=$encoded")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use emptyList()
            val arr = JSONArray(response.body?.string().orEmpty())
            (0 until minOf(arr.length(), 10)).mapNotNull { i ->
                val wrapper = arr.optJSONObject(i) ?: return@mapNotNull null
                val show = wrapper.optJSONObject("show") ?: return@mapNotNull null
                val id = show.optInt("id", -1)
                if (id <= 0) return@mapNotNull null
                val name = show.optString("name", "")
                val premiered = show.optString("premiered", "")
                val year = if (premiered.length >= 4) premiered.substring(0, 4) else ""
                val externals = show.optJSONObject("externals")
                val imdbId = externals?.optString("imdb")?.takeIf { it.isNotBlank() && it != "null" }
                val tvdbId = externals?.optInt("thetvdb", 0)?.takeIf { it > 0 }?.toString()
                val image = show.optJSONObject("image")
                val poster = image?.optString("original")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: image?.optString("medium")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: ""
                val rating = show.optJSONObject("rating")?.optDouble("average")?.takeIf { !it.isNaN() }
                val genresArr = show.optJSONArray("genres")
                val genres = if (genresArr != null) {
                    (0 until genresArr.length()).map { genresArr.getString(it) }.joinToString(", ")
                } else ""
                val rawSummary = show.optString("summary", "")
                val cleanSummary = if (rawSummary.isNotBlank()) Jsoup.parse(rawSummary).text() else ""
                val slug = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

                MediaItemEntity(
                    id = "tvmaze_$id",
                    title = name,
                    originalTitle = name,
                    mediaType = "TV",
                    year = year,
                    posterUrl = poster,
                    imdbId = imdbId,
                    tvdbId = tvdbId,
                    tvmazeId = id,
                    traktSlug = slug,
                    rating = rating,
                    genresCsv = genres,
                    summary = cleanSummary,
                    lastEpisodeLabel = "S01E01",
                    isTracked = false
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun searchImdbSuggestions(query: String): List<MediaItemEntity> = runCatching {
        val clean = query.lowercase().replace(Regex("[^a-z0-9 ]"), "").trim()
        if (clean.isEmpty()) return@runCatching emptyList()
        val firstChar = clean.first()
        val encoded = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
        val request = Request.Builder()
            .url("https://v3.sg.media-imdb.com/suggestion/$firstChar/$encoded.json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use emptyList()
            val root = JSONObject(response.body?.string().orEmpty())
            val list = root.optJSONArray("d") ?: return@use emptyList()
            (0 until minOf(list.length(), 8)).mapNotNull { i ->
                val item = list.optJSONObject(i) ?: return@mapNotNull null
                val id = item.optString("id", "")
                if (!id.startsWith("tt")) return@mapNotNull null
                val title = item.optString("l", "")
                if (title.isBlank()) return@mapNotNull null
                val qid = item.optString("qid", "")
                val mediaType = if (qid.contains("series", ignoreCase = true) || qid == "tvSeries") "TV" else "MOVIE"
                val year = item.optInt("y", 0).let { if (it > 0) it.toString() else "" }
                val poster = item.optJSONObject("i")?.optString("imageUrl").orEmpty()
                val stars = item.optString("s", "")
                val slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

                MediaItemEntity(
                    id = "imdb_$id",
                    title = title,
                    originalTitle = title,
                    mediaType = mediaType,
                    year = year,
                    posterUrl = poster,
                    imdbId = id,
                    traktSlug = slug,
                    genresCsv = if (mediaType == "TV") "TV Series" else "Movie",
                    summary = stars,
                    lastEpisodeLabel = if (mediaType == "TV") "S01E01" else null,
                    isTracked = false
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun searchItunesMovies(query: String): List<MediaItemEntity> = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val request = Request.Builder()
            .url("https://itunes.apple.com/search?term=$encoded&country=tr&media=movie&entity=movie&limit=8")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use emptyList()
            val root = JSONObject(response.body?.string().orEmpty())
            val results = root.optJSONArray("results") ?: return@use emptyList()
            (0 until results.length()).mapNotNull { i ->
                val obj = results.optJSONObject(i) ?: return@mapNotNull null
                val trackId = obj.optLong("trackId", 0L)
                val title = obj.optString("trackName", "")
                if (title.isBlank() || trackId == 0L) return@mapNotNull null
                val art = obj.optString("artworkUrl100", "").replace("100x100bb", "600x600bb")
                val releaseDate = obj.optString("releaseDate", "")
                val year = if (releaseDate.length >= 4) releaseDate.substring(0, 4) else ""
                val genre = obj.optString("primaryGenreName", "")
                val summary = obj.optString("longDescription", obj.optString("shortDescription", ""))
                MediaItemEntity(
                    id = "itunes_$trackId",
                    title = title,
                    originalTitle = title,
                    mediaType = "MOVIE",
                    year = year,
                    posterUrl = art,
                    traktSlug = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-'),
                    genresCsv = genre,
                    summary = summary,
                    isTracked = false
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun searchOmdb(query: String, apiKey: String): List<MediaItemEntity> = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val request = Request.Builder()
            .url("https://www.omdbapi.com/?apikey=$apiKey&t=$encoded")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use emptyList()
            val obj = JSONObject(response.body?.string().orEmpty())
            if (obj.optString("Response") != "True") return@use emptyList()
            val imdbId = obj.optString("imdbID", "")
            val title = obj.optString("Title", "")
            val type = if (obj.optString("Type") == "series") "TV" else "MOVIE"
            val rating = obj.optString("imdbRating", "").toDoubleOrNull()
            val poster = obj.optString("Poster", "").takeIf { it != "N/A" } ?: ""
            listOf(
                MediaItemEntity(
                    id = "omdb_${imdbId.ifBlank { title.hashCode() }}",
                    title = title,
                    originalTitle = title,
                    mediaType = type,
                    year = obj.optString("Year", ""),
                    posterUrl = poster,
                    imdbId = imdbId.takeIf { it.isNotBlank() },
                    rating = rating,
                    genresCsv = obj.optString("Genre", ""),
                    summary = obj.optString("Plot", ""),
                    lastEpisodeLabel = if (type == "TV") "S01E01" else null,
                    isTracked = false
                )
            )
        }
    }.getOrDefault(emptyList())
}
