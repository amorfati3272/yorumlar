package com.example.data.network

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
    val airdate: String
) {
    val code: String
        get() = "S%02dE%02d".format(season, number)
}

class MetadataApiService {
    private val client = CloudflareCookieStore.okHttpClient

    suspend fun searchMedia(query: String, omdbApiKey: String = ""): List<MediaItemEntity> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isBlank()) return@withContext emptyList()

            coroutineScope {
                val tvMazeDeferred = async { searchTvMaze(trimmed) }
                val imdbDeferred = async { searchImdbSuggestions(trimmed) }
                val itunesDeferred = async { searchItunesMovies(trimmed) }
                val omdbDeferred = async {
                    if (omdbApiKey.isNotBlank()) searchOmdb(trimmed, omdbApiKey) else emptyList()
                }

                val tvMaze = tvMazeDeferred.await()
                val imdb = imdbDeferred.await()
                val itunes = itunesDeferred.await()
                val omdb = omdbDeferred.await()

                val merged = LinkedHashMap<String, MediaItemEntity>()
                // Prefer TVMaze for TV (has IMDb + TVDB IDs + original posters), then OMDb, IMDb, iTunes
                (tvMaze + omdb + imdb + itunes).forEach { item ->
                    val dedupeKey = item.imdbId?.lowercase()
                        ?: "${item.title.lowercase().trim()}_${item.mediaType}"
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
                val arr = JSONArray(body)
                (0 until arr.length()).mapNotNull { i ->
                    val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                    val season = obj.optInt("season", 0)
                    val number = obj.optInt("number", 0)
                    if (season <= 0 || number <= 0) return@mapNotNull null
                    EpisodeInfo(
                        id = obj.optInt("id", i),
                        season = season,
                        number = number,
                        name = obj.optString("name", ""),
                        airdate = obj.optString("airdate", "")
                    )
                }
            }
        }.getOrDefault(emptyList())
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
            .url("https://itunes.apple.com/search?term=$encoded&media=movie&entity=movie&limit=6")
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
