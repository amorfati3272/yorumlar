package com.example

import com.example.data.ai.SentimentAnalyzerService
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.ScrapingTargetEntity
import com.example.data.local.SourceGroups
import com.example.data.local.YorumlarDatabase
import com.example.data.network.CloudflareCookieStore
import com.example.data.network.CommentHtmlParser
import com.example.data.network.CommentScraperEngine
import com.example.data.network.ScraperUtils
import com.example.data.network.WebViewHtmlFetcher
import com.example.ui.components.SpoilerDetector
import com.example.ui.components.formatScanError
import com.example.ui.components.isActualDomainFailure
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

    @Test
    fun isTargetCompatibleWithMediaTypeFiltersMismatchingStreamingSitesOnly() {
        val tvOnly = ScrapingTargetEntity(
            id = "dizilla", name = "Dizilla", activeDomain = "dizilla.club",
            candidateDomainsCsv = "dizilla.club", searchPathTemplate = "/arama?q={query}",
            categoriesCsv = "Dizi,Yabancı", sourceGroup = SourceGroups.STREAMING,
            protectionType = "CLOUDFLARE", status = "UNKNOWN", isEnabled = true
        )
        val movieOnly = ScrapingTargetEntity(
            id = "filmmodu", name = "FilmModu", activeDomain = "filmmodu.cc",
            candidateDomainsCsv = "filmmodu.cc", searchPathTemplate = "/film-ara?term={query}",
            categoriesCsv = "Film", sourceGroup = SourceGroups.STREAMING,
            protectionType = "NONE", status = "UNKNOWN", isEnabled = true
        )
        val both = movieOnly.copy(id = "hdfilmizle", categoriesCsv = "Film,Dizi")
        val community = tvOnly.copy(id = "letterboxd", sourceGroup = SourceGroups.COMMUNITY)

        assertFalse(CommentScraperEngine.isTargetCompatibleWithMediaType(tvOnly, "MOVIE"))
        assertTrue(CommentScraperEngine.isTargetCompatibleWithMediaType(tvOnly, "TV"))
        assertTrue(CommentScraperEngine.isTargetCompatibleWithMediaType(movieOnly, "MOVIE"))
        assertFalse(CommentScraperEngine.isTargetCompatibleWithMediaType(movieOnly, "TV"))
        assertTrue(CommentScraperEngine.isTargetCompatibleWithMediaType(both, "MOVIE"))
        assertTrue(CommentScraperEngine.isTargetCompatibleWithMediaType(both, "TV"))
        assertTrue(CommentScraperEngine.isTargetCompatibleWithMediaType(community, "MOVIE"))
        assertTrue(CommentScraperEngine.isTargetCompatibleWithMediaType(tvOnly, null))
    }

    @Test
    fun removedTargetsExcludeNonCommentSites() {
        assertTrue("justwatch" in YorumlarDatabase.removedScamTargetIds)
        assertTrue("sinewix" in YorumlarDatabase.removedScamTargetIds)
        assertTrue("filmizlesene" in YorumlarDatabase.removedScamTargetIds)
        assertTrue("sinemaizle" in YorumlarDatabase.removedScamTargetIds)
        assertTrue("filmkovasi" in YorumlarDatabase.removedScamTargetIds)
        val defaultIds = YorumlarDatabase.defaultTargets().map { it.id }.toSet()
        assertFalse("justwatch" in defaultIds)
        assertFalse("sinewix" in defaultIds)
        assertFalse("filmizlesene" in defaultIds)
        assertFalse("sinemaizle" in defaultIds)
        assertFalse("filmkovasi" in defaultIds)
    }

    @Test
    fun rootDomainAndSearchUrlBuilderHandleTurkishTldsAndPathEncoding() {
        assertEquals("filmizlesene.com.tr", ScraperUtils.rootDomainOf("www.filmizlesene.com.tr"))
        assertEquals("example.co.uk", ScraperUtils.rootDomainOf("sub.example.co.uk"))
        assertEquals("hdfilmizle.to", ScraperUtils.rootDomainOf("https://www.hdfilmizle.to/dizi/dexter"))

        assertEquals(
            "https://www.fullhdfilmizlesene.so/arama/The%20Batman",
            ScraperUtils.buildSearchUrl("www.fullhdfilmizlesene.so", "/arama/{query}", "The Batman")
        )
        assertEquals(
            "https://hdfilmizle.to/?s=The+Batman",
            ScraperUtils.buildSearchUrl("hdfilmizle.to", "/?s={query}", "The Batman")
        )
    }

    @Test
    fun isActualDomainFailureSeparatesHealthyEmptyResponsesFromNetworkErrors() {
        assertFalse(isActualDomainFailure(null))
        assertFalse(isActualDomainFailure(""))
        assertFalse(isActualDomainFailure("No matching title"))
        assertFalse(isActualDomainFailure("No matching threads"))
        assertFalse(isActualDomainFailure("0 comments on page"))
        assertFalse(isActualDomainFailure("0 Letterboxd reviews"))
        assertFalse(isActualDomainFailure("No MAL reviews"))
        assertFalse(isActualDomainFailure("IMDb ID not found"))

        assertTrue(isActualDomainFailure("Unable to resolve host \"filmkovasi.net\""))
        assertTrue(isActualDomainFailure("HTTP 404"))
        assertTrue(isActualDomainFailure("Blocked/Seized"))
        assertTrue(isActualDomainFailure("Timeout"))
        assertTrue(isActualDomainFailure("Failed to connect to selcukflix.com"))
    }

    @Test
    fun formatScanErrorProducesReadableLabelsWithoutMidWordTruncation() {
        assertEquals(
            "DNS çözülemedi (filmkovasi.co)",
            formatScanError("Unable to resolve host \"filmkovasi.co\": No address associated with hostname", true)
        )
        assertEquals(
            "HTTP yönlendirmesi engellendi",
            formatScanError("CLEARTEXT communication to filmmodu.cc not permitted by network security policy", true)
        )
        assertEquals("Bulunamadı (404)", formatScanError("HTTP 404", true))
        assertEquals("Zaman aşımı", formatScanError("timeout", true))
        assertEquals("Engelli / kapalı", formatScanError("Blocked/Seized", true))
        assertEquals("Yorum yok", formatScanError("0 comments on page", true))
    }

    @Test
    fun findBestContentLinkMatchesPosterCardsDataHrefAndWatchSuffixSlugs() {
        val posterHtml = """
            <html><body>
              <div class="movie-card">
                <a href="https://hdfilmcehennemi.is/film/inception-izle-2"><img src="/p.jpg" alt="Inception izle"/></a>
              </div>
              <div class="movie-card">
                <a href="https://hdfilmcehennemi.is/film/inception-returns">Inception Returns</a>
              </div>
            </body></html>
        """.trimIndent()
        val posterDoc = Jsoup.parse(posterHtml, "https://hdfilmcehennemi.is/?s=Inception")
        val pickedPoster = ScraperUtils.findBestContentLink(
            doc = posterDoc,
            targetId = "hdfilmcehennemi",
            allowedHost = "hdfilmcehennemi.is",
            titles = listOf("Inception"),
            episodeLabel = ""
        )
        assertEquals("https://hdfilmcehennemi.is/film/inception-izle-2", pickedPoster)

        val dataHrefHtml = """
            <html><body>
              <article data-href="/dizi/severance" title="Severance"><h3>Severance</h3></article>
            </body></html>
        """.trimIndent()
        val dataDoc = Jsoup.parse(dataHrefHtml, "https://dizilla.club/arama?q=Severance")
        val pickedData = ScraperUtils.findBestContentLink(
            doc = dataDoc,
            targetId = "dizilla",
            allowedHost = "dizilla.club",
            titles = listOf("Severance"),
            episodeLabel = ""
        )
        assertEquals("https://dizilla.club/dizi/severance", pickedData)
    }

    @Test
    fun htmlParserExtractsTurkishStreamingCommentsWithoutParagraphTagsAndWithArticleHeader() {
        val html = """
            <html><body>
              <div id="yorumlar">
                <div class="yorum-item">
                  <span class="yorum-yazar">EmreK</span>
                  <span class="yorum-tarih">3 saat önce</span>
                  <div class="yorum-yazisi"><span>Bu bölümdeki son sahne tüyleri diken diken etti resmen.</span></div>
                </div>
                <article class="comment">
                  <header><span class="author">Selin</span></header>
                  <div class="msg">İlk sezondan beri tempoyu hiç düşürmediler, harikaydı.</div>
                </article>
              </div>
            </body></html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://dizibox.live/dizi/dexter/1-sezon-1-bolum")
        val comments = parser.parseCommentsFromHtml(
            doc = doc,
            pageUrl = "https://dizibox.live/dizi/dexter/1-sezon-1-bolum",
            mediaTitle = "Dexter",
            episodeLabel = "S01E01",
            sourceName = "Dizibox",
            sourceDomain = "dizibox.live",
            sourceGroup = SourceGroups.STREAMING
        )
        assertEquals(2, comments.size)
        assertEquals("EmreK", comments[0].author)
        assertTrue(comments[0].content.contains("tüyleri diken diken etti"))
        assertEquals("Selin", comments[1].author)
        assertTrue(comments[1].content.contains("tempoyu hiç düşürmediler"))
    }

    @Test
    fun htmlParserExtractsNextDataCommentsAndDisqusAndWordPressPostId() {
        val html = """
            <html>
              <head>
                <link rel="shortlink" href="https://diziyou.love/?p=4821"/>
                <script id="__NEXT_DATA__" type="application/json">
                  {"props":{"pageProps":{"movie":{"description":"A long overview that is not a comment at all and should be skipped."},"comments":[{"username":"Mert34","comment":"Gerçekten sürükleyici bir bölümdü, tavsiye ederim.","createdAt":"2025-11-01"}]}}}
                </script>
              </head>
              <body class="postid-4821">
                <div id="disqus_thread"></div>
                <script>var disqus_shortname = 'sezonlukdizi';</script>
              </body>
            </html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://diziyou.love/dizi/dexter")
        assertEquals(4821, CommentHtmlParser.extractWordPressPostId(doc))
        val disqusCfg = CommentHtmlParser.extractDisqusConfig(doc)
        assertNotNull(disqusCfg)
        assertEquals("sezonlukdizi", disqusCfg?.shortname)

        val parsed = parser.parseCommentsFromHtml(
            doc = doc,
            pageUrl = "https://diziyou.love/dizi/dexter",
            mediaTitle = "Dexter",
            episodeLabel = "Genel",
            sourceName = "DiziYOU",
            sourceDomain = "diziyou.love",
            sourceGroup = SourceGroups.STREAMING
        )
        assertEquals(1, parsed.size)
        assertEquals("Mert34", parsed.first().author)
        assertTrue(parsed.first().content.contains("sürükleyici bir bölümdü"))

        val disqusEmbedHtml = """
            <html><body>
              <script id="disqus-threadData" type="text/json">
                {"response":{"posts":[{"id":"991","raw_message":"Bölümün finali şok etti gerçekten mükemmeldi!","author":{"name":"Bora"},"createdAt":"2025-10-12T18:00:00","likes":14}]}}
              </script>
            </body></html>
        """.trimIndent()
        val disqusComments = CommentHtmlParser.parseDisqusEmbedThreadData(
            disqusHtml = disqusEmbedHtml,
            pageUrl = "https://sezonlukdizi.cc/dizi/dexter/1-sezon-1-bolum",
            mediaTitle = "Dexter",
            episodeLabel = "S01E01",
            sourceName = "SezonlukDizi",
            sourceDomain = "sezonlukdizi.cc",
            sourceGroup = SourceGroups.STREAMING
        )
        assertEquals(1, disqusComments.size)
        assertEquals("Bora", disqusComments.first().author)
        assertEquals(14L, disqusComments.first().likesCount)
    }

    @Test
    fun findEpisodeCandidatesAndPostSearchFormWorkOnTurkishStreamingHtml() {
        val html = """
            <html><body>
              <form method="post" action="/arama-sonuc">
                <input type="search" name="kelime" placeholder="Dizi ara..."/>
              </form>
              <a href="https://yabancidizi.news/dizi/dexter/1-sezon/2-bolum">1. Sezon 2. Bölüm</a>
              <a href="https://yabancidizi.news/dizi/dexter/1-sezon/1-bolum">1. Sezon 1. Bölüm</a>
            </body></html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://yabancidizi.news/dizi/dexter")
        val postForm = com.example.data.network.SiteDiscoveryScanner.inferPostSearchForm(
            doc = doc,
            baseUrl = "https://yabancidizi.news/dizi/dexter"
        )
        assertNotNull(postForm)
        assertEquals("https://yabancidizi.news/arama-sonuc", postForm?.actionUrl)
        assertEquals("kelime", postForm?.queryParam)

        val eps = ScraperUtils.findEpisodeCandidates(doc, "https://yabancidizi.news/dizi/dexter")
        assertEquals(2, eps.size)
        assertEquals("S01E01", eps.first().second)
        assertTrue(ScraperUtils.urlMatchesEpisode("https://yabancidizi.news/dizi/dexter/1-sezon/1-bolum", "S01E01"))
    }

    @Test
    fun webViewSubresourceFilterDropsHeavyMediaAndAdsButPreservesCloudflareAndSameSite() {
        val host = "yabancidizi.news"
        assertTrue(WebViewHtmlFetcher.shouldDropHeavyMediaOrAd(host, "https://cdn.example.com/video/stream.m3u8?token=abc"))
        assertTrue(WebViewHtmlFetcher.shouldDropHeavyMediaOrAd(host, "https://vidmoly.to/embed-123.html"))
        assertTrue(WebViewHtmlFetcher.shouldDropHeavyMediaOrAd(host, "https://googleads.g.doubleclick.net/pagead/ads"))

        assertFalse(WebViewHtmlFetcher.shouldDropHeavyMediaOrAd(host, "https://challenges.cloudflare.com/turnstile/v0/api.js"))
        assertFalse(WebViewHtmlFetcher.shouldDropHeavyMediaOrAd(host, "https://yabancidizi.news/cdn-cgi/challenge-platform/h/b/orchestrate/chl_page/v1"))
        assertFalse(WebViewHtmlFetcher.shouldDropHeavyMediaOrAd(host, "https://yabancidizi.news/assets/logo.png"))

        assertTrue(WebViewHtmlFetcher.shouldDropSubresource(host, "https://yabancidizi.news/assets/poster.jpg"))
        assertTrue(WebViewHtmlFetcher.shouldDropSubresource(host, "https://yabancidizi.news/assets/font.woff2"))
        assertFalse(WebViewHtmlFetcher.shouldDropSubresource(host, "https://yabancidizi.news/js/comments.js"))
        assertFalse(WebViewHtmlFetcher.shouldDropSubresource(host, "https://challenges.cloudflare.com/cdn-cgi/challenge.png"))
    }

    @Test
    fun webViewCircuitBreakerPausesAfterCrashesAndResetsOnSuccess() {
        WebViewHtmlFetcher.resetCircuitBreakerForTest()
        val t0 = 1_000_000L
        assertFalse(WebViewHtmlFetcher.isCircuitOpen(t0))

        // First crash applies short 10s cooldown
        WebViewHtmlFetcher.recordRendererCrash(t0)
        assertTrue(WebViewHtmlFetcher.isCircuitOpen(t0 + 5_000L))
        assertFalse(WebViewHtmlFetcher.isCircuitOpen(t0 + 11_000L))

        // Second crash within 60s opens longer 90s circuit breaker
        WebViewHtmlFetcher.recordRendererCrash(t0 + 12_000L)
        assertTrue(WebViewHtmlFetcher.isCircuitOpen(t0 + 60_000L))
        assertFalse(WebViewHtmlFetcher.isCircuitOpen(t0 + 105_000L))

        // Success clears the breaker immediately
        WebViewHtmlFetcher.recordFetchSuccess()
        assertFalse(WebViewHtmlFetcher.isCircuitOpen(t0 + 13_000L))
    }

    @Test
    fun commentFingerprintAndNormalizeUrlKeyDeduplicateAcrossMirrorsAndFragments() {
        val base = AggregatedCommentEntity(
            id = "id_1",
            mediaTitle = "Only Murders in the Building",
            episodeLabel = "Genel",
            author = "Kaan",
            content = "Çok sürükleyici   bir dizi, finali efsaneydi!",
            sourceName = "YabancıDizi",
            sourceDomain = "yabancidizi.news",
            sourceGroup = SourceGroups.STREAMING,
            commentUrl = "https://yabancidizi.news/dizi/only-murders",
            commentTimestamp = 1_000L
        )
        val mirroredSame = base.copy(
            id = "id_2",
            sourceDomain = "yabancidizi.pro",
            content = "cok surukleyici bir dizi finali efsaneydi",
            commentUrl = "https://yabancidizi.pro/dizi/only-murders"
        )
        val differentSite = base.copy(
            id = "id_3",
            sourceName = "SezonlukDizi"
        )

        assertEquals(
            CommentScraperEngine.commentFingerprint(base),
            CommentScraperEngine.commentFingerprint(mirroredSame)
        )
        assertTrue(
            CommentScraperEngine.commentFingerprint(base) != CommentScraperEngine.commentFingerprint(differentSite)
        )

        assertEquals(
            "https://yabancidizi.news/dizi/only-murders",
            ScraperUtils.normalizeUrlKey("https://yabancidizi.news/dizi/only-murders/#comments")
        )
        assertEquals(
            ScraperUtils.normalizeUrlKey("https://YabanciDizi.news/dizi/only-murders/"),
            ScraperUtils.normalizeUrlKey("https://yabancidizi.news/dizi/only-murders")
        )
    }

    @Test
    fun spoilerDetectorFlagsPlotRevealsAndLeavesNormalReviewsUnblurred() {
        assertTrue(SpoilerDetector.isLikelySpoiler("Spoiler uyarısı: finalde başrol ölüyor."))
        assertTrue(SpoilerDetector.isLikelySpoiler("Katilin aslında kardeşi olduğu ortaya çıktı."))
        assertTrue(SpoilerDetector.isLikelySpoiler("Can't believe he dies at the end of the season finale."))
        assertTrue(SpoilerDetector.isLikelySpoiler("Huge plot twist when she betrayed the whole team."))

        assertFalse(SpoilerDetector.isLikelySpoiler("Oyunculuk ve sinematografi gerçekten harikaydı, kesinlikle izleyin."))
        assertFalse(SpoilerDetector.isLikelySpoiler("Great pacing, moody soundtrack, and solid performances throughout."))
        assertFalse(SpoilerDetector.isLikelySpoiler("Spoiler vermeden söyleyeyim, kesinlikle izlenmeli."))

        val redacted = SpoilerDetector.redactPreviewText("Katil aslında kardeşi çıktı")
        assertFalse(redacted.contains("Katil"))
        assertTrue(redacted.contains("•"))
    }
}
