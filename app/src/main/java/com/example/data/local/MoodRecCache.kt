package com.example.data.local

import android.content.Context
import com.example.data.ai.MoodRecommendation
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class CachedMoodRecommendations(
    val moodKey: String,
    val items: List<MoodRecommendation>
)

internal object MoodRecCache {
    private const val FILE_NAME = "mood_rec_cache.json"

    fun load(context: Context): CachedMoodRecommendations? = runCatching {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return@runCatching null
        val root = JSONObject(file.readText())
        val moodKey = root.optString("moodKey", "").trim()
        val arr = root.optJSONArray("items") ?: return@runCatching null
        val items = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val title = obj.optString("title", "").trim()
                val reason = obj.optString("reason", "").trim()
                if (title.isBlank() || reason.isBlank()) continue
                add(
                    MoodRecommendation(
                        title = title,
                        mediaType = obj.optString("mediaType", "TV"),
                        reason = reason,
                        viewerQuoteHighlight = obj.optString("viewerQuoteHighlight", ""),
                        posterUrl = obj.optString("posterUrl", ""),
                        year = obj.optString("year", ""),
                        rating = if (obj.has("rating") && !obj.isNull("rating")) obj.optDouble("rating") else null,
                        imdbId = obj.optString("imdbId", "").takeIf { it.isNotBlank() },
                        genresCsv = obj.optString("genresCsv", ""),
                        summary = obj.optString("summary", "")
                    )
                )
            }
        }
        if (moodKey.isNotBlank() && items.isNotEmpty()) CachedMoodRecommendations(moodKey, items) else null
    }.getOrNull()

    fun save(context: Context, moodKey: String, items: List<MoodRecommendation>) {
        if (moodKey.isBlank() || items.isEmpty()) return
        runCatching {
            val arr = JSONArray()
            items.forEach { rec ->
                arr.put(
                    JSONObject()
                        .put("title", rec.title)
                        .put("mediaType", rec.mediaType)
                        .put("reason", rec.reason)
                        .put("viewerQuoteHighlight", rec.viewerQuoteHighlight)
                        .put("posterUrl", rec.posterUrl)
                        .put("year", rec.year)
                        .put("rating", rec.rating)
                        .put("imdbId", rec.imdbId ?: JSONObject.NULL)
                        .put("genresCsv", rec.genresCsv)
                        .put("summary", rec.summary)
                )
            }
            val root = JSONObject()
                .put("moodKey", moodKey)
                .put("items", arr)
                .put("savedAt", System.currentTimeMillis())
            File(context.filesDir, FILE_NAME).writeText(root.toString())
        }
    }
}
