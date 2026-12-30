package com.example.data.network

import com.example.data.cloud.SiteSchemaIds
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.ScrapingTargetEntity
import com.example.data.local.SourceGroups
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URLEncoder

internal class PortalCommentScrapers(
    private val client: OkHttpClient,
    private val fetchHtml: suspend (String) -> FetchOutcome,
    private val htmlParser: CommentHtmlParser
) {
    suspend fun fetchLetterboxdReviews(
        target: ScrapingTargetEntity,
        title: String,
        episodeLabel: String
    ): SingleTargetOutcome {
        val slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val directUrls = listOf(
            "https://letterboxd.com/film/$slug/reviews/by/activity/",
            "https://letterboxd.com/film/$slug/reviews/"
        )
        var cfTask: CloudflareChallengeTask? = null
        for (url in directUrls) {
            when (val fetch = fetchHtml(url)) {
                is FetchOutcome.CloudflareRequired -> {
                    if (cfTask == null) {
                        cfTask = CloudflareChallengeTask(
                            targetId = target.id,
                            targetName = target.name,
                            domain = target.activeDomain,
                            challengeUrl = url,
                            sourceGroup = target.sourceGroup
                        )
                    }
                }
                is FetchOutcome.Success -> {
                    val parsed = htmlParser.parseCommentsFromHtml(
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

        // Search fallback for year-disambiguated slugs (e.g. dune-2021, the-batman-2022)
        if (cfTask == null) {
            val encoded = URLEncoder.encode(title.trim(), "UTF-8")
            val searchUrl = "https://letterboxd.com/search/films/$encoded/"
            when (val searchFetch = fetchHtml(searchUrl)) {
                is FetchOutcome.CloudflareRequired -> {
                    cfTask = CloudflareChallengeTask(
                        targetId = target.id,
                        targetName = target.name,
                        domain = target.activeDomain,
                        challengeUrl = searchUrl,
                        sourceGroup = target.sourceGroup
                    )
                }
                is FetchOutcome.Success -> {
                    val filmPath = searchFetch.document
                        .select("div[data-target-link^=/film/], span.film-title-wrapper a[href^=/film/], a[href^=/film/]")
                        .firstOrNull()
                        ?.let { el -> el.attr("data-target-link").ifBlank { el.attr("href") } }
                        .orEmpty()
                    if (filmPath.startsWith("/film/")) {
                        val reviewUrl = "https://letterboxd.com${filmPath.trimEnd('/')}/reviews/by/activity/"
                        val revFetch = fetchHtml(reviewUrl)
                        if (revFetch is FetchOutcome.Success) {
                            val parsed = htmlParser.parseCommentsFromHtml(
                                doc = revFetch.document,
                                pageUrl = revFetch.finalUrl,
                                mediaTitle = title,
                                episodeLabel = episodeLabel.ifBlank { "Film" },
                                sourceName = target.name,
                                sourceDomain = "letterboxd.com",
                                sourceGroup = target.sourceGroup
                            )
                            if (parsed.isNotEmpty()) return SingleTargetOutcome(comments = parsed)
                        }
                    }
                }
                is FetchOutcome.Failure -> Unit
            }
        }
        return SingleTargetOutcome(cfTask = cfTask)
    }

    fun fetchTmdbApiReviews(
        title: String,
        imdbId: String?,
        episodeLabel: String,
        tmdbApiKey: String
    ): List<AggregatedCommentEntity> = runCatching {
        val cleanKey = tmdbApiKey.trim()
        if (cleanKey.isBlank()) return@runCatching emptyList()
        val isBearer = cleanKey.length > 45 || cleanKey.startsWith("eyJ")

        fun buildReq(url: String): Request {
            val finalUrl = if (isBearer) url else {
                val sep = if (url.contains("?")) "&" else "?"
                "$url${sep}api_key=${URLEncoder.encode(cleanKey, "UTF-8")}"
            }
            val builder = Request.Builder().url(finalUrl).header("Accept", "application/json")
            if (isBearer) builder.header("Authorization", "Bearer $cleanKey")
            return builder.build()
        }

        // Resolve TMDB (mediaType, tmdbId) via IMDb ID or search
        var resolved: Pair<String, Int>? = null
        if (!imdbId.isNullOrBlank() && imdbId.startsWith("tt")) {
            val findUrl = "https://api.themoviedb.org/3/find/$imdbId?external_source=imdb_id"
            client.newCall(buildReq(findUrl)).execute().use { res ->
                if (res.isSuccessful) {
                    val root = JSONObject(res.body?.string().orEmpty())
                    val tvFirst = root.optJSONArray("tv_results")?.optJSONObject(0)
                    val movieFirst = root.optJSONArray("movie_results")?.optJSONObject(0)
                    resolved = when {
                        tvFirst != null -> "tv" to tvFirst.optInt("id", 0)
                        movieFirst != null -> "movie" to movieFirst.optInt("id", 0)
                        else -> null
                    }?.takeIf { it.second > 0 }
                }
            }
        }

        if (resolved == null) {
            val encoded = URLEncoder.encode(title.trim(), "UTF-8")
            val searchUrl = "https://api.themoviedb.org/3/search/multi?query=$encoded"
            client.newCall(buildReq(searchUrl)).execute().use { res ->
                if (res.isSuccessful) {
                    val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("results")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            val type = item.optString("media_type", "")
                            val id = item.optInt("id", 0)
                            if ((type == "tv" || type == "movie") && id > 0) {
                                resolved = type to id
                                break
                            }
                        }
                    }
                }
            }
        }

        val (mediaType, tmdbId) = resolved ?: return@runCatching emptyList()
        val collected = mutableListOf<AggregatedCommentEntity>()
        for (lang in listOf("tr-TR", "en-US")) {
            val revUrl = "https://api.themoviedb.org/3/$mediaType/$tmdbId/reviews?language=$lang&page=1"
            runCatching {
                client.newCall(buildReq(revUrl)).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("results") ?: return@use
                    for (i in 0 until minOf(arr.length(), 10)) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val rawContent = obj.optString("content", "").trim()
                        val clean = CommentHtmlParser.cleanCommentText(Jsoup.parse(rawContent).text())
                        if (clean.length < 18 || CommentHtmlParser.isNoiseOrBoilerplateComment(clean)) continue
                        val author = obj.optString("author", "")
                            .ifBlank { obj.optJSONObject("author_details")?.optString("username").orEmpty() }
                            .ifBlank { "TMDBUser" }
                        val authorDetails = obj.optJSONObject("author_details")
                        val authorRating = authorDetails?.optDouble("rating", Double.NaN)
                            ?.takeIf { !it.isNaN() && it in 0.5..10.0 }
                        val username = authorDetails?.optString("username").orEmpty()
                        val createdRaw = obj.optString("created_at", "")
                        val created = ScraperUtils.parseIsoTimestamp(createdRaw)
                        val url = obj.optString("url", "https://www.themoviedb.org/$mediaType/$tmdbId/reviews")
                        val extras = SiteSchemaIds.encodeMetaJson(
                            buildMap {
                                put("lang", lang.substringBefore("-"))
                                if (username.isNotBlank()) put("username", username)
                                if (authorRating != null) put("authorRating", authorRating.toString())
                            }
                        )
                        collected.add(
                            AggregatedCommentEntity(
                                id = ScraperUtils.hashId("themoviedb.org", url, author, clean),
                                mediaTitle = title,
                                episodeLabel = episodeLabel.ifBlank { "Genel" },
                                author = author.take(40),
                                content = clean.take(800),
                                sourceName = "TMDB Community",
                                sourceDomain = "themoviedb.org",
                                sourceGroup = SourceGroups.COMMUNITY,
                                commentUrl = url,
                                commentTimestamp = created,
                                hasSpoiler = rawContent.contains("spoiler", ignoreCase = true),
                                siteId = "tmdb",
                                rawDateText = createdRaw.take(60),
                                userRating = authorRating,
                                siteMetaJson = extras
                            )
                        )
                    }
                }
            }
            if (collected.size >= 10) break
        }
        ScraperUtils.deduplicateComments(collected)
    }.getOrDefault(emptyList())

    suspend fun fetchTmdbWebReviews(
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
                .firstOrNull()?.absUrl("href")
                ?: ScraperUtils.findBestContentLink(
                    doc = searchFetch.document,
                    targetId = target.id,
                    allowedHost = "themoviedb.org",
                    titles = listOf(title),
                    episodeLabel = episodeLabel
                )
                ?: continue
            val baseReviewUrl = "${link.substringBefore("?").trimEnd('/')}/reviews"
            for (reviewsUrl in listOf(baseReviewUrl, "$baseReviewUrl?language=en-US", "$baseReviewUrl?language=tr-TR")) {
                val revFetch = fetchHtml(reviewsUrl)
                if (revFetch !is FetchOutcome.Success) continue
                val parsed = htmlParser.parseCommentsFromHtml(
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
        }
        return SingleTargetOutcome()
    }

    fun fetchTraktComments(
        title: String,
        imdbId: String?,
        episodeLabel: String,
        clientId: String
    ): List<AggregatedCommentEntity> = runCatching {
        val lookupId = imdbId ?: title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val (season, episode) = ScraperUtils.parseSeasonEpisode(episodeLabel)
        val endpoints = buildList {
            if (season != null && episode != null) {
                add("https://api.trakt.tv/shows/$lookupId/seasons/$season/episodes/$episode/comments?limit=15")
            }
            add("https://api.trakt.tv/shows/$lookupId/comments?limit=15")
            add("https://api.trakt.tv/movies/$lookupId/comments?limit=15")
        }
        for (endpoint in endpoints) {
            val req = Request.Builder()
                .url(endpoint)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("trakt-api-version", "2")
                .header("trakt-api-key", clientId)
                .build()
            val items = runCatching {
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use emptyList()
                    val arr = JSONArray(res.body?.string().orEmpty())
                    (0 until arr.length()).mapNotNull { idx ->
                        val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                        val comment = CommentHtmlParser.cleanCommentText(obj.optString("comment", ""))
                        if (comment.length < 12 || CommentHtmlParser.isNoiseOrBoilerplateComment(comment)) return@mapNotNull null
                        val userObj = obj.optJSONObject("user")
                        val user = userObj?.optString("username", "TraktUser") ?: "TraktUser"
                        val isVip = userObj?.optBoolean("vip", false) == true
                        val createdRaw = obj.optString("created_at", "")
                        val createdAt = ScraperUtils.parseIsoTimestamp(createdRaw)
                        val spoiler = obj.optBoolean("spoiler", false)
                        val likes = obj.optLong("likes", 0L).coerceAtLeast(0L)
                        val replies = obj.optLong("replies", 0L).coerceAtLeast(0L)
                        val userRating = obj.optDouble("user_rating", Double.NaN)
                            .takeIf { !it.isNaN() && it in 1.0..10.0 }
                        val isReview = obj.optBoolean("review", false)
                        val id = obj.optLong("id", idx.toLong())
                        val commentUrl = "https://trakt.tv/comments/$id"
                        val extras = SiteSchemaIds.encodeMetaJson(
                            buildMap {
                                put("username", user)
                                if (likes > 0L) put("likes", likes.toString())
                                if (replies > 0L) put("replies", replies.toString())
                                if (userRating != null) put("userRating", userRating.toString())
                                if (isReview) put("review", "true")
                                if (isVip) put("isVip", "true")
                            }
                        )
                        AggregatedCommentEntity(
                            id = ScraperUtils.hashId("trakt", commentUrl, user, comment),
                            mediaTitle = title,
                            episodeLabel = episodeLabel.ifBlank { "Genel" },
                            author = user.take(40),
                            content = comment.take(800),
                            sourceName = "Trakt.tv",
                            sourceDomain = "trakt.tv",
                            sourceGroup = SourceGroups.COMMUNITY,
                            commentUrl = commentUrl,
                            commentTimestamp = createdAt,
                            hasSpoiler = spoiler,
                            siteId = "trakt",
                            rawDateText = createdRaw.take(60),
                            likesCount = likes,
                            repliesCount = replies,
                            userRating = userRating,
                            siteMetaJson = extras
                        )
                    }
                }
            }.getOrDefault(emptyList())
            if (items.isNotEmpty()) return@runCatching items
        }
        emptyList()
    }.getOrDefault(emptyList())

    suspend fun fetchTraktWebComments(
        target: ScrapingTargetEntity,
        title: String,
        episodeLabel: String
    ): SingleTargetOutcome {
        val slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val (s, e) = ScraperUtils.parseSeasonEpisode(episodeLabel)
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
                    val parsed = htmlParser.parseCommentsFromHtml(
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

    suspend fun fetchBeyazperdeReviews(
        target: ScrapingTargetEntity,
        turkishQuery: String,
        originalQuery: String,
        displayTitle: String,
        episodeLabel: String
    ): SingleTargetOutcome {
        val queries = listOf(turkishQuery, originalQuery).filter { it.isNotBlank() }.distinctBy { it.lowercase() }
        for (q in queries) {
            val encoded = URLEncoder.encode(q, "UTF-8")
            val searchUrls = listOf(
                "https://www.beyazperde.com/ara/?q=$encoded",
                "https://www.beyazperde.com/ara/film/?q=$encoded",
                "https://www.beyazperde.com/ara/dizi/?q=$encoded"
            )
            var detailBase: String? = null
            for (searchUrl in searchUrls) {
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
                        val candidate = searchFetch.document
                            .select("a.meta-title-link[href*=/filmler/film-], a.meta-title-link[href*=/diziler/dizi-], a[href*=/filmler/film-], a[href*=/diziler/dizi-]")
                            .firstOrNull()?.absUrl("href")
                            ?: ScraperUtils.findBestContentLink(
                                doc = searchFetch.document,
                                targetId = target.id,
                                allowedHost = "beyazperde.com",
                                titles = listOf(turkishQuery, originalQuery, displayTitle),
                                episodeLabel = episodeLabel
                            )
                        if (!candidate.isNullOrBlank()) {
                            detailBase = candidate.substringBefore("?").trimEnd('/')
                            break
                        }
                    }
                    is FetchOutcome.Failure -> continue
                }
            }
            val cleanBase = detailBase ?: continue
            val reviewPaths = listOf(
                "$cleanBase/elestiriler-izleyici/",
                "$cleanBase/kullanici-elestirileri/",
                "$cleanBase/elestiriler-basin/"
            )
            for (reviewsUrl in reviewPaths) {
                val revFetch = fetchHtml(reviewsUrl)
                if (revFetch is FetchOutcome.Success) {
                    val parsed = htmlParser.parseCommentsFromHtml(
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
        }
        return SingleTargetOutcome()
    }

    suspend fun fetchRottenTomatoesReviews(
        target: ScrapingTargetEntity,
        originalQuery: String,
        displayTitle: String,
        episodeLabel: String
    ): SingleTargetOutcome {
        val slug = originalQuery.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
        if (slug.isBlank()) return SingleTargetOutcome()
        val (season, _) = ScraperUtils.parseSeasonEpisode(episodeLabel)
        val urls = buildList {
            if (season != null) {
                add("https://www.rottentomatoes.com/tv/$slug/s%02d/reviews?type=user".format(season))
            }
            add("https://www.rottentomatoes.com/m/$slug/reviews?type=user")
            add("https://www.rottentomatoes.com/tv/$slug/reviews?type=user")
            add("https://www.rottentomatoes.com/tv/$slug/s01/reviews?type=user")
            add("https://www.rottentomatoes.com/m/$slug/reviews")
            add("https://www.rottentomatoes.com/tv/$slug/reviews")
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
                    val parsed = htmlParser.parseCommentsFromHtml(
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

        // Search fallback when direct slug fails (year suffixes or alternate titles)
        val encoded = URLEncoder.encode(originalQuery.trim(), "UTF-8")
        val searchFetch = fetchHtml("https://www.rottentomatoes.com/search?search=$encoded")
        if (searchFetch is FetchOutcome.Success) {
            val foundLink = searchFetch.document
                .select("search-page-media-row a[href*=/m/], search-page-media-row a[href*=/tv/], a[data-qa=info-name]")
                .firstOrNull()?.absUrl("href")
                ?.substringBefore("?")?.trimEnd('/')
            if (!foundLink.isNullOrBlank()) {
                for (suffix in listOf("/reviews?type=user", "/reviews")) {
                    val revFetch = fetchHtml("$foundLink$suffix")
                    if (revFetch is FetchOutcome.Success) {
                        val parsed = htmlParser.parseCommentsFromHtml(
                            doc = revFetch.document,
                            pageUrl = revFetch.finalUrl,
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
                }
            }
        }
        return SingleTargetOutcome()
    }

    suspend fun fetchMetacriticReviews(
        target: ScrapingTargetEntity,
        originalQuery: String,
        displayTitle: String,
        episodeLabel: String
    ): SingleTargetOutcome {
        val slug = originalQuery.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        if (slug.isBlank()) return SingleTargetOutcome()
        val urls = listOf(
            "https://www.metacritic.com/tv/$slug/user-reviews/",
            "https://www.metacritic.com/movie/$slug/user-reviews/",
            "https://www.metacritic.com/tv/$slug/critic-reviews/",
            "https://www.metacritic.com/movie/$slug/critic-reviews/"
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
                    val parsed = htmlParser.parseCommentsFromHtml(
                        doc = fetch.document,
                        pageUrl = fetch.finalUrl,
                        mediaTitle = displayTitle,
                        episodeLabel = episodeLabel.ifBlank { "Genel" },
                        sourceName = target.name,
                        sourceDomain = "metacritic.com",
                        sourceGroup = target.sourceGroup
                    )
                    if (parsed.isNotEmpty()) {
                        return SingleTargetOutcome(comments = parsed, resolvedDomain = "www.metacritic.com")
                    }
                }
                is FetchOutcome.Failure -> continue
            }
        }
        return SingleTargetOutcome()
    }

    suspend fun fetchEksiSozlukEntries(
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
                        val body = CommentHtmlParser.cleanCommentText(li.selectFirst(".content")?.text().orEmpty())
                        if (body.length < 20 || CommentHtmlParser.isNoiseOrBoilerplateComment(body)) return@mapNotNull null
                        val author = li.attr("data-author")
                            .ifBlank { li.selectFirst(".entry-author")?.text().orEmpty() }
                            .ifBlank { "ekşi yazarı" }
                        val dateText = li.selectFirst(".entry-date")?.text().orEmpty()
                        val entryLink = li.selectFirst(".entry-date")?.absUrl("href").orEmpty().ifBlank { fetch.finalUrl }
                        val entryId = li.attr("data-id").trim()
                        val favCount = li.attr("data-favorite-count").trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                        val extras = SiteSchemaIds.encodeMetaJson(
                            buildMap {
                                if (entryId.isNotBlank()) put("entryId", entryId)
                                if (favCount > 0L) put("favoriteCount", favCount.toString())
                                put("lang", "tr")
                            }
                        )
                        AggregatedCommentEntity(
                            id = ScraperUtils.hashId("eksisozluk.com", entryLink, author, body),
                            mediaTitle = displayTitle,
                            episodeLabel = episodeLabel.ifBlank { "Genel" },
                            author = author.take(40),
                            content = body.take(800),
                            sourceName = target.name,
                            sourceDomain = "eksisozluk.com",
                            sourceGroup = target.sourceGroup,
                            commentUrl = entryLink,
                            commentTimestamp = ScraperUtils.parseFlexibleTimestamp(dateText),
                            hasSpoiler = body.contains("spoiler", ignoreCase = true),
                            siteId = "eksisozluk",
                            rawDateText = dateText.take(60),
                            likesCount = favCount,
                            siteMetaJson = extras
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

    suspend fun fetchSinemalarReviews(
        target: ScrapingTargetEntity,
        turkishQuery: String,
        originalQuery: String,
        displayTitle: String,
        episodeLabel: String
    ): SingleTargetOutcome {
        val queries = listOf(turkishQuery, originalQuery).filter { it.isNotBlank() }.distinctBy { it.lowercase() }
        for (q in queries) {
            val encoded = URLEncoder.encode(q.trim(), "UTF-8")
            val searchUrls = listOf(
                "https://www.sinemalar.com/ara?q=$encoded",
                "https://www.sinemalar.com/bul?q=$encoded"
            )
            for (searchUrl in searchUrls) {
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
                        val detailLink = ScraperUtils.findBestContentLink(
                            doc = searchFetch.document,
                            targetId = target.id,
                            allowedHost = "sinemalar.com",
                            titles = listOf(turkishQuery, originalQuery, displayTitle),
                            episodeLabel = episodeLabel
                        ) ?: continue
                        val cleanDetail = detailLink.substringBefore("?").trimEnd('/')
                        for (candidateUrl in listOf("$cleanDetail/yorumlar", detailLink)) {
                            val detailFetch = fetchHtml(candidateUrl)
                            if (detailFetch is FetchOutcome.Success) {
                                val parsed = htmlParser.parseCommentsFromHtml(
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
                    }
                    is FetchOutcome.Failure -> continue
                }
            }
        }
        return SingleTargetOutcome()
    }

    fun fetchWordPressCommentsByPostId(
        cleanDomain: String,
        postId: Int,
        postLink: String,
        sourceName: String,
        sourceGroup: String,
        mediaTitle: String,
        episodeLabel: String
    ): List<AggregatedCommentEntity> = runCatching {
        if (postId <= 0) return@runCatching emptyList()
        val commentsReq = Request.Builder()
            .url("https://$cleanDomain/wp-json/wp/v2/comments?post=$postId&per_page=25")
            .header("Accept", "application/json")
            .build()
        client.newCall(commentsReq).execute().use { res ->
            if (!res.isSuccessful) return@use emptyList()
            val body = res.body?.string().orEmpty()
            if (!body.trimStart().startsWith("[")) return@use emptyList()
            val arr = JSONArray(body)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val rawContent = obj.optJSONObject("content")?.optString("rendered").orEmpty()
                val cleanText = CommentHtmlParser.cleanCommentText(Jsoup.parse(rawContent).text())
                if (cleanText.length < 12 || CommentHtmlParser.isNoiseOrBoilerplateComment(cleanText)) return@mapNotNull null
                val author = obj.optString("author_name", "Anonim").ifBlank { "Anonim" }
                val dateRaw = obj.optString("date_gmt", obj.optString("date", ""))
                val date = ScraperUtils.parseIsoTimestamp(dateRaw)
                val link = obj.optString("link", postLink)
                val wpId = obj.optLong("id", 0L)
                val wpParent = obj.optLong("parent", 0L)
                val authorUrl = obj.optString("author_url", "")
                val extras = SiteSchemaIds.encodeMetaJson(
                    buildMap {
                        if (wpId > 0L) put("commentId", wpId.toString())
                        if (wpParent > 0L) put("parentId", wpParent.toString())
                        if (authorUrl.isNotBlank()) put("authorUrl", authorUrl.take(200))
                    }
                )
                AggregatedCommentEntity(
                    id = ScraperUtils.hashId(cleanDomain, link, author, cleanText),
                    mediaTitle = mediaTitle,
                    episodeLabel = episodeLabel.ifBlank { "Genel" },
                    author = author.take(40),
                    content = cleanText.take(800),
                    sourceName = sourceName,
                    sourceDomain = cleanDomain,
                    sourceGroup = sourceGroup,
                    commentUrl = link,
                    commentTimestamp = date,
                    hasSpoiler = cleanText.contains("spoiler", ignoreCase = true),
                    siteId = SiteSchemaIds.normalizeSiteId("", cleanDomain, sourceName),
                    rawDateText = dateRaw.take(60),
                    siteMetaJson = extras
                )
            }
        }
    }.getOrDefault(emptyList())

    fun fetchWordPressJsonComments(
        cleanDomain: String,
        sourceName: String,
        sourceGroup: String,
        title: String,
        episodeLabel: String
    ): List<AggregatedCommentEntity> = runCatching {
        val encoded = URLEncoder.encode(title.trim(), "UTF-8")
        val queryTokens = ScraperUtils.foldTurkish(title).split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }
        val postTypes = listOf("posts", "diziler", "filmler", "series", "movies")
        var postMatch: Pair<Int, String>? = null

        for (postType in postTypes) {
            val postsReq = Request.Builder()
                .url("https://$cleanDomain/wp-json/wp/v2/$postType?search=$encoded&per_page=4")
                .header("Accept", "application/json")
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
                        val postTitle = ScraperUtils.foldTurkish(Jsoup.parse(postTitleRaw).text())
                        val link = post.optString("link", "https://$cleanDomain")
                        val matchesTitle = queryTokens.isEmpty() ||
                            queryTokens.count { postTitle.contains(it) || ScraperUtils.foldTurkish(link).contains(it) } >=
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
        fetchWordPressCommentsByPostId(
            cleanDomain = cleanDomain,
            postId = postId,
            postLink = postLink,
            sourceName = sourceName,
            sourceGroup = sourceGroup,
            mediaTitle = title,
            episodeLabel = episodeLabel
        )
    }.getOrDefault(emptyList())
}
