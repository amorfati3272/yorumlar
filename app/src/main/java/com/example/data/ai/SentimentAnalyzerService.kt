package com.example.data.ai

import android.util.Log
import com.example.data.local.AggregatedCommentEntity
import com.example.i18n.AppLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "SentimentAnalyzer"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class SentimentAnalysisResult(
    val updatedComments: List<AggregatedCommentEntity>,
    val consensusSummary: String,
    val avgScore: Double,
    val positiveCount: Int,
    val neutralCount: Int,
    val negativeCount: Int
)

class SentimentAnalyzerService {

    private val sentimentSchema = Schema.obj(
        properties = mapOf(
            "consensusSummary" to Schema.string(
                description = "Concise 2-sentence consensus summary of viewer reactions in the requested output language"
            ),
            "items" to Schema.array(
                description = "Sentiment classifications matching each input comment id",
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(description = "Exact comment ID from input"),
                        "sentiment" to Schema.enumeration(
                            values = listOf("POSITIVE", "NEUTRAL", "NEGATIVE"),
                            description = "Overall sentiment polarity"
                        ),
                        "score" to Schema.double(
                            description = "Sentiment score from -1.0 (very negative) to 1.0 (very positive)"
                        ),
                        "moodTag" to Schema.string(
                            description = "1-2 word mood tag in the requested language, e.g. Heyecanlı, Hayal Kırıklığı, Sürükleyici, Thrilling"
                        ),
                        "hasSpoiler" to Schema.boolean(
                            description = "True if the comment contains plot spoilers"
                        ),
                        "note" to Schema.string(
                            description = "Short 1-line takeaway in the requested language"
                        )
                    )
                )
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = sentimentSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzeComments(
        comments: List<AggregatedCommentEntity>,
        mediaTitle: String,
        episodeLabel: String,
        language: AppLanguage
    ): SentimentAnalysisResult {
        if (comments.isEmpty()) {
            return SentimentAnalysisResult(
                updatedComments = emptyList(),
                consensusSummary = "",
                avgScore = 0.0,
                positiveCount = 0,
                neutralCount = 0,
                negativeCount = 0
            )
        }

        val batch = comments.take(25)
        val outputLang = if (language == AppLanguage.TR) "Turkish (Türkçe)" else "English"
        val serializedInput = batch.joinToString("\n") { c ->
            "- id=\"${c.id}\" source=\"${c.sourceName}\" text=\"${c.content.replace("\"", "'").take(320)}\""
        }

        val prompt = """
            Analyze the following TV/movie user comments for "$mediaTitle" ($episodeLabel).
            Comments may be in Turkish or English (including Turkish slang, sarcasm, or cinema expressions).
            Output consensusSummary, moodTag, and note in $outputLang.
            Classify every comment id below:
            $serializedInput
        """.trimIndent()

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini returned an empty sentiment response.")
        }

        val root = JSONObject(jsonString)
        val consensus = root.optString("consensusSummary", "")
        val itemsArr = root.optJSONArray("items")

        val analyzedMap = HashMap<String, AggregatedCommentEntity>()
        val inputById = batch.associateBy { it.id }

        if (itemsArr != null) {
            for (i in 0 until itemsArr.length()) {
                val obj = itemsArr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "")
                val orig = inputById[id] ?: continue
                val label = obj.optString("sentiment", "NEUTRAL").uppercase()
                val score = obj.optDouble("score", 0.0).coerceIn(-1.0, 1.0)
                val mood = obj.optString("moodTag", "")
                val spoiler = obj.optBoolean("hasSpoiler", orig.hasSpoiler)
                val note = obj.optString("note", "")

                analyzedMap[id] = orig.copy(
                    sentimentLabel = if (label in listOf("POSITIVE", "NEUTRAL", "NEGATIVE")) label else "NEUTRAL",
                    sentimentScore = score,
                    moodTag = mood,
                    hasSpoiler = spoiler,
                    aiSummaryNote = note
                )
            }
        }

        val updatedList = comments.map { analyzedMap[it.id] ?: it }
        val analyzedSubset = updatedList.filter { it.sentimentLabel != "UNANALYZED" }
        val pos = analyzedSubset.count { it.sentimentLabel == "POSITIVE" }
        val neu = analyzedSubset.count { it.sentimentLabel == "NEUTRAL" }
        val neg = analyzedSubset.count { it.sentimentLabel == "NEGATIVE" }
        val avg = if (analyzedSubset.isNotEmpty()) {
            analyzedSubset.map { it.sentimentScore }.average()
        } else 0.0

        return SentimentAnalysisResult(
            updatedComments = updatedList,
            consensusSummary = consensus,
            avgScore = avg,
            positiveCount = pos,
            neutralCount = neu,
            negativeCount = neg
        )
    }
}
