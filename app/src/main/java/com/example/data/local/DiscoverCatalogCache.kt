package com.example.data.local

import android.content.Context
import android.util.Log
import com.example.data.network.AiringTodayItem
import com.example.data.network.DiscoverCatalog
import com.example.data.network.DiscoverRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val CACHE_FILE_NAME = "discover_catalog_cache.json"
private const val CACHE_TAG = "DiscoverCatalogCache"

internal object DiscoverCatalogCache {

    suspend fun load(context: Context): DiscoverCatalog? = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(context.filesDir, CACHE_FILE_NAME)
            if (!file.exists() || file.length() <= 0L) return@runCatching null
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) return@runCatching null
            fromJson(JSONObject(raw))
        }.onFailure { e ->
            Log.w(CACHE_TAG, "Failed to read discover cache", e)
        }.getOrNull()
    }

    suspend fun save(context: Context, catalog: DiscoverCatalog) = withContext(Dispatchers.IO) {
        if (catalog.rows.isEmpty() && catalog.airingToday.isEmpty()) return@withContext
        runCatching {
            val file = File(context.filesDir, CACHE_FILE_NAME)
            val tmpFile = File(context.filesDir, "$CACHE_FILE_NAME.tmp")
            tmpFile.writeText(toJson(catalog).toString(), Charsets.UTF_8)
            if (!tmpFile.renameTo(file)) {
                file.writeText(tmpFile.readText(Charsets.UTF_8), Charsets.UTF_8)
                tmpFile.delete()
            }
        }.onFailure { e ->
            Log.w(CACHE_TAG, "Failed to write discover cache", e)
        }
    }

    private fun toJson(catalog: DiscoverCatalog): JSONObject {
        val rowsArray = JSONArray()
        catalog.rows.forEach { row ->
            val itemsArray = JSONArray()
            row.items.forEach { item ->
                itemsArray.put(mediaToJson(item))
            }
            rowsArray.put(
                JSONObject()
                    .put("id", row.id)
                    .put("provider", row.provider.name)
                    .put("titleTr", row.titleTr)
                    .put("titleEn", row.titleEn)
                    .put("items", itemsArray)
            )
        }
        val airingArray = JSONArray()
        catalog.airingToday.forEach { ep ->
            airingArray.put(
                JSONObject()
                    .put("id", ep.id)
                    .put("showTitle", ep.showTitle)
                    .put("episodeCode", ep.episodeCode)
                    .put("episodeTitle", ep.episodeTitle)
                    .put("posterUrl", ep.posterUrl)
                    .put("networkName", ep.networkName)
                    .put("imdbId", ep.imdbId ?: "")
                    .put("tvmazeId", ep.tvmazeId ?: -1)
                    .put("season", ep.season)
                    .put("number", ep.number)
            )
        }
        return JSONObject()
            .put("savedAt", System.currentTimeMillis())
            .put("rows", rowsArray)
            .put("airingToday", airingArray)
    }

    private fun fromJson(root: JSONObject): DiscoverCatalog? {
        val rowsArray = root.optJSONArray("rows") ?: JSONArray()
        val rows = buildList {
            for (i in 0 until rowsArray.length()) {
                val rowObj = rowsArray.optJSONObject(i) ?: continue
                val id = rowObj.optString("id", "").trim()
                val providerName = rowObj.optString("provider", DiscoverProvider.CINEMETA.name)
                val provider = runCatching { DiscoverProvider.valueOf(providerName) }
                    .getOrDefault(DiscoverProvider.CINEMETA)
                val titleTr = rowObj.optString("titleTr", "")
                val titleEn = rowObj.optString("titleEn", "")
                val itemsArr = rowObj.optJSONArray("items") ?: JSONArray()
                val items = buildList {
                    for (j in 0 until itemsArr.length()) {
                        itemsArr.optJSONObject(j)?.let(::jsonToMedia)?.let(::add)
                    }
                }
                if (id.isNotBlank() && id in DiscoverCatalogRegistry.validIds && items.isNotEmpty()) {
                    add(
                        DiscoverRow(
                            id = id,
                            provider = provider,
                            titleTr = titleTr,
                            titleEn = titleEn,
                            items = items
                        )
                    )
                }
            }
        }
        val airingArray = root.optJSONArray("airingToday") ?: JSONArray()
        val airingToday = buildList {
            for (i in 0 until airingArray.length()) {
                val obj = airingArray.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                val showTitle = obj.optString("showTitle", "").trim()
                if (id.isBlank() || showTitle.isBlank()) continue
                val tvmazeId = obj.optInt("tvmazeId", -1).takeIf { it > 0 }
                val imdbId = obj.optString("imdbId", "").trim().takeIf { it.isNotBlank() }
                add(
                    AiringTodayItem(
                        id = id,
                        showTitle = showTitle,
                        episodeCode = obj.optString("episodeCode", ""),
                        episodeTitle = obj.optString("episodeTitle", ""),
                        posterUrl = obj.optString("posterUrl", ""),
                        networkName = obj.optString("networkName", ""),
                        imdbId = imdbId,
                        tvmazeId = tvmazeId,
                        season = obj.optInt("season", 1),
                        number = obj.optInt("number", 1)
                    )
                )
            }
        }
        if (rows.isEmpty() && airingToday.isEmpty()) return null
        return DiscoverCatalog(rows = rows, airingToday = airingToday)
    }

    private fun mediaToJson(item: MediaItemEntity): JSONObject {
        val obj = JSONObject()
            .put("id", item.id)
            .put("title", item.title)
            .put("originalTitle", item.originalTitle)
            .put("mediaType", item.mediaType)
            .put("year", item.year)
            .put("posterUrl", item.posterUrl)
            .put("imdbId", item.imdbId ?: "")
            .put("tvdbId", item.tvdbId ?: "")
            .put("tvmazeId", item.tvmazeId ?: -1)
            .put("traktSlug", item.traktSlug ?: "")
            .put("genresCsv", item.genresCsv)
            .put("summary", item.summary)
            .put("lastEpisodeLabel", item.lastEpisodeLabel ?: "")
        item.rating?.let { obj.put("rating", it) }
        return obj
    }

    private fun jsonToMedia(obj: JSONObject): MediaItemEntity? {
        val id = obj.optString("id", "").trim()
        val title = obj.optString("title", "").trim()
        if (id.isBlank() || title.isBlank()) return null
        val rating = if (obj.has("rating") && !obj.isNull("rating")) {
            obj.optDouble("rating", Double.NaN).takeIf { !it.isNaN() }
        } else null
        return MediaItemEntity(
            id = id,
            title = title,
            originalTitle = obj.optString("originalTitle", title).ifBlank { title },
            mediaType = obj.optString("mediaType", "TV").ifBlank { "TV" },
            year = obj.optString("year", ""),
            posterUrl = obj.optString("posterUrl", ""),
            imdbId = obj.optString("imdbId", "").takeIf { it.isNotBlank() },
            tvdbId = obj.optString("tvdbId", "").takeIf { it.isNotBlank() },
            tvmazeId = obj.optInt("tvmazeId", -1).takeIf { it > 0 },
            traktSlug = obj.optString("traktSlug", "").takeIf { it.isNotBlank() },
            rating = rating,
            genresCsv = obj.optString("genresCsv", ""),
            summary = obj.optString("summary", ""),
            lastEpisodeLabel = obj.optString("lastEpisodeLabel", "").takeIf { it.isNotBlank() },
            isTracked = false
        )
    }
}
