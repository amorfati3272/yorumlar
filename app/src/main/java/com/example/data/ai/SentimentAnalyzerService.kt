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
    val rejectedCommentIds: List<String> = emptyList(),
    val consensusSummary: String,
    val avgScore: Double,
    val positiveCount: Int,
    val neutralCount: Int,
    val negativeCount: Int
)

data class MoodRecommendation(
    val title: String,
    val mediaType: String,
    val reason: String,
    val viewerQuoteHighlight: String,
    val posterUrl: String = "",
    val year: String = "",
    val rating: Double? = null,
    val imdbId: String? = null,
    val genresCsv: String = "",
    val summary: String = ""
)

data class CompareTitleInput(
    val title: String,
    val meta: String,
    val comments: List<AggregatedCommentEntity>
)

data class TitleComparisonEntry(
    val title: String,
    val bestFor: String,
    val strengths: List<String>
)

data class TitleComparisonResult(
    val summaryVerdict: String,
    val topPickTitle: String,
    val entries: List<TitleComparisonEntry>
)

class SentimentAnalyzerService {

    private val sentimentSchema = Schema.obj(
        properties = mapOf(
            "consensusSummary" to Schema.string(
                description = "Concise 2-sentence consensus summary of valid human viewer reactions in the requested output language"
            ),
            "items" to Schema.array(
                description = "Classifications matching each input comment id",
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(description = "Exact comment ID from input"),
                        "isValidComment" to Schema.boolean(
                            description = "True ONLY if this is an actual human viewer comment/review about a TV show or movie. Set FALSE if it is website UI text, a comment-form label, email/cookie/privacy/legal notice, login prompt, bot/access verification wall, session message, or technical error."
                        ),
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
                rejectedCommentIds = emptyList(),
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
            Analyze the following scraped TV/movie comments for "$mediaTitle" ($episodeLabel).
            Comments may be in Turkish or English (including Turkish slang, sarcasm, or cinema expressions).
            CRITICAL FILTERING RULE: Set isValidComment=false for any item that is NOT an actual human viewer review/comment (for example: WordPress comment form notices like "E-posta adresiniz yayınlanmayacak", browser/cookie save checkboxes, privacy/legal disclaimers, login prompts, anti-bot verification messages like "Please wait while we verify your access", session errors, or technical errors). Ignore invalid items when writing consensusSummary.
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
        val rejectedIds = HashSet<String>()
        val inputById = batch.associateBy { it.id }

        if (itemsArr != null) {
            for (i in 0 until itemsArr.length()) {
                val obj = itemsArr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "")
                val orig = inputById[id] ?: continue
                val isValid = obj.optBoolean("isValidComment", true)
                if (!isValid) {
                    rejectedIds.add(id)
                    continue
                }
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

        val updatedList = comments
            .filterNot { it.id in rejectedIds }
            .map { analyzedMap[it.id] ?: it }
        val analyzedSubset = updatedList.filter { it.sentimentLabel != "UNANALYZED" }
        val pos = analyzedSubset.count { it.sentimentLabel == "POSITIVE" }
        val neu = analyzedSubset.count { it.sentimentLabel == "NEUTRAL" }
        val neg = analyzedSubset.count { it.sentimentLabel == "NEGATIVE" }
        val avg = if (analyzedSubset.isNotEmpty()) {
            analyzedSubset.map { it.sentimentScore }.average()
        } else 0.0

        return SentimentAnalysisResult(
            updatedComments = updatedList,
            rejectedCommentIds = rejectedIds.toList(),
            consensusSummary = if (updatedList.isEmpty()) "" else consensus,
            avgScore = avg,
            positiveCount = pos,
            neutralCount = neu,
            negativeCount = neg
        )
    }

    private val translationCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    private val translationSchema = Schema.obj(
        properties = mapOf(
            "translations" to Schema.array(
                description = "Turkish translations matching each input id",
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(description = "Exact item id from input"),
                        "tr" to Schema.string(description = "Natural, fluent Turkish synopsis translation")
                    )
                )
            )
        )
    )

    private val translationModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = translationSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    fun looksTurkish(text: String): Boolean = isLikelyTurkish(text)

    companion object {
        private val TURKISH_ONLY_CHARS = charArrayOf('ğ', 'ş', 'ı')
        private val TURKISH_DIACRITICS = charArrayOf('ç', 'ğ', 'ı', 'ö', 'ş', 'ü')
        private val TURKISH_COMMENT_WORDS = Regex(
            "(?i)\\b(bir|ve|için|icin|olan|ile|bu|çok|cok|ama|gibi|dizi|film|bölüm|bolum|sezon|" +
                "harika|efsane|mükemmel|mukemmel|güzel|guzel|kötü|kotu|berbat|sıkıcı|sikici|" +
                "oyunculuk|sonu|bence|kesinlikle|izleyin|bakalım|bakalim|başlayalım|baslayalim|" +
                "anlamıyorum|anlamiyorum|sevdim|böyle|boyle|daha|değil|degil|kadar|falan|" +
                "gerçekten|gercekten|olmuş|olmus|varmı|niye|neden|yine|bile|türkçe|altyazı|" +
                "dublaj|izledikçe|süper|saçma|harbi|kral|adam|kadın|kadin|çocuk|cocuk|yani|artık)\\b"
        )

        fun isLikelyTurkish(text: String): Boolean {
            if (text.isBlank()) return true
            if (text.contains('İ')) return true
            val lower = text.lowercase(java.util.Locale.forLanguageTag("tr-TR"))
            // ğ, ş, and dotless ı do not appear in English prose
            if (lower.any { it in TURKISH_ONLY_CHARS }) return true
            val diacriticCount = lower.count { it in TURKISH_DIACRITICS }
            val wordHits = TURKISH_COMMENT_WORDS.findAll(lower).count()
            return diacriticCount >= 2 || wordHits >= 2 || (diacriticCount >= 1 && wordHits >= 1)
        }
    }

    suspend fun translateTextsToTurkish(items: Map<String, String>): Map<String, String> {
        if (items.isEmpty()) return emptyMap()
        val result = HashMap<String, String>()
        val pending = LinkedHashMap<String, String>()

        items.forEach { (id, text) ->
            val clean = text.trim()
            if (clean.isBlank() || looksTurkish(clean)) return@forEach
            val cached = translationCache[clean]
            if (cached != null) {
                result[id] = cached
            } else {
                pending[id] = clean
            }
        }

        if (pending.isEmpty()) return result

        val serialized = pending.entries.take(16).joinToString("\n") { (id, text) ->
            "- id=\"$id\" text=\"${text.replace("\"", "'").take(450)}\""
        }
        val prompt = """
            Translate the following TV show/movie viewer comments, reviews, or descriptions into natural, fluent Turkish (Türkçe).
            Preserve slang tone, character names, and proper nouns naturally. Do not add extra commentary.
            Return every id in the JSON translations array:
            $serialized
        """.trimIndent()

        runCatching {
            val jsonStr = withTimeout(PRIMARY_TIMEOUT_MS) {
                val buffer = StringBuilder()
                translationModel.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { buffer.append(it) }
                }
                buffer.toString()
            }
            if (jsonStr.isBlank()) return@runCatching
            val arr = JSONObject(jsonStr).optJSONArray("translations") ?: return@runCatching
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "")
                val tr = obj.optString("tr", "").trim()
                if (id.isNotBlank() && tr.isNotBlank()) {
                    result[id] = tr
                    pending[id]?.let { orig -> translationCache[orig] = tr }
                }
            }
        }.onFailure { e ->
            if (e is CancellationException) throw e
            Log.w(TAG, "Turkish translation skipped", e)
        }

        return result
    }

    private val moodSchema = Schema.obj(
        properties = mapOf(
            "recommendations" to Schema.array(
                description = "Exactly 3 curated TV show or movie recommendations matching the viewer mood",
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Exact TV show or movie title"),
                        "mediaType" to Schema.enumeration(values = listOf("TV", "MOVIE")),
                        "reason" to Schema.string(description = "1-2 punchy sentences explaining why viewer reactions match this mood"),
                        "viewerQuoteHighlight" to Schema.string(description = "Short viewer vibe highlight in requested language (under 110 chars)")
                    )
                )
            )
        )
    )

    private val moodModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = moodSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    suspend fun recommendByMood(
        moodLabel: String,
        comments: List<AggregatedCommentEntity>,
        catalogTitles: List<String>,
        language: AppLanguage,
        formatFilter: String = "ALL",
        lengthFilter: String = "ANY",
        excludeTitles: Set<String> = emptySet(),
        customQuery: String = ""
    ): List<MoodRecommendation> {
        val outputLang = if (language == AppLanguage.TR) "Turkish (Türkçe)" else "English"
        val commentSnippets = comments
            .filter { it.mediaTitle.isNotBlank() && it.content.length >= 25 }
            .distinctBy { it.mediaTitle.lowercase() to it.id }
            .take(24)
            .joinToString("\n") { c ->
                "- [${c.mediaTitle}] (${c.sentimentLabel}): \"${c.content.replace("\"", "'").take(140)}\""
            }
        val catalogContext = catalogTitles
            .filterNot { it.trim().lowercase() in excludeTitles }
            .distinct()
            .take(36)
            .joinToString(", ")

        val formatConstraint = when (formatFilter.uppercase()) {
            "TV" -> "STRICT FORMAT: Recommend ONLY TV series (mediaType = \"TV\"). Do NOT return movies."
            "MOVIE" -> "STRICT FORMAT: Recommend ONLY feature movies (mediaType = \"MOVIE\"). Do NOT return TV series."
            else -> "Format: Mix TV series and movies as best fits the request."
        }
        val lengthConstraint = when (lengthFilter.uppercase()) {
            "SHORT" -> "STRICT LENGTH: Recommend quick-watch titles under ~2 hours (single movies or short features)."
            "MINI" -> "STRICT LENGTH: Recommend tight limited/mini-series (1 season or <= 10 episodes) or single movies."
            "LONG" -> "STRICT LENGTH: Recommend multi-season binge-worthy series (3+ seasons) or epic sagas."
            else -> ""
        }
        val excludeConstraint = if (excludeTitles.isNotEmpty()) {
            "STRICT EXCLUSION: The user already has these titles in their Library — NEVER recommend any of them: ${excludeTitles.take(40).joinToString(", ")}."
        } else ""
        val customConstraint = if (customQuery.isNotBlank()) {
            "User's exact custom craving: \"${customQuery.trim()}\"."
        } else ""

        val prompt = """
            You are a cinema & TV curator inside a viewer-review app.
            The user wants something to watch matching this mood/request: "$moodLabel".
            $customConstraint
            $formatConstraint
            $lengthConstraint
            $excludeConstraint
            Do NOT recommend anime.
            Use the viewer reviews and catalog titles below as inspiration (you may also include iconic critically acclaimed live-action TV shows or movies that strongly fit, especially Turkish or global hits if relevant).
            Viewer reviews in app:
            ${commentSnippets.ifBlank { "(none yet)" }}
            Catalog titles in app:
            ${catalogContext.ifBlank { "Severance, Breaking Bad, Dark, Succession, The Bear, Gibi, Şahsiyet, Parasite, Interstellar, Whiplash" }}

            Return exactly 3 distinct, compelling recommendations with reason and viewerQuoteHighlight written in $outputLang.
        """.trimIndent()

        val jsonStr = withTimeout(PRIMARY_TIMEOUT_MS) {
            val buffer = StringBuilder()
            moodModel.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString()
        }
        if (jsonStr.isBlank()) return emptyList()

        val arr = JSONObject(jsonStr).optJSONArray("recommendations") ?: return emptyList()
        val list = mutableListOf<MoodRecommendation>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val title = obj.optString("title", "").trim()
            val mediaType = obj.optString("mediaType", "TV").uppercase()
            val reason = obj.optString("reason", "").trim()
            val quote = obj.optString("viewerQuoteHighlight", "").trim()
            if (title.isNotBlank() && reason.isNotBlank()) {
                if (title.lowercase() in excludeTitles) continue
                list.add(
                    MoodRecommendation(
                        title = title,
                        mediaType = if (mediaType == "MOVIE") "MOVIE" else "TV",
                        reason = reason,
                        viewerQuoteHighlight = quote
                    )
                )
            }
        }
        return list.take(3)
    }

    private val compareSchema = Schema.obj(
        properties = mapOf(
            "summaryVerdict" to Schema.string(
                description = "2-3 punchy sentences directly comparing all candidate titles and giving an honest overall verdict"
            ),
            "topPickTitle" to Schema.string(
                description = "Exact title of the single strongest recommendation to watch first among the provided titles"
            ),
            "entries" to Schema.array(
                description = "One breakdown entry for each input title in the same order",
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Exact title from input"),
                        "bestFor" to Schema.string(description = "1 concise sentence stating what kind of viewer/mood should pick this title"),
                        "strengths" to Schema.array(
                            description = "Exactly 2 short standout strengths (each under 65 chars)",
                            items = Schema.string()
                        )
                    )
                )
            )
        )
    )

    private val compareModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = compareSchema
                maxOutputTokens = 3072
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    suspend fun compareTitles(
        items: List<CompareTitleInput>,
        language: AppLanguage
    ): TitleComparisonResult {
        val candidates = items.take(5)
        val outputLang = if (language == AppLanguage.TR) "Turkish (Türkçe)" else "English"
        val sectionsText = candidates.mapIndexed { idx, item ->
            val snippets = item.comments.take(8).joinToString("\n") { c ->
                "  - (${c.sentimentLabel}): \"${c.content.replace("\"", "'").take(140)}\""
            }.ifBlank { "  (no scanned viewer reviews yet; use your cinema knowledge)" }
            """
                OPTION ${idx + 1}: "${item.title}" (${item.meta})
                Viewer reviews:
                $snippets
            """.trimIndent()
        }.joinToString("\n\n")

        val prompt = """
            You are an insightful cinema & TV critic inside a viewer-review app.
            Compare these ${candidates.size} titles head-to-head to help a viewer decide which one to watch tonight.
            Keep every field spoiler-free and written in natural $outputLang.
            Include an entry in `entries` for ALL ${candidates.size} titles using their exact titles.

            $sectionsText

            Respond strictly with JSON matching the schema.
        """.trimIndent()

        val jsonStr = withTimeout(PRIMARY_TIMEOUT_MS) {
            val buffer = StringBuilder()
            compareModel.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString()
        }
        val obj = JSONObject(jsonStr)
        val entriesArr = obj.optJSONArray("entries")
        val parsedEntries = buildList {
            if (entriesArr != null) {
                for (i in 0 until entriesArr.length()) {
                    val eObj = entriesArr.optJSONObject(i) ?: continue
                    val title = eObj.optString("title", "").trim()
                    val bestFor = eObj.optString("bestFor", "").trim()
                    val strengthsArr = eObj.optJSONArray("strengths")
                    val strengths = buildList {
                        if (strengthsArr != null) {
                            for (j in 0 until strengthsArr.length()) {
                                val s = strengthsArr.optString(j, "").trim()
                                if (s.isNotBlank()) add(s)
                            }
                        }
                    }.take(2)
                    if (title.isNotBlank()) {
                        add(TitleComparisonEntry(title = title, bestFor = bestFor, strengths = strengths))
                    }
                }
            }
        }
        val finalEntries = candidates.map { input ->
            parsedEntries.firstOrNull { it.title.equals(input.title, ignoreCase = true) }
                ?: parsedEntries.getOrNull(candidates.indexOf(input))?.copy(title = input.title)
                ?: TitleComparisonEntry(title = input.title, bestFor = "", strengths = emptyList())
        }
        val topPick = obj.optString("topPickTitle", "").trim()
            .ifBlank { finalEntries.firstOrNull()?.title.orEmpty() }
        return TitleComparisonResult(
            summaryVerdict = obj.optString("summaryVerdict", "").trim(),
            topPickTitle = topPick,
            entries = finalEntries
        )
    }
}
