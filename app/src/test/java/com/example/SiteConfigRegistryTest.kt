package com.example

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ScrapingTargetEntity
import com.example.data.local.SourceGroups
import com.example.data.local.YorumlarDatabase
import com.example.data.network.CommentHtmlParser
import com.example.data.network.ScraperUtils
import com.example.data.network.SiteConfigGitHubClient
import com.example.data.network.SiteConfigIndexManifest
import com.example.data.network.SiteConfigRegistry
import com.example.data.network.SiteConfigSourceLabels
import com.example.data.network.SiteConfigSpec
import com.example.data.network.SiteFetchModes
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.jsoup.Jsoup
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SiteConfigRegistryTest {

    private var inMemoryDb: YorumlarDatabase? = null

    @After
    fun tearDown() {
        inMemoryDb?.close()
        inMemoryDb = null
    }

    @Test
    fun bundledAssetsLoadAll45SiteConfigsAndResolveByIdAndDomain() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val indexRaw = app.assets.open("index.json").bufferedReader().use { it.readText() }
        val manifest = SiteConfigIndexManifest.fromJsonString(indexRaw)
        assertNotNull(manifest)
        assertEquals(45, manifest!!.entries.size)

        var streamingCount = 0
        var communityCount = 0
        val loadedSpecs = manifest.entries.map { entry ->
            val expectedPrefix = if (entry.sourceGroup.equals(SourceGroups.COMMUNITY, ignoreCase = true)) {
                communityCount++
                "community/"
            } else {
                streamingCount++
                "sites/"
            }
            assertTrue(
                "Expected ${entry.siteId} to live under $expectedPrefix, got ${entry.file}",
                entry.file.startsWith(expectedPrefix)
            )
            val raw = app.assets.open(entry.file).bufferedReader().use { it.readText() }
            val spec = SiteConfigSpec.fromJson(JSONObject(raw), fallbackSiteId = entry.siteId)
            assertNotNull("Failed to parse bundled config ${entry.file}", spec)
            assertTrue("Missing activeDomain for ${entry.siteId}", spec!!.activeDomain.isNotBlank())
            assertTrue("Missing searchPathTemplate for ${entry.siteId}", spec.searchPathTemplate.isNotBlank())
            spec
        }
        assertEquals(26, streamingCount)
        assertEquals(19, communityCount)

        SiteConfigRegistry.overrideRulesForTest(loadedSpecs, SiteConfigSourceLabels.BUNDLED)

        assertEquals(45, SiteConfigRegistry.getAllRules().size)
        val ydRule = SiteConfigRegistry.getRule("yabancidizi")
        assertNotNull(ydRule)
        assertEquals("yabancidizi.news", ydRule?.activeDomain)

        val byMirrorDomain = SiteConfigRegistry.getRule("", domain = "https://www.hdfilmcehennemi.is/film/dexter")
        assertEquals("hdfilmcehennemi", byMirrorDomain?.siteId)
    }

    @Test
    fun parserUsesRuleSelectorsAndFallsBackWhenRuleMatchesNothing() {
        val parser = CommentHtmlParser(OkHttpClient())
        val customRule = SiteConfigSpec(
            siteId = "custom_test_site",
            name = "CustomTest",
            activeDomain = "customtest.example",
            commentItemSelector = "section.x-yorum-list > div.x-card",
            authorSelector = "strong.x-user",
            bodySelector = "div.x-msg",
            dateSelector = "span.x-time",
            dateAttr = "data-iso",
            likesSelector = "button.x-like",
            likesAttr = "data-votes",
            stripSelectors = listOf(".x-badge-spam"),
            minCommentLength = 10
        )

        val html = """
            <html><body>
              <section class="x-yorum-list">
                <div class="x-card">
                  <strong class="x-user">Deniz99</strong>
                  <span class="x-time" data-iso="2025-11-10T12:00:00Z">Dün</span>
                  <button class="x-like" data-votes="27">Beğen (27)</button>
                  <div class="x-msg">
                    <span class="x-badge-spam">Sponsorlu</span>
                    <p>Bölümün kurgusu ve temposu baştan sona harikaydı.</p>
                  </div>
                </div>
              </section>
            </body></html>
        """.trimIndent()

        val doc = Jsoup.parse(html, "https://customtest.example/dizi/dexter")
        val parsed = parser.parseCommentsFromHtml(
            doc = doc,
            pageUrl = "https://customtest.example/dizi/dexter",
            mediaTitle = "Dexter",
            episodeLabel = "S01E01",
            sourceName = "CustomTest",
            sourceDomain = "customtest.example",
            sourceGroup = SourceGroups.STREAMING,
            siteId = "custom_test_site",
            ruleOverride = customRule
        )

        assertEquals(1, parsed.size)
        val first = parsed.first()
        assertEquals("Deniz99", first.author)
        assertTrue(first.content.contains("kurgusu ve temposu"))
        assertFalse(first.content.contains("Sponsorlu"))
        assertEquals(27L, first.likesCount)
        assertTrue(first.siteMetaJson.contains("custom_test_site"))

        // Fallback check when rule selector finds nothing but standard .comment-item exists
        val fallbackHtml = """
            <html><body>
              <div class="comments-list">
                <div class="comment-item">
                  <span class="comment-author">Merve</span>
                  <span class="comment-date">2 gün önce</span>
                  <div class="comment-text">Klasik fallback seçicisi de sorunsuz yakaladı bu yorumu.</div>
                </div>
              </div>
            </body></html>
        """.trimIndent()
        val fallbackParsed = parser.parseCommentsFromHtml(
            doc = Jsoup.parse(fallbackHtml, "https://customtest.example/dizi/dexter"),
            pageUrl = "https://customtest.example/dizi/dexter",
            mediaTitle = "Dexter",
            episodeLabel = "Genel",
            sourceName = "CustomTest",
            sourceDomain = "customtest.example",
            sourceGroup = SourceGroups.STREAMING,
            siteId = "custom_test_site",
            ruleOverride = customRule
        )
        assertEquals(1, fallbackParsed.size)
        assertEquals("Merve", fallbackParsed.first().author)
    }

    @Test
    fun findBestContentAndEpisodeLinksPreferRuleSelectors() {
        val searchHtml = """
            <html><body>
              <div class="sidebar-popular">
                <a href="https://dizitest.cc/dizi/dexter-spinoff">Dexter</a>
              </div>
              <div class="search-results">
                <a class="result-card" href="https://dizitest.cc/dizi/dexter">Dexter</a>
              </div>
            </body></html>
        """.trimIndent()
        val searchDoc = Jsoup.parse(searchHtml, "https://dizitest.cc/?s=Dexter")
        val pickedResult = ScraperUtils.findBestContentLink(
            doc = searchDoc,
            targetId = "dizitest",
            allowedHost = "dizitest.cc",
            titles = listOf("Dexter"),
            episodeLabel = "",
            preferredResultSelector = ".search-results a.result-card"
        )
        assertEquals("https://dizitest.cc/dizi/dexter", pickedResult)

        val episodeHtml = """
            <html><body>
              <div class="other-links">
                <a href="https://dizitest.cc/fragman/1-sezon-2-bolum">1. Sezon 2. Bölüm Fragman</a>
              </div>
              <div class="episode-grid">
                <a class="ep-link" href="https://dizitest.cc/dizi/dexter/1-sezon-2-bolum">1. Sezon 2. Bölüm</a>
              </div>
            </body></html>
        """.trimIndent()
        val epDoc = Jsoup.parse(episodeHtml, "https://dizitest.cc/dizi/dexter")
        val pickedEpisode = ScraperUtils.findEpisodeLink(
            doc = epDoc,
            episodeLabel = "S01E02",
            preferredEpisodeSelector = ".episode-grid a.ep-link"
        )
        assertEquals("https://dizitest.cc/dizi/dexter/1-sezon-2-bolum", pickedEpisode)
    }

    @Test
    fun syncSpecsIntoTargetsUpdatesDomainAndPreservesDisabledFlag() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, YorumlarDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        inMemoryDb = db
        val dao = db.scrapingTargetDao()

        dao.upsert(
            ScrapingTargetEntity(
                id = "dizibox",
                name = "Dizibox",
                activeDomain = "dizibox.old",
                candidateDomainsCsv = "dizibox.old",
                searchPathTemplate = "/?s={query}",
                categoriesCsv = "Dizi",
                sourceGroup = SourceGroups.STREAMING,
                protectionType = "NONE",
                status = "BROKEN",
                hasValidCfCookie = true,
                isEnabled = false,
                isCustom = false
            )
        )

        val remoteSpecs = listOf(
            SiteConfigSpec(
                siteId = "dizibox",
                name = "Dizibox",
                sourceGroup = SourceGroups.STREAMING,
                categories = listOf("Dizi", "Yabancı"),
                activeDomain = "dizibox.new",
                candidateDomains = listOf("dizibox.new", "dizibox.live"),
                protectionType = "CLOUDFLARE",
                defaultEnabled = true,
                fetchMode = SiteFetchModes.WEBVIEW_CLICK_AND_SCROLL,
                configVersion = 2
            ),
            SiteConfigSpec(
                siteId = "yenidizisitesi",
                name = "YeniDizi",
                sourceGroup = SourceGroups.STREAMING,
                categories = listOf("Dizi"),
                activeDomain = "yenidizi.org",
                candidateDomains = listOf("yenidizi.org"),
                defaultEnabled = true,
                configVersion = 1
            )
        )

        val report = SiteConfigRegistry.syncSpecsIntoTargets(dao, remoteSpecs)
        assertEquals(1, report.updatedCount)
        assertEquals(1, report.insertedCount)
        assertEquals(1, report.domainsChangedCount)

        val updatedDizibox = dao.getAllOnce().first { it.id == "dizibox" }
        assertEquals("dizibox.new", updatedDizibox.activeDomain)
        assertFalse("Existing user isEnabled=false must be preserved", updatedDizibox.isEnabled)
        assertEquals("UNKNOWN", updatedDizibox.status)
        assertFalse(updatedDizibox.hasValidCfCookie)
        assertTrue(updatedDizibox.candidateDomainsCsv.contains("dizibox.old"))
        assertTrue(updatedDizibox.candidateDomainsCsv.contains("dizibox.live"))

        val insertedNew = dao.getAllOnce().firstOrNull { it.id == "yenidizisitesi" }
        assertNotNull(insertedNew)
        assertEquals("yenidizi.org", insertedNew?.activeDomain)
    }

    @Test
    fun gitHubClientFetchesManifestAndSiteConfigsWithoutLogin() = runTest {
        val indexJson = """
            {
              "schemaVersion": 1,
              "version": "2026.12.30.99",
              "repo": "amorfati3272/yorumlar",
              "sites": [
                { "siteId": "sezonlukdizi", "file": "sites/sezonlukdizi.json", "sourceGroup": "STREAMING" },
                { "siteId": "letterboxd", "file": "community/letterboxd.json", "sourceGroup": "COMMUNITY" }
              ]
            }
        """.trimIndent()
        val sezonlukJson = """
            {
              "siteId": "sezonlukdizi",
              "name": "SezonlukDizi",
              "sourceGroup": "STREAMING",
              "activeDomain": "sezonlukdizi.vip",
              "candidateDomains": ["sezonlukdizi.vip", "sezonlukdizi.cc"],
              "fetchMode": "DISQUS",
              "configVersion": 3
            }
        """.trimIndent()
        val letterboxdJson = """
            {
              "siteId": "letterboxd",
              "name": "Letterboxd",
              "sourceGroup": "COMMUNITY",
              "activeDomain": "letterboxd.com",
              "commentItemSelector": "li.film-detail",
              "configVersion": 2
            }
        """.trimIndent()

        val mockInterceptor = Interceptor { chain ->
            val url = chain.request().url.toString()
            val bodyText = when {
                url.endsWith("/index.json") -> indexJson
                url.endsWith("/sites/sezonlukdizi.json") -> sezonlukJson
                url.endsWith("/community/letterboxd.json") -> letterboxdJson
                else -> null
            }
            if (bodyText != null) {
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(bodyText.toResponseBody("application/json".toMediaType()))
                    .build()
            } else {
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(404)
                    .message("Not Found")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
        }

        val okHttp = OkHttpClient.Builder().addInterceptor(mockInterceptor).build()
        val client = SiteConfigGitHubClient(
            client = okHttp,
            baseRawUrl = "https://raw.githubusercontent.com/amorfati3272/yorumlar/main/sites"
        )
        val result = client.fetchAllSiteConfigs()
        assertTrue(result.isSuccess)
        val payload = result.getOrThrow()
        assertEquals("2026.12.30.99", payload.manifestVersion)
        assertEquals(0, payload.failedEntriesCount)
        assertEquals(2, payload.specs.size)
        assertEquals("sezonlukdizi.vip", payload.specs.first { it.siteId == "sezonlukdizi" }.activeDomain)
        assertEquals(SiteFetchModes.DISQUS, payload.specs.first { it.siteId == "sezonlukdizi" }.fetchMode)
        assertEquals("letterboxd.com", payload.specs.first { it.siteId == "letterboxd" }.activeDomain)
    }
}
