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

/**
 * Fetches live person filmographies (actor / director tap-to-explore) and
 * similar movie/series recommendations using keyless Cinemeta & TVMaze endpoints
 * plus TMDB when an API key is configured.
 */
internal class MetadataExtrasFetcher(
    private val client: OkHttpClient,
    private val activeTmdbKey: () -> String?,
    private val fetchTmdbJson: (String) -> JSONObject?,
    private val fetchGenreCatalog: suspend (genreKey: String, mediaScope: String, preferTurkish: Boolean) -> List<MediaItemEntity>
) {
    suspend fun fetchPersonFilmography(
        personName: String,
        preferTurkish: Boolean = true
    ): List<MediaItemEntity> = withContext(Dispatchers.IO) {
        val cleanName = personName.trim()
        if (cleanName.length < 2) return@withContext emptyList()

        coroutineScope {
            val tmdbDef = async {
                if (activeTmdbKey() != null) fetchTmdbPersonCredits(cleanName, preferTurkish) else emptyList()
            }
            val tvMazeDef = async { fetchTvMazePersonCredits(cleanName) }
            val cinemetaMovieDef = async { fetchCinemetaPersonSearch("movie", cleanName) }
            val cinemetaSeriesDef = async { fetchCinemetaPersonSearch("series", cleanName) }

            val combined = tmdbDef.await() +
                cinemetaMovieDef.await() +
                cinemetaSeriesDef.await() +
                tvMazeDef.await()

            deduplicateAndRank(combined).take(24)
        }
    }

    suspend fun fetchSimilarTitles(
        detail: SeriesDetailData,
        localPool: List<MediaItemEntity> = emptyList(),
        preferTurkish: Boolean = true
    ): List<MediaItemEntity> = withContext(Dispatchers.IO) {
        val media = detail.media
        val isMovie = media.mediaType.equals("MOVIE", ignoreCase = true)
        val selfImdb = media.imdbId?.trim()?.lowercase().orEmpty()
        val selfTitles = setOf(
            media.title.trim().lowercase(),
            media.originalTitle.trim().lowercase()
        ).filter { it.isNotBlank() }.toSet()

        fun isSelf(item: MediaItemEntity): Boolean {
            if (item.id == media.id) return true
            val itemImdb = item.imdbId?.trim()?.lowercase().orEmpty()
            if (selfImdb.isNotBlank() && itemImdb == selfImdb) return true
            val t1 = item.title.trim().lowercase()
            val t2 = item.originalTitle.trim().lowercase()
            return (t1.isNotBlank() && t1 in selfTitles) || (t2.isNotBlank() && t2 in selfTitles)
        }

        val genres = media.genresCsv
            .split(",", "/", "•", "|")
            .map { canonicalEnglishGenre(it) }
            .filter { it.isNotBlank() }
            .distinct()
        val targetGenreTokens = genres.map { it.lowercase() }.toSet()
        val targetScope = if (isMovie) "MOVIE" else "TV"

        coroutineScope {
            val tmdbDef = async {
                val tmdbId = detail.tmdbId
                if (activeTmdbKey() != null && tmdbId != null && tmdbId > 0) {
                    fetchTmdbRecommendations(tmdbId, isMovie, preferTurkish)
                } else {
                    emptyList()
                }
            }
            val primaryGenreDef = async {
                val g1 = genres.firstOrNull() ?: return@async emptyList()
                runCatching { fetchGenreCatalog(g1, targetScope, preferTurkish) }.getOrDefault(emptyList())
            }
            val secondaryGenreDef = async {
                val g2 = genres.getOrNull(1) ?: return@async emptyList()
                runCatching { fetchGenreCatalog(g2, targetScope, preferTurkish) }.getOrDefault(emptyList())
            }

            val tmdbItems = tmdbDef.await().filterNot(::isSelf)
            val genreItems = (primaryGenreDef.await() + secondaryGenreDef.await() + localPool)
                .filterNot(::isSelf)
                .filter { it.posterUrl.isNotBlank() }

            val scoredGenreItems = genreItems
                .distinctBy { dedupKey(it) }
                .sortedByDescending { item ->
                    val itemGenres = item.genresCsv.lowercase()
                    val overlap = targetGenreTokens.count { token -> itemGenres.contains(token) }
                    val sameTypeBonus = if (item.mediaType.equals(media.mediaType, ignoreCase = true)) 4.0 else 0.0
                    overlap * 10.0 + sameTypeBonus + (item.rating ?: 6.0)
                }

            val merged = LinkedHashMap<String, MediaItemEntity>()
            (tmdbItems + scoredGenreItems).forEach { item ->
                if (isSelf(item) || item.posterUrl.isBlank()) return@forEach
                val key = dedupKey(item)
                if (key !in merged) merged[key] = item
            }
            merged.values.take(14)
        }
    }

    private fun fetchTmdbRecommendations(
        tmdbId: Int,
        isMovie: Boolean,
        preferTurkish: Boolean
    ): List<MediaItemEntity> {
        val type = if (isMovie) "movie" else "tv"
        val lang = if (preferTurkish) "tr-TR" else "en-US"
        val recJson = fetchTmdbJson("/$type/$tmdbId/recommendations?language=$lang&page=1")
        val recArr = recJson?.optJSONArray("results")
        val arr = if (recArr != null && recArr.length() >= 4) {
            recArr
        } else {
            fetchTmdbJson("/$type/$tmdbId/similar?language=$lang&page=1")?.optJSONArray("results") ?: recArr
        } ?: return emptyList()

        return (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            parseTmdbMediaItem(obj, forcedType = type, preferTurkish = preferTurkish)
        }
    }

    private fun fetchTmdbPersonCredits(
        personName: String,
        preferTurkish: Boolean
    ): List<MediaItemEntity> {
        val lang = if (preferTurkish) "tr-TR" else "en-US"
        val encoded = URLEncoder.encode(personName, "UTF-8")
        val search = fetchTmdbJson("/search/person?query=$encoded&language=$lang")
        val personId = search?.optJSONArray("results")?.optJSONObject(0)?.optInt("id", 0)
            ?.takeIf { it > 0 } ?: return emptyList()

        val credits = fetchTmdbJson("/person/$personId/combined_credits?language=$lang") ?: return emptyList()
        val results = mutableListOf<Pair<Double, MediaItemEntity>>()

        fun collect(arr: JSONArray?, filterCrew: Boolean) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (filterCrew) {
                    val job = obj.optString("job", "")
                    if (!job.equals("Director", ignoreCase = true) &&
                        !job.equals("Creator", ignoreCase = true) &&
                        !job.equals("Writer", ignoreCase = true)
                    ) continue
                }
                val mType = obj.optString("media_type", "")
                if (mType != "movie" && mType != "tv") continue
                val item = parseTmdbMediaItem(obj, forcedType = mType, preferTurkish = preferTurkish) ?: continue
                val pop = obj.optDouble("popularity", 0.0) + (item.rating ?: 5.0) * 3.0
                results.add(pop to item)
            }
        }

        collect(credits.optJSONArray("cast"), filterCrew = false)
        collect(credits.optJSONArray("crew"), filterCrew = true)
        return results.sortedByDescending { it.first }.map { it.second }
    }

    private fun parseTmdbMediaItem(
        obj: JSONObject,
        forcedType: String,
        preferTurkish: Boolean
    ): MediaItemEntity? {
        val id = obj.optInt("id", 0)
        if (id <= 0) return null
        val isMovie = forcedType == "movie"
        val title = obj.optString(if (isMovie) "title" else "name", "").trim()
        val origTitle = obj.optString(if (isMovie) "original_title" else "original_name", title).trim()
        if (title.isBlank()) return null
        val posterPath = obj.optString("poster_path", "").takeIf { it.isNotBlank() && it != "null" } ?: return null
        val date = obj.optString(if (isMovie) "release_date" else "first_air_date", "")
        val year = if (date.length >= 4) date.substring(0, 4) else ""
        val voteAvg = obj.optDouble("vote_average", 0.0).takeIf { !it.isNaN() && it > 0.0 }
        val genresCsv = mapTmdbGenreIds(obj.optJSONArray("genre_ids"), preferTurkish)
        return MediaItemEntity(
            id = "tmdb_${forcedType}_$id",
            title = title,
            originalTitle = origTitle.ifBlank { title },
            mediaType = if (isMovie) "MOVIE" else "TV",
            year = year,
            posterUrl = "https://image.tmdb.org/t/p/w342$posterPath",
            rating = voteAvg,
            genresCsv = genresCsv,
            summary = obj.optString("overview", "").trim(),
            isTracked = false
        )
    }

    private fun fetchTvMazePersonCredits(personName: String): List<MediaItemEntity> = runCatching {
        val encoded = URLEncoder.encode(personName, "UTF-8")
        val searchReq = Request.Builder()
            .url("https://api.tvmaze.com/search/people?q=$encoded")
            .build()
        val personId = client.newCall(searchReq).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val arr = JSONArray(resp.body?.string().orEmpty())
            val lowerTarget = personName.lowercase()
            var bestId: Int? = null
            for (i in 0 until arr.length().coerceAtMost(5)) {
                val p = arr.optJSONObject(i)?.optJSONObject("person") ?: continue
                val pName = p.optString("name", "").trim()
                val id = p.optInt("id", 0).takeIf { it > 0 } ?: continue
                if (pName.equals(lowerTarget, ignoreCase = true)) {
                    return@use id
                }
                if (bestId == null) bestId = id
            }
            bestId
        } ?: return@runCatching emptyList()

        val items = mutableListOf<MediaItemEntity>()
        listOf(
            "https://api.tvmaze.com/people/$personId/castcredits?embed=show",
            "https://api.tvmaze.com/people/$personId/crewcredits?embed=show"
        ).forEach { url ->
            runCatching {
                client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val arr = JSONArray(resp.body?.string().orEmpty())
                    for (i in 0 until arr.length()) {
                        val show = arr.optJSONObject(i)
                            ?.optJSONObject("_embedded")
                            ?.optJSONObject("show") ?: continue
                        val showId = show.optInt("id", 0)
                        val name = show.optString("name", "").trim()
                        if (showId <= 0 || name.isBlank()) continue
                        val img = show.optJSONObject("image")
                        val poster = img?.optString("medium")?.takeIf { it.startsWith("http") }
                            ?: img?.optString("original")?.takeIf { it.startsWith("http") }
                            ?: ""
                        if (poster.isBlank()) continue
                        val premiered = show.optString("premiered", "")
                        val year = if (premiered.length >= 4) premiered.substring(0, 4) else ""
                        val rating = show.optJSONObject("rating")?.optDouble("average")?.takeIf { !it.isNaN() }
                        val imdbId = show.optJSONObject("externals")?.optString("imdb")
                            ?.takeIf { it.startsWith("tt", ignoreCase = true) }
                        val genresArr = show.optJSONArray("genres")
                        val genres = if (genresArr != null && genresArr.length() > 0) {
                            (0 until genresArr.length()).map { genresArr.optString(it) }.filter { it.isNotBlank() }.joinToString(", ")
                        } else ""
                        val summary = show.optString("summary", "").takeIf { it.isNotBlank() && it != "null" }
                            ?.let { Jsoup.parse(it).text() }.orEmpty()
                        items.add(
                            MediaItemEntity(
                                id = "tvmaze_$showId",
                                title = name,
                                originalTitle = name,
                                mediaType = "TV",
                                year = year,
                                posterUrl = poster,
                                imdbId = imdbId,
                                tvmazeId = showId,
                                rating = rating,
                                genresCsv = genres,
                                summary = summary,
                                isTracked = false
                            )
                        )
                    }
                }
            }
        }
        items
    }.getOrDefault(emptyList())

    private fun fetchCinemetaPersonSearch(type: String, personName: String): List<MediaItemEntity> = runCatching {
        val encoded = URLEncoder.encode(personName, "UTF-8").replace("+", "%20")
        val req = Request.Builder()
            .url("https://v3-cinemeta.strem.io/catalog/$type/top/search=$encoded.json")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val metas = JSONObject(resp.body?.string().orEmpty()).optJSONArray("metas") ?: return@use emptyList()
            val isMovie = type == "movie"
            val lowerPerson = personName.lowercase()
            (0 until metas.length().coerceAtMost(20)).mapNotNull { i ->
                val obj = metas.optJSONObject(i) ?: return@mapNotNull null
                val id = obj.optString("imdb_id", "").ifBlank { obj.optString("id", "") }
                val name = obj.optString("name", "").trim()
                if (id.isBlank() || name.isBlank()) return@mapNotNull null
                val poster = obj.optString("poster", "").takeIf { it.startsWith("http") } ?: return@mapNotNull null

                // Verify person actually appears in cast or director if Cinemeta includes those arrays
                val castArr = obj.optJSONArray("cast")
                val dirArr = obj.optJSONArray("director")
                val hasCreditInfo = (castArr != null && castArr.length() > 0) || (dirArr != null && dirArr.length() > 0)
                if (hasCreditInfo) {
                    val matchesCast = (0 until (castArr?.length() ?: 0)).any {
                        castArr!!.optString(it).contains(lowerPerson, ignoreCase = true)
                    }
                    val matchesDir = (0 until (dirArr?.length() ?: 0)).any {
                        dirArr!!.optString(it).contains(lowerPerson, ignoreCase = true)
                    }
                    if (!matchesCast && !matchesDir) return@mapNotNull null
                }

                val year = obj.optString("releaseInfo", "").take(4).filter { it.isDigit() }
                val rating = obj.optString("imdbRating", "").toDoubleOrNull()
                val genresArr = obj.optJSONArray("genres")
                val genres = if (genresArr != null && genresArr.length() > 0) {
                    (0 until genresArr.length()).map { genresArr.optString(it) }.filter { it.isNotBlank() }.joinToString(", ")
                } else ""

                MediaItemEntity(
                    id = if (id.startsWith("tt")) "imdb_$id" else "cinemeta_${type}_$id",
                    title = name,
                    originalTitle = name,
                    mediaType = if (isMovie) "MOVIE" else "TV",
                    year = year,
                    posterUrl = poster,
                    imdbId = id.takeIf { it.startsWith("tt") },
                    rating = rating,
                    genresCsv = genres,
                    summary = obj.optString("description", "").trim(),
                    isTracked = false
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun deduplicateAndRank(items: List<MediaItemEntity>): List<MediaItemEntity> {
        val byKey = LinkedHashMap<String, MediaItemEntity>()
        items.forEach { item ->
            if (item.posterUrl.isBlank()) return@forEach
            val key = dedupKey(item)
            val existing = byKey[key]
            if (existing == null || (existing.rating == null && item.rating != null)) {
                byKey[key] = item
            }
        }
        return byKey.values.sortedByDescending { it.rating ?: 0.0 }
    }

    private fun dedupKey(item: MediaItemEntity): String {
        val imdb = item.imdbId?.trim()?.lowercase()
        if (!imdb.isNullOrBlank()) return "imdb:$imdb"
        return "${item.title.trim().lowercase()}_${item.mediaType.lowercase()}"
    }

    private fun canonicalEnglishGenre(raw: String): String {
        val lower = raw.trim().lowercase()
        return when {
            lower.contains("dram") -> "Drama"
            lower.contains("aksiyon") || lower.contains("action") -> "Action"
            lower.contains("bilim") || lower.contains("sci") || lower.contains("science") -> "Sci-Fi"
            lower.contains("gerilim") || lower.contains("thriller") -> "Thriller"
            lower.contains("suç") || lower.contains("suc") || lower.contains("crime") -> "Crime"
            lower.contains("komedi") || lower.contains("comedy") -> "Comedy"
            lower.contains("korku") || lower.contains("horror") -> "Horror"
            lower.contains("romantik") || lower.contains("romance") -> "Romance"
            lower.contains("fantastik") || lower.contains("fantasy") -> "Fantasy"
            lower.contains("gizem") || lower.contains("mystery") -> "Mystery"
            lower.contains("animasyon") || lower.contains("animation") || lower.contains("anime") -> "Animation"
            lower.contains("macera") || lower.contains("adventure") -> "Adventure"
            lower.contains("belgesel") || lower.contains("documentary") -> "Documentary"
            lower.contains("tarih") || lower.contains("history") || lower.contains("biyografi") || lower.contains("biography") -> "History"
            lower.contains("aile") || lower.contains("family") -> "Family"
            lower.contains("savaş") || lower.contains("savas") || lower.contains("war") -> "War"
            else -> raw.trim()
        }
    }
}
