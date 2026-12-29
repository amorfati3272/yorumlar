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
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class CommentScraperEngine {
    private val client = CloudflareCookieStore.okHttpClient
    private val imdbIdCache = ConcurrentHashMap<String, String>()
    private val localizedTitleCache = ConcurrentHashMap<String, LocalizedTitlePair>()
    private val htmlParser = CommentHtmlParser(client)
    private val communityScrapers = CommunityCommentScrapers(client, ::fetchHtml, htmlParser)
    private val portalScrapers = PortalCommentScrapers(client, ::fetchHtml, htmlParser)

    suspend fun scanTargetsForMedia(
        title: String,
        episodeLabel: String,
        targets: List<ScrapingTargetEntity>,
        traktClientId: String = "",
        tmdbApiKey: String = "",
        imdbId: String? = null,
        onSourceCompleted: ((completed: Int, total: Int, foundSoFar: Int) -> Unit)? = null
    ): ScrapeBatchResult = withContext(Dispatchers.IO) {
        val enabledTargets = targets.filter { it.isEnabled }
        if (enabledTargets.isEmpty()) {
            return@withContext ScrapeBatchResult(emptyList(), emptyList(), 0, emptyList(), emptyList())
        }

        val normalizedTitleKey = title.trim().lowercase()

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

        val fastAdapterIds = setOf(
            "imdb", "reddit", "tmdb", "letterboxd", "trakt", "beyazperde",
            "rottentomatoes", "sinemalar", "eksisozluk", "metacritic"
        )
        val orderedTargets = enabledTargets.sortedByDescending { if (it.id in fastAdapterIds) 1 else 0 }
        val concurrencyGate = Semaphore(permits = 10)
        val completedCount = AtomicInteger(0)
        val foundCount = AtomicInteger(0)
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
                                tmdbApiKey = tmdbApiKey,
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
            comments = ScraperUtils.deduplicateComments(allComments),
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
                val parsed = htmlParser.parseCommentsFromHtml(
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
        return htmlParser.parseCommentsFromHtml(
            doc = doc,
            pageUrl = pageUrl,
            mediaTitle = mediaTitle.ifBlank { doc.title().take(60) },
            episodeLabel = episodeLabel.ifBlank { "Genel" },
            sourceName = sourceName,
            sourceDomain = sourceDomain,
            sourceGroup = sourceGroup
        )
    }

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

    private fun logDebug(message: String) {
        runCatching { android.util.Log.d("CommentScraper", message) }
    }

    private fun collectCommentsWithPagination(
        initialDoc: org.jsoup.nodes.Document,
        initialUrl: String,
        mediaTitle: String,
        episodeLabel: String,
        sourceName: String,
        sourceDomain: String,
        sourceGroup: String,
        maxAdditionalPages: Int = 3
    ): List<AggregatedCommentEntity> {
        val all = mutableListOf<AggregatedCommentEntity>()
        val firstPage = htmlParser.parseCommentsFromHtml(
            doc = initialDoc,
            pageUrl = initialUrl,
            mediaTitle = mediaTitle,
            episodeLabel = episodeLabel,
            sourceName = sourceName,
            sourceDomain = sourceDomain,
            sourceGroup = sourceGroup
        )
        all.addAll(firstPage)
        if (firstPage.isEmpty() || maxAdditionalPages <= 0) {
            return ScraperUtils.deduplicateComments(all)
        }

        val visitedUrls = hashSetOf(initialUrl.substringBefore("#"))
        var currentDoc = initialDoc
        var currentUrl = initialUrl
        repeat(maxAdditionalPages) {
            val nextUrl = CommentHtmlParser.findNextCommentsPageUrl(currentDoc, currentUrl, sourceDomain)
                ?: return@repeat
            if (!visitedUrls.add(nextUrl.substringBefore("#"))) return@repeat
            when (val nextFetch = fetchHtml(nextUrl)) {
                is FetchOutcome.Success -> {
                    val pageComments = htmlParser.parseCommentsFromHtml(
                        doc = nextFetch.document,
                        pageUrl = nextFetch.finalUrl,
                        mediaTitle = mediaTitle,
                        episodeLabel = episodeLabel,
                        sourceName = sourceName,
                        sourceDomain = sourceDomain,
                        sourceGroup = sourceGroup
                    )
                    if (pageComments.isEmpty()) return ScraperUtils.deduplicateComments(all)
                    all.addAll(pageComments)
                    currentDoc = nextFetch.document
                    currentUrl = nextFetch.finalUrl
                }
                else -> return ScraperUtils.deduplicateComments(all)
            }
        }
        return ScraperUtils.deduplicateComments(all)
    }

    private fun scrapeSingleTarget(
        target: ScrapingTargetEntity,
        displayTitle: String,
        localized: LocalizedTitlePair,
        episodeLabel: String,
        traktClientId: String,
        tmdbApiKey: String,
        imdbId: String?
    ): SingleTargetOutcome {
        val globalQuery = localized.originalTitle.ifBlank { displayTitle }
        val turkishQuery = localized.turkishTitle.ifBlank { displayTitle }
        val isTurkish = isTurkishSite(target)
        var adapterError: String? = null

        when (target.id) {
            "reddit" -> {
                val reddit = communityScrapers.fetchRedditComments(globalQuery, episodeLabel)
                return if (reddit.isNotEmpty()) {
                    SingleTargetOutcome(comments = reddit.map { it.copy(mediaTitle = displayTitle) })
                } else {
                    SingleTargetOutcome(error = "No matching threads")
                }
            }
            "myanimelist" -> {
                val mal = communityScrapers.fetchJikanMalReviews(globalQuery, episodeLabel)
                return if (mal.isNotEmpty()) {
                    SingleTargetOutcome(comments = mal.map { it.copy(mediaTitle = displayTitle) })
                } else {
                    SingleTargetOutcome(error = "No MAL reviews")
                }
            }
            "anilist" -> {
                val ani = communityScrapers.fetchAniListReviews(globalQuery, episodeLabel)
                return if (ani.isNotEmpty()) {
                    SingleTargetOutcome(comments = ani.map { it.copy(mediaTitle = displayTitle) })
                } else {
                    SingleTargetOutcome(error = "No AniList reviews")
                }
            }
            "trakt" -> {
                val traktComments = if (traktClientId.isNotBlank()) {
                    portalScrapers.fetchTraktComments(globalQuery, imdbId, episodeLabel, traktClientId)
                } else emptyList()
                if (traktComments.isNotEmpty()) {
                    return SingleTargetOutcome(comments = traktComments.map { it.copy(mediaTitle = displayTitle) })
                }
                val webTrakt = portalScrapers.fetchTraktWebComments(target, globalQuery, episodeLabel)
                if (webTrakt.comments.isNotEmpty() || webTrakt.cfTask != null) {
                    return webTrakt.copy(comments = webTrakt.comments.map { it.copy(mediaTitle = displayTitle) })
                }
                adapterError = webTrakt.error ?: if (traktClientId.isBlank()) "No Trakt API key / 0 web comments" else "0 Trakt comments"
            }
            "imdb" -> {
                if (!imdbId.isNullOrBlank()) {
                    val imdbOutcome = communityScrapers.fetchImdbReviews(target, displayTitle, episodeLabel, imdbId)
                    if (imdbOutcome.comments.isNotEmpty() || imdbOutcome.cfTask != null) {
                        return imdbOutcome
                    }
                    adapterError = imdbOutcome.error ?: "0 IMDb reviews"
                } else {
                    adapterError = "IMDb ID not found"
                }
            }
            "letterboxd" -> {
                val lbOutcome = portalScrapers.fetchLetterboxdReviews(target, globalQuery, episodeLabel)
                if (lbOutcome.comments.isNotEmpty() || lbOutcome.cfTask != null) {
                    return lbOutcome.copy(comments = lbOutcome.comments.map { it.copy(mediaTitle = displayTitle) })
                }
                adapterError = lbOutcome.error ?: "0 Letterboxd reviews"
            }
            "tmdb" -> {
                val apiTmdb = if (tmdbApiKey.isNotBlank()) {
                    portalScrapers.fetchTmdbApiReviews(globalQuery, imdbId, episodeLabel, tmdbApiKey)
                } else emptyList()
                if (apiTmdb.isNotEmpty()) {
                    return SingleTargetOutcome(comments = apiTmdb.map { it.copy(mediaTitle = displayTitle) })
                }
                val tmdbOutcome = portalScrapers.fetchTmdbWebReviews(target, globalQuery, episodeLabel)
                if (tmdbOutcome.comments.isNotEmpty()) {
                    return tmdbOutcome.copy(comments = tmdbOutcome.comments.map { it.copy(mediaTitle = displayTitle) })
                }
                adapterError = tmdbOutcome.error ?: "0 TMDB reviews"
            }
            "beyazperde" -> {
                val bpOutcome = portalScrapers.fetchBeyazperdeReviews(target, turkishQuery, globalQuery, displayTitle, episodeLabel)
                if (bpOutcome.comments.isNotEmpty() || bpOutcome.cfTask != null) {
                    return bpOutcome
                }
                adapterError = bpOutcome.error ?: "0 Beyazperde reviews"
            }
            "rottentomatoes" -> {
                val rtOutcome = portalScrapers.fetchRottenTomatoesReviews(target, globalQuery, displayTitle, episodeLabel)
                if (rtOutcome.comments.isNotEmpty() || rtOutcome.cfTask != null) {
                    return rtOutcome
                }
                adapterError = rtOutcome.error ?: "0 RottenTomatoes reviews"
            }
            "metacritic" -> {
                val mcOutcome = portalScrapers.fetchMetacriticReviews(target, globalQuery, displayTitle, episodeLabel)
                if (mcOutcome.comments.isNotEmpty() || mcOutcome.cfTask != null) {
                    return mcOutcome
                }
                adapterError = mcOutcome.error ?: "0 Metacritic reviews"
            }
            "eksisozluk" -> {
                val eksiOutcome = portalScrapers.fetchEksiSozlukEntries(target, turkishQuery, globalQuery, displayTitle, episodeLabel)
                if (eksiOutcome.comments.isNotEmpty() || eksiOutcome.cfTask != null) {
                    return eksiOutcome
                }
                adapterError = eksiOutcome.error ?: "0 Ekşi entries"
            }
            "sinemalar" -> {
                val sinOutcome = portalScrapers.fetchSinemalarReviews(target, turkishQuery, globalQuery, displayTitle, episodeLabel)
                if (sinOutcome.comments.isNotEmpty() || sinOutcome.cfTask != null) {
                    return sinOutcome
                }
                adapterError = sinOutcome.error ?: "0 Sinemalar reviews"
            }
        }

        val queriesToTry = if (isTurkish) {
            listOf(turkishQuery, globalQuery).map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
        } else {
            listOf(globalQuery, displayTitle).map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
        }
        val matchTitles = listOf(turkishQuery, globalQuery, displayTitle)
            .map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
        val slugsToTry = queriesToTry.map(ScraperUtils::slugify).filter { it.length >= 2 }.distinct()

        val domainsToTry = buildList {
            add(target.activeDomain)
            target.candidateDomainsCsv.split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() && it != target.activeDomain }
                .take(2)
                .forEach { add(it) }
        }

        val wpEditorialIds = setOf(
            "filmloverss", "kayiprihtim", "22dakika", "altyazi", "episodedergi",
            "indiewire", "variety", "hollywoodreporter", "decider", "denofgeek",
            "tvline", "flickeringmyth"
        )

        val fallbackSearchTemplates = listOf(
            target.searchPathTemplate,
            "/?s={query}",
            "/arama?q={query}",
            "/search?q={query}"
        ).filter { it.isNotBlank() }.distinct()

        var lastError: String? = adapterError
        var firstCfTask: CloudflareChallengeTask? = null
        var anyDomainResponded = false

        for (rawDomain in domainsToTry) {
            val cleanDomain = rawDomain.removePrefix("https://").removePrefix("http://").trimEnd('/')

            // Only probe WordPress REST API upfront for known WP editorial sites.
            // Streaming sites get probed only AFTER HTML confirms WordPress signals.
            if (target.id in wpEditorialIds) {
                for (q in queriesToTry) {
                    val wpComments = portalScrapers.fetchWordPressJsonComments(cleanDomain, target.name, target.sourceGroup, q, episodeLabel)
                    if (wpComments.isNotEmpty()) {
                        logDebug("${target.id}: WP-JSON hit ${wpComments.size} on $cleanDomain")
                        return SingleTargetOutcome(
                            comments = wpComments.map { it.copy(mediaTitle = displayTitle) },
                            resolvedDomain = cleanDomain
                        )
                    }
                }
            }

            var domainNetworkFailed = false
            var wpProbedForDomain = target.id in wpEditorialIds
            val testedUrls = HashSet<String>()

            // 1. Try search templates (starting with configured template, falling back on 404/405)
            outer@ for (queryText in queriesToTry) {
                val encodedQuery = URLEncoder.encode(queryText, "UTF-8")
                for (template in fallbackSearchTemplates.take(3)) {
                    val searchUrl = "https://$cleanDomain${template.replace("{query}", encodedQuery)}"
                    if (!testedUrls.add(searchUrl)) continue

                    when (val searchFetch = fetchHtml(searchUrl)) {
                        is FetchOutcome.CloudflareRequired -> {
                            logDebug("${target.id}: CF required at $searchUrl")
                            if (firstCfTask == null) {
                                firstCfTask = CloudflareChallengeTask(
                                    targetId = target.id,
                                    targetName = target.name,
                                    domain = cleanDomain,
                                    challengeUrl = searchUrl,
                                    sourceGroup = target.sourceGroup
                                )
                            }
                            break@outer
                        }
                        is FetchOutcome.Failure -> {
                            logDebug("${target.id}: Search failed $searchUrl -> ${searchFetch.reason}")
                            lastError = searchFetch.reason
                            if (searchFetch.reason.startsWith("HTTP 404") ||
                                searchFetch.reason.startsWith("HTTP 405") ||
                                searchFetch.reason.startsWith("HTTP 400")
                            ) {
                                // Wrong search path template on a live host — try alternate search path
                                anyDomainResponded = true
                                continue
                            } else {
                                // DNS / TLS / connection error on this domain — skip to next candidate domain
                                domainNetworkFailed = true
                                break@outer
                            }
                        }
                        is FetchOutcome.Success -> {
                            anyDomainResponded = true

                            if (!wpProbedForDomain && CommentHtmlParser.hasWordPressSignals(searchFetch.document)) {
                                wpProbedForDomain = true
                                val wpComments = portalScrapers.fetchWordPressJsonComments(cleanDomain, target.name, target.sourceGroup, queryText, episodeLabel)
                                if (wpComments.isNotEmpty()) {
                                    logDebug("${target.id}: detected WP-JSON hit ${wpComments.size} on $cleanDomain")
                                    return SingleTargetOutcome(
                                        comments = wpComments.map { it.copy(mediaTitle = displayTitle) },
                                        resolvedDomain = cleanDomain
                                    )
                                }
                            }

                            val matchedUrl = ScraperUtils.findBestContentLink(
                                doc = searchFetch.document,
                                targetId = target.id,
                                allowedHost = cleanDomain,
                                titles = matchTitles,
                                episodeLabel = episodeLabel
                            )
                            if (matchedUrl == null) {
                                logDebug("${target.id}: No matching content link on $searchUrl")
                                if (lastError == null) lastError = "No matching title"
                                continue
                            }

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
                                    is FetchOutcome.Failure -> {
                                        lastError = pageFetch.reason
                                        continue
                                    }
                                }
                            } else {
                                searchFetch
                            }

                            val finalPage = if (episodeLabel.isNotBlank() && !ScraperUtils.urlMatchesEpisode(targetPage.finalUrl, episodeLabel)) {
                                val epUrl = ScraperUtils.findEpisodeLink(targetPage.document, episodeLabel)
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
                            val comments = collectCommentsWithPagination(
                                initialDoc = finalPage.document,
                                initialUrl = finalPage.finalUrl,
                                mediaTitle = displayTitle,
                                episodeLabel = episodeLabel.ifBlank { "Genel" },
                                sourceName = target.name,
                                sourceDomain = finalHost,
                                sourceGroup = target.sourceGroup,
                                maxAdditionalPages = 3
                            )
                            if (comments.isNotEmpty()) {
                                logDebug("${target.id}: Parsed ${comments.size} comments from ${finalPage.finalUrl}")
                                return SingleTargetOutcome(comments = comments, resolvedDomain = finalHost)
                            }
                            logDebug("${target.id}: 0 comments parsed on ${finalPage.finalUrl}")
                            lastError = "0 comments on page"
                            break
                        }
                    }
                }
            }

            if (firstCfTask != null) break

            // 2. Direct-slug fallback for Turkish streaming sites (e.g. /dizi/dexter, /film/inception)
            if (!domainNetworkFailed && target.sourceGroup == SourceGroups.STREAMING) {
                val cats = target.categoriesCsv.lowercase()
                val directPaths = buildList {
                    for (slug in slugsToTry.take(2)) {
                        if (cats.contains("dizi") || cats.isBlank()) {
                            add("/dizi/$slug")
                            add("/diziler/$slug")
                            add("/series/$slug")
                        }
                        if (cats.contains("film") || cats.isBlank()) add("/film/$slug")
                        if (!cats.contains("dizi")) add("/dizi/$slug")
                    }
                }.distinct().take(4)

                for (path in directPaths) {
                    val directUrl = "https://$cleanDomain$path"
                    if (!testedUrls.add(directUrl)) continue
                    when (val directFetch = fetchHtml(directUrl)) {
                        is FetchOutcome.CloudflareRequired -> {
                            firstCfTask = CloudflareChallengeTask(
                                targetId = target.id,
                                targetName = target.name,
                                domain = cleanDomain,
                                challengeUrl = directUrl,
                                sourceGroup = target.sourceGroup
                            )
                            break
                        }
                        is FetchOutcome.Success -> {
                            anyDomainResponded = true
                            val finalPath = runCatching { java.net.URI(directFetch.finalUrl).path.orEmpty().trimEnd('/') }
                                .getOrDefault("")
                            if (finalPath.isBlank() || finalPath == "/") {
                                continue
                            }
                            val finalPage = if (episodeLabel.isNotBlank() && !ScraperUtils.urlMatchesEpisode(directFetch.finalUrl, episodeLabel)) {
                                val epUrl = ScraperUtils.findEpisodeLink(directFetch.document, episodeLabel)
                                if (epUrl != null && epUrl != directFetch.finalUrl) {
                                    (fetchHtml(epUrl) as? FetchOutcome.Success) ?: directFetch
                                } else directFetch
                            } else directFetch
                            val finalHost = runCatching { java.net.URI(finalPage.finalUrl).host ?: cleanDomain }
                                .getOrDefault(cleanDomain)
                            val comments = collectCommentsWithPagination(
                                initialDoc = finalPage.document,
                                initialUrl = finalPage.finalUrl,
                                mediaTitle = displayTitle,
                                episodeLabel = episodeLabel.ifBlank { "Genel" },
                                sourceName = target.name,
                                sourceDomain = finalHost,
                                sourceGroup = target.sourceGroup,
                                maxAdditionalPages = 3
                            )
                            if (comments.isNotEmpty()) {
                                logDebug("${target.id}: Direct-slug hit ${comments.size} on ${finalPage.finalUrl}")
                                return SingleTargetOutcome(comments = comments, resolvedDomain = finalHost)
                            }
                            lastError = "0 comments on $path"
                        }
                        is FetchOutcome.Failure -> continue
                    }
                }
            }

            if (firstCfTask != null) break
        }

        return if (firstCfTask != null) {
            SingleTargetOutcome(cfTask = firstCfTask)
        } else {
            val errorMsg = lastError ?: if (anyDomainResponded) "0 comments found" else "Unreachable"
            SingleTargetOutcome(error = errorMsg)
        }
    }

    private fun fetchHtml(url: String): FetchOutcome {
        return try {
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                val body = response.body?.string().orEmpty()
                if (CloudflareCookieStore.isSeizedOrErrorPage(finalUrl, body)) {
                    FetchOutcome.Failure("Blocked/Seized")
                } else if (CloudflareCookieStore.isCloudflareChallenge(response.code, response.headers, body)) {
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

    private fun resolveLocalizedTitles(inputTitle: String, imdbId: String?): LocalizedTitlePair {
        val cleanInput = inputTitle.trim()
        if (cleanInput.isBlank()) return LocalizedTitlePair(cleanInput, cleanInput)

        var trTitle: String? = null
        var enTitle: String? = null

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

    companion object {
        fun isSpoilerPlaceholderOnly(rawText: String): Boolean =
            CommentHtmlParser.isSpoilerPlaceholderOnly(rawText)

        fun isNoiseOrBoilerplateComment(rawText: String): Boolean =
            CommentHtmlParser.isNoiseOrBoilerplateComment(rawText)
    }
}
