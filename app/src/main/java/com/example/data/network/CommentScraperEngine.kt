package com.example.data.network

import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.ScrapingTargetEntity
import com.example.data.local.SourceGroups
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class CloudflareChallengeTask(
    val targetId: String,
    val targetName: String,
    val domain: String,
    val challengeUrl: String,
    val sourceGroup: String = SourceGroups.STREAMING
)

data class SourceScanReport(
    val targetId: String,
    val sourceName: String,
    val sourceGroup: String,
    val commentCount: Int,
    val needsCloudflare: Boolean = false,
    val error: String? = null,
    val resolvedDomain: String? = null
)

data class LocalizedTitlePair(
    val turkishTitle: String,
    val originalTitle: String
)

data class ScrapeBatchResult(
    val comments: List<AggregatedCommentEntity>,
    val cloudflareTasks: List<CloudflareChallengeTask>,
    val sourcesScanned: Int,
    val reports: List<SourceScanReport>,
    val errors: List<String>,
    val turkishTitle: String = "",
    val originalTitle: String = ""
)

class CommentScraperEngine {
    private val client = CloudflareCookieStore.okHttpClient
    private val imdbIdCache = ConcurrentHashMap<String, String>()
    private val localizedTitleCache = ConcurrentHashMap<String, LocalizedTitlePair>()

    suspend fun scanTargetsForMedia(
        title: String,
        episodeLabel: String,
        targets: List<ScrapingTargetEntity>,
        traktClientId: String = "",
        imdbId: String? = null,
        onSourceCompleted: ((completed: Int, total: Int, foundSoFar: Int) -> Unit)? = null
    ): ScrapeBatchResult = withContext(Dispatchers.IO) {
        val enabledTargets = targets.filter { it.isEnabled }
        if (enabledTargets.isEmpty()) {
            return@withContext ScrapeBatchResult(emptyList(), emptyList(), 0, emptyList(), emptyList())
        }

        val normalizedTitleKey = title.trim().lowercase()

        // 1. Resolve both Turkish & Original/English titles (cached Wikidata + iTunes TR) and IMDb ID
        val initialImdbId = imdbId?.takeIf { it.isNotBlank() }
            ?: imdbIdCache[normalizedTitleKey]
            ?: resolveImdbIdQuick(title)?.also { imdbIdCache[normalizedTitleKey] = it }

        val localized = localizedTitleCache[normalizedTitleKey] ?: (
            withTimeoutOrNull(3_500L) {
                resolveLocalizedTitles(title, initialImdbId)
            } ?: LocalizedTitlePair(turkishTitle = title.trim(), originalTitle = title.trim())
            ).also { localizedTitleCache[normalizedTitleKey] = it }

        val resolvedImdbId = initialImdbId
            ?: resolveImdbIdQuick(localized.originalTitle)?.also { imdbIdCache[normalizedTitleKey] = it }

        val allComments = mutableListOf<AggregatedCommentEntity>()
        val cfTasks = mutableListOf<CloudflareChallengeTask>()
        val reports = mutableListOf<SourceScanReport>()
        val errors = mutableListOf<String>()

        // Order fast structured/API targets first and bound concurrency so connection pools never starve
        val fastAdapterIds = setOf(
            "imdb", "reddit", "tmdb", "letterboxd", "trakt", "beyazperde",
            "rottentomatoes", "sinemalar", "eksisozluk", "metacritic"
        )
        val orderedTargets = enabledTargets.sortedByDescending { if (it.id in fastAdapterIds) 1 else 0 }
        val concurrencyGate = Semaphore(permits = 10)
        val completedCount = java.util.concurrent.atomic.AtomicInteger(0)
        val foundCount = java.util.concurrent.atomic.AtomicInteger(0)
        val totalTargets = orderedTargets.size
        onSourceCompleted?.invoke(0, totalTargets, 0)

        coroutineScope {
            val jobs = orderedTargets.map { target ->
                async {
                    concurrencyGate.withPermit {
                        val timeoutMs = if (target.id in fastAdapterIds) 15_000L else 12_000L
                        val outcome = withTimeoutOrNull(timeoutMs) {
                            scrapeSingleTarget(
                                target = target,
                                displayTitle = title.trim(),
                                localized = localized,
                                episodeLabel = episodeLabel,
                                traktClientId = traktClientId,
                                imdbId = resolvedImdbId
                            )
                        } ?: SingleTargetOutcome(error = "Timeout")
                        val doneNow = completedCount.incrementAndGet()
                        val foundNow = foundCount.addAndGet(outcome.comments.size)
                        onSourceCompleted?.invoke(doneNow, totalTargets, foundNow)
                        target to outcome
                    }
                }
            }
            jobs.awaitAll().forEach { (target, outcome) ->
                allComments.addAll(outcome.comments)
                outcome.cfTask?.let { cfTasks.add(it) }
                outcome.error?.let { errors.add("${target.name}: $it") }
                reports.add(
                    SourceScanReport(
                        targetId = target.id,
                        sourceName = target.name,
                        sourceGroup = target.sourceGroup,
                        commentCount = outcome.comments.size,
                        needsCloudflare = outcome.cfTask != null,
                        error = outcome.error,
                        resolvedDomain = outcome.resolvedDomain
                    )
                )
            }
        }

        ScrapeBatchResult(
            comments = deduplicateComments(allComments),
            cloudflareTasks = cfTasks,
            sourcesScanned = enabledTargets.size,
            reports = reports,
            errors = errors,
            turkishTitle = localized.turkishTitle,
            originalTitle = localized.originalTitle
        )
    }

    suspend fun scrapeCustomUrl(
        url: String,
        mediaTitle: String,
        episodeLabel: String,
        sourceName: String = "",
        sourceGroup: String = SourceGroups.CUSTOM
    ): ScrapeBatchResult = withContext(Dispatchers.IO) {
        val normalizedUrl = if (url.startsWith("http")) url else "https://$url"
        val host = runCatching { java.net.URI(normalizedUrl).host ?: "custom" }.getOrDefault("custom")
        val label = sourceName.ifBlank { host }

        when (val fetch = fetchHtml(normalizedUrl)) {
            is FetchOutcome.CloudflareRequired -> {
                ScrapeBatchResult(
                    comments = emptyList(),
                    cloudflareTasks = listOf(
                        CloudflareChallengeTask(
                            targetId = "custom_${host.hashCode()}",
                            targetName = label,
                            domain = host,
                            challengeUrl = normalizedUrl,
                            sourceGroup = sourceGroup
                        )
                    ),
                    sourcesScanned = 1,
                    reports = listOf(SourceScanReport("custom", label, sourceGroup, 0, needsCloudflare = true)),
                    errors = emptyList()
                )
            }
            is FetchOutcome.Success -> {
                val parsed = parseCommentsFromHtml(
                    doc = fetch.document,
                    pageUrl = fetch.finalUrl,
                    mediaTitle = mediaTitle.ifBlank { fetch.document.title().take(60) },
                    episodeLabel = episodeLabel.ifBlank { "Genel" },
                    sourceName = label,
                    sourceDomain = host,
                    sourceGroup = sourceGroup
                )
                ScrapeBatchResult(
                    comments = parsed,
                    cloudflareTasks = emptyList(),
                    sourcesScanned = 1,
                    reports = listOf(SourceScanReport("custom", label, sourceGroup, parsed.size)),
                    errors = emptyList()
                )
            }
            is FetchOutcome.Failure -> {
                ScrapeBatchResult(
                    comments = emptyList(),
                    cloudflareTasks = emptyList(),
                    sourcesScanned = 1,
                    reports = listOf(SourceScanReport("custom", label, sourceGroup, 0, error = fetch.reason)),
                    errors = listOf("$label: ${fetch.reason}")
                )
            }
        }
    }

    fun parseHtmlDirectly(
        html: String,
        pageUrl: String,
        mediaTitle: String,
        episodeLabel: String,
        sourceName: String,
        sourceDomain: String,
        sourceGroup: String
    ): List<AggregatedCommentEntity> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html, pageUrl)
        return parseCommentsFromHtml(
            doc = doc,
            pageUrl = pageUrl,
            mediaTitle = mediaTitle.ifBlank { doc.title().take(60) },
            episodeLabel = episodeLabel.ifBlank { "Genel" },
            sourceName = sourceName,
            sourceDomain = sourceDomain,
            sourceGroup = sourceGroup
        )
    }

    private data class SingleTargetOutcome(
        val comments: List<AggregatedCommentEntity> = emptyList(),
        val cfTask: CloudflareChallengeTask? = null,
        val error: String? = null,
        val resolvedDomain: String? = null
    )

    private fun isTurkishSite(target: ScrapingTargetEntity): Boolean {
        val trIds = setOf(
            "yabancidizi", "hdfilmcehennemi", "dizibox", "dizilla", "filmmodu",
            "sinefy", "dizipal", "diziwatch", "dizigom", "fullhdfilmizlesene",
            "webteizle", "jetfilmizle", "sezonlukdizi", "dizipub", "yabancidizibox",
            "dizimore", "filmkovasi", "hdfilmizle", "turkanimetv",
            "diziyou", "roketdizi", "dizigong", "dizifun", "dizikorea",
            "asyafanatikleri", "hdfilmgecesi", "sinemaizle", "filmizlesene", "bicaps",
            "720pizle", "sinewix", "setfilmizle", "selcukflix", "dizimag",
            "beyazperde", "sinemalar", "sinematurk", "eksisozluk", "boxofficeturkiye",
            "filmloverss", "kayiprihtim", "22dakika", "raninitv", "altyazi", "episodedergi"
        )
        if (target.id in trIds) return true
        return !target.categoriesCsv.contains("Global", ignoreCase = true)
    }

    private fun scrapeSingleTarget(
        target: ScrapingTargetEntity,
        displayTitle: String,
        localized: LocalizedTitlePair,
        episodeLabel: String,
        traktClientId: String,
        imdbId: String?
    ): SingleTargetOutcome {
        val globalQuery = localized.originalTitle.ifBlank { displayTitle }
        val turkishQuery = localized.turkishTitle.ifBlank { displayTitle }
        val isTurkish = isTurkishSite(target)

        // 1. Dedicated reliable JSON / GraphQL / Structured adapters first (global platforms use original title)
        when (target.id) {
            "reddit" -> {
                val reddit = fetchRedditComments(globalQuery, episodeLabel)
                return if (reddit.isNotEmpty()) {
                    SingleTargetOutcome(comments = reddit.map { it.copy(mediaTitle = displayTitle) })
                } else {
                    SingleTargetOutcome(error = "No matching threads")
                }
            }
            "myanimelist" -> {
                val mal = fetchJikanMalReviews(globalQuery, episodeLabel)
                return if (mal.isNotEmpty()) {
                    SingleTargetOutcome(comments = mal.map { it.copy(mediaTitle = displayTitle) })
                } else {
                    SingleTargetOutcome(error = "No MAL reviews")
                }
            }
            "anilist" -> {
                val ani = fetchAniListReviews(globalQuery, episodeLabel)
                return if (ani.isNotEmpty()) {
                    SingleTargetOutcome(comments = ani.map { it.copy(mediaTitle = displayTitle) })
                } else {
                    SingleTargetOutcome(error = "No AniList reviews")
                }
            }
            "trakt" -> {
                val traktComments = if (traktClientId.isNotBlank()) {
                    fetchTraktComments(globalQuery, imdbId, episodeLabel, traktClientId)
                } else emptyList()
                if (traktComments.isNotEmpty()) {
                    return SingleTargetOutcome(comments = traktComments.map { it.copy(mediaTitle = displayTitle) })
                }
                val webTrakt = fetchTraktWebComments(target, globalQuery, episodeLabel)
                if (webTrakt.comments.isNotEmpty() || webTrakt.cfTask != null) {
                    return webTrakt.copy(comments = webTrakt.comments.map { it.copy(mediaTitle = displayTitle) })
                }
            }
            "imdb" -> {
                if (!imdbId.isNullOrBlank()) {
                    val imdbOutcome = fetchImdbReviews(target, displayTitle, episodeLabel, imdbId)
                    if (imdbOutcome.comments.isNotEmpty() || imdbOutcome.cfTask != null) {
                        return imdbOutcome
                    }
                }
            }
            "letterboxd" -> {
                val lbOutcome = fetchLetterboxdReviews(target, globalQuery, episodeLabel)
                if (lbOutcome.comments.isNotEmpty() || lbOutcome.cfTask != null) {
                    return lbOutcome.copy(comments = lbOutcome.comments.map { it.copy(mediaTitle = displayTitle) })
                }
            }
            "tmdb" -> {
                val tmdbOutcome = fetchTmdbWebReviews(target, globalQuery, episodeLabel)
                if (tmdbOutcome.comments.isNotEmpty()) {
                    return tmdbOutcome.copy(comments = tmdbOutcome.comments.map { it.copy(mediaTitle = displayTitle) })
                }
            }
            "beyazperde" -> {
                val bpOutcome = fetchBeyazperdeReviews(target, turkishQuery, globalQuery, displayTitle, episodeLabel)
                if (bpOutcome.comments.isNotEmpty() || bpOutcome.cfTask != null) {
                    return bpOutcome
                }
            }
            "rottentomatoes" -> {
                val rtOutcome = fetchRottenTomatoesReviews(target, globalQuery, displayTitle, episodeLabel)
                if (rtOutcome.comments.isNotEmpty() || rtOutcome.cfTask != null) {
                    return rtOutcome
                }
            }
            "eksisozluk" -> {
                val eksiOutcome = fetchEksiSozlukEntries(target, turkishQuery, globalQuery, displayTitle, episodeLabel)
                if (eksiOutcome.comments.isNotEmpty() || eksiOutcome.cfTask != null) {
                    return eksiOutcome
                }
            }
            "sinemalar" -> {
                val sinOutcome = fetchSinemalarReviews(target, turkishQuery, globalQuery, displayTitle, episodeLabel)
                if (sinOutcome.comments.isNotEmpty() || sinOutcome.cfTask != null) {
                    return sinOutcome
                }
            }
        }

        // 2. Build language-appropriate queries:
        //    Turkish sites try Turkish localized title FIRST, then fallback to original title if distinct (many foreign shows keep English names).
        //    Global sites search with original/English title first.
        val queriesToTry = if (isTurkish) {
            listOf(turkishQuery, globalQuery).map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
        } else {
            listOf(globalQuery, displayTitle).map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
        }
        val matchTitles = listOf(turkishQuery, globalQuery, displayTitle)
            .map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }

        // 3. Try activeDomain + up to 2 mirror domains if unreachable
        val domainsToTry = buildList {
            add(target.activeDomain)
            target.candidateDomainsCsv.split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() && it != target.activeDomain }
                .take(2)
                .forEach { add(it) }
        }

        var lastError: String? = null
        var firstCfTask: CloudflareChallengeTask? = null

        for (rawDomain in domainsToTry) {
            val cleanDomain = rawDomain.removePrefix("https://").removePrefix("http://").trimEnd('/')

            // Try WordPress JSON comments API quickly on streaming sites with localized queries
            if (target.sourceGroup == SourceGroups.STREAMING) {
                for (q in queriesToTry) {
                    val wpComments = fetchWordPressJsonComments(cleanDomain, target.name, target.sourceGroup, q, episodeLabel)
                    if (wpComments.isNotEmpty()) {
                        return SingleTargetOutcome(
                            comments = wpComments.map { it.copy(mediaTitle = displayTitle) },
                            resolvedDomain = cleanDomain
                        )
                    }
                }
            }

            var domainUnreachable = false
            for (queryText in queriesToTry) {
                val encodedQuery = URLEncoder.encode(queryText, "UTF-8")
                val searchUrl = "https://$cleanDomain${target.searchPathTemplate.replace("{query}", encodedQuery)}"

                when (val searchFetch = fetchHtml(searchUrl)) {
                    is FetchOutcome.CloudflareRequired -> {
                        if (firstCfTask == null) {
                            firstCfTask = CloudflareChallengeTask(
                                targetId = target.id,
                                targetName = target.name,
                                domain = cleanDomain,
                                challengeUrl = searchUrl,
                                sourceGroup = target.sourceGroup
                            )
                        }
                        domainUnreachable = true
                        break
                    }
                    is FetchOutcome.Failure -> {
                        lastError = searchFetch.reason
                        domainUnreachable = true
                        break
                    }
                    is FetchOutcome.Success -> {
                        val matchedUrl = findBestContentLink(
                            doc = searchFetch.document,
                            targetId = target.id,
                            allowedHost = cleanDomain,
                            titles = matchTitles,
                            episodeLabel = episodeLabel
                        ) ?: searchFetch.finalUrl

                        val targetPage = if (matchedUrl != searchFetch.finalUrl) {
                            when (val pageFetch = fetchHtml(matchedUrl)) {
                                is FetchOutcome.CloudflareRequired -> {
                                    return SingleTargetOutcome(
                                        cfTask = CloudflareChallengeTask(
                                            targetId = target.id,
                                            targetName = target.name,
                                            domain = cleanDomain,
                                            challengeUrl = matchedUrl,
                                            sourceGroup = target.sourceGroup
                                        )
                                    )
                                }
                                is FetchOutcome.Success -> pageFetch
                                is FetchOutcome.Failure -> searchFetch
                            }
                        } else {
                            searchFetch
                        }

                        val finalPage = if (episodeLabel.isNotBlank() && !urlMatchesEpisode(targetPage.finalUrl, episodeLabel)) {
                            val epUrl = findEpisodeLink(targetPage.document, episodeLabel)
                            if (epUrl != null && epUrl != targetPage.finalUrl) {
                                when (val epFetch = fetchHtml(epUrl)) {
                                    is FetchOutcome.Success -> epFetch
                                    is FetchOutcome.CloudflareRequired -> {
                                        return SingleTargetOutcome(
                                            cfTask = CloudflareChallengeTask(
                                                targetId = target.id,
                                                targetName = target.name,
                                                domain = cleanDomain,
                                                challengeUrl = epUrl,
                                                sourceGroup = target.sourceGroup
                                            )
                                        )
                                    }
                                    is FetchOutcome.Failure -> targetPage
                                }
                            } else targetPage
                        } else targetPage

                        val finalHost = runCatching { java.net.URI(finalPage.finalUrl).host ?: cleanDomain }
                            .getOrDefault(cleanDomain)
                        val comments = parseCommentsFromHtml(
                            doc = finalPage.document,
                            pageUrl = finalPage.finalUrl,
                            mediaTitle = displayTitle,
                            episodeLabel = episodeLabel.ifBlank { "Genel" },
                            sourceName = target.name,
                            sourceDomain = finalHost,
                            sourceGroup = target.sourceGroup
                        )
                        if (comments.isNotEmpty()) {
                            return SingleTargetOutcome(comments = comments, resolvedDomain = finalHost)
                        }
                    }
                }
            }
            if (firstCfTask != null) break
            if (!domainUnreachable) {
                // Domain responded cleanly to all query variants with 0 comments; no need to hammer mirrors
                return SingleTargetOutcome(comments = emptyList(), resolvedDomain = cleanDomain)
            }
        }

        return if (firstCfTask != null) {
            SingleTargetOutcome(cfTask = firstCfTask)
        } else {
            SingleTargetOutcome(error = lastError ?: "Unreachable")
        }
    }

    // === AUTOMATIC TURKISH / ORIGINAL TITLE LOCALIZER ===

    private fun resolveLocalizedTitles(inputTitle: String, imdbId: String?): LocalizedTitlePair {
        val cleanInput = inputTitle.trim()
        if (cleanInput.isBlank()) return LocalizedTitlePair(cleanInput, cleanInput)

        var trTitle: String? = null
        var enTitle: String? = null

        // 1. Wikidata lookup (exact via IMDb P345 statement, or search fallback) -> gives official TR + EN titles
        runCatching {
            val qid = findWikidataQid(cleanInput, imdbId)
            if (!qid.isNullOrBlank()) {
                val entityUrl = "https://www.wikidata.org/w/api.php?action=wbgetentities&ids=$qid&props=labels&languages=tr|en&format=json"
                val req = Request.Builder()
                    .url(entityUrl)
                    .header("User-Agent", "YorumlarAndroid/1.0")
                    .build()
                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val labels = JSONObject(res.body?.string().orEmpty())
                            .optJSONObject("entities")
                            ?.optJSONObject(qid)
                            ?.optJSONObject("labels")
                        trTitle = labels?.optJSONObject("tr")?.optString("value")?.takeIf { it.isNotBlank() }
                        enTitle = labels?.optJSONObject("en")?.optString("value")?.takeIf { it.isNotBlank() }
                    }
                }
            }
        }

        // 2. Fallback: Apple iTunes Turkey store for Turkish localized movie titles if Wikidata lacked TR
        if (trTitle.isNullOrBlank()) {
            runCatching {
                val encoded = URLEncoder.encode(enTitle ?: cleanInput, "UTF-8")
                val req = Request.Builder()
                    .url("https://itunes.apple.com/search?term=$encoded&country=tr&media=movie&entity=movie&limit=2")
                    .build()
                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("results")
                        val trackName = arr?.optJSONObject(0)?.optString("trackName")?.trim()
                        if (!trackName.isNullOrBlank() && trackName.length <= 80) {
                            trTitle = trackName
                        }
                    }
                }
            }
        }

        return LocalizedTitlePair(
            turkishTitle = trTitle ?: cleanInput,
            originalTitle = enTitle ?: cleanInput
        )
    }

    private fun findWikidataQid(title: String, imdbId: String?): String? {
        // Prefer exact IMDb ID match on Wikidata (property P345)
        if (!imdbId.isNullOrBlank() && imdbId.startsWith("tt")) {
            val q = URLEncoder.encode("haswbstatement:P345=$imdbId", "UTF-8")
            val url = "https://www.wikidata.org/w/api.php?action=query&list=search&srsearch=$q&srlimit=1&format=json"
            runCatching {
                val req = Request.Builder().url(url).header("User-Agent", "YorumlarAndroid/1.0").build()
                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val first = JSONObject(res.body?.string().orEmpty())
                            .optJSONObject("query")
                            ?.optJSONArray("search")
                            ?.optJSONObject(0)
                        val qid = first?.optString("title")
                        if (!qid.isNullOrBlank() && qid.startsWith("Q")) return qid
                    }
                }
            }
        }

        // Fallback: search Wikidata in Turkish first, then English, preferring film/TV descriptions
        for (lang in listOf("tr", "en")) {
            val encoded = URLEncoder.encode(title, "UTF-8")
            val url = "https://www.wikidata.org/w/api.php?action=wbsearchentities&search=$encoded&language=$lang&limit=5&format=json"
            runCatching {
                val req = Request.Builder().url(url).header("User-Agent", "YorumlarAndroid/1.0").build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val list = JSONObject(res.body?.string().orEmpty()).optJSONArray("search") ?: return@use
                    for (i in 0 until list.length()) {
                        val item = list.optJSONObject(i) ?: continue
                        val desc = item.optString("description", "").lowercase()
                        if (desc.contains("film") || desc.contains("movie") || desc.contains("dizi") ||
                            desc.contains("series") || desc.contains("television") || desc.contains("anime") ||
                            desc.contains("show")
                        ) {
                            val id = item.optString("id")
                            if (id.startsWith("Q")) return id
                        }
                    }
                }
            }
        }
        return null
    }

    // === LIVE STRUCTURED ADAPTERS ===

    private fun resolveImdbIdQuick(title: String): String? = runCatching {
        val clean = title.lowercase().replace(Regex("[^a-z0-9 ]"), "").trim()
        if (clean.isEmpty()) return@runCatching null
        val firstChar = clean.first()
        val encoded = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
        val req = Request.Builder()
            .url("https://v3.sg.media-imdb.com/suggestion/$firstChar/$encoded.json")
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@use null
            val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("d") ?: return@use null
            for (i in 0 until arr.length()) {
                val id = arr.optJSONObject(i)?.optString("id").orEmpty()
                if (id.startsWith("tt")) return@use id
            }
            null
        }
    }.getOrNull()

    private fun fetchRedditComments(title: String, episodeLabel: String): List<AggregatedCommentEntity> {
        val redditUa = "android:com.aistudio.yorumlar:v1.2 (by /u/yorumlar_reader)"
        val cleanTitle = title.trim()
        val cleanEp = episodeLabel.trim()
        val searchQueries = buildList {
            if (cleanEp.isNotBlank()) {
                add("$cleanTitle $cleanEp")
                val (s, e) = parseSeasonEpisode(cleanEp)
                if (s != null && e != null) {
                    add("$cleanTitle season $s episode $e")
                }
            }
            add("$cleanTitle discussion")
            add(cleanTitle)
        }.distinct()

        // 1. Try Reddit JSON API directly across www.reddit.com and old.reddit.com
        val hosts = listOf("https://www.reddit.com", "https://old.reddit.com")
        for (host in hosts) {
            for (query in searchQueries.take(2)) {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val searchUrl = "$host/search.json?q=$encoded&sort=relevance&limit=6&raw_json=1"
                val permalinks = runCatching {
                    val req = Request.Builder()
                        .url(searchUrl)
                        .header("User-Agent", redditUa)
                        .header("Accept", "application/json")
                        .build()
                    client.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) return@use emptyList()
                        val root = JSONObject(res.body?.string().orEmpty())
                        val children = root.optJSONObject("data")?.optJSONArray("children") ?: return@use emptyList()
                        (0 until children.length()).mapNotNull { i ->
                            val data = children.optJSONObject(i)?.optJSONObject("data") ?: return@mapNotNull null
                            val numComments = data.optInt("num_comments", 0)
                            val permalink = data.optString("permalink", "")
                            if (permalink.isBlank() || numComments == 0) return@mapNotNull null
                            val sub = data.optString("subreddit_name_prefixed", "r/reddit")
                            Triple(permalink, sub, data.optString("title", ""))
                        }.take(2)
                    }
                }.getOrDefault(emptyList())

                if (permalinks.isEmpty()) continue

                val results = mutableListOf<AggregatedCommentEntity>()
                for ((permalink, subreddit, _) in permalinks) {
                    val threadUrl = "$host$permalink.json?limit=12&sort=top&raw_json=1"
                    runCatching {
                        val threadReq = Request.Builder()
                            .url(threadUrl)
                            .header("User-Agent", redditUa)
                            .header("Accept", "application/json")
                            .build()
                        client.newCall(threadReq).execute().use { tRes ->
                            if (!tRes.isSuccessful) return@use
                            val listings = JSONArray(tRes.body?.string().orEmpty())
                            if (listings.length() < 2) return@use
                            val commentsArr = listings.optJSONObject(1)
                                ?.optJSONObject("data")
                                ?.optJSONArray("children") ?: return@use
                            for (j in 0 until minOf(commentsArr.length(), 10)) {
                                val cData = commentsArr.optJSONObject(j)?.optJSONObject("data") ?: continue
                                val bodyRaw = cData.optString("body", "").trim()
                                val body = cleanCommentText(bodyRaw)
                                val author = cData.optString("author", "")
                                if (body.length < 18 || body == "[deleted]" || body == "[removed]") continue
                                if (isNoiseOrBoilerplateComment(body)) continue
                                if (author.equals("AutoModerator", ignoreCase = true) || author.endsWith("Bot", ignoreCase = true) || author.isBlank()) continue
                                val createdUtc = (cData.optDouble("created_utc", 0.0) * 1000.0).toLong()
                                    .takeIf { it > 0L } ?: System.currentTimeMillis()
                                val cPermalink = cData.optString("permalink", permalink)
                                val fullUrl = "https://www.reddit.com$cPermalink"
                                val spoiler = bodyRaw.contains("spoiler", ignoreCase = true) || bodyRaw.contains(">!")

                                results.add(
                                    AggregatedCommentEntity(
                                        id = hashId("reddit.com", fullUrl, author, body),
                                        mediaTitle = cleanTitle,
                                        episodeLabel = cleanEp.ifBlank { subreddit },
                                        author = "$author ($subreddit)".take(40),
                                        content = body.take(800),
                                        sourceName = "Reddit",
                                        sourceDomain = "reddit.com",
                                        sourceGroup = SourceGroups.COMMUNITY,
                                        commentUrl = fullUrl,
                                        commentTimestamp = createdUtc,
                                        hasSpoiler = spoiler
                                    )
                                )
                            }
                        }
                    }
                }
                if (results.isNotEmpty()) return results
            }
        }

        // 2. Fallback: Arctic Shift public Reddit mirror API (no API key, resilient on cloud/emulator IPs)
        return fetchRedditViaArcticShift(cleanTitle, cleanEp)
    }

    private fun fetchRedditViaArcticShift(title: String, episodeLabel: String): List<AggregatedCommentEntity> =
        runCatching {
            val query = if (episodeLabel.isNotBlank()) "$title $episodeLabel" else title
            val encoded = URLEncoder.encode(query, "UTF-8")
            val postsUrl = "https://arctic-shift.photon-reddit.com/api/posts/search?title=$encoded&limit=3&sort=desc"
            val postIds = runCatching {
                val req = Request.Builder()
                    .url(postsUrl)
                    .header("User-Agent", "YorumlarAndroid/1.2")
                    .header("Accept", "application/json")
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use emptyList()
                    val data = JSONObject(res.body?.string().orEmpty()).optJSONArray("data") ?: return@use emptyList()
                    (0 until data.length()).mapNotNull { i ->
                        val p = data.optJSONObject(i) ?: return@mapNotNull null
                        val id = p.optString("id", "")
                        val sub = p.optString("subreddit", "television")
                        if (id.isBlank()) null else (id to "r/$sub")
                    }
                }
            }.getOrDefault(emptyList())

            val collected = mutableListOf<AggregatedCommentEntity>()
            for ((postId, sub) in postIds.take(2)) {
                val cUrl = "https://arctic-shift.photon-reddit.com/api/comments/search?link_id=t3_$postId&limit=8"
                runCatching {
                    val req = Request.Builder()
                        .url(cUrl)
                        .header("User-Agent", "YorumlarAndroid/1.2")
                        .header("Accept", "application/json")
                        .build()
                    client.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) return@use
                        val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("data") ?: return@use
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val body = obj.optString("body", "").trim()
                            val author = obj.optString("author", "")
                            if (body.length < 18 || body == "[deleted]" || body == "[removed]") continue
                            if (author.isBlank() || author.equals("AutoModerator", ignoreCase = true)) continue
                            val created = (obj.optLong("created_utc", 0L) * 1000L).takeIf { it > 0L }
                                ?: System.currentTimeMillis()
                            val permalink = obj.optString("permalink", "")
                            val fullUrl = if (permalink.startsWith("/")) {
                                "https://www.reddit.com$permalink"
                            } else {
                                "https://www.reddit.com/comments/$postId"
                            }
                            collected.add(
                                AggregatedCommentEntity(
                                    id = hashId("reddit.com", fullUrl, author, body),
                                    mediaTitle = title,
                                    episodeLabel = episodeLabel.ifBlank { sub },
                                    author = "$author ($sub)".take(40),
                                    content = body.replace(Regex("\\s+"), " ").take(800),
                                    sourceName = "Reddit",
                                    sourceDomain = "reddit.com",
                                    sourceGroup = SourceGroups.COMMUNITY,
                                    commentUrl = fullUrl,
                                    commentTimestamp = created,
                                    hasSpoiler = body.contains("spoiler", ignoreCase = true) || body.contains(">!")
                                )
                            )
                        }
                    }
                }
                if (collected.size >= 10) break
            }
            collected
        }.getOrDefault(emptyList())

    private fun fetchImdbReviews(
        target: ScrapingTargetEntity,
        title: String,
        episodeLabel: String,
        imdbId: String
    ): SingleTargetOutcome {
        // 1. First try IMDb's public GraphQL API (structured JSON, bypasses heavy HTML/JS rendering)
        val gqlComments = fetchImdbGraphQlReviews(title, episodeLabel, imdbId)
        if (gqlComments.isNotEmpty()) {
            return SingleTargetOutcome(comments = gqlComments)
        }

        // 2. Fallback to HTML + __NEXT_DATA__ on www.imdb.com & m.imdb.com
        val urls = listOf(
            "https://www.imdb.com/title/$imdbId/reviews/",
            "https://m.imdb.com/title/$imdbId/reviews/",
            "https://www.imdb.com/title/$imdbId/reviews/_ajax"
        )
        for (url in urls) {
            when (val fetch = fetchHtml(url)) {
                is FetchOutcome.CloudflareRequired -> {
                    return SingleTargetOutcome(
                        cfTask = CloudflareChallengeTask(
                            targetId = target.id,
                            targetName = target.name,
                            domain = target.activeDomain,
                            challengeUrl = url,
                            sourceGroup = target.sourceGroup
                        )
                    )
                }
                is FetchOutcome.Success -> {
                    val nextDataComments = extractImdbNextDataReviews(
                        doc = fetch.document,
                        pageUrl = fetch.finalUrl,
                        mediaTitle = title,
                        episodeLabel = episodeLabel.ifBlank { "Genel" }
                    )
                    if (nextDataComments.isNotEmpty()) {
                        return SingleTargetOutcome(comments = nextDataComments)
                    }
                    val htmlComments = parseCommentsFromHtml(
                        doc = fetch.document,
                        pageUrl = fetch.finalUrl,
                        mediaTitle = title,
                        episodeLabel = episodeLabel.ifBlank { "Genel" },
                        sourceName = target.name,
                        sourceDomain = "imdb.com",
                        sourceGroup = target.sourceGroup
                    )
                    if (htmlComments.isNotEmpty()) {
                        return SingleTargetOutcome(comments = htmlComments)
                    }
                }
                is FetchOutcome.Failure -> continue
            }
        }
        return SingleTargetOutcome()
    }

    private fun fetchImdbGraphQlReviews(
        mediaTitle: String,
        episodeLabel: String,
        imdbId: String
    ): List<AggregatedCommentEntity> = runCatching {
        val query = """
            query {
              title(id: "$imdbId") {
                reviews(first: 15, sort: { by: HELPFULNESS_SCORE, order: DESC }) {
                  edges {
                    node {
                      id
                      spoiler
                      submissionDate
                      author { nickName }
                      summary { originalText }
                      text { originalText { plainText } }
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val payload = JSONObject().put("query", query)
        val req = Request.Builder()
            .url("https://caching.graphql.imdb.com/")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@use emptyList()
            val edges = JSONObject(res.body?.string().orEmpty())
                .optJSONObject("data")
                ?.optJSONObject("title")
                ?.optJSONObject("reviews")
                ?.optJSONArray("edges") ?: return@use emptyList()

            (0 until edges.length()).mapNotNull { i ->
                val node = edges.optJSONObject(i)?.optJSONObject("node") ?: return@mapNotNull null
                val plain = cleanCommentText(node.optJSONObject("text")?.optJSONObject("originalText")?.optString("plainText").orEmpty())
                val summary = cleanCommentText(node.optJSONObject("summary")?.optString("originalText").orEmpty())
                val combined = when {
                    summary.isNotBlank() && plain.isNotBlank() -> "$summary — $plain"
                    plain.isNotBlank() -> plain
                    else -> summary
                }
                if (combined.length < 18 || isNoiseOrBoilerplateComment(combined)) return@mapNotNull null
                val author = node.optJSONObject("author")?.optString("nickName").orEmpty().ifBlank { "IMDbUser" }
                val dateStr = node.optString("submissionDate", "")
                val spoiler = node.optBoolean("spoiler", false)
                val revId = node.optString("id", "")
                val reviewUrl = if (revId.isNotBlank()) "https://www.imdb.com/review/$revId/" else "https://www.imdb.com/title/$imdbId/reviews/"

                AggregatedCommentEntity(
                    id = hashId("imdb.com", reviewUrl, author, combined),
                    mediaTitle = mediaTitle,
                    episodeLabel = episodeLabel.ifBlank { "Genel" },
                    author = author.take(40),
                    content = combined.take(800),
                    sourceName = "IMDb Reviews",
                    sourceDomain = "imdb.com",
                    sourceGroup = SourceGroups.COMMUNITY,
                    commentUrl = reviewUrl,
                    commentTimestamp = parseIsoTimestamp(dateStr),
                    hasSpoiler = spoiler
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun extractImdbNextDataReviews(
        doc: Document,
        pageUrl: String,
        mediaTitle: String,
        episodeLabel: String
    ): List<AggregatedCommentEntity> = runCatching {
        val scriptText = doc.selectFirst("script#__NEXT_DATA__")?.data() ?: return@runCatching emptyList()
        val root = JSONObject(scriptText)
        val collected = mutableListOf<AggregatedCommentEntity>()

        fun walk(node: Any?) {
            if (collected.size >= 15 || node == null) return
            when (node) {
                is JSONObject -> {
                    val textObj = node.optJSONObject("text")
                    val origText = textObj?.optJSONObject("originalText")
                    val rawHtml = origText?.optString("plaidHtml").orEmpty()
                        .ifBlank { origText?.optString("plainText").orEmpty() }
                        .ifBlank { node.optString("reviewText", "") }
                    val summaryText = node.optJSONObject("summary")?.optString("originalText").orEmpty()
                        .ifBlank { node.optString("reviewSummary", "") }
                    val authorObj = node.optJSONObject("author")
                    val authorDirect = node.optString("authorNickName", "")
                    if ((rawHtml.length >= 20 || summaryText.length >= 20) && (authorObj != null || authorDirect.isNotBlank())) {
                        val cleanBody = if (rawHtml.isNotBlank()) Jsoup.parse(rawHtml).text().trim() else ""
                        val combined = if (summaryText.isNotBlank() && cleanBody.isNotBlank()) {
                            "$summaryText — $cleanBody"
                        } else cleanBody.ifBlank { summaryText }
                        val author = authorObj?.optString("nickName", "")
                            ?.ifBlank { authorObj.optString("username", "") }
                            ?.ifBlank { authorDirect }
                            .orEmpty()
                            .ifBlank { "IMDbUser" }
                        val dateStr = node.optString("submissionDate", "")
                        val spoiler = node.optBoolean("spoiler", false)
                        val revId = node.optString("id", "")
                        val reviewUrl = if (revId.isNotBlank()) "https://www.imdb.com/review/$revId/" else pageUrl

                        if (combined.length >= 15) {
                            collected.add(
                                AggregatedCommentEntity(
                                    id = hashId("imdb.com", reviewUrl, author, combined),
                                    mediaTitle = mediaTitle,
                                    episodeLabel = episodeLabel,
                                    author = author.take(40),
                                    content = combined.take(800),
                                    sourceName = "IMDb Reviews",
                                    sourceDomain = "imdb.com",
                                    sourceGroup = SourceGroups.COMMUNITY,
                                    commentUrl = reviewUrl,
                                    commentTimestamp = parseIsoTimestamp(dateStr),
                                    hasSpoiler = spoiler
                                )
                            )
                        }
                        return
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        walk(node.opt(keys.next()))
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        walk(node.opt(i))
                    }
                }
            }
        }
        walk(root)
        collected
    }.getOrDefault(emptyList())

    private fun fetchJikanMalReviews(title: String, episodeLabel: String): List<AggregatedCommentEntity> =
        runCatching {
            val encoded = URLEncoder.encode(title.trim(), "UTF-8")
            val searchReq = Request.Builder()
                .url("https://api.jikan.moe/v4/anime?q=$encoded&limit=1")
                .build()
            val malMatch = client.newCall(searchReq).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val data = JSONObject(res.body?.string().orEmpty()).optJSONArray("data")
                val first = data?.optJSONObject(0) ?: return@use null
                val foundTitle = first.optString("title", "")
                val foundEnglish = first.optString("title_english", "")
                // Only match if reasonably close to queried title (so non-anime shows don't get unrelated anime)
                val qLower = title.lowercase().trim()
                val matches = foundTitle.lowercase().contains(qLower) ||
                    foundEnglish.lowercase().contains(qLower) ||
                    qLower.contains(foundTitle.lowercase().take(6))
                if (!matches) return@use null
                first.optInt("mal_id", 0).takeIf { it > 0 }
            } ?: return@runCatching emptyList()

            val revReq = Request.Builder()
                .url("https://api.jikan.moe/v4/anime/$malMatch/reviews")
                .build()
            client.newCall(revReq).execute().use { res ->
                if (!res.isSuccessful) return@use emptyList()
                val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("data") ?: return@use emptyList()
                (0 until minOf(arr.length(), 8)).mapNotNull { i ->
                    val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                    val body = obj.optString("review", "").trim()
                    if (body.length < 15) return@mapNotNull null
                    val user = obj.optJSONObject("user")?.optString("username", "MALUser") ?: "MALUser"
                    val url = obj.optString("url", "https://myanimelist.net/anime/$malMatch/reviews")
                    val date = parseIsoTimestamp(obj.optString("date", ""))
                    val spoiler = obj.optBoolean("is_spoiler", false)
                    AggregatedCommentEntity(
                        id = hashId("myanimelist.net", url, user, body),
                        mediaTitle = title,
                        episodeLabel = episodeLabel.ifBlank { "Genel" },
                        author = user.take(40),
                        content = body.replace(Regex("\\s+"), " ").take(800),
                        sourceName = "MyAnimeList",
                        sourceDomain = "myanimelist.net",
                        sourceGroup = SourceGroups.COMMUNITY,
                        commentUrl = url,
                        commentTimestamp = date,
                        hasSpoiler = spoiler
                    )
                }
            }
        }.getOrDefault(emptyList())

    private fun fetchAniListReviews(title: String, episodeLabel: String): List<AggregatedCommentEntity> =
        runCatching {
            val gqlQuery = """
                query (${"$"}search: String) {
                  Media(search: ${"$"}search, type: ANIME) {
                    title { romaji english }
                    siteUrl
                    reviews(sort: RATING_DESC, perPage: 6) {
                      nodes {
                        id
                        summary
                        body
                        createdAt
                        siteUrl
                        user { name }
                      }
                    }
                  }
                }
            """.trimIndent()
            val payload = JSONObject().apply {
                put("query", gqlQuery)
                put("variables", JSONObject().put("search", title.trim()))
            }
            val req = Request.Builder()
                .url("https://graphql.anilist.co")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use emptyList()
                val media = JSONObject(res.body?.string().orEmpty())
                    .optJSONObject("data")
                    ?.optJSONObject("Media") ?: return@use emptyList()
                val titleObj = media.optJSONObject("title")
                val romaji = titleObj?.optString("romaji", "").orEmpty()
                val english = titleObj?.optString("english", "").orEmpty()
                val qLower = title.lowercase().trim()
                val closeMatch = romaji.lowercase().contains(qLower) ||
                    english.lowercase().contains(qLower) ||
                    qLower.contains(romaji.lowercase().take(6))
                if (!closeMatch) return@use emptyList()

                val nodes = media.optJSONObject("reviews")?.optJSONArray("nodes") ?: return@use emptyList()
                (0 until nodes.length()).mapNotNull { i ->
                    val node = nodes.optJSONObject(i) ?: return@mapNotNull null
                    val summary = node.optString("summary", "").trim()
                    val body = node.optString("body", "").trim()
                    val text = if (summary.length >= 20) summary else body
                    if (text.length < 15) return@mapNotNull null
                    val user = node.optJSONObject("user")?.optString("name", "AniListUser") ?: "AniListUser"
                    val siteUrl = node.optString("siteUrl", media.optString("siteUrl", "https://anilist.co"))
                    val ts = node.optLong("createdAt", 0L).let { if (it > 0) it * 1000L else System.currentTimeMillis() }

                    AggregatedCommentEntity(
                        id = hashId("anilist.co", siteUrl, user, text),
                        mediaTitle = title,
                        episodeLabel = episodeLabel.ifBlank { "Genel" },
                        author = user.take(40),
                        content = text.replace(Regex("\\s+"), " ").take(800),
                        sourceName = "AniList",
                        sourceDomain = "anilist.co",
                        sourceGroup = SourceGroups.COMMUNITY,
                        commentUrl = siteUrl,
                        commentTimestamp = ts,
                        hasSpoiler = text.contains("spoiler", ignoreCase = true)
                    )
                }
            }
        }.getOrDefault(emptyList())

    private fun fetchLetterboxdReviews(
        target: ScrapingTargetEntity,
        title: String,
        episodeLabel: String
    ): SingleTargetOutcome {
        val slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val urls = listOf(
            "https://letterboxd.com/film/$slug/reviews/by/activity/",
            "https://letterboxd.com/film/$slug/reviews/"
        )
        for (url in urls) {
            when (val fetch = fetchHtml(url)) {
                is FetchOutcome.CloudflareRequired -> {
                    return SingleTargetOutcome(
                        cfTask = CloudflareChallengeTask(
                            targetId = target.id,
                            targetName = target.name,
                            domain = target.activeDomain,
                            challengeUrl = url,
                            sourceGroup = target.sourceGroup
                        )
                    )
                }
                is FetchOutcome.Success -> {
                    val parsed = parseCommentsFromHtml(
                        doc = fetch.document,
                        pageUrl = fetch.finalUrl,
                        mediaTitle = title,
                        episodeLabel = episodeLabel.ifBlank { "Film" },
                        sourceName = target.name,
                        sourceDomain = "letterboxd.com",
                        sourceGroup = target.sourceGroup
                    )
                    if (parsed.isNotEmpty()) return SingleTargetOutcome(comments = parsed)
                }
                is FetchOutcome.Failure -> continue
            }
        }
        return SingleTargetOutcome()
    }

    private fun fetchTmdbWebReviews(
        target: ScrapingTargetEntity,
        title: String,
        episodeLabel: String
    ): SingleTargetOutcome {
        val encoded = URLEncoder.encode(title.trim(), "UTF-8")
        val searchUrls = listOf(
            "https://www.themoviedb.org/search?query=$encoded",
            "https://www.themoviedb.org/search/tv?query=$encoded",
            "https://www.themoviedb.org/search/movie?query=$encoded"
        )
        for (searchUrl in searchUrls) {
            val searchFetch = fetchHtml(searchUrl)
            if (searchFetch !is FetchOutcome.Success) continue
            val link = searchFetch.document
                .select("a.result[href^=/tv/], a.result[href^=/movie/], div.title a[href^=/tv/], div.title a[href^=/movie/]")
                .firstOrNull()?.absUrl("href") ?: continue
            val reviewsUrl = "${link.substringBefore("?").trimEnd('/')}/reviews"
            val revFetch = fetchHtml(reviewsUrl)
            if (revFetch !is FetchOutcome.Success) continue
            val parsed = parseCommentsFromHtml(
                doc = revFetch.document,
                pageUrl = revFetch.finalUrl,
                mediaTitle = title,
                episodeLabel = episodeLabel.ifBlank { "Genel" },
                sourceName = target.name,
                sourceDomain = "themoviedb.org",
                sourceGroup = target.sourceGroup
            )
            if (parsed.isNotEmpty()) return SingleTargetOutcome(comments = parsed)
        }
        return SingleTargetOutcome()
    }

    private fun fetchTraktWebComments(
        target: ScrapingTargetEntity,
        title: String,
        episodeLabel: String
    ): SingleTargetOutcome {
        val slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val (s, e) = parseSeasonEpisode(episodeLabel)
        val urls = buildList {
            if (s != null && e != null) {
                add("https://trakt.tv/shows/$slug/seasons/$s/episodes/$e/comments")
            }
            add("https://trakt.tv/shows/$slug/comments")
            add("https://trakt.tv/movies/$slug/comments")
        }
        for (url in urls) {
            when (val fetch = fetchHtml(url)) {
                is FetchOutcome.CloudflareRequired -> {
                    return SingleTargetOutcome(
                        cfTask = CloudflareChallengeTask(
                            targetId = target.id,
                            targetName = target.name,
                            domain = target.activeDomain,
                            challengeUrl = url,
                            sourceGroup = target.sourceGroup
                        )
                    )
                }
                is FetchOutcome.Success -> {
                    val parsed = parseCommentsFromHtml(
                        doc = fetch.document,
                        pageUrl = fetch.finalUrl,
                        mediaTitle = title,
                        episodeLabel = episodeLabel.ifBlank { "Genel" },
                        sourceName = target.name,
                        sourceDomain = "trakt.tv",
                        sourceGroup = target.sourceGroup
                    )
                    if (parsed.isNotEmpty()) return SingleTargetOutcome(comments = parsed)
                }
                is FetchOutcome.Failure -> continue
            }
        }
        return SingleTargetOutcome()
    }

    private fun fetchBeyazperdeReviews(
        target: ScrapingTargetEntity,
        turkishQuery: String,
        originalQuery: String,
        displayTitle: String,
        episodeLabel: String
    ): SingleTargetOutcome {
        val queries = listOf(turkishQuery, originalQuery).distinctBy { it.lowercase() }
        for (q in queries) {
            val encoded = URLEncoder.encode(q, "UTF-8")
            val searchUrl = "https://www.beyazperde.com/aramalar/?q=$encoded"
            when (val searchFetch = fetchHtml(searchUrl)) {
                is FetchOutcome.CloudflareRequired -> {
                    return SingleTargetOutcome(
                        cfTask = CloudflareChallengeTask(
                            targetId = target.id,
                            targetName = target.name,
                            domain = target.activeDomain,
                            challengeUrl = searchUrl,
                            sourceGroup = target.sourceGroup
                        )
                    )
                }
                is FetchOutcome.Success -> {
                    val detailLink = searchFetch.document
                        .select("a.meta-title-link[href*=/filmler/film-], a.meta-title-link[href*=/diziler/dizi-], a[href*=/filmler/film-], a[href*=/diziler/dizi-]")
                        .firstOrNull()?.absUrl("href") ?: continue
                    val cleanBase = detailLink.substringBefore("?").trimEnd('/')
                    val reviewsUrl = "$cleanBase/elestiriler-izleyici/"
                    val revFetch = fetchHtml(reviewsUrl)
                    if (revFetch is FetchOutcome.Success) {
                        val parsed = parseCommentsFromHtml(
                            doc = revFetch.document,
                            pageUrl = revFetch.finalUrl,
                            mediaTitle = displayTitle,
                            episodeLabel = episodeLabel.ifBlank { "Genel" },
                            sourceName = target.name,
                            sourceDomain = "beyazperde.com",
                            sourceGroup = target.sourceGroup
                        )
                        if (parsed.isNotEmpty()) {
                            return SingleTargetOutcome(comments = parsed, resolvedDomain = "www.beyazperde.com")
                        }
                    }
                }
                is FetchOutcome.Failure -> continue
            }
        }
        return SingleTargetOutcome()
    }

    private fun fetchRottenTomatoesReviews(
        target: ScrapingTargetEntity,
        originalQuery: String,
        displayTitle: String,
        episodeLabel: String
    ): SingleTargetOutcome {
        val slug = originalQuery.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
        if (slug.isBlank()) return SingleTargetOutcome()
        val urls = listOf(
            "https://www.rottentomatoes.com/m/$slug/reviews?type=user",
            "https://www.rottentomatoes.com/tv/$slug/reviews?type=user",
            "https://www.rottentomatoes.com/m/$slug/reviews",
            "https://www.rottentomatoes.com/tv/$slug/reviews"
        )
        for (url in urls) {
            when (val fetch = fetchHtml(url)) {
                is FetchOutcome.CloudflareRequired -> {
                    return SingleTargetOutcome(
                        cfTask = CloudflareChallengeTask(
                            targetId = target.id,
                            targetName = target.name,
                            domain = target.activeDomain,
                            challengeUrl = url,
                            sourceGroup = target.sourceGroup
                        )
                    )
                }
                is FetchOutcome.Success -> {
                    val parsed = parseCommentsFromHtml(
                        doc = fetch.document,
                        pageUrl = fetch.finalUrl,
                        mediaTitle = displayTitle,
                        episodeLabel = episodeLabel.ifBlank { "Genel" },
                        sourceName = target.name,
                        sourceDomain = "rottentomatoes.com",
                        sourceGroup = target.sourceGroup
                    )
                    if (parsed.isNotEmpty()) {
                        return SingleTargetOutcome(comments = parsed, resolvedDomain = "www.rottentomatoes.com")
                    }
                }
                is FetchOutcome.Failure -> continue
            }
        }
        return SingleTargetOutcome()
    }

    private fun fetchEksiSozlukEntries(
        target: ScrapingTargetEntity,
        turkishQuery: String,
        originalQuery: String,
        displayTitle: String,
        episodeLabel: String
    ): SingleTargetOutcome {
        val queries = listOf(turkishQuery, originalQuery).distinctBy { it.lowercase() }
        for (q in queries) {
            val encoded = URLEncoder.encode(q.trim(), "UTF-8")
            val url = "https://eksisozluk.com/?q=$encoded"
            when (val fetch = fetchHtml(url)) {
                is FetchOutcome.CloudflareRequired -> {
                    return SingleTargetOutcome(
                        cfTask = CloudflareChallengeTask(
                            targetId = target.id,
                            targetName = target.name,
                            domain = target.activeDomain,
                            challengeUrl = url,
                            sourceGroup = target.sourceGroup
                        )
                    )
                }
                is FetchOutcome.Success -> {
                    val entries = fetch.document.select("#entry-item-list > li").take(12).mapNotNull { li ->
                        val body = cleanCommentText(li.selectFirst(".content")?.text().orEmpty())
                        if (body.length < 20 || isNoiseOrBoilerplateComment(body)) return@mapNotNull null
                        val author = li.attr("data-author")
                            .ifBlank { li.selectFirst(".entry-author")?.text().orEmpty() }
                            .ifBlank { "ekşi yazarı" }
                        val dateText = li.selectFirst(".entry-date")?.text().orEmpty()
                        val entryLink = li.selectFirst(".entry-date")?.absUrl("href").orEmpty().ifBlank { fetch.finalUrl }
                        AggregatedCommentEntity(
                            id = hashId("eksisozluk.com", entryLink, author, body),
                            mediaTitle = displayTitle,
                            episodeLabel = episodeLabel.ifBlank { "Genel" },
                            author = author.take(40),
                            content = body.take(800),
                            sourceName = target.name,
                            sourceDomain = "eksisozluk.com",
                            sourceGroup = target.sourceGroup,
                            commentUrl = entryLink,
                            commentTimestamp = parseFlexibleTimestamp(dateText),
                            hasSpoiler = body.contains("spoiler", ignoreCase = true)
                        )
                    }
                    if (entries.isNotEmpty()) {
                        return SingleTargetOutcome(comments = entries, resolvedDomain = "eksisozluk.com")
                    }
                }
                is FetchOutcome.Failure -> continue
            }
        }
        return SingleTargetOutcome()
    }

    private fun fetchSinemalarReviews(
        target: ScrapingTargetEntity,
        turkishQuery: String,
        originalQuery: String,
        displayTitle: String,
        episodeLabel: String
    ): SingleTargetOutcome {
        val queries = listOf(turkishQuery, originalQuery).distinctBy { it.lowercase() }
        for (q in queries) {
            val encoded = URLEncoder.encode(q.trim(), "UTF-8")
            val searchUrl = "https://www.sinemalar.com/ara/?q=$encoded"
            when (val searchFetch = fetchHtml(searchUrl)) {
                is FetchOutcome.CloudflareRequired -> {
                    return SingleTargetOutcome(
                        cfTask = CloudflareChallengeTask(
                            targetId = target.id,
                            targetName = target.name,
                            domain = target.activeDomain,
                            challengeUrl = searchUrl,
                            sourceGroup = target.sourceGroup
                        )
                    )
                }
                is FetchOutcome.Success -> {
                    val detailLink = findBestContentLink(
                        doc = searchFetch.document,
                        targetId = target.id,
                        allowedHost = "www.sinemalar.com",
                        titles = listOf(turkishQuery, originalQuery, displayTitle),
                        episodeLabel = episodeLabel
                    ) ?: continue
                    val detailFetch = fetchHtml(detailLink)
                    if (detailFetch is FetchOutcome.Success) {
                        val parsed = parseCommentsFromHtml(
                            doc = detailFetch.document,
                            pageUrl = detailFetch.finalUrl,
                            mediaTitle = displayTitle,
                            episodeLabel = episodeLabel.ifBlank { "Genel" },
                            sourceName = target.name,
                            sourceDomain = "sinemalar.com",
                            sourceGroup = target.sourceGroup
                        )
                        if (parsed.isNotEmpty()) {
                            return SingleTargetOutcome(comments = parsed, resolvedDomain = "www.sinemalar.com")
                        }
                    }
                }
                is FetchOutcome.Failure -> continue
            }
        }
        return SingleTargetOutcome()
    }

    private fun fetchWordPressJsonComments(
        cleanDomain: String,
        sourceName: String,
        sourceGroup: String,
        title: String,
        episodeLabel: String
    ): List<AggregatedCommentEntity> = runCatching {
        val encoded = URLEncoder.encode(title.trim(), "UTF-8")
        val queryTokens = foldTurkish(title).split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }
        val postTypes = listOf("posts", "diziler", "filmler", "series", "movies")
        var postMatch: Pair<Int, String>? = null

        for (postType in postTypes) {
            val postsReq = Request.Builder()
                .url("https://$cleanDomain/wp-json/wp/v2/$postType?search=$encoded&per_page=4")
                .build()
            val candidate = runCatching {
                client.newCall(postsReq).execute().use { res ->
                    if (!res.isSuccessful) return@use null
                    val body = res.body?.string().orEmpty()
                    if (!body.trimStart().startsWith("[")) return@use null
                    val arr = JSONArray(body)
                    for (i in 0 until arr.length()) {
                        val post = arr.optJSONObject(i) ?: continue
                        val postTitleRaw = post.optJSONObject("title")?.optString("rendered").orEmpty()
                        val postTitle = foldTurkish(Jsoup.parse(postTitleRaw).text())
                        val link = post.optString("link", "https://$cleanDomain")
                        val matchesTitle = queryTokens.isEmpty() ||
                            queryTokens.count { postTitle.contains(it) || foldTurkish(link).contains(it) } >=
                            ((queryTokens.size + 1) / 2).coerceAtLeast(1)
                        if (matchesTitle) {
                            val id = post.optInt("id", 0)
                            if (id > 0) return@use id to link
                        }
                    }
                    null
                }
            }.getOrNull()
            if (candidate != null) {
                postMatch = candidate
                break
            }
        }

        val (postId, postLink) = postMatch ?: return@runCatching emptyList()

        val commentsReq = Request.Builder()
            .url("https://$cleanDomain/wp-json/wp/v2/comments?post=$postId&per_page=15")
            .build()
        client.newCall(commentsReq).execute().use { res ->
            if (!res.isSuccessful) return@use emptyList()
            val body = res.body?.string().orEmpty()
            if (!body.trimStart().startsWith("[")) return@use emptyList()
            val arr = JSONArray(body)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val rawContent = obj.optJSONObject("content")?.optString("rendered").orEmpty()
                val cleanText = cleanCommentText(Jsoup.parse(rawContent).text())
                if (cleanText.length < 12 || isNoiseOrBoilerplateComment(cleanText)) return@mapNotNull null
                val author = obj.optString("author_name", "Anonim").ifBlank { "Anonim" }
                val date = parseIsoTimestamp(obj.optString("date_gmt", obj.optString("date", "")))
                val link = obj.optString("link", postLink)
                AggregatedCommentEntity(
                    id = hashId(cleanDomain, link, author, cleanText),
                    mediaTitle = title,
                    episodeLabel = episodeLabel.ifBlank { "Genel" },
                    author = author.take(40),
                    content = cleanText.take(800),
                    sourceName = sourceName,
                    sourceDomain = cleanDomain,
                    sourceGroup = sourceGroup,
                    commentUrl = link,
                    commentTimestamp = date,
                    hasSpoiler = cleanText.contains("spoiler", ignoreCase = true)
                )
            }
        }
    }.getOrDefault(emptyList())

    private sealed interface FetchOutcome {
        data class Success(val document: Document, val finalUrl: String) : FetchOutcome
        data class CloudflareRequired(val url: String) : FetchOutcome
        data class Failure(val reason: String) : FetchOutcome
    }

    private fun fetchHtml(url: String): FetchOutcome {
        return try {
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                val body = response.body?.string().orEmpty()
                if (CloudflareCookieStore.isCloudflareChallenge(response.code, response.headers, body)) {
                    FetchOutcome.CloudflareRequired(finalUrl)
                } else if (!response.isSuccessful) {
                    FetchOutcome.Failure("HTTP ${response.code}")
                } else {
                    FetchOutcome.Success(Jsoup.parse(body, finalUrl), finalUrl)
                }
            }
        } catch (e: Exception) {
            FetchOutcome.Failure(e.localizedMessage ?: "Network error")
        }
    }

    private fun fetchTraktComments(
        title: String,
        imdbId: String?,
        episodeLabel: String,
        clientId: String
    ): List<AggregatedCommentEntity> = runCatching {
        val lookupId = imdbId ?: title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val (season, episode) = parseSeasonEpisode(episodeLabel)
        val endpoint = if (season != null && episode != null) {
            "https://api.trakt.tv/shows/$lookupId/seasons/$season/episodes/$episode/comments?limit=15"
        } else {
            "https://api.trakt.tv/shows/$lookupId/comments?limit=15"
        }
        val req = Request.Builder()
            .url(endpoint)
            .header("Content-Type", "application/json")
            .header("trakt-api-version", "2")
            .header("trakt-api-key", clientId)
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@use emptyList()
            val arr = JSONArray(res.body?.string().orEmpty())
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val comment = obj.optString("comment", "").trim()
                if (comment.length < 4) return@mapNotNull null
                val user = obj.optJSONObject("user")?.optString("username", "TraktUser") ?: "TraktUser"
                val createdAt = parseIsoTimestamp(obj.optString("created_at", ""))
                val spoiler = obj.optBoolean("spoiler", false)
                val id = obj.optLong("id", idx.toLong())
                val commentUrl = "https://trakt.tv/comments/$id"
                AggregatedCommentEntity(
                    id = hashId("trakt", commentUrl, user, comment),
                    mediaTitle = title,
                    episodeLabel = episodeLabel.ifBlank { "Genel" },
                    author = user,
                    content = comment,
                    sourceName = "Trakt.tv",
                    sourceDomain = "trakt.tv",
                    sourceGroup = SourceGroups.COMMUNITY,
                    commentUrl = commentUrl,
                    commentTimestamp = createdAt,
                    hasSpoiler = spoiler
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun foldTurkish(raw: String): String =
        raw.lowercase(Locale("tr", "TR"))
            .replace('ç', 'c')
            .replace('ğ', 'g')
            .replace('ı', 'i')
            .replace('ö', 'o')
            .replace('ş', 's')
            .replace('ü', 'u')
            .replace('î', 'i')
            .replace('â', 'a')
            .replace('û', 'u')

    private fun rootDomainOf(host: String): String {
        val clean = host.lowercase().removePrefix("www.").removePrefix("m.").trim()
        val parts = clean.split(".")
        return if (parts.size >= 2) "${parts[parts.size - 2]}.${parts.last()}" else clean
    }

    private fun findBestContentLink(
        doc: Document,
        targetId: String,
        allowedHost: String,
        titles: List<String>,
        episodeLabel: String
    ): String? {
        val titleTokenSets = titles
            .map { foldTurkish(it).split(Regex("[^a-z0-9]+")).filter { t -> t.length >= 2 } }
            .filter { it.isNotEmpty() }
        if (titleTokenSets.isEmpty()) return null

        val allowedRoot = rootDomainOf(allowedHost)
        val links = doc.select("a[href]")
        var bestUrl: String? = null
        var bestScore = 0

        for (el in links) {
            val href = el.absUrl("href")
            if (href.isBlank() || href.contains("#") || href.contains("javascript:")) continue
            if (href.contains("/arama") || href.contains("?s=") || href.contains("/kategori") || href.contains("/search?")) continue
            val linkHost = runCatching { java.net.URI(href).host.orEmpty() }.getOrDefault("")
            if (allowedRoot.isNotBlank() && linkHost.isNotBlank() && rootDomainOf(linkHost) != allowedRoot) {
                continue
            }
            val text = foldTurkish("${el.text()} ${el.attr("title")} $href")

            var bestVariantScore = 0
            var minRequired = Int.MAX_VALUE
            for (tokens in titleTokenSets) {
                var variantScore = 0
                tokens.forEach { token ->
                    if (text.contains(token)) variantScore += 3
                }
                if (variantScore > bestVariantScore) {
                    bestVariantScore = variantScore
                    minRequired = tokens.size * 2
                }
            }

            var score = bestVariantScore
            if (href.contains("/dizi/") || href.contains("/film/") || href.contains("/series/") ||
                href.contains("/izle") || href.contains("/title/tt") || href.contains("/shows/") ||
                href.contains("/movies/") || href.contains("/reviews") || href.contains("/filmler/") ||
                href.contains("/diziler/")
            ) {
                score += 2
            }
            if (targetId == "letterboxd" && href.contains("/film/")) score += 3
            if (targetId == "imdb" && href.contains("/title/tt")) score += 3
            if (episodeLabel.isNotBlank() && urlMatchesEpisode(text, episodeLabel)) {
                score += 4
            }
            if (score > bestScore && score >= minRequired) {
                bestScore = score
                bestUrl = href
            }
        }
        return bestUrl
    }

    private fun findEpisodeLink(doc: Document, episodeLabel: String): String? {
        val (s, e) = parseSeasonEpisode(episodeLabel)
        if (s == null || e == null) return null
        val patterns = listOf(
            "s%02de%02d".format(s, e),
            "${s}x%02d".format(e),
            "$s-sezon-$e-bolum",
            "sezon-$s-bolum-$e",
            "sezon-$s/bolum-$e",
            "$s.sezon $e.bolum",
            "$s. sezon $e. bolum"
        )
        for (el in doc.select("a[href]")) {
            val combined = foldTurkish("${el.absUrl("href")} ${el.text()} ${el.attr("title")}")
            if (patterns.any { combined.contains(it) }) {
                val abs = el.absUrl("href")
                if (abs.isNotBlank()) return abs
            }
        }
        return null
    }

    private fun urlMatchesEpisode(text: String, episodeLabel: String): Boolean {
        val (s, e) = parseSeasonEpisode(episodeLabel)
        if (s == null || e == null) return false
        val lower = foldTurkish(text)
        return lower.contains("s%02de%02d".format(s, e)) ||
            lower.contains("$s-sezon-$e-bolum") ||
            lower.contains("sezon-$s-bolum-$e") ||
            lower.contains("sezon-$s/bolum-$e")
    }

    private fun parseSeasonEpisode(label: String): Pair<Int?, Int?> {
        val match = Regex("(?i)s?(\\d{1,2})[ex.-]+(\\d{1,2})").find(label.trim())
            ?: Regex("(?i)(\\d{1,2})\\s*\\.?\\s*sezon\\s*(\\d{1,2})").find(label.trim())
        return if (match != null) {
            match.groupValues[1].toIntOrNull() to match.groupValues[2].toIntOrNull()
        } else {
            null to null
        }
    }

    private fun parseCommentsFromHtml(
        doc: Document,
        pageUrl: String,
        mediaTitle: String,
        episodeLabel: String,
        sourceName: String,
        sourceDomain: String,
        sourceGroup: String
    ): List<AggregatedCommentEntity> {
        val results = mutableListOf<AggregatedCommentEntity>()

        // 1. Structured JSON-LD + embedded SPA JSON review/comment extraction
        results.addAll(
            extractJsonLdReviews(
                doc = doc,
                pageUrl = pageUrl,
                mediaTitle = mediaTitle,
                episodeLabel = episodeLabel,
                sourceName = sourceName,
                sourceDomain = sourceDomain,
                sourceGroup = sourceGroup
            )
        )
        if (results.size < 4) {
            results.addAll(
                extractEmbeddedJsonReviews(
                    doc = doc,
                    pageUrl = pageUrl,
                    mediaTitle = mediaTitle,
                    episodeLabel = episodeLabel,
                    sourceName = sourceName,
                    sourceDomain = sourceDomain,
                    sourceGroup = sourceGroup
                )
            )
        }

        // 2. Targeted platform & CMS CSS selectors
        val selectors = listOf(
            // Letterboxd
            "li.film-detail",
            ".film-detail-content",
            // Ekşi Sözlük
            "#entry-item-list > li",
            // IMDb
            ".review-container",
            "article.user-review-item",
            // TMDB
            ".review_container .card",
            ".review_container .content",
            // Rotten Tomatoes & Metacritic
            ".audience-reviews__item",
            ".review-row",
            "review-card",
            ".c-siteReview",
            // Beyazperde, AlloCiné, Filmstarts & Sinemalar
            ".review-card",
            ".review-item",
            ".content-txt.review-card-content",
            ".yorum-satir",
            // Turkish streaming sites (WordPress / custom comment engines)
            "#comments .comment-list > li",
            "ol.commentlist > li",
            "#comments .comment",
            ".yorum-listesi .yorum-item",
            ".yorum-listesi li",
            ".yorumlar .yorum",
            ".comment-body",
            "[itemprop=review]",
            ".user-comment",
            "article.comment"
        )

        // Strip forms, comment submission boxes, cookie banners, navs, headers, footers before DOM scraping
        val cleanDoc = doc.clone()
        cleanDoc.select(
            "form, #respond, .comment-respond, .comment-form, .comment-notes, " +
                ".comment-form-cookies-consent, .logged-in-as, .must-log-in, .no-comments, " +
                ".comments-closed, .form-allowed-tags, nav, header, footer, aside, script, style, " +
                "noscript, .cookie-banner, .cookie-notice, .cookies-notice, .gdpr, " +
                "[class*=cookie], [id*=cookie], [class*=consent], [id*=consent], " +
                "[class*=captcha], [id*=captcha], .paywall, .privacy-notice"
        ).remove()

        val candidates = selectors.asSequence()
            .flatMap { cleanDoc.select(it).asSequence() }
            .distinct()
            .take(35)
            .toList()

        for (el in candidates) {
            val author = el.selectFirst(
                ".name, .entry-author, .display-name-link, .audience-reviews__name, " +
                    ".c-siteReviewHeader_username, .comment-author, .fn, .author, .username, " +
                    ".yorum-yazar, [itemprop=author], h3 a, strong"
            )?.text()?.trim().orEmpty().ifBlank { "Anonim" }

            val hasDomSpoilerFlag = el.hasClass("spoiler") ||
                el.selectFirst(
                    ".contains-spoilers, .spoiler-warning, .spoiler-alert, .spoiler-notice, " +
                        ".hidden-spoilers, .spoiler-content, .spoiler-text, [data-spoiler]"
                ) != null

            // Clone element and remove spoiler-gate warning prompts/buttons before reading the real review body
            val elClean = el.clone()
            elClean.select(
                ".contains-spoilers, .spoiler-warning, .spoiler-alert, .spoiler-notice, " +
                    ".spoiler-toggle, .spoiler-btn, .spoiler-header, .warning-spoilers, " +
                    "[class*=spoiler-warn], [class*=spoiler-alert], [class*=spoiler-notice]"
            ).remove()

            var rawText = elClean.selectFirst(
                ".hidden-spoilers, .spoiler-content, .spoiler-text, .spoiler-body, " +
                    ".body-text, .collapsible-text, .content, .teaser, .ipc-html-content-inner-div, " +
                    ".text.show-more__control, .audience-reviews__review, .review-text, .c-siteReview_quote, " +
                    ".review-card-content, .comment-content, .comment-text, .yorum-metin, " +
                    ".yorum-icerik, [itemprop=reviewBody], p"
            )?.text()?.trim().orEmpty()
                .ifBlank { elClean.ownText().trim() }

            // Letterboxd lazily loads spoiler/long review bodies via data-full-text-url
            if ((rawText.length < 25 || isSpoilerPlaceholderOnly(rawText)) &&
                sourceDomain.contains("letterboxd.com", ignoreCase = true)
            ) {
                val fullTextPath = el.selectFirst("[data-full-text-url]")?.attr("data-full-text-url").orEmpty()
                if (fullTextPath.isNotBlank()) {
                    val fullUrl = if (fullTextPath.startsWith("http")) fullTextPath else "https://letterboxd.com$fullTextPath"
                    val fetchedFull = fetchLetterboxdFullText(fullUrl)
                    if (fetchedFull.length >= 20) {
                        rawText = fetchedFull
                    }
                }
            }

            val text = stripSpoilerGatePrefixes(cleanCommentText(rawText))

            if (text.length < 15) continue
            if (isNoiseOrBoilerplateComment(text)) continue

            val timeText = el.selectFirst(
                "time, .entry-date, .review-date, .audience-reviews__duration, " +
                    ".comment-date, .yorum-tarih, .date, [itemprop=datePublished]"
            )?.let { it.attr("datetime").ifBlank { it.text() } }.orEmpty()

            val timestamp = parseFlexibleTimestamp(timeText)
            val spoiler = hasDomSpoilerFlag || text.contains("spoiler", ignoreCase = true)

            results.add(
                AggregatedCommentEntity(
                    id = hashId(sourceDomain, pageUrl, author, text),
                    mediaTitle = mediaTitle,
                    episodeLabel = episodeLabel.ifBlank { "Genel" },
                    author = author.take(40),
                    content = text.take(800),
                    sourceName = sourceName,
                    sourceDomain = sourceDomain,
                    sourceGroup = sourceGroup,
                    commentUrl = pageUrl,
                    commentTimestamp = timestamp,
                    hasSpoiler = spoiler
                )
            )
        }

        // 3. Broad heuristic fallback for custom Turkish themes (operating strictly on cleanDoc with forms/banners removed)
        if (results.isEmpty()) {
            val broadNodes = cleanDoc.select(
                ".comment-list p, ol.commentlist p, .yorum-listesi p, .yorumlar p, " +
                    "[class*=comment-body] p, [class*=comment-content] p, [class*=review-body] p, [class*=yorum-metin] p"
            ).take(20)
            for (p in broadNodes) {
                val text = cleanCommentText(p.text())
                if (text.length < 25) continue
                if (isNoiseOrBoilerplateComment(text)) continue
                results.add(
                    AggregatedCommentEntity(
                        id = hashId(sourceDomain, pageUrl, "İzleyici", text),
                        mediaTitle = mediaTitle,
                        episodeLabel = episodeLabel.ifBlank { "Genel" },
                        author = "İzleyici",
                        content = text.take(800),
                        sourceName = sourceName,
                        sourceDomain = sourceDomain,
                        sourceGroup = sourceGroup,
                        commentUrl = pageUrl,
                        commentTimestamp = System.currentTimeMillis(),
                        hasSpoiler = text.contains("spoiler", ignoreCase = true)
                    )
                )
            }
        }

        return deduplicateComments(results)
    }

    private fun extractEmbeddedJsonReviews(
        doc: Document,
        pageUrl: String,
        mediaTitle: String,
        episodeLabel: String,
        sourceName: String,
        sourceDomain: String,
        sourceGroup: String
    ): List<AggregatedCommentEntity> {
        val found = mutableListOf<AggregatedCommentEntity>()
        val scripts = doc.select("script#__NEXT_DATA__, script[type=application/json]").take(4)
        for (script in scripts) {
            val raw = script.data().trim()
            if (raw.length < 50 || raw.length > 650_000) continue
            runCatching {
                val root: Any = if (raw.startsWith("[")) JSONArray(raw) else JSONObject(raw)
                fun walk(node: Any?, depth: Int) {
                    if (found.size >= 12 || depth > 8 || node == null) return
                    when (node) {
                        is JSONArray -> {
                            for (i in 0 until minOf(node.length(), 25)) walk(node.opt(i), depth + 1)
                        }
                        is JSONObject -> {
                            val rawBody = node.optString("reviewBody", "")
                                .ifBlank { node.optString("quote", "") }
                                .ifBlank { node.optString("review", "") }
                                .ifBlank { node.optString("commentText", "") }
                            if (rawBody.length >= 25) {
                                val cleaned = cleanCommentText(Jsoup.parse(rawBody).text())
                                if (cleaned.length >= 25 && !isNoiseOrBoilerplateComment(cleaned)) {
                                    val author = node.optString("displayName", "")
                                        .ifBlank { node.optString("authorName", "") }
                                        .ifBlank { node.optString("criticName", "") }
                                        .ifBlank { node.optString("username", "") }
                                        .ifBlank { node.optJSONObject("user")?.optString("displayName").orEmpty() }
                                        .ifBlank { "İzleyici" }
                                    val dateStr = node.optString("creationDate", "")
                                        .ifBlank { node.optString("createdAt", "") }
                                        .ifBlank { node.optString("date", "") }
                                    found.add(
                                        AggregatedCommentEntity(
                                            id = hashId(sourceDomain, pageUrl, author, cleaned),
                                            mediaTitle = mediaTitle,
                                            episodeLabel = episodeLabel,
                                            author = author.take(40),
                                            content = cleaned.take(800),
                                            sourceName = sourceName,
                                            sourceDomain = sourceDomain,
                                            sourceGroup = sourceGroup,
                                            commentUrl = pageUrl,
                                            commentTimestamp = parseFlexibleTimestamp(dateStr),
                                            hasSpoiler = cleaned.contains("spoiler", ignoreCase = true) ||
                                                node.optBoolean("isSpoiler", false)
                                        )
                                    )
                                }
                            } else {
                                val keys = node.keys()
                                while (keys.hasNext() && found.size < 12) {
                                    walk(node.opt(keys.next()), depth + 1)
                                }
                            }
                        }
                    }
                }
                walk(root, 0)
            }
        }
        return found
    }

    private fun fetchLetterboxdFullText(url: String): String = runCatching {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@use ""
            val body = res.body?.string().orEmpty()
            if (body.isBlank()) return@use ""
            val parsed = Jsoup.parseBodyFragment(body)
            parsed.select(".contains-spoilers, .spoiler-warning").remove()
            cleanCommentText(parsed.text())
        }
    }.getOrDefault("")

    private fun stripSpoilerGatePrefixes(text: String): String {
        var result = text.trim()
        val prefixes = listOf(
            Regex("(?i)^this review may contain spoilers\\.?\\s*(i can handle the truth\\.?)?\\s*"),
            Regex("(?i)^warning:?\\s*spoilers?!?\\s*"),
            Regex("(?i)^contains spoilers\\.?\\s*"),
            Regex("(?i)^spoiler alert:?\\s*"),
            Regex("(?i)^bu (yorum|inceleme|eleştiri) spoiler içer(ebilir|mektedir|iyor)\\.?\\s*(gerçeği kaldırabilirim\\.?|görmek için tıklayın\\.?)?\\s*"),
            Regex("(?i)^dikkat:?\\s*spoiler içerir\\.?\\s*")
        )
        for (rx in prefixes) {
            result = result.replace(rx, "").trim()
        }
        return result
    }

    private fun cleanCommentText(raw: String): String {
        if (raw.isBlank()) return ""
        return raw
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            // Strip Reddit spoiler tags >!text!< while preserving the text
            .replace(Regex(">!([^!]+)!<"), "$1")
            // Convert markdown links [label](https://...) to label
            .replace(Regex("\\[([^\\]]+)]\\(https?://[^)]+\\)"), "$1")
            // Strip raw standalone URLs that add visual clutter
            .replace(Regex("https?://\\S+"), "")
            // Strip basic markdown emphasis markers
            .replace(Regex("[*_~`#]{1,3}"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun deduplicateComments(comments: List<AggregatedCommentEntity>): List<AggregatedCommentEntity> {
        val seenIds = HashSet<String>()
        val seenFingerprints = HashSet<String>()
        val unique = ArrayList<AggregatedCommentEntity>(comments.size)
        for (c in comments) {
            if (!seenIds.add(c.id)) continue
            val fingerprint = foldTurkish(c.content)
                .replace(Regex("[^a-z0-9]"), "")
                .take(65)
            if (fingerprint.length >= 20 && !seenFingerprints.add(fingerprint)) continue
            unique.add(c)
        }
        return unique
    }

    private fun extractJsonLdReviews(
        doc: Document,
        pageUrl: String,
        mediaTitle: String,
        episodeLabel: String,
        sourceName: String,
        sourceDomain: String,
        sourceGroup: String
    ): List<AggregatedCommentEntity> {
        val found = mutableListOf<AggregatedCommentEntity>()
        val scripts = doc.select("script[type=application/ld+json]")
        for (script in scripts) {
            runCatching {
                val raw = script.data().trim()
                if (raw.isBlank()) return@runCatching
                val root: Any = if (raw.startsWith("[")) JSONArray(raw) else JSONObject(raw)

                fun collectReviews(node: Any?) {
                    when (node) {
                        is JSONArray -> {
                            for (i in 0 until node.length()) collectReviews(node.opt(i))
                        }
                        is JSONObject -> {
                            val type = node.optString("@type", "")
                            if (type.equals("Review", ignoreCase = true) || type.equals("Comment", ignoreCase = true)) {
                                val body = node.optString("reviewBody", node.optString("text", "")).trim()
                                val cleanBody = Jsoup.parse(body).text().trim()
                                if (cleanBody.length >= 15 && !isNoiseOrBoilerplateComment(cleanBody)) {
                                    val authorNode = node.opt("author")
                                    val author = when (authorNode) {
                                        is JSONObject -> authorNode.optString("name", "Anonim")
                                        is String -> authorNode
                                        else -> "Anonim"
                                    }.ifBlank { "Anonim" }
                                    val dateStr = node.optString("datePublished", node.optString("dateCreated", ""))
                                    found.add(
                                        AggregatedCommentEntity(
                                            id = hashId(sourceDomain, pageUrl, author, body),
                                            mediaTitle = mediaTitle,
                                            episodeLabel = episodeLabel,
                                            author = author.take(40),
                                            content = Jsoup.parse(body).text().take(800),
                                            sourceName = sourceName,
                                            sourceDomain = sourceDomain,
                                            sourceGroup = sourceGroup,
                                            commentUrl = pageUrl,
                                            commentTimestamp = parseIsoTimestamp(dateStr),
                                            hasSpoiler = body.contains("spoiler", ignoreCase = true)
                                        )
                                    )
                                }
                            }
                            node.opt("review")?.let { collectReviews(it) }
                            node.opt("comment")?.let { collectReviews(it) }
                            node.opt("@graph")?.let { collectReviews(it) }
                        }
                    }
                }
                collectReviews(root)
            }
        }
        return found
    }

    private fun parseFlexibleTimestamp(raw: String): Long {
        val now = System.currentTimeMillis()
        val lower = raw.lowercase().trim()
        if (lower.isBlank()) return now

        val numMatch = Regex("(\\d+)").find(lower)?.groupValues?.get(1)?.toLongOrNull() ?: 1L
        when {
            lower.contains("az önce") || lower.contains("just now") || lower.contains("saniye") -> return now
            lower.contains("dakika") || lower.contains("minute") || lower.contains("min") ->
                return now - numMatch * 60_000L
            lower.contains("saat") || lower.contains("hour") ->
                return now - numMatch * 3_600_000L
            lower.contains("dün") || lower.contains("yesterday") ->
                return now - 86_400_000L
            lower.contains("gün") || lower.contains("day") ->
                return now - numMatch * 86_400_000L
            lower.contains("hafta") || lower.contains("week") ->
                return now - numMatch * 7 * 86_400_000L
            lower.contains("ay") || lower.contains("month") ->
                return now - numMatch * 30 * 86_400_000L
        }

        val iso = parseIsoTimestamp(raw)
        if (iso > 0L) return iso
        return now
    }

    private fun parseIsoTimestamp(raw: String): Long {
        if (raw.isBlank()) return System.currentTimeMillis()
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd",
            "dd.MM.yyyy HH:mm",
            "dd.MM.yyyy"
        )
        for (pattern in formats) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                sdf.parse(raw.trim())?.time
            }.getOrNull()?.let { return it }
        }
        return System.currentTimeMillis()
    }

    private fun hashId(domain: String, url: String, author: String, content: String): String {
        val raw = "$domain|$url|$author|${content.take(80)}"
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return bytes.take(12).joinToString("") { "%02x".format(it) }
    }

    companion object {
        private val NOISE_PHRASES = listOf(
            // Turkish WordPress / CMS comment form & privacy boilerplate
            "e-posta adresiniz yayınlanmayacak",
            "eposta adresiniz yayınlanmayacak",
            "gerekli alanlar * ile işaretlen",
            "daha sonraki yorumlarımda kullanılması için",
            "bu tarayıcıya kaydedilsin",
            "yorum yapabilmek için giriş",
            "yorum yazabilmek için giriş",
            "yorum yapmanız için",
            "bir cevap yazın",
            "cevabı iptal et",
            "yorumunuz denetim bekliyor",
            "yorumunuz onay bekliyor",
            "henüz yorum yapılmamış",
            "ilk yorumu siz yapın",
            "çerez politikası",
            "çerez tercih",
            "gizlilik politikası",
            "kvkk aydınlatma",
            "tüm hakları saklıdır",
            "oturum süreniz doldu",
            "giriş yapmanız gerekiyor",
            "üye olmanız gerekiyor",
            // English WordPress / CMS comment form & privacy boilerplate
            "your email address will not be published",
            "required fields are marked",
            "save my name, email, and website in this browser",
            "save my name, email",
            "you must be logged in to post a comment",
            "sign in to leave a comment",
            "log in to comment",
            "leave a reply",
            "cancel reply",
            "your comment is awaiting moderation",
            "be the first to comment",
            "no comments yet",
            "privacy policy",
            "cookie policy",
            "accept cookies",
            "we use cookies",
            "all rights reserved",
            "subscribe to our newsletter",
            // Anti-bot / access verification / technical errors
            "please wait while we verify your access",
            "verify your access",
            "verify you are human",
            "verifying you are human",
            "checking your browser",
            "just a moment...",
            "enable javascript and cookies",
            "javascript must be enabled",
            "cookies must be enabled",
            "access to this page has been denied",
            "pardon our interruption",
            "you have been blocked",
            "too many requests",
            "403 forbidden",
            "404 not found",
            "cloudflare ray id",
            "ddos protection by",
            "session has expired",
            "your session has expired",
            "please complete the security check",
            "are you a robot",
            "recaptcha",
            // Empty spoiler-gate placeholder banners scraped without actual review body
            "i can handle the truth",
            "gerçeği kaldırabilirim",
            "this review may contain spoilers",
            "spoiler görmek için tıklayın",
            "spoilers! click to view",
            "click to reveal spoiler"
        )

        fun isSpoilerPlaceholderOnly(rawText: String): Boolean {
            val clean = rawText.trim()
            if (clean.isEmpty()) return true
            val lower = clean.lowercase(Locale("tr", "TR"))
            if (!lower.contains("spoiler")) return false
            val stripped = lower
                .replace(Regex("(this|review|comment|entry|may|contain|contains|spoilers?|warning|alert|click|tap|here|to|view|show|read|reveal|handle|the|truth|can|bu|yorum|inceleme|eleştiri|içeriyor|içerir|içerebilir|içermektedir|dikkat|uyarı|görmek|okumak|açmak|için|tıklayın|tıkla|dokun|gerçeği|kaldırabilirim)"), " ")
                .replace(Regex("[^a-zçğıöşü0-9]"), "")
            return stripped.length < 18
        }

        fun isNoiseOrBoilerplateComment(rawText: String): Boolean {
            val clean = rawText.trim()
            if (clean.length < 10) return true
            if (isSpoilerPlaceholderOnly(clean)) return true
            val lower = clean.lowercase(Locale("tr", "TR"))
            if (NOISE_PHRASES.any { lower.contains(it) }) return true
            if ((lower.contains("yorum yap") || lower.contains("giriş yap") || lower.contains("kayıt ol")) && clean.length < 55) {
                return true
            }
            if ((lower.contains("cookie") || lower.contains("çerez")) &&
                (lower.contains("accept") || lower.contains("kabul") || lower.contains("tarayıcı") || lower.contains("browser"))
            ) {
                return true
            }
            if ((lower.contains("verify") || lower.contains("doğrula")) &&
                (lower.contains("access") || lower.contains("human") || lower.contains("browser") || lower.contains("erişim"))
            ) {
                return true
            }
            return false
        }
    }
}
