package com.example.ui.components

import java.util.Locale

/**
 * Lightweight, bilingual (Turkish + English) heuristic detector for plot spoilers
 * in scraped viewer comments.
 */
object SpoilerDetector {
    private val SPOILER_FREE_DISCLAIMER_RX = Regex(
        """(?i)(\bspoiler\s*(vermeden|yok|içermez|içermiyor|değil|free)\b|\bspoilers[ıi]z\b|\b(no|without)\s+spoilers?\b)"""
    )

    private val EXPLICIT_SPOILER_RX = Regex(
        """(?i)(\bspoiler\b|\[spoiler\]|spoiler\s*(var|uyar|içer|alert|warning)|dikkat\s*spoiler)"""
    )

    private val TURKISH_PLOT_SPOILER_RX = Regex(
        """(?i)(\b(öldü|ölüyor|öldürdü|öldürüldü|ölecek|öldürmüş|ölmemiş|yaşıyormuş|intihar\s+etti|ihanet\s+etti)\b""" +
            """|\bkatil(i|in|miş|dir)?\s+(o|bu|çıktı|olduğu|meğer|aslında|kim\s+olduğu)""" +
            """|\b(meğer|aslında)\s+\S+(?:\s+\S+){0,3}\s+(katil|hain|yaşıyor|ölmemiş|hayatta|babası|annesi|kardeşi|oğlu|kızı|ajan|casus)""" +
            """|\b(finalde|sonunda|son\s+sahne(de|sinde)?)\s+\S+(?:\s+\S+){0,5}\s+(öldü|ayrıldı|kaçtı|çıktı|ihanet|yakalandı|evlendi|gitti|patladı|kazandı))"""
    )

    private val ENGLISH_PLOT_SPOILER_RX = Regex(
        """(?i)(\b(plot\s+twist|big\s+twist|dies\s+at|died\s+in|gets\s+killed|was\s+killed|killed\s+by|kills\s+(him|her|them)|is\s+the\s+killer|was\s+the\s+killer|turns\s+out\s+to\s+be|actually\s+alive|faked\s+(his|her|their)\s+death|betrays\s+(him|her|them))\b""" +
            """|\b(at\s+the\s+end|in\s+the\s+finale)\s+\S+(?:\s+\S+){0,5}\s+(dies|died|kills|killed|betrays|leaves|survives))"""
    )

    fun isLikelySpoiler(content: String, translatedContentTr: String = ""): Boolean {
        val combined = buildString {
            append(content)
            if (translatedContentTr.isNotBlank()) {
                append(' ')
                append(translatedContentTr)
            }
        }.trim()
        if (combined.length < 18) return false
        val normalized = combined.lowercase(Locale("tr", "TR"))
        val withoutDisclaimers = SPOILER_FREE_DISCLAIMER_RX.replace(normalized, " ")
        return EXPLICIT_SPOILER_RX.containsMatchIn(withoutDisclaimers) ||
            TURKISH_PLOT_SPOILER_RX.containsMatchIn(normalized) ||
            ENGLISH_PLOT_SPOILER_RX.containsMatchIn(normalized)
    }

    /**
     * Generates redacted block placeholders matching approximate word lengths
     * so spoilers remain unreadable on Android versions below API 31 where RenderEffect blur is a no-op.
     */
    fun redactPreviewText(text: String): String {
        return text.trim()
            .take(180)
            .split(Regex("\\s+"))
            .joinToString(" ") { word ->
                val len = word.length.coerceIn(2, 8)
                "•".repeat(len)
            }
    }
}
