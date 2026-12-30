package com.example.data.network

import com.example.data.local.DiscoverCatalogRegistry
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
        val validIds = DiscoverCatalogRegistry.allOptions.map { it.id }.toSet()
        val activeIds = enabledCatalogIds.filter { it in validIds }.toSet()
            .ifEmpty { DiscoverCatalogRegistry.defaultEnabledIds }
        val selectedOptions = DiscoverCatalogRegistry.allOptions.filter { it.id in activeIds }

        coroutineScope {
            val airingDeferred = if (DiscoverCatalogRegistry.NUVIO_AIRING_TODAY in activeIds) {
                async { fetchAiringToday() }
            } else {
                null
            }

            val rowDeferreds = selectedOptions
                .filter { it.id != DiscoverCatalogRegistry.NUVIO_AIRING_TODAY }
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

            DiscoverCatalog(rows = rows, airingToday = airing)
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
        coroutineScope {
            val movieDef = if (includeMovies) {
                async { fetchCinemetaCatalog("movie", "top", genre = cleanGenre) }
            } else null
            val seriesDef = if (includeSeries) {
                async { fetchCinemetaCatalog("series", "top", genre = cleanGenre) }
            } else null
            val tmdbGenreId = mapGenreKeyToTmdbId(cleanGenre)
            val tmdbDef = if (tmdbGenreId != null && activeTmdbKey() != null && includeMovies) {
                async { fetchTmdbGenreMovies(tmdbGenreId, preferTurkish) }
            } else null

            val movies = movieDef?.await().orEmpty()
            val series = seriesDef?.await().orEmpty()
            val tmdbMovies = tmdbDef?.await().orEmpty()

            val interleaved = buildList {
                val maxLen = maxOf(series.size, movies.size)
                for (i in 0 until maxLen) {
                    series.getOrNull(i)?.let(::add)
                    movies.getOrNull(i)?.let(::add)
                }
                addAll(tmdbMovies)
            }
            val dedup = LinkedHashMap<String, MediaItemEntity>()
            interleaved.forEach { item ->
                val key = item.imdbId?.lowercase()?.takeIf { it.isNotBlank() }
                    ?: "${item.title.trim().lowercase()}_${item.mediaType.lowercase()}"
                if (key !in dedup) {
                    dedup[key] = item
                }
            }
            dedup.values.take(36)
        }
    }

    private fun mapGenreKeyToTmdbId(genreKey: String): String? = when (genreKey) {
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

    private fun fetchCatalogItemsForOption(catalogId: String, preferTurkish: Boolean): List<MediaItemEntity> {
        return when (catalogId) {
            DiscoverCatalogRegistry.TRAKT_TRENDING_SHOWS ->
                fetchTraktTrending("shows").ifEmpty {
                    fetchCinemetaCatalog("series", "top").ifEmpty { fetchTrendingTvShows() }
                }
            DiscoverCatalogRegistry.TRAKT_TRENDING_MOVIES ->
                fetchTraktTrending("movies").ifEmpty {
                    fetchCinemetaCatalog("movie", "top").ifEmpty { fetchTopMovies() }
                }
            DiscoverCatalogRegistry.LETTERBOXD_POPULAR_FILMS ->
                fetchLetterboxdCatalog("popular").ifEmpty {
                    fetchCinemetaCatalog("movie", "top").ifEmpty { fetchTopMovies() }
                }
            DiscoverCatalogRegistry.LETTERBOXD_TOP_RATED ->
                fetchLetterboxdCatalog("top_rated").ifEmpty {
                    fetchCinemetaCatalog("movie", "imdbRating").ifEmpty { fetchTopMovies() }
                }
            DiscoverCatalogRegistry.CINEMETA_TOP_SERIES ->
                fetchCinemetaCatalog("series", "top").ifEmpty { fetchTrendingTvShows() }
            DiscoverCatalogRegistry.CINEMETA_TOP_MOVIES ->
                fetchCinemetaCatalog("movie", "top").ifEmpty { fetchTopMovies() }
            DiscoverCatalogRegistry.CINEMETA_IMDB_SERIES ->
                fetchCinemetaCatalog("series", "imdbRating")
            DiscoverCatalogRegistry.CINEMETA_IMDB_MOVIES ->
                fetchCinemetaCatalog("movie", "imdbRating")
            DiscoverCatalogRegistry.CINEMETA_NEW_SERIES ->
                fetchCinemetaCatalog("series", "year")
            DiscoverCatalogRegistry.CINEMETA_NEW_MOVIES ->
                fetchCinemetaCatalog("movie", "year")
            DiscoverCatalogRegistry.NUVIO_TRENDING -> {
                val tmdb = if (activeTmdbKey() != null) fetchTmdbTrendingAll(preferTurkish) else emptyList()
                tmdb.ifEmpty {
                    val shows = fetchTrendingTvShows().take(10)
                    val movies = fetchTopMovies().take(10)
                    shows.zip(movies).flatMap { listOf(it.first, it.second) }
                        .ifEmpty { fetchCinemetaCatalog("series", "top").take(12) }
                }
            }
            DiscoverCatalogRegistry.NUVIO_NETFLIX -> {
                val tmdb = if (activeTmdbKey() != null) fetchTmdbNetworkShows("213", preferTurkish) else emptyList()
                tmdb.ifEmpty { fetchCinemetaCatalog("series", "top", genre = "Drama") }
            }
            DiscoverCatalogRegistry.NUVIO_HBO_APPLE -> {
                val tmdb = if (activeTmdbKey() != null) fetchTmdbNetworkShows("49|2552", preferTurkish) else emptyList()
                tmdb.ifEmpty { fetchCinemetaCatalog("series", "top", genre = "Crime") }
            }
            DiscoverCatalogRegistry.NUVIO_SCIFI_THRILLER -> {
                val tmdb = if (activeTmdbKey() != null) fetchTmdbGenreMovies("878,53", preferTurkish) else emptyList()
                tmdb.ifEmpty { fetchCinemetaCatalog("movie", "top", genre = "Sci-Fi") }
            }
            else -> emptyList()
        }
    }

    private fun fetchTraktTrending(kind: String): List<MediaItemEntity> {
        val isTv = kind == "shows"
        val clientId = activeTraktClientId()?.trim().orEmpty()
        if (clientId.isNotBlank()) {
            val apiItems = runCatching {
                val req = Request.Builder()
                    .url("https://api.trakt.tv/$kind/trending?extended=full&limit=20")
                    .header("Content-Type", "application/json")
                    .header("trakt-api-version", "2")
                    .header("trakt-api-key", clientId)
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList()
                    val arr = JSONArray(resp.body?.string().orEmpty())
                    val objKey = if (isTv) "show" else "movie"
                    (0 until arr.length()).mapNotNull { i ->
                        val item = arr.optJSONObject(i)?.optJSONObject(objKey) ?: return@mapNotNull null
                        val title = item.optString("title", "").trim()
                        val ids = item.optJSONObject("ids")
                        val imdbId = ids?.optString("imdb", "")?.trim()?.takeIf { it.startsWith("tt") }
                        val slug = ids?.optString("slug", "")?.trim().orEmpty()
                            .ifBlank { title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-') }
                        if (title.isBlank() || imdbId == null) return@mapNotNull null
                        val year = item.optInt("year", 0).takeIf { it > 1900 }?.toString().orEmpty()
                        val rating = item.optDouble("rating", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
                        val genresArr = item.optJSONArray("genres")
                        val genres = if (genresArr != null) {
                            (0 until genresArr.length()).mapNotNull { g ->
                                genresArr.optString(g).takeIf { it.isNotBlank() }
                                    ?.replaceFirstChar { it.uppercase() }
                            }.take(3).joinToString(", ")
                        } else ""
                        val overview = item.optString("overview", "").trim()
                        MediaItemEntity(
                            id = "trakt_${kind}_$imdbId",
                            title = title,
                            originalTitle = title,
                            mediaType = if (isTv) "TV" else "MOVIE",
                            year = year,
                            posterUrl = "https://images.metahub.space/poster/medium/$imdbId/img",
                            imdbId = imdbId,
                            traktSlug = slug,
                            rating = rating,
                            genresCsv = genres,
                            summary = overview,
                            lastEpisodeLabel = if (isTv) "S01E01" else null,
                            isTracked = false
                        )
                    }.distinctBy { it.id }
                }
            }.getOrDefault(emptyList())
            if (apiItems.isNotEmpty()) return apiItems
        }

        return runCatching {
            val req = Request.Builder()
                .url("https://trakt.tv/$kind/trending")
                .header("Accept", "text/html,application/xhtml+xml")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return@use emptyList()
                val doc = Jsoup.parse(html, "https://trakt.tv")
                val cards = doc.select("div.grid-item[data-type]")
                cards.take(22).mapNotNull { card ->
                    val link = card.selectFirst("a[href*=/$kind/]") ?: return@mapNotNull null
                    val title = card.selectFirst("h3, .titles h3, meta[itemprop=name]")
                        ?.let { it.attr("content").ifBlank { it.text() } }
                        ?.trim()
                        ?: link.attr("title").trim()
                    if (title.isBlank()) return@mapNotNull null
                    val href = link.attr("href").trim()
                    val slug = href.substringAfter("/$kind/").substringBefore("/").substringBefore("?").trim()
                        .ifBlank { title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-') }
                    val posterRaw = card.selectFirst("img.real, img.poster, img")
                        ?.let { img ->
                            img.attr("data-original").ifBlank { img.attr("src") }
                        }.orEmpty().trim()
                    val poster = when {
                        posterRaw.startsWith("http") -> posterRaw
                        posterRaw.startsWith("//") -> "https:$posterRaw"
                        else -> ""
                    }
                    if (poster.isBlank()) return@mapNotNull null
                    val year = Regex("\\b(19|20)\\d{2}\\b").find(card.text())?.value.orEmpty()
                    MediaItemEntity(
                        id = "trakt_${kind}_$slug",
                        title = title,
                        originalTitle = title,
                        mediaType = if (isTv) "TV" else "MOVIE",
                        year = year,
                        posterUrl = poster,
                        traktSlug = slug,
                        lastEpisodeLabel = if (isTv) "S01E01" else null,
                        isTracked = false
                    )
                }.distinctBy { it.id }
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchLetterboxdCatalog(mode: String): List<MediaItemEntity> = runCatching {
        val url = if (mode == "top_rated") {
            "https://letterboxd.com/films/ajax/popular/by/rating/"
        } else {
            "https://letterboxd.com/films/ajax/popular/this/week/"
        }
        val req = Request.Builder()
            .url(url)
            .header("Accept", "text/html,application/xhtml+xml")
            .header("X-Requested-With", "XMLHttpRequest")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val html = resp.body?.string().orEmpty()
            if (html.isBlank() || html.contains("Just a moment", ignoreCase = true)) {
                return@use emptyList()
            }
            val doc = Jsoup.parse(html, "https://letterboxd.com")
            val posters = doc.select("div.film-poster, li.poster-container div[data-film-slug]")
            posters.take(22).mapNotNull { el ->
                val rawName = el.attr("data-film-name").ifBlank {
                    el.selectFirst("img")?.attr("alt").orEmpty()
                }.trim()
                if (rawName.isBlank()) return@mapNotNull null
                val year = Regex("\\((\\d{4})\\)$").find(rawName)?.groupValues?.getOrNull(1)
                    ?: el.attr("data-film-release-year").trim()
                val cleanTitle = rawName.replace(Regex("\\s*\\(\\d{4}\\)$"), "").trim()
                val slug = el.attr("data-film-slug").trim()
                    .ifBlank { cleanTitle.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-') }
                val img = el.selectFirst("img")
                val posterRaw = img?.attr("src")?.takeIf { it.startsWith("http") && !it.contains("empty-poster") }
                    ?: img?.attr("data-src")?.takeIf { it.startsWith("http") }
                    ?: ""
                if (posterRaw.isBlank()) return@mapNotNull null
                MediaItemEntity(
                    id = "letterboxd_${mode}_$slug",
                    title = cleanTitle,
                    originalTitle = cleanTitle,
                    mediaType = "MOVIE",
                    year = year,
                    posterUrl = posterRaw,
                    traktSlug = slug,
                    isTracked = false
                )
            }.distinctBy { it.id }
        }
    }.getOrDefault(emptyList())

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

    private fun fetchTmdbNetworkShows(networkIds: String, preferTurkish: Boolean): List<MediaItemEntity> = runCatching {
        val lang = if (preferTurkish) "tr-TR" else "en-US"
        val encodedNetworks = URLEncoder.encode(networkIds, "UTF-8")
        val root = fetchTmdbJson("/discover/tv?with_networks=$encodedNetworks&sort_by=popularity.desc&language=$lang")
            ?: return@runCatching emptyList()
        val results = root.optJSONArray("results") ?: return@runCatching emptyList()
        (0 until minOf(results.length(), 18)).mapNotNull { i ->
            val obj = results.optJSONObject(i) ?: return@mapNotNull null
            parseTmdbCatalogItem(obj, isTv = true, preferTurkish = preferTurkish)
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
