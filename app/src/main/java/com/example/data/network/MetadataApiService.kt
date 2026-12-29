package com.example.data.network

import com.example.BuildConfig
import com.example.data.local.MediaItemEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URLEncoder

data class EpisodeInfo(
    val id: Int,
    val season: Int,
    val number: Int,
    val name: String,
    val airdate: String,
    val imageUrl: String = "",
    val summary: String = "",
    val runtime: Int? = null,
    val rating: Double? = null
) {
    val code: String
        get() = "S%02dE%02d".format(season, number)
}

data class SeasonInfo(
    val id: Int,
    val number: Int,
    val name: String = "",
    val episodeCount: Int = 0,
    val premiereDate: String = "",
    val endDate: String = "",
    val imageUrl: String = "",
    val summary: String = ""
)

data class SeriesDetailData(
    val media: MediaItemEntity,
    val networkName: String = "",
    val status: String = "",
    val seasons: List<SeasonInfo> = emptyList(),
    val episodes: List<EpisodeInfo> = emptyList(),
    val tmdbId: Int? = null
)

data class AiringTodayItem(
    val id: String,
    val showTitle: String,
    val episodeCode: String,
    val episodeTitle: String,
    val posterUrl: String,
    val networkName: String,
    val imdbId: String?,
    val tvmazeId: Int?,
    val season: Int = 1,
    val number: Int = 1
)

data class DiscoverRow(
    val id: String,
    val provider: com.example.data.local.DiscoverProvider,
    val titleTr: String,
    val titleEn: String,
    val items: List<MediaItemEntity> = emptyList()
)

data class DiscoverCatalog(
    val rows: List<DiscoverRow> = emptyList(),
    val airingToday: List<AiringTodayItem> = emptyList()
) {
    val allItems: List<MediaItemEntity>
        get() = rows.flatMap { it.items }
}

data class TmdbEpisodeLocalization(
    val number: Int,
    val name: String,
    val overview: String
)

private data class TmdbShowLocalization(
    val tmdbId: Int,
    val title: String,
    val overview: String,
    val seasonOverviews: Map<Int, Pair<String, String>> // seasonNumber -> (name, overview)
)

class MetadataApiService {
    private val client = CloudflareCookieStore.okHttpClient

    private fun activeTmdbKey(): String? {
        val raw = runCatching { BuildConfig.TMDB_API_KEY }.getOrDefault("").trim()
        if (raw.isBlank() || raw == "TMDB_API_KEY_DEFAULT_VALUE" || raw.startsWith("YOUR_")) {
            return null
        }
        return raw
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
        enabledCatalogIds: Set<String> = com.example.data.local.DiscoverCatalogRegistry.defaultEnabledIds,
        preferTurkish: Boolean = true
    ): DiscoverCatalog = withContext(Dispatchers.IO) {
        val activeIds = enabledCatalogIds.ifEmpty {
            com.example.data.local.DiscoverCatalogRegistry.defaultEnabledIds
        }
        val selectedOptions = com.example.data.local.DiscoverCatalogRegistry.allOptions
            .filter { it.id in activeIds }

        coroutineScope {
            val airingDeferred = if (com.example.data.local.DiscoverCatalogRegistry.NUVIO_AIRING_TODAY in activeIds) {
                async { fetchAiringToday() }
            } else {
                null
            }

            val rowDeferreds = selectedOptions
                .filter { it.id != com.example.data.local.DiscoverCatalogRegistry.NUVIO_AIRING_TODAY }
                .map { option ->
                    async {
                        val items = fetchCatalogItemsForOption(option.id, preferTurkish)
                        if (items.isNotEmpty()) {
                            DiscoverRow(
                                id = option.id,
                                provider = option.provider,
                                titleTr = option.titleTr,
                                titleEn = option.titleEn,
                                items = items
                            )
                        } else null
                    }
                }

            val rows = rowDeferreds.mapNotNull { it.await() }
            val airing = airingDeferred?.await() ?: emptyList()

            DiscoverCatalog(
                rows = rows,
                airingToday = airing
            )
        }
    }

    private fun fetchCatalogItemsForOption(catalogId: String, preferTurkish: Boolean): List<MediaItemEntity> {
        return when (catalogId) {
            com.example.data.local.DiscoverCatalogRegistry.CINEMETA_TOP_SERIES ->
                fetchCinemetaCatalog("series", "top").ifEmpty { fetchTrendingTvShows() }
            com.example.data.local.DiscoverCatalogRegistry.CINEMETA_TOP_MOVIES ->
                fetchCinemetaCatalog("movie", "top").ifEmpty { fetchTopMovies() }
            com.example.data.local.DiscoverCatalogRegistry.CINEMETA_IMDB_SERIES ->
                fetchCinemetaCatalog("series", "imdbRating")
            com.example.data.local.DiscoverCatalogRegistry.CINEMETA_IMDB_MOVIES ->
                fetchCinemetaCatalog("movie", "imdbRating")
            com.example.data.local.DiscoverCatalogRegistry.CINEMETA_NEW_SERIES ->
                fetchCinemetaCatalog("series", "year")
            com.example.data.local.DiscoverCatalogRegistry.CINEMETA_NEW_MOVIES ->
                fetchCinemetaCatalog("movie", "year")
            com.example.data.local.DiscoverCatalogRegistry.NUVIO_TRENDING -> {
                val tmdb = if (activeTmdbKey() != null) fetchTmdbTrendingAll(preferTurkish) else emptyList()
                tmdb.ifEmpty {
                    val shows = fetchTrendingTvShows().take(10)
                    val movies = fetchTopMovies().take(10)
                    shows.zip(movies).flatMap { listOf(it.first, it.second) }
                        .ifEmpty { fetchCinemetaCatalog("series", "top").take(12) }
                }
            }
            com.example.data.local.DiscoverCatalogRegistry.NUVIO_NETFLIX -> {
                val tmdb = if (activeTmdbKey() != null) fetchTmdbNetworkShows("213", preferTurkish) else emptyList()
                tmdb.ifEmpty { fetchCinemetaCatalog("series", "top", genre = "Drama") }
            }
            com.example.data.local.DiscoverCatalogRegistry.NUVIO_HBO_APPLE -> {
                val tmdb = if (activeTmdbKey() != null) fetchTmdbNetworkShows("49|2552", preferTurkish) else emptyList()
                tmdb.ifEmpty { fetchCinemetaCatalog("series", "top", genre = "Crime") }
            }
            com.example.data.local.DiscoverCatalogRegistry.NUVIO_SCIFI_THRILLER -> {
                val tmdb = if (activeTmdbKey() != null) fetchTmdbGenreMovies("878,53", preferTurkish) else emptyList()
                tmdb.ifEmpty { fetchCinemetaCatalog("movie", "top", genre = "Sci-Fi") }
            }
            else -> emptyList()
        }
    }

    private fun fetchCinemetaCatalog(
        type: String,
        catalog: String,
        genre: String? = null
    ): List<MediaItemEntity> = runCatching {
        val url = if (!genre.isNullOrBlank()) {
            "https://v3-cinemeta.strem.io/catalog/$type/$catalog/genre=${URLEncoder.encode(genre, "UTF-8")}.json"
        } else {
            "https://v3-cinemeta.strem.io/catalog/$type/$catalog.json"
        }
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use emptyList()
            val root = JSONObject(response.body?.string().orEmpty())
            val metas = root.optJSONArray("metas") ?: return@use emptyList()
            val isTv = type == "series"
            (0 until minOf(metas.length(), 22)).mapNotNull { i ->
                val obj = metas.optJSONObject(i) ?: return@mapNotNull null
                val imdbId = obj.optString("imdb_id", obj.optString("id", "")).trim()
                val name = obj.optString("name", "").trim()
                val poster = obj.optString("poster", "").takeIf { it.startsWith("http") } ?: ""
                if (name.isBlank() || poster.isBlank()) return@mapNotNull null
                val releaseInfo = obj.optString("releaseInfo", obj.optString("year", ""))
                val year = Regex("\\d{4}").find(releaseInfo)?.value ?: ""
                val rating = obj.optString("imdbRating", "").toDoubleOrNull()
                val genresArr = obj.optJSONArray("genres")
                val genres = if (genresArr != null) {
                    (0 until genresArr.length()).mapNotNull { idx ->
                        genresArr.optString(idx).takeIf { it.isNotBlank() }
                    }.take(3).joinToString(", ")
                } else ""
                val desc = obj.optString("description", "").trim()
                val slug = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

                MediaItemEntity(
                    id = "cinemeta_${type}_${imdbId.ifBlank { name.hashCode() }}",
                    title = name,
                    originalTitle = name,
                    mediaType = if (isTv) "TV" else "MOVIE",
                    year = year,
                    posterUrl = poster,
                    imdbId = imdbId.takeIf { it.startsWith("tt") },
                    traktSlug = slug,
                    rating = rating,
                    genresCsv = genres,
                    summary = desc,
                    lastEpisodeLabel = if (isTv) "S01E01" else null,
                    isTracked = false
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun fetchTmdbTrendingAll(preferTurkish: Boolean): List<MediaItemEntity> = runCatching {
        val lang = if (preferTurkish) "tr-TR" else "en-US"
        val root = fetchTmdbJson("/trending/all/week?language=$lang") ?: return@runCatching emptyList()
        val results = root.optJSONArray("results") ?: return@runCatching emptyList()
        (0 until minOf(results.length(), 20)).mapNotNull { i ->
            val obj = results.optJSONObject(i) ?: return@mapNotNull null
            val mediaTypeRaw = obj.optString("media_type", "")
            if (mediaTypeRaw != "tv" && mediaTypeRaw != "movie") return@mapNotNull null
            val isTv = mediaTypeRaw == "tv"
            val tmdbId = obj.optInt("id", 0)
            val title = obj.optString(if (isTv) "name" else "title", "").trim()
            val original = obj.optString(if (isTv) "original_name" else "original_title", title).trim().ifBlank { title }
            val posterPath = obj.optString("poster_path", "").takeIf { it.isNotBlank() && it != "null" }
            if (tmdbId <= 0 || title.isBlank() || posterPath == null) return@mapNotNull null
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
                posterUrl = "https://image.tmdb.org/t/p/w500$posterPath",
                traktSlug = original.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-'),
                rating = rating,
                genresCsv = genres,
                summary = overview,
                lastEpisodeLabel = if (isTv) "S01E01" else null,
                isTracked = false
            )
        }
    }.getOrDefault(emptyList())

    private fun fetchTmdbNetworkShows(networkIds: String, preferTurkish: Boolean): List<MediaItemEntity> = runCatching {
        val lang = if (preferTurkish) "tr-TR" else "en-US"
        val encodedNetworks = URLEncoder.encode(networkIds, "UTF-8")
        val root = fetchTmdbJson("/discover/tv?with_networks=$encodedNetworks&sort_by=popularity.desc&language=$lang")
            ?: return@runCatching emptyList()
        val results = root.optJSONArray("results") ?: return@runCatching emptyList()
        (0 until minOf(results.length(), 18)).mapNotNull { i ->
            val obj = results.optJSONObject(i) ?: return@mapNotNull null
            val tmdbId = obj.optInt("id", 0)
            val name = obj.optString("name", "").trim()
            val original = obj.optString("original_name", name).trim().ifBlank { name }
            val posterPath = obj.optString("poster_path", "").takeIf { it.isNotBlank() && it != "null" }
            if (tmdbId <= 0 || name.isBlank() || posterPath == null) return@mapNotNull null
            val firstAir = obj.optString("first_air_date", "")
            val year = if (firstAir.length >= 4) firstAir.substring(0, 4) else ""
            val rating = obj.optDouble("vote_average", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
            val overview = obj.optString("overview", "").trim()
            val genres = mapTmdbGenreIds(obj.optJSONArray("genre_ids"), preferTurkish)

            MediaItemEntity(
                id = "tmdb_tv_$tmdbId",
                title = name,
                originalTitle = original,
                mediaType = "TV",
                year = year,
                posterUrl = "https://image.tmdb.org/t/p/w500$posterPath",
                traktSlug = original.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-'),
                rating = rating,
                genresCsv = genres,
                summary = overview,
                lastEpisodeLabel = "S01E01",
                isTracked = false
            )
        }
    }.getOrDefault(emptyList())

    private fun fetchTmdbGenreMovies(genreIds: String, preferTurkish: Boolean): List<MediaItemEntity> = runCatching {
        val lang = if (preferTurkish) "tr-TR" else "en-US"
        val encodedGenres = URLEncoder.encode(genreIds, "UTF-8")
        val root = fetchTmdbJson("/discover/movie?with_genres=$encodedGenres&sort_by=popularity.desc&language=$lang")
            ?: return@runCatching emptyList()
        val results = root.optJSONArray("results") ?: return@runCatching emptyList()
        (0 until minOf(results.length(), 18)).mapNotNull { i ->
            val obj = results.optJSONObject(i) ?: return@mapNotNull null
            val tmdbId = obj.optInt("id", 0)
            val title = obj.optString("title", "").trim()
            val original = obj.optString("original_title", title).trim().ifBlank { title }
            val posterPath = obj.optString("poster_path", "").takeIf { it.isNotBlank() && it != "null" }
            if (tmdbId <= 0 || title.isBlank() || posterPath == null) return@mapNotNull null
            val release = obj.optString("release_date", "")
            val year = if (release.length >= 4) release.substring(0, 4) else ""
            val rating = obj.optDouble("vote_average", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
            val overview = obj.optString("overview", "").trim()
            val genres = mapTmdbGenreIds(obj.optJSONArray("genre_ids"), preferTurkish)

            MediaItemEntity(
                id = "tmdb_movie_$tmdbId",
                title = title,
                originalTitle = original,
                mediaType = "MOVIE",
                year = year,
                posterUrl = "https://image.tmdb.org/t/p/w500$posterPath",
                traktSlug = original.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-'),
                rating = rating,
                genresCsv = genres,
                summary = overview,
                isTracked = false
            )
        }
    }.getOrDefault(emptyList())

    private fun fetchTmdbTrendingShows(preferTurkish: Boolean): List<MediaItemEntity> = runCatching {
        val lang = if (preferTurkish) "tr-TR" else "en-US"
        val root = fetchTmdbJson("/trending/tv/week?language=$lang") ?: return@runCatching emptyList()
        val results = root.optJSONArray("results") ?: return@runCatching emptyList()
        (0 until minOf(results.length(), 20)).mapNotNull { i ->
            val obj = results.optJSONObject(i) ?: return@mapNotNull null
            val tmdbId = obj.optInt("id", 0)
            val name = obj.optString("name", "").trim()
            val originalName = obj.optString("original_name", name).trim().ifBlank { name }
            val posterPath = obj.optString("poster_path", "").takeIf { it.isNotBlank() && it != "null" }
            if (tmdbId <= 0 || name.isBlank() || posterPath == null) return@mapNotNull null
            val firstAir = obj.optString("first_air_date", "")
            val year = if (firstAir.length >= 4) firstAir.substring(0, 4) else ""
            val rating = obj.optDouble("vote_average", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
            val overview = obj.optString("overview", "").trim()
            val genreNames = mapTmdbGenreIds(obj.optJSONArray("genre_ids"), preferTurkish)
            val slug = originalName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

            MediaItemEntity(
                id = "tmdb_tv_$tmdbId",
                title = name,
                originalTitle = originalName,
                mediaType = "TV",
                year = year,
                posterUrl = "https://image.tmdb.org/t/p/w500$posterPath",
                traktSlug = slug,
                rating = rating,
                genresCsv = genreNames,
                summary = overview,
                lastEpisodeLabel = "S01E01",
                isTracked = false
            )
        }
    }.getOrDefault(emptyList())

    private fun fetchTmdbPopularMovies(preferTurkish: Boolean): List<MediaItemEntity> = runCatching {
        val lang = if (preferTurkish) "tr-TR" else "en-US"
        val root = fetchTmdbJson("/movie/popular?language=$lang&region=TR") ?: return@runCatching emptyList()
        val results = root.optJSONArray("results") ?: return@runCatching emptyList()
        (0 until minOf(results.length(), 20)).mapNotNull { i ->
            val obj = results.optJSONObject(i) ?: return@mapNotNull null
            val tmdbId = obj.optInt("id", 0)
            val title = obj.optString("title", "").trim()
            val originalTitle = obj.optString("original_title", title).trim().ifBlank { title }
            val posterPath = obj.optString("poster_path", "").takeIf { it.isNotBlank() && it != "null" }
            if (tmdbId <= 0 || title.isBlank() || posterPath == null) return@mapNotNull null
            val release = obj.optString("release_date", "")
            val year = if (release.length >= 4) release.substring(0, 4) else ""
            val rating = obj.optDouble("vote_average", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
            val overview = obj.optString("overview", "").trim()
            val genreNames = mapTmdbGenreIds(obj.optJSONArray("genre_ids"), preferTurkish)
            val slug = originalTitle.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

            MediaItemEntity(
                id = "tmdb_movie_$tmdbId",
                title = title,
                originalTitle = originalTitle,
                mediaType = "MOVIE",
                year = year,
                posterUrl = "https://image.tmdb.org/t/p/w500$posterPath",
                traktSlug = slug,
                rating = rating,
                genresCsv = genreNames,
                summary = overview,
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

    private fun mapTmdbGenreIds(arr: JSONArray?, preferTurkish: Boolean): String {
        if (arr == null || arr.length() == 0) return ""
        val trMap = mapOf(
            28 to "Aksiyon", 12 to "Macera", 16 to "Animasyon", 35 to "Komedi",
            80 to "Suç", 99 to "Belgesel", 18 to "Dram", 10751 to "Aile",
            14 to "Fantastik", 36 to "Tarih", 27 to "Korku", 10402 to "Müzik",
            9648 to "Gizem", 10749 to "Romantik", 878 to "Bilim Kurgu",
            53 to "Gerilim", 10752 to "Savaş", 37 to "Western",
            10759 to "Aksiyon & Macera", 10765 to "Bilim Kurgu & Fantastik",
            10768 to "Savaş & Politik"
        )
        val enMap = mapOf(
            28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy",
            80 to "Crime", 99 to "Documentary", 18 to "Drama", 10751 to "Family",
            14 to "Fantasy", 36 to "History", 27 to "Horror", 10402 to "Music",
            9648 to "Mystery", 10749 to "Romance", 878 to "Sci-Fi",
            53 to "Thriller", 10752 to "War", 37 to "Western",
            10759 to "Action & Adventure", 10765 to "Sci-Fi & Fantasy",
            10768 to "War & Politics"
        )
        val lookup = if (preferTurkish) trMap else enMap
        return (0 until arr.length())
            .mapNotNull { lookup[arr.optInt(it)] }
            .distinct()
            .take(3)
            .joinToString(", ")
    }

    private fun fetchTrendingTvShows(): List<MediaItemEntity> = runCatching {
        val request = Request.Builder()
            .url("https://api.tvmaze.com/shows?page=0")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use emptyList()
            val arr = JSONArray(response.body?.string().orEmpty())
            val shows = (0 until arr.length()).mapNotNull { i ->
                val show = arr.optJSONObject(i) ?: return@mapNotNull null
                val weight = show.optInt("weight", 0)
                val rating = show.optJSONObject("rating")?.optDouble("average")?.takeIf { !it.isNaN() }
                val image = show.optJSONObject("image")
                val poster = image?.optString("original")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: image?.optString("medium")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: ""
                if (poster.isBlank()) return@mapNotNull null
                val id = show.optInt("id", -1)
                val name = show.optString("name", "")
                if (id <= 0 || name.isBlank()) return@mapNotNull null
                val premiered = show.optString("premiered", "")
                val year = if (premiered.length >= 4) premiered.substring(0, 4) else ""
                val externals = show.optJSONObject("externals")
                val imdbId = externals?.optString("imdb")?.takeIf { it.isNotBlank() && it != "null" }
                val tvdbId = externals?.optInt("thetvdb", 0)?.takeIf { it > 0 }?.toString()
                val genresArr = show.optJSONArray("genres")
                val genres = if (genresArr != null) {
                    (0 until genresArr.length()).map { genresArr.getString(it) }.joinToString(", ")
                } else ""
                val rawSummary = show.optString("summary", "")
                val cleanSummary = if (rawSummary.isNotBlank()) Jsoup.parse(rawSummary).text() else ""
                val slug = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

                weight to MediaItemEntity(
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
            shows.sortedByDescending { (weight, item) -> weight * 10 + ((item.rating ?: 0.0) * 10).toInt() }
                .take(24)
                .map { it.second }
        }
    }.getOrDefault(emptyList())

    private fun fetchTopMovies(): List<MediaItemEntity> = runCatching {
        val rssRequest = Request.Builder()
            .url("https://itunes.apple.com/tr/rss/topmovies/limit=24/json")
            .build()
        val rssItems = client.newCall(rssRequest).execute().use { response ->
            if (!response.isSuccessful) return@use emptyList()
            val root = JSONObject(response.body?.string().orEmpty())
            val entries = root.optJSONObject("feed")?.optJSONArray("entry") ?: return@use emptyList()
            (0 until entries.length()).mapNotNull { i ->
                val entry = entries.optJSONObject(i) ?: return@mapNotNull null
                val title = entry.optJSONObject("im:name")?.optString("label").orEmpty()
                if (title.isBlank()) return@mapNotNull null
                val id = entry.optJSONObject("id")?.optJSONObject("attributes")?.optString("im:id")
                    ?: "movie_${title.hashCode()}"
                val images = entry.optJSONArray("im:image")
                val posterRaw = if (images != null && images.length() > 0) {
                    images.optJSONObject(images.length() - 1)?.optString("label").orEmpty()
                } else ""
                val poster = posterRaw
                    .replace("113x170bb", "600x900bb")
                    .replace("60x60bb", "600x600bb")
                val releaseDate = entry.optJSONObject("im:releaseDate")?.optString("label").orEmpty()
                val year = if (releaseDate.length >= 4) releaseDate.substring(0, 4) else ""
                val genre = entry.optJSONObject("category")?.optJSONObject("attributes")?.optString("label").orEmpty()
                val summary = entry.optJSONObject("summary")?.optString("label").orEmpty()
                val slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

                MediaItemEntity(
                    id = "itunes_$id",
                    title = title,
                    originalTitle = title,
                    mediaType = "MOVIE",
                    year = year,
                    posterUrl = poster,
                    traktSlug = slug,
                    genresCsv = genre,
                    summary = summary,
                    isTracked = false
                )
            }
        }
        if (rssItems.isNotEmpty()) return@runCatching rssItems
        searchItunesMovies("2025")
    }.getOrDefault(emptyList())

    private fun fetchAiringToday(): List<AiringTodayItem> = runCatching {
        val request = Request.Builder()
            .url("https://api.tvmaze.com/schedule")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use emptyList()
            val arr = JSONArray(response.body?.string().orEmpty())
            (0 until arr.length()).mapNotNull { i ->
                val ep = arr.optJSONObject(i) ?: return@mapNotNull null
                val show = ep.optJSONObject("show") ?: return@mapNotNull null
                val showName = show.optString("name", "")
                val season = ep.optInt("season", 0)
                val number = ep.optInt("number", 0)
                if (showName.isBlank() || season <= 0 || number <= 0) return@mapNotNull null
                val image = show.optJSONObject("image")
                val poster = image?.optString("medium")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: image?.optString("original")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: ""
                if (poster.isBlank()) return@mapNotNull null
                val network = show.optJSONObject("network")?.optString("name")
                    ?: show.optJSONObject("webChannel")?.optString("name")
                    ?: "TV"
                val imdbId = show.optJSONObject("externals")?.optString("imdb")
                    ?.takeIf { it.isNotBlank() && it != "null" }
                val showId = show.optInt("id", 0).takeIf { it > 0 }

                AiringTodayItem(
                    id = "air_${ep.optInt("id", i)}",
                    showTitle = showName,
                    episodeCode = "S%02dE%02d".format(season, number),
                    episodeTitle = ep.optString("name", ""),
                    posterUrl = poster,
                    networkName = network,
                    imdbId = imdbId,
                    tvmazeId = showId,
                    season = season,
                    number = number
                )
            }.distinctBy { "${it.showTitle}_${it.episodeCode}" }.take(15)
        }
    }.getOrDefault(emptyList())

    suspend fun searchMedia(
        query: String,
        omdbApiKey: String = "",
        preferTurkish: Boolean = true
    ): List<MediaItemEntity> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isBlank()) return@withContext emptyList()

            coroutineScope {
                val tmdbDeferred = async {
                    if (activeTmdbKey() != null) searchTmdbMulti(trimmed, preferTurkish) else emptyList()
                }
                val tvMazeDeferred = async { searchTvMaze(trimmed) }
                val imdbDeferred = async { searchImdbSuggestions(trimmed) }
                val itunesDeferred = async { searchItunesMovies(trimmed) }
                val omdbDeferred = async {
                    if (omdbApiKey.isNotBlank()) searchOmdb(trimmed, omdbApiKey) else emptyList()
                }

                val tmdb = tmdbDeferred.await()
                val tvMaze = tvMazeDeferred.await()
                val imdb = imdbDeferred.await()
                val itunes = itunesDeferred.await()
                val omdb = omdbDeferred.await()

                val merged = LinkedHashMap<String, MediaItemEntity>()
                (tmdb + tvMaze + omdb + imdb + itunes).forEach { item ->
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
        withContext(Dispatchers.IO) {
            if (!preferTurkish) return@withContext media
            // Tier 1: TMDB tr-TR API
            val tmdbResult = fetchTmdbMovieLocalization(media)
            if (tmdbResult != null) {
                return@withContext media.copy(
                    title = tmdbResult.first.ifBlank { media.title },
                    summary = tmdbResult.second.ifBlank { media.summary }
                )
            }
            // Tier 2: Turkish Wikipedia summary
            val wikiTr = fetchTurkishWikipediaSummary(media.originalTitle.ifBlank { media.title }, media.imdbId)
            if (!wikiTr.isNullOrBlank()) {
                return@withContext media.copy(summary = wikiTr)
            }
            media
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
                    // Also localize the first season's episodes via TMDB tr-TR immediately
                    val firstSeasonNum = enrichedSeasons.firstOrNull()?.number
                    if (firstSeasonNum != null && preferTurkish) {
                        val trEps = fetchTmdbSeasonEpisodes(tmdbLoc.tmdbId, firstSeasonNum, true)
                        if (trEps.isNotEmpty()) {
                            enrichedEpisodes = mergeTmdbSeasonEpisodes(enrichedEpisodes, firstSeasonNum, trEps)
                        }
                    }
                }

                // Tier 2 fallback: Turkish Wikipedia summary when TMDB didn't provide a Turkish overview
                if (preferTurkish && (tmdbLoc == null || tmdbLoc.overview.isBlank())) {
                    val wikiTr = fetchTurkishWikipediaSummary(
                        title = enrichedMedia.originalTitle.ifBlank { enrichedMedia.title },
                        imdbId = enrichedMedia.imdbId
                    )
                    if (!wikiTr.isNullOrBlank()) {
                        enrichedMedia = enrichedMedia.copy(summary = wikiTr)
                    }
                }

                base.copy(
                    media = enrichedMedia,
                    seasons = enrichedSeasons,
                    episodes = enrichedEpisodes,
                    tmdbId = resolvedTmdbId
                )
            }
        }.getOrDefault(SeriesDetailData(media = media))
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

    private fun extractTmdbIdFromEntity(media: MediaItemEntity): Int? {
        return when {
            media.id.startsWith("tmdb_tv_") -> media.id.removePrefix("tmdb_tv_").toIntOrNull()
            media.id.startsWith("tmdb_movie_") -> media.id.removePrefix("tmdb_movie_").toIntOrNull()
            else -> null
        }
    }

    private fun fetchTmdbShowLocalization(
        media: MediaItemEntity,
        preferTurkish: Boolean
    ): TmdbShowLocalization? {
        if (activeTmdbKey() == null) return null
        val lang = if (preferTurkish) "tr-TR" else "en-US"

        // 1. Resolve TMDB ID directly, by IMDb ID, or by title search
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
        return TmdbShowLocalization(
            tmdbId = tmdbId,
            title = title,
            overview = overview,
            seasonOverviews = seasonMap
        )
    }

    private fun fetchTmdbMovieLocalization(media: MediaItemEntity): Pair<String, String>? {
        if (activeTmdbKey() == null) return null
        var tmdbId = extractTmdbIdFromEntity(media)
        if (tmdbId == null && !media.imdbId.isNullOrBlank()) {
            val found = fetchTmdbJson("/find/${media.imdbId}?external_source=imdb_id&language=tr-TR")
            val movieResults = found?.optJSONArray("movie_results")
            if (movieResults != null && movieResults.length() > 0) {
                tmdbId = movieResults.optJSONObject(0)?.optInt("id", 0)?.takeIf { it > 0 }
            }
        }
        if (tmdbId == null) {
            val q = URLEncoder.encode(media.originalTitle.ifBlank { media.title }, "UTF-8")
            val searched = fetchTmdbJson("/search/movie?query=$q&language=tr-TR")
            val results = searched?.optJSONArray("results")
            if (results != null && results.length() > 0) {
                tmdbId = results.optJSONObject(0)?.optInt("id", 0)?.takeIf { it > 0 }
            }
        }
        if (tmdbId == null) return null

        val details = fetchTmdbJson("/movie/$tmdbId?language=tr-TR") ?: return null
        val title = details.optString("title", "").trim()
        val overview = details.optString("overview", "").trim()
        return if (overview.isNotBlank() || title.isNotBlank()) title to overview else null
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

    private fun resolveTrWikiTitleFromWikidata(title: String, imdbId: String?): String? {
        // 1. Prefer exact IMDb P345 lookup on Wikidata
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

        // 2. Fallback: Wikidata wbsearchentities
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
