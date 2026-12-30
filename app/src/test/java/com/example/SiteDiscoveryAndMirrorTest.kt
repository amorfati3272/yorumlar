package com.example

import com.example.data.network.DiscoveryScope
import com.example.data.network.DomainHealthChecker
import com.example.data.network.SiteDiscoveryScanner
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SiteDiscoveryAndMirrorTest {

    @Test
    fun generateMirrorCandidatesCreatesNumberedAndTldVariantsWithoutDuplicates() {
        val numbered = DomainHealthChecker.generateMirrorCandidates(
            activeDomain = "dizipal742.com",
            existingCsv = "dizipal742.com,dizipal743.com"
        )
        assertTrue(numbered.contains("dizipal744.com"))
        assertFalse(numbered.contains("dizipal742.com"))
        assertFalse(numbered.contains("dizipal743.com"))

        val tldSwap = DomainHealthChecker.generateMirrorCandidates(
            activeDomain = "dizigom.org",
            existingCsv = "dizigom.org"
        )
        assertTrue(tldSwap.contains("dizigom.to") || tldSwap.contains("dizigom.pro"))
        assertFalse(tldSwap.contains("dizigom.org"))
    }

    @Test
    fun matchesBrandStemAcceptsSameBrandAndRejectsUnrelatedSpam() {
        assertTrue(
            DomainHealthChecker.matchesBrandStem(
                originalDomain = "dizigom.org",
                siteName = "Dizigom",
                finalHost = "dizigom.to",
                bodySnippet = "<html><head><title>Dizi izle</title></head></html>"
            )
        )
        assertTrue(
            DomainHealthChecker.matchesBrandStem(
                originalDomain = "dizigom.org",
                siteName = "Dizigom",
                finalHost = "yenisite.cc",
                bodySnippet = "<html><head><title>Dizigom - Yabancı Dizi İzle</title></head></html>"
            )
        )
        assertFalse(
            DomainHealthChecker.matchesBrandStem(
                originalDomain = "dizigom.org",
                siteName = "Dizigom",
                finalHost = "randomcasino99.xyz",
                bodySnippet = "<html><head><title>Free Bonus Casino</title></head></html>"
            )
        )
    }

    @Test
    fun extractDuckDuckGoUrlsDecodesRedirectsAndSkipsInternalLinks() {
        val html = """
            <html><body>
              <a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fexampledizi.org%2Fdizi%2Fdexter&amp;rut=123">Dexter</a>
              <a class="result__a" href="https://duckduckgo.com/?q=dexter">DDG</a>
              <a class="result-link" href="https://yenidizi.net/dexter-yorumlar">YeniDizi</a>
            </body></html>
        """.trimIndent()
        val urls = SiteDiscoveryScanner.extractDuckDuckGoUrls(html, maxResults = 10)
        assertEquals(
            listOf("https://exampledizi.org/dizi/dexter", "https://yenidizi.net/dexter-yorumlar"),
            urls
        )
    }

    @Test
    fun inferSearchPathTemplateDetectsCustomAndWordPressForms() {
        val customDoc = Jsoup.parse(
            """<html><body><form action="/arama"><input type="search" name="kelime"></form></body></html>"""
        )
        assertEquals("/arama?kelime={query}", SiteDiscoveryScanner.inferSearchPathTemplate(customDoc, customDoc.html()))

        val wpDoc = Jsoup.parse(
            """<html><head><link rel="https://api.w.org/" href="https://site.com/wp-json/"></head><body></body></html>"""
        )
        assertEquals("/?s={query}", SiteDiscoveryScanner.inferSearchPathTemplate(wpDoc, wpDoc.html()))
    }

    @Test
    fun detectCommentSignalsAndScorePrioritizesParsedComments() {
        val disqusHtml = """<html><body><div id="disqus_thread"></div></body></html>"""
        assertEquals("DISQUS", SiteDiscoveryScanner.detectCommentSignals(Jsoup.parse(disqusHtml), disqusHtml, 0))
        assertEquals("HTML_PARSED", SiteDiscoveryScanner.detectCommentSignals(Jsoup.parse(disqusHtml), disqusHtml, 6))

        val parsedScore = SiteDiscoveryScanner.computeCandidateScore(
            parsedCommentCount = 10,
            signal = "HTML_PARSED",
            isCloudflare = false,
            hasSearchForm = true
        )
        val cfScore = SiteDiscoveryScanner.computeCandidateScore(
            parsedCommentCount = 0,
            signal = "NONE",
            isCloudflare = true,
            hasSearchForm = false
        )
        assertTrue(parsedScore > cfScore)
    }

    @Test
    fun ignoredDiscoveryHostsFiltersSocialAndSeizedDomains() {
        assertTrue(SiteDiscoveryScanner.isIgnoredDiscoveryHost("www.youtube.com"))
        assertTrue(SiteDiscoveryScanner.isIgnoredDiscoveryHost("alliance4creativity.com"))
        assertTrue(SiteDiscoveryScanner.isIgnoredDiscoveryHost("tr.wikipedia.org"))
        assertTrue(SiteDiscoveryScanner.isIgnoredDiscoveryHost("netflix.com"))
        assertFalse(SiteDiscoveryScanner.isIgnoredDiscoveryHost("yenidizisitesi.org"))
        assertTrue(SiteDiscoveryScanner.buildDiscoveryQueries(DiscoveryScope.SERIES, "Dexter").any { it.contains("dizi izle") })
    }
}
