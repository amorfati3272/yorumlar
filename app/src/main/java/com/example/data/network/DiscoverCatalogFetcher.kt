package com.example.data.network

import com.example.data.local.DiscoverCatalogRegistry
import com.example.data.local.DiscoverProvider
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

/**
 * Unified Discover catalog engine:
 * - Primary: TMDB (when API key is configured) for native Turkish localization, real weekly trending,
 *   and Turkey streaming platform shelves.
 * - Automatic keyless fallback: Cinemeta (movies/series) + TVMaze (Airing Today & backup TV).
 * - Deduplicates repeated items across consecutive shelves so Discover rows stay varied.
 */
internal class DiscoverCatalogFetcher(
    private val client: OkHttpClient,
    private val activeTmdbKey: () -> String?,
    private val activeTraktClientId: () -> String?,
    private val fetchTmdbJson: (String) -> JSONObject?,
    private val searchItunesMovies: (String) -> List<MediaItemEntity>
) {
    suspend fun fetchDiscoverCatalog(
        enabledCatalogIds: Set<String> = DiscoverCatalogRegistry.defaultEnabledIds,
        preferTurkish: Boolean = true
    ): DiscoverCatalog = withContext(Dispatchers.IO) {
        val activeIds = enabledCatalogIds.filter { it in DiscoverCatalogRegistry.validIds }.toSet()
            .ifEmpty { DiscoverCatalogRegistry.defaultEnabledIds }
        val selectedOptions = DiscoverCatalogRegistry.allOptions.filter { it.id in activeIds }

        coroutineScope {
            val airingDeferred = if (DiscoverCatalogRegistry.AIRING_TODAY in activeIds) {
                async { fetchAiringToday() }
            } else {
                null
            }

            val rowDeferreds = selectedOptions
                .filter { it.id != DiscoverCatalogRegistry.AIRING_TODAY }
                .map { option ->
                    async {
                        val (provider, items) = fetchShelf(option.id, preferTurkish)
                        if (items.isNotEmpty()) {
                            DiscoverRow(
                                id = option.id,
                                provider = provider,
                                titleTr = option.titleTr,
                                titleEn = option.titleEn,
                                items = items
                            )
                        } else null
                    }
                }

            val rawRows = rowDeferreds.mapNotNull { it.await() }
            val dedupedRows = deduplicateAcrossRows(rawRows)
            val airing = airingDeferred?.await() ?: emptyList()

            DiscoverCatalog(rows = dedupedRows, airingToday = airing)
        }
    }

    suspend fun fetchGenreCatalog(
        genreKey: String,
        mediaScope: String,
        preferTurkish: Boolean
    ): List<MediaItemEntity> = withContext(Dispatchers.IO) {
        val cleanGenre = genreKey.trim()
        if (cleanGenre.isBlank() || cleanGenre.equals("ALL", ignoreCase = true)) {
            return@withContext emptyList()
        }
        val includeMovies = mediaScope != "TV"
        val includeSeries = mediaScope != "MOVIE"
        val hasTmdb = activeTmdbKey() != null
        val tmdbMovieGenreId = mapGenreKeyToTmdbMovieId(cleanGenre)
        val tmdbTvGenreId = mapGenreKeyToTmdbTvId(cleanGenre)

        coroutineScope {
            val tmdbMovieDef = if (hasTmdb && includeMovies && tmdbMovieGenreId != null) {
                async { fetchTmdbGenreMovies(tmdbMovieGenreId, preferTurkish) }
            } else null
            val tmdbTvDef = if (hasTmdb && includeSeries && tmdbTvGenreId != null) {
                async { fetchTmdbGenreSeries(tmdbTvGenreId, preferTurkish) }
            } else null
            val cinemetaMovieDef = if (includeMovies) {
                async { fetchCinemetaCatalog("movie", "top", genre = cleanGenre) }
            } else null
            val cinemetaSeriesDef = if (includeSeries) {
                async { fetchCinemetaCatalog("series", "top", genre = cleanGenre) }
            } else null

            val primarySeries = tmdbTvDef?.await().orEmpty().ifEmpty { cinemetaSeriesDef?.await().orEmpty() }
            val primaryMovies = tmdbMovieDef?.await().orEmpty().ifEmpty { cinemetaMovieDef?.await().orEmpty() }

            val interleaved = interleave(primarySeries, primaryMovies)
            dedupeMediaList(interleaved).take(36)
        }
    }

    private fun fetchShelf(
        catalogId: String,
        preferTurkish: Boolean
    ): Pair<DiscoverProvider, List<MediaItemEntity>> {
        val hasTmdb = activeTmdbKey() != null
        return when (catalogId) {
            DiscoverCatalogRegistry.TRENDING -> {
                val tmdb = if (hasTmdb) fetchTmdbTrendingAll(preferTurkish) else emptyList()
                if (tmdb.isNotEmpty()) {
                    DiscoverProvider.TMDB to tmdb
                } else {
                    val shows = fetchCinemetaCatalog("series", "top").take(14)
                    val movies = fetchCinemetaCatalog("movie", "top").take(14)
                    val mixed = interleave(shows, movies).ifEmpty { fetchTrendingTvShows() }
                    DiscoverProvider.CINEMETA to mixed
                }
            }

            DiscoverCatalogRegistry.POPULAR_SERIES -> {
                val tmdb = if (hasTmdb) fetchTmdbList("/tv/popular", isTv = true, preferTurkish = preferTurkish) else emptyList()
                if (tmdb.isNotEmpty()) {
                    DiscoverProvider.TMDB to tmdb
                } else {
                    val fallback = fetchCinemetaCatalog("series", "top").ifEmpty { fetchTrendingTvShows() }
                    DiscoverProvider.CINEMETA to fallback
                }
            }

            DiscoverCatalogRegistry.POPULAR_MOVIES -> {
                val tmdb = if (hasTmdb) fetchTmdbList("/movie/popular", isTv = false, preferTurkish = preferTurkish) else emptyList()
                if (tmdb.isNotEmpty()) {
                    DiscoverProvider.TMDB to tmdb
                } else {
                    val fallback = fetchCinemetaCatalog("movie", "top").ifEmpty { fetchTopMovies() }
                    DiscoverProvider.CINEMETA to fallback
                }
            }

            DiscoverCatalogRegistry.TOP_RATED -> {
                val tmdb = if (hasTmdb) {
                    interleave(
                        fetchTmdbList("/tv/top_rated", isTv = true, preferTurkish = preferTurkish).take(12),
                        fetchTmdbList("/movie/top_rated", isTv = false, preferTurkish = preferTurkish).take(12)
                    )
                } else emptyList()
                if (tmdb.isNotEmpty()) {
                    DiscoverProvider.TMDB to tmdb
                } else {
                    val series = fetchCinemetaCatalog("series", "imdbRating").take(12)
                    val movies = fetchCinemetaCatalog("movie", "imdbRating").take(12)
                    DiscoverProvider.CINEMETA to interleave(series, movies)
                }
            }

            DiscoverCatalogRegistry.NEW_RELEASES -> {
                val tmdb = if (hasTmdb) {
                    interleave(
                        fetchTmdbList("/movie/now_playing", isTv = false, preferTurkish = preferTurkish).take(12),
                        fetchTmdbList("/tv/on_the_air", isTv = true, preferTurkish = preferTurkish).take(12)
                    )
                } else emptyList()
                if (tmdb.isNotEmpty()) {
                    DiscoverProvider.TMDB to tmdb
                } else {
                    val movies = fetchCinemetaCatalog("movie", "year").take(12)
                    val series = fetchCinemetaCatalog("series", "year").take(12)
                    DiscoverProvider.CINEMETA to interleave(movies, series)
                }
            }

            DiscoverCatalogRegistry.STREAMING_PICKS -> {
                val tmdb = if (hasTmdb) {
                    val region = if (preferTurkish) "TR" else "US"
                    val tvPicks = fetchTmdbStreamingDiscover(isTv = true, region = region, preferTurkish = preferTurkish)
                    val moviePicks = fetchTmdbStreamingDiscover(isTv = false, region = region, preferTurkish = preferTurkish)
                    interleave(tvPicks.take(12), moviePicks.take(12))
                } else emptyList()
                if (tmdb.isNotEmpty()) {
                    DiscoverProvider.TMDB to tmdb
                } else {
                    val drama = fetchCinemetaCatalog("series", "top", genre = "Drama").take(12)
                    val thriller = fetchCinemetaCatalog("movie", "top", genre = "Thriller").take(12)
                    DiscoverProvider.CINEMETA to interleave(drama, thriller)
                }
            }

            else -> DiscoverProvider.CINEMETA to emptyList()
        }
    }

    /**
     * Prevents the exact same titles from dominating the front of consecutive shelves
     * (especially in zero-key Cinemeta mode where Trending and Popular share items).
     */
    private fun deduplicateAcrossRows(rows: List<DiscoverRow>): List<DiscoverRow> {
        val seenLeadingKeys = mutableSetOf<String>()
        return rows.mapIndexed { rowIndex, row ->
            val uniqueInRow = dedupeMediaList(row.items)
            if (rowIndex == 0 || uniqueInRow.size <= 6) {
                uniqueInRow.take(8).forEach { seenLeadingKeys.add(dedupeKeyOf(it)) }
                row.copy(items = uniqueInRow)
            } else {
                val fresh = uniqueInRow.filter { dedupeKeyOf(it) !in seenLeadingKeys }
                val repeated = uniqueInRow.filter { dedupeKeyOf(it) in seenLeadingKeys }
                val reordered = if (fresh.size >= 5) fresh + repeated.take(4) else uniqueInRow
                reordered.take(6).forEach { seenLeadingKeys.add(dedupeKeyOf(it)) }
                row.copy(items = reordered)
            }
        }
    }

    private fun dedupeMediaList(items: List<MediaItemEntity>): List<MediaItemEntity> {
        val map = LinkedHashMap<String, MediaItemEntity>()
        items.forEach { item ->
            val key = dedupeKeyOf(item)
            if (key !in map) map[key] = item
        }
        return map.values.toList()
    }

    private fun dedupeKeyOf(item: MediaItemEntity): String {
        return item.imdbId?.lowercase()?.takeIf { it.isNotBlank() }
            ?: "${item.originalTitle.ifBlank { item.title }.trim().lowercase()}_${item.mediaType.lowercase()}"
    }

    private fun interleave(first: List<MediaItemEntity>, second: List<MediaItemEntity>): List<MediaItemEntity> {
        val out = ArrayList<MediaItemEntity>(first.size + second.size)
        val maxLen = maxOf(first.size, second.size)
        for (i in 0 until maxLen) {
            first.getOrNull(i)?.let(out::add)
            second.getOrNull(i)?.let(out::add)
        }
        return dedupeMediaList(out)
    }

    private fun mapGenreKeyToTmdbMovieId(genreKey: String): String? = when (genreKey) {
        "Drama" -> "18"
        "Action" -> "28"
        "Sci-Fi" -> "878"
        "Thriller" -> "53"
        "Crime" -> "80"
        "Comedy" -> "35"
        "Horror" -> "27"
        "Romance" -> "10749"
        "Fantasy" -> "14"
        "Mystery" -> "9648"
        "Animation" -> "16"
        "Adventure" -> "12"
        "Documentary" -> "99"
        "History" -> "36"
        else -> null
    }

    private fun mapGenreKeyToTmdbTvId(genreKey: String): String? = when (genreKey) {
        "Drama" -> "18"
        "Action" -> "10759"
        "Sci-Fi" -> "10765"
        "Thriller" -> "9648"
        "Crime" -> "80"
        "Comedy" -> "35"
        "Mystery" -> "9648"
        "Animation" -> "16"
        "Documentary" -> "99"
        "Fantasy" -> "10765"
        else -> null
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
            }.distinctBy { it.id }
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
            parseTmdbCatalogItem(obj, isTv = mediaTypeRaw == "tv", preferTurkish = preferTurkish)
        }.distinctBy { it.id }
    }.getOrDefault(emptyList())

    private fun fetchTmdbList(path: String, isTv: Boolean, preferTurkish: Boolean): List<MediaItemEntity> = runCatching {
        val lang = if (preferTurkish) "tr-TR" else "en-US"
        val regionParam = if (!isTv && preferTurkish) "&region=TR" else ""
        val root = fetchTmdbJson("$path?language=$lang$regionParam&page=1") ?: return@runCatching emptyList()
        val results = root.optJSONArray("results") ?: return@runCatching emptyList()
        (0 until minOf(results.length(), 20)).mapNotNull { i ->
            val obj = results.optJSONObject(i) ?: return@mapNotNull null
            parseTmdbCatalogItem(obj, isTv = isTv, preferTurkish = preferTurkish)
        }.distinctBy { it.id }
    }.getOrDefault(emptyList())

    private fun fetchTmdbStreamingDiscover(
        isTv: Boolean,
        region: String,
        preferTurkish: Boolean
    ): List<MediaItemEntity> = runCatching {
        val lang = if (preferTurkish) "tr-TR" else "en-US"
        val type = if (isTv) "tv" else "movie"
        // Netflix (8), Prime Video (119), Disney+ (337), Apple TV+ (350), Max (1899)
        val providers = URLEncoder.encode("8|119|337|350|1899", "UTF-8")
        val root = fetchTmdbJson(
            "/discover/$type?with_watch_providers=$providers&watch_region=$region&sort_by=popularity.desc&language=$lang"
        ) ?: return@runCatching emptyList()
        val results = root.optJSONArray("results") ?: return@runCatching emptyList()
        (0 until minOf(results.length(), 16)).mapNotNull { i ->
            val obj = results.optJSONObject(i) ?: return@mapNotNull null
            parseTmdbCatalogItem(obj, isTv = isTv, preferTurkish = preferTurkish)
        }.distinctBy { it.id }
    }.getOrDefault(emptyList())

    private fun fetchTmdbGenreMovies(genreIds: String, preferTurkish: Boolean): List<MediaItemEntity> = runCatching {
        val lang = if (preferTurkish) "tr-TR" else "en-US"
        val encodedGenres = URLEncoder.encode(genreIds, "UTF-8")
        val root = fetchTmdbJson("/discover/movie?with_genres=$encodedGenres&sort_by=popularity.desc&language=$lang")
            ?: return@runCatching emptyList()
        val results = root.optJSONArray("results") ?: return@runCatching emptyList()
        (0 until minOf(results.length(), 18)).mapNotNull { i ->
            val obj = results.optJSONObject(i) ?: return@mapNotNull null
            parseTmdbCatalogItem(obj, isTv = false, preferTurkish = preferTurkish)
        }.distinctBy { it.id }
    }.getOrDefault(emptyList())

    private fun fetchTmdbGenreSeries(genreIds: String, preferTurkish: Boolean): List<MediaItemEntity> = runCatching {
        val lang = if (preferTurkish) "tr-TR" else "en-US"
        val encodedGenres = URLEncoder.encode(genreIds, "UTF-8")
        val root = fetchTmdbJson("/discover/tv?with_genres=$encodedGenres&sort_by=popularity.desc&language=$lang")
            ?: return@runCatching emptyList()
        val results = root.optJSONArray("results") ?: return@runCatching emptyList()
        (0 until minOf(results.length(), 18)).mapNotNull { i ->
            val obj = results.optJSONObject(i) ?: return@mapNotNull null
            parseTmdbCatalogItem(obj, isTv = true, preferTurkish = preferTurkish)
        }.distinctBy { it.id }
    }.getOrDefault(emptyList())

    private fun parseTmdbCatalogItem(obj: JSONObject, isTv: Boolean, preferTurkish: Boolean): MediaItemEntity? {
        val tmdbId = obj.optInt("id", 0)
        val title = obj.optString(if (isTv) "name" else "title", "").trim()
        val original = obj.optString(if (isTv) "original_name" else "original_title", title).trim().ifBlank { title }
        val posterPath = obj.optString("poster_path", "").takeIf { it.isNotBlank() && it != "null" }
        if (tmdbId <= 0 || title.isBlank() || posterPath == null) return null
        val date = obj.optString(if (isTv) "first_air_date" else "release_date", "")
        val year = if (date.length >= 4) date.substring(0, 4) else ""
        val rating = obj.optDouble("vote_average", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
        val overview = obj.optString("overview", "").trim()
        val genres = mapTmdbGenreIds(obj.optJSONArray("genre_ids"), preferTurkish)

        return MediaItemEntity(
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
                .map { it.second }
                .distinctBy { it.id }
                .take(24)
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
            }.distinctBy { it.id }
        }
        if (rssItems.isNotEmpty()) return@runCatching rssItems
        searchItunesMovies("2025").distinctBy { it.id }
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
            }
                .distinctBy { "${it.showTitle}_${it.episodeCode}" }
                .distinctBy { it.id }
                .take(15)
        }
    }.getOrDefault(emptyList())
}
