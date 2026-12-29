package com.example

import com.example.data.ai.SentimentAnalyzerService
import com.example.data.network.CloudflareCookieStore
import com.example.data.network.CommentHtmlParser
import com.example.data.network.ScraperUtils
import okhttp3.Headers
import okhttp3.OkHttpClient
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CommentScraperFixTest {

    private val parser = CommentHtmlParser(OkHttpClient())

    @Test
    fun findBestContentLinkPrefersExactSeriesSlugAndRejectsTagsAndSubstrings() {
        val html = """
            <html><body>
              <a href="https://yabancidizi.news/etiket/dexter">Dexter Etiket</a>
              <a href="https://yabancidizi.news/dizi/dexter/sezon-1/bolum-1">Dexter 1. Sezon 1. Bölüm</a>
              <a href="https://yabancidizi.news/dizi/dexter-new-blood">Dexter: New Blood</a>
              <a href="https://yabancidizi.news/dizi/dexter">Dexter</a>
            </body></html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://yabancidizi.news/arama?q=Dexter")
        val picked = ScraperUtils.findBestContentLink(
            doc = doc,
            targetId = "yabancidizi",
            allowedHost = "yabancidizi.news",
            titles = listOf("Dexter"),
            episodeLabel = ""
        )
        assertEquals("https://yabancidizi.news/dizi/dexter", picked)
    }

    @Test
    fun findBestContentLinkDoesNotMatchShortWordInsideUnrelatedWords() {
        val html = """
            <html><body>
              <a href="https://example.com/film/with-other-title">Another Title</a>
              <a href="https://example.com/film/youtube-darkness">Darker Nights</a>
            </body></html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://example.com/?s=it")
        val picked = ScraperUtils.findBestContentLink(
            doc = doc,
            targetId = "generic",
            allowedHost = "example.com",
            titles = listOf("It"),
            episodeLabel = ""
        )
        assertNull(picked)
    }

    @Test
    fun parseFlexibleTimestampUsesWordBoundariesAndParsesYearsAndDates() {
        val now = System.currentTimeMillis()
        val twoMonths = ScraperUtils.parseFlexibleTimestamp("2 ay önce")
        assertTrue(twoMonths < now - 50L * 86_400_000L)

        val oneYear = ScraperUtils.parseFlexibleTimestamp("1 yıl önce")
        assertTrue(oneYear < now - 350L * 86_400_000L)

        // Words containing "ay" or "min" should NOT be misinterpreted as relative offsets
        val adminText = ScraperUtils.parseFlexibleTimestamp("admin")
        assertTrue(kotlin.math.abs(adminText - now) < 5_000L)

        val mayDate = ScraperUtils.parseFlexibleTimestamp("12 May 2024")
        assertTrue(mayDate < now - 100L * 86_400_000L)
    }

    @Test
    fun isCloudflareChallengeIgnoresLargeValidHtmlPagesMentioningKeywords() {
        val padding = "Harika bir dizi bölümü incelemesi. ".repeat(1_100) // > 35KB
        val html = """
            <html>
              <head><title>Dexter Yorumlar - YabancıDizi</title></head>
              <body>
                <p>Wait just a moment before judging the finale, it was worth it. $padding</p>
                <div class="cf-turnstile"></div>
              </body>
            </html>
        """.trimIndent()
        val headers = Headers.Builder().add("Server", "cloudflare").build()
        assertFalse(CloudflareCookieStore.isCloudflareChallenge(200, headers, html))

        val realChallenge = """
            <html><head><title>Just a moment...</title></head><body><div id="challenge-running"></div></body></html>
        """.trimIndent()
        assertTrue(CloudflareCookieStore.isCloudflareChallenge(403, headers, realChallenge))
    }

    @Test
    fun htmlParserHandlesTurkishStreamingCommentsWithoutCookieWipeOrAuthorPollution() {
        val html = """
            <html>
              <head><title>Dexter</title></head>
              <body class="has-cookie-consent-accepted">
                <div class="cookie-banner">Çerezleri kabul edin.</div>
                <div class="comments-container" id="comments">
                  <div class="comments-list">
                    <div class="comment-item" data-comment-id="101">
                      <div class="comment-body">
                        <div class="comment-meta">
                          <span class="comment-author">Alihan</span>
                          <span class="comment-date">2 ay önce</span>
                        </div>
                        <div class="comment-text">
                          <p><strong>Spoiler</strong> vermeden söyleyeyim, ilk paragraf çok iyi.</p>
                          <p>İkinci paragrafta atmosfer tamamen zirveye çıkıyor.</p>
                        </div>
                        <div class="comment-actions"><button class="reply-btn">Cevapla (0)</button></div>
                      </div>
                    </div>
                    <div class="comment-item" data-comment-id="102">
                      <div class="comment-body">
                        <div class="comment-meta">
                          <span class="comment-author">Zeynep</span>
                          <span class="comment-date">1 yıl önce</span>
                        </div>
                        <div class="spoiler-warning">Bu yorum bölüm hakkında spoiler içeriyor. Okumak istiyorsan tıkla.</div>
                        <div class="spoiler-content">Final sezonu gerçekten çok farklı hissettirdi ama oyunculuk efsaneydi.</div>
                      </div>
                    </div>
                  </div>
                  <div class="pagination">
                    <a class="active" href="https://yabancidizi.news/dizi/dexter?page=1">1</a>
                    <a href="https://yabancidizi.news/dizi/dexter?page=2">2</a>
                  </div>
                </div>
              </body>
            </html>
        """.trimIndent()

        val doc = Jsoup.parse(html, "https://yabancidizi.news/dizi/dexter")
        val comments = parser.parseCommentsFromHtml(
            doc = doc,
            pageUrl = "https://yabancidizi.news/dizi/dexter",
            mediaTitle = "Dexter",
            episodeLabel = "Genel",
            sourceName = "YabancıDizi",
            sourceDomain = "yabancidizi.news",
            sourceGroup = "STREAMING"
        )

        assertEquals(2, comments.size)
        val first = comments.first { it.author == "Alihan" }
        assertTrue(first.content.contains("ilk paragraf çok iyi"))
        assertTrue(first.content.contains("İkinci paragrafta"))
        assertFalse(first.content.contains("Cevapla"))

        val second = comments.first { it.author == "Zeynep" }
        assertTrue(second.hasSpoiler)
        assertTrue(second.content.contains("oyunculuk efsaneydi"))

        val nextUrl = CommentHtmlParser.findNextCommentsPageUrl(
            doc = doc,
            currentUrl = "https://yabancidizi.news/dizi/dexter",
            allowedHost = "yabancidizi.news"
        )
        assertNotNull(nextUrl)
        assertEquals("https://yabancidizi.news/dizi/dexter?page=2", nextUrl)
    }

    @Test
    fun hasWordPressSignalsDetectsWordPressOnlyWhenPresent() {
        val wpDoc = Jsoup.parse("<html><head><link rel='https://api.w.org/' href='https://site.com/wp-json/'></head></html>")
        val nonWpDoc = Jsoup.parse("<html><head><title>YabancıDizi</title></head><body></body></html>")
        assertTrue(CommentHtmlParser.hasWordPressSignals(wpDoc))
        assertFalse(CommentHtmlParser.hasWordPressSignals(nonWpDoc))
    }

    @Test
    fun isSeizedOrErrorPageDetectsSeizureAndDnsErrorsButNotNormalPages() {
        assertTrue(
            CloudflareCookieStore.isSeizedOrErrorPage(
                "https://www.alliance4creativity.com/site-seized",
                "<html><body>This domain has been seized</body></html>"
            )
        )
        assertTrue(
            CloudflareCookieStore.isSeizedOrErrorPage(
                "https://dizigong.org/",
                "<html><body>Web sayfası mevcut değil. net::ERR_NAME_NOT_RESOLVED</body></html>"
            )
        )
        assertFalse(
            CloudflareCookieStore.isSeizedOrErrorPage(
                "https://www.hdfilmizle.to/dizi/dexter/",
                "<html><head><title>Dexter izle</title></head><body><div class='comment-item'>Çok iyi dizi</div></body></html>"
            )
        )
    }

    @Test
    fun isLikelyTurkishDetectsShortTurkishCommentsAndExcludesEnglish() {
        assertTrue(SentimentAnalyzerService.isLikelyTurkish("22.04.2025 hadi başlayalım bakalım övüldüğü kadar varmı"))
        assertTrue(SentimentAnalyzerService.isLikelyTurkish("Lumen güzel kadınmış."))
        assertTrue(SentimentAnalyzerService.isLikelyTurkish("Ritayı niye seviyorlar anlamıyorum"))
        assertFalse(SentimentAnalyzerService.isLikelyTurkish("Amazing episode with great acting and pacing."))
    }

    @Test
    fun parseFlexibleTimestampParsesTurkishAndSlashDates() {
        val now = System.currentTimeMillis()
        val slashDate = ScraperUtils.parseFlexibleTimestamp("22/04/2025")
        val trMonthDate = ScraperUtils.parseFlexibleTimestamp("28 Ara 2025")

        assertTrue(slashDate < now - 200L * 86_400_000L)
        assertTrue(trMonthDate < now - 100L * 86_400_000L)
        assertTrue(kotlin.math.abs(slashDate - now) > 86_400_000L)
        assertTrue(kotlin.math.abs(trMonthDate - now) > 86_400_000L)
    }
}
