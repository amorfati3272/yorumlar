package com.example.data.network

import com.example.data.cloud.SiteSchemaIds
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.ScrapingTargetEntity
import com.example.data.local.SourceGroups
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URLEncoder

internal class CommunityCommentScrapers(
    private val client: OkHttpClient,
    private val fetchHtml: suspend (String) -> FetchOutcome,
    private val htmlParser: CommentHtmlParser
) {
    fun fetchRedditComments(title: String, episodeLabel: String): List<AggregatedCommentEntity> {
        val redditUa = "android:com.aistudio.yorumlar:v1.2 (by /u/yorumlar_reader)"
        val cleanTitle = title.trim()
        val normalizedTitle = cleanTitle.replace(Regex("[:/\\-]+"), " ").replace(Regex("\\s+"), " ").trim()
        val cleanEp = episodeLabel.trim()
        val searchQueries = buildList {
            if (cleanEp.isNotBlank()) {
                add("$cleanTitle $cleanEp")
                if (normalizedTitle != cleanTitle) add("$normalizedTitle $cleanEp")
                val (s, e) = ScraperUtils.parseSeasonEpisode(cleanEp)
                if (s != null && e != null) {
                    add("$normalizedTitle season $s episode $e")
                }
            }
            add("$normalizedTitle discussion")
            add(cleanTitle)
            if (normalizedTitle != cleanTitle) add(normalizedTitle)
        }.distinct()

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
                        val titleTokens = ScraperUtils.foldTurkish(cleanTitle)
                            .split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }
                        val ranked = (0 until children.length()).mapNotNull { i ->
                            val data = children.optJSONObject(i)?.optJSONObject("data") ?: return@mapNotNull null
                            val numComments = data.optInt("num_comments", 0)
                            val permalink = data.optString("permalink", "")
                            if (permalink.isBlank() || numComments == 0) return@mapNotNull null
                            val sub = data.optString("subreddit_name_prefixed", "r/reddit")
                            val threadTitle = data.optString("title", "")
                            val foldedTitle = ScraperUtils.foldTurkish(threadTitle)
                            val matchedTokens = titleTokens.count { t ->
                                Regex("(?<![a-z0-9])${Regex.escape(t)}(?![a-z0-9])").containsMatchIn(foldedTitle)
                            }
                            if (titleTokens.isNotEmpty() && matchedTokens == 0) return@mapNotNull null
                            val subBonus = if (sub.equals("r/television", true) || sub.equals("r/movies", true) ||
                                sub.equals("r/netflix", true) || sub.equals("r/anime", true) ||
                                foldedTitle.contains("discussion") || foldedTitle.contains("episode")
                            ) 2 else 0
                            Triple(permalink, sub, matchedTokens * 3 + subBonus)
                        }
                        ranked.sortedByDescending { it.third }.take(2).map { Triple(it.first, it.second, "") }
                    }
                }.getOrDefault(emptyList())

                if (permalinks.isEmpty()) continue

                val results = mutableListOf<AggregatedCommentEntity>()
                for ((permalink, subreddit, _) in permalinks) {
                    val threadUrl = "$host$permalink.json?limit=15&sort=top&raw_json=1"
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
                            for (j in 0 until minOf(commentsArr.length(), 12)) {
                                val cData = commentsArr.optJSONObject(j)?.optJSONObject("data") ?: continue
                                val bodyRaw = cData.optString("body", "").trim()
                                val body = CommentHtmlParser.cleanCommentText(bodyRaw)
                                val author = cData.optString("author", "")
                                if (body.length < 18 || body == "[deleted]" || body == "[removed]") continue
                                if (CommentHtmlParser.isNoiseOrBoilerplateComment(body)) continue
                                if (author.equals("AutoModerator", ignoreCase = true) || author.endsWith("Bot", ignoreCase = true) || author.isBlank()) continue
                                val createdUtc = (cData.optDouble("created_utc", 0.0) * 1000.0).toLong()
                                    .takeIf { it > 0L } ?: System.currentTimeMillis()
                                val cPermalink = cData.optString("permalink", permalink)
                                val fullUrl = "https://www.reddit.com$cPermalink"
                                val spoiler = bodyRaw.contains("spoiler", ignoreCase = true) || bodyRaw.contains(">!")

                                val score = cData.optLong("score", cData.optLong("ups", 0L)).coerceAtLeast(0L)
                                val commentId = cData.optString("id", "")
                                val repliesObj = cData.optJSONObject("replies")
                                val replyCount = repliesObj?.optJSONObject("data")?.optJSONArray("children")?.length()?.toLong() ?: 0L
                                val extras = SiteSchemaIds.encodeMetaJson(
                                    buildMap {
                                        put("subreddit", subreddit)
                                        put("score", score.toString())
                                        if (replyCount > 0L) put("replies", replyCount.toString())
                                        if (commentId.isNotBlank()) put("commentId", commentId)
                                    }
                                )

                                results.add(
                                    AggregatedCommentEntity(
                                        id = ScraperUtils.hashId("reddit.com", fullUrl, author, body),
                                        mediaTitle = cleanTitle,
                                        episodeLabel = cleanEp.ifBlank { subreddit },
                                        author = "$author ($subreddit)".take(40),
                                        content = body.take(800),
                                        sourceName = "Reddit",
                                        sourceDomain = "reddit.com",
                                        sourceGroup = SourceGroups.COMMUNITY,
                                        commentUrl = fullUrl,
                                        commentTimestamp = createdUtc,
                                        hasSpoiler = spoiler,
                                        siteId = "reddit",
                                        rawDateText = cData.optLong("created_utc", 0L).takeIf { it > 0L }?.toString().orEmpty(),
                                        likesCount = score,
                                        repliesCount = replyCount,
                                        siteMetaJson = extras
                                    )
                                )
                            }
                        }
                    }
                }
                if (results.isNotEmpty()) return results
            }
        }

        // Tier 2: Public Reddit RSS feeds (often open when .json returns 403)
        val rssComments = fetchRedditRssComments(cleanTitle, cleanEp, searchQueries)
        if (rssComments.isNotEmpty()) return rssComments

        // Tier 3: PullPush Reddit Comment Archive (filtered to TV/Movie/Anime subreddits)
        val pullPush = fetchRedditViaPullPush(cleanTitle, cleanEp)
        if (pullPush.isNotEmpty()) return pullPush

        // Tier 4: Arctic Shift subreddit-scoped comment archive
        return fetchRedditViaArcticShift(cleanTitle, cleanEp)
    }

    private fun fetchRedditRssComments(
        title: String,
        episodeLabel: String,
        searchQueries: List<String>
    ): List<AggregatedCommentEntity> = runCatching {
        val rssUa = "Mozilla/5.0 (compatible; YorumlarFeed/2.0; +https://yorumlar.app)"
        val q = searchQueries.firstOrNull().orEmpty().ifBlank { title }
        val encoded = URLEncoder.encode(q, "UTF-8")
        val searchFeeds = listOf(
            "https://www.reddit.com/r/television/search.rss?q=$encoded&restrict_sr=1&sort=relevance&limit=4",
            "https://www.reddit.com/r/movies/search.rss?q=$encoded&restrict_sr=1&sort=relevance&limit=4",
            "https://www.reddit.com/search.rss?q=$encoded&sort=relevance&limit=5"
        )
        val threadLinks = LinkedHashSet<String>()
        for (feedUrl in searchFeeds) {
            runCatching {
                val req = Request.Builder()
                    .url(feedUrl)
                    .header("User-Agent", rssUa)
                    .header("Accept", "application/atom+xml,application/xml,text/xml;q=0.9,*/*;q=0.8")
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val xml = Jsoup.parse(res.body?.string().orEmpty(), feedUrl, org.jsoup.parser.Parser.xmlParser())
                    xml.select("entry > link[href]").forEach { linkEl ->
                        val href = linkEl.attr("href")
                        if (href.contains("/comments/")) threadLinks.add(href.substringBefore("?").trimEnd('/'))
                    }
                }
            }
            if (threadLinks.size >= 2) break
        }

        val collected = mutableListOf<AggregatedCommentEntity>()
        for (threadUrl in threadLinks.take(2)) {
            runCatching {
                val rssThreadUrl = "$threadUrl.rss?sort=top&limit=12"
                val req = Request.Builder()
                    .url(rssThreadUrl)
                    .header("User-Agent", rssUa)
                    .header("Accept", "application/atom+xml,application/xml,text/xml;q=0.9,*/*;q=0.8")
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val xml = Jsoup.parse(res.body?.string().orEmpty(), rssThreadUrl, org.jsoup.parser.Parser.xmlParser())
                    val entries = xml.select("entry")
                    val subreddit = Regex("/r/([^/]+)/").find(threadUrl)?.groupValues?.get(1)?.let { "r/$it" } ?: "r/reddit"
                    // Skip first entry (usually the OP submission) and take comment entries
                    for (entry in entries.drop(1).take(10)) {
                        val rawHtml = entry.selectFirst("content")?.text().orEmpty()
                        val body = CommentHtmlParser.cleanCommentText(Jsoup.parse(rawHtml).text())
                        if (body.length < 18 || CommentHtmlParser.isNoiseOrBoilerplateComment(body)) continue
                        val author = entry.selectFirst("author > name")?.text().orEmpty()
                            .removePrefix("/u/").removePrefix("u/").trim()
                        if (author.isBlank() || author.equals("AutoModerator", ignoreCase = true) || author.endsWith("Bot", ignoreCase = true)) continue
                        val link = entry.selectFirst("link[href]")?.attr("href").orEmpty().ifBlank { threadUrl }
                        val updated = entry.selectFirst("updated")?.text().orEmpty()
                        collected.add(
                            AggregatedCommentEntity(
                                id = ScraperUtils.hashId("reddit.com", link, author, body),
                                mediaTitle = title,
                                episodeLabel = episodeLabel.ifBlank { subreddit },
                                author = "$author ($subreddit)".take(40),
                                content = body.take(800),
                                sourceName = "Reddit",
                                sourceDomain = "reddit.com",
                                sourceGroup = SourceGroups.COMMUNITY,
                                commentUrl = link,
                                commentTimestamp = ScraperUtils.parseIsoTimestamp(updated),
                                hasSpoiler = rawHtml.contains("spoiler", ignoreCase = true) || rawHtml.contains(">!"),
                                siteId = "reddit",
                                rawDateText = updated.take(60),
                                siteMetaJson = SiteSchemaIds.encodeMetaJson(mapOf("subreddit" to subreddit))
                            )
                        )
                    }
                }
            }
            if (collected.size >= 10) break
        }
        collected
    }.getOrDefault(emptyList())

    private fun fetchRedditViaPullPush(title: String, episodeLabel: String): List<AggregatedCommentEntity> =
        runCatching {
            val q = if (episodeLabel.isNotBlank()) "$title $episodeLabel" else title
            val encoded = URLEncoder.encode(q, "UTF-8")
            val subs = "television,movies,netflix,kdrama,anime,series,sinema"
            val url = "https://api.pullpush.io/reddit/search/comment/?q=$encoded&subreddit=$subs&size=12&sort=desc"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "YorumlarAndroid/2.0")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use emptyList()
                val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("data") ?: return@use emptyList()
                (0 until arr.length()).mapNotNull { i ->
                    val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                    val rawBody = obj.optString("body", "").trim()
                    val body = CommentHtmlParser.cleanCommentText(rawBody)
                    val author = obj.optString("author", "").trim()
                    if (body.length < 22 || body == "[deleted]" || body == "[removed]") return@mapNotNull null
                    if (CommentHtmlParser.isNoiseOrBoilerplateComment(body)) return@mapNotNull null
                    if (author.isBlank() || author.equals("AutoModerator", ignoreCase = true) || author.endsWith("Bot", ignoreCase = true)) {
                        return@mapNotNull null
                    }
                    val sub = obj.optString("subreddit", "television").let { "r/$it" }
                    val created = (obj.optLong("created_utc", 0L) * 1000L).takeIf { it > 0L } ?: System.currentTimeMillis()
                    val permalink = obj.optString("permalink", "")
                    val fullUrl = if (permalink.startsWith("/")) "https://www.reddit.com$permalink" else "https://www.reddit.com/$sub"
                    val score = obj.optLong("score", obj.optLong("ups", 0L)).coerceAtLeast(0L)
                    val commentId = obj.optString("id", "")
                    val extras = SiteSchemaIds.encodeMetaJson(
                        buildMap {
                            put("subreddit", sub)
                            put("score", score.toString())
                            if (commentId.isNotBlank()) put("commentId", commentId)
                        }
                    )
                    AggregatedCommentEntity(
                        id = ScraperUtils.hashId("reddit.com", fullUrl, author, body),
                        mediaTitle = title,
                        episodeLabel = episodeLabel.ifBlank { sub },
                        author = "$author ($sub)".take(40),
                        content = body.take(800),
                        sourceName = "Reddit",
                        sourceDomain = "reddit.com",
                        sourceGroup = SourceGroups.COMMUNITY,
                        commentUrl = fullUrl,
                        commentTimestamp = created,
                        hasSpoiler = rawBody.contains("spoiler", ignoreCase = true) || rawBody.contains(">!"),
                        siteId = "reddit",
                        rawDateText = obj.optLong("created_utc", 0L).takeIf { it > 0L }?.toString().orEmpty(),
                        likesCount = score,
                        siteMetaJson = extras
                    )
                }.take(10)
            }
        }.getOrDefault(emptyList())

    private fun fetchRedditViaArcticShift(title: String, episodeLabel: String): List<AggregatedCommentEntity> =
        runCatching {
            val query = if (episodeLabel.isNotBlank()) "$title $episodeLabel" else title
            val encoded = URLEncoder.encode(query, "UTF-8")
            val collected = mutableListOf<AggregatedCommentEntity>()
            for (subName in listOf("television", "movies")) {
                val cUrl = "https://arctic-shift.photon-reddit.com/api/comments/search?subreddit=$subName&body=$encoded&limit=8&sort=desc"
                runCatching {
                    val req = Request.Builder()
                        .url(cUrl)
                        .header("User-Agent", "YorumlarAndroid/2.0")
                        .header("Accept", "application/json")
                        .build()
                    client.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) return@use
                        val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("data") ?: return@use
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val rawBody = obj.optString("body", "").trim()
                            val body = CommentHtmlParser.cleanCommentText(rawBody)
                            val author = obj.optString("author", "")
                            if (body.length < 22 || body == "[deleted]" || body == "[removed]") continue
                            if (CommentHtmlParser.isNoiseOrBoilerplateComment(body)) continue
                            if (author.isBlank() || author.equals("AutoModerator", ignoreCase = true) || author.endsWith("Bot", ignoreCase = true)) continue
                            val created = (obj.optLong("created_utc", 0L) * 1000L).takeIf { it > 0L }
                                ?: System.currentTimeMillis()
                            val permalink = obj.optString("permalink", "")
                            val fullUrl = if (permalink.startsWith("/")) {
                                "https://www.reddit.com$permalink"
                            } else {
                                "https://www.reddit.com/r/$subName"
                            }
                            val score = obj.optLong("score", obj.optLong("ups", 0L)).coerceAtLeast(0L)
                            val commentId = obj.optString("id", "")
                            val extras = SiteSchemaIds.encodeMetaJson(
                                buildMap {
                                    put("subreddit", "r/$subName")
                                    put("score", score.toString())
                                    if (commentId.isNotBlank()) put("commentId", commentId)
                                }
                            )
                            collected.add(
                                AggregatedCommentEntity(
                                    id = ScraperUtils.hashId("reddit.com", fullUrl, author, body),
                                    mediaTitle = title,
                                    episodeLabel = episodeLabel.ifBlank { "r/$subName" },
                                    author = "$author (r/$subName)".take(40),
                                    content = body.take(800),
                                    sourceName = "Reddit",
                                    sourceDomain = "reddit.com",
                                    sourceGroup = SourceGroups.COMMUNITY,
                                    commentUrl = fullUrl,
                                    commentTimestamp = created,
                                    hasSpoiler = rawBody.contains("spoiler", ignoreCase = true) || rawBody.contains(">!"),
                                    siteId = "reddit",
                                    rawDateText = obj.optLong("created_utc", 0L).takeIf { it > 0L }?.toString().orEmpty(),
                                    likesCount = score,
                                    siteMetaJson = extras
                                )
                            )
                        }
                    }
                }
                if (collected.size >= 8) break
            }
            collected
        }.getOrDefault(emptyList())

    suspend fun fetchImdbReviews(
        target: ScrapingTargetEntity,
        title: String,
        episodeLabel: String,
        imdbId: String
    ): SingleTargetOutcome {
        val gqlComments = fetchImdbGraphQlReviews(title, episodeLabel, imdbId)
        if (gqlComments.isNotEmpty()) {
            return SingleTargetOutcome(comments = gqlComments)
        }

        val urls = listOf(
            "https://www.imdb.com/title/$imdbId/reviews/_ajax?sort=helpfulnessScore&dir=desc&ratingFilter=0",
            "https://www.imdb.com/title/$imdbId/reviews/",
            "https://m.imdb.com/title/$imdbId/reviews/"
        )
        var cfTask: CloudflareChallengeTask? = null
        for (url in urls) {
            when (val fetch = fetchHtml(url)) {
                is FetchOutcome.CloudflareRequired -> {
                    if (cfTask == null) {
                        cfTask = CloudflareChallengeTask(
                            targetId = target.id,
                            targetName = target.name,
                            domain = target.activeDomain,
                            challengeUrl = "https://www.imdb.com/title/$imdbId/reviews/",
                            sourceGroup = target.sourceGroup
                        )
                    }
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
                    val htmlComments = htmlParser.parseCommentsFromHtml(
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
        return SingleTargetOutcome(cfTask = cfTask)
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
                      authorRating
                      helpfulness { upVotes downVotes }
                      author { nickName }
                      summary { originalText }
                      text { originalText { plainText } }
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val payload = JSONObject().put("query", query).toString()
        val endpoints = listOf(
            "https://caching.graphql.imdb.com/",
            "https://api.graphql.imdb.com/"
        )
        for (endpoint in endpoints) {
            val req = Request.Builder()
                .url(endpoint)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Origin", "https://www.imdb.com")
                .header("Referer", "https://www.imdb.com/title/$imdbId/reviews/")
                .header("x-imdb-client-name", "imdb-web-next")
                .header("x-imdb-user-language", "en-US")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            val parsed = runCatching {
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use emptyList()
                    val edges = JSONObject(res.body?.string().orEmpty())
                        .optJSONObject("data")
                        ?.optJSONObject("title")
                        ?.optJSONObject("reviews")
                        ?.optJSONArray("edges") ?: return@use emptyList()

                    (0 until edges.length()).mapNotNull { i ->
                        val node = edges.optJSONObject(i)?.optJSONObject("node") ?: return@mapNotNull null
                        val plain = CommentHtmlParser.cleanCommentText(
                            node.optJSONObject("text")?.optJSONObject("originalText")?.optString("plainText").orEmpty()
                        )
                        val summary = CommentHtmlParser.cleanCommentText(
                            node.optJSONObject("summary")?.optString("originalText").orEmpty()
                        )
                        val combined = when {
                            summary.isNotBlank() && plain.isNotBlank() -> "$summary — $plain"
                            plain.isNotBlank() -> plain
                            else -> summary
                        }
                        if (combined.length < 18 || CommentHtmlParser.isNoiseOrBoilerplateComment(combined)) return@mapNotNull null
                        val author = node.optJSONObject("author")?.optString("nickName").orEmpty().ifBlank { "IMDbUser" }
                        val dateStr = node.optString("submissionDate", "")
                        val spoiler = node.optBoolean("spoiler", false)
                        val revId = node.optString("id", "")
                        val reviewUrl = if (revId.isNotBlank()) "https://www.imdb.com/review/$revId/" else "https://www.imdb.com/title/$imdbId/reviews/"

                        val helpfulObj = node.optJSONObject("helpfulness")
                        val upVotes = helpfulObj?.optLong("upVotes", 0L)?.coerceAtLeast(0L) ?: 0L
                        val downVotes = helpfulObj?.optLong("downVotes", 0L)?.coerceAtLeast(0L)
                        val authorRating = node.optDouble("authorRating", Double.NaN)
                            .takeIf { !it.isNaN() && it in 1.0..10.0 }
                        val extras = SiteSchemaIds.encodeMetaJson(
                            buildMap {
                                if (summary.isNotBlank()) put("headline", summary.take(120))
                                if (upVotes > 0L) put("helpfulUp", upVotes.toString())
                                if (downVotes != null && downVotes > 0L) put("helpfulDown", downVotes.toString())
                                if (downVotes != null && (upVotes + downVotes) > 0L) put("helpfulTotal", (upVotes + downVotes).toString())
                                if (authorRating != null) put("authorRating", authorRating.toString())
                                if (revId.isNotBlank()) put("reviewId", revId)
                            }
                        )

                        AggregatedCommentEntity(
                            id = ScraperUtils.hashId("imdb.com", reviewUrl, author, combined),
                            mediaTitle = mediaTitle,
                            episodeLabel = episodeLabel.ifBlank { "Genel" },
                            author = author.take(40),
                            content = combined.take(800),
                            sourceName = "IMDb Reviews",
                            sourceDomain = "imdb.com",
                            sourceGroup = SourceGroups.COMMUNITY,
                            commentUrl = reviewUrl,
                            commentTimestamp = ScraperUtils.parseIsoTimestamp(dateStr),
                            hasSpoiler = spoiler,
                            siteId = "imdb",
                            rawDateText = dateStr.take(60),
                            likesCount = upVotes,
                            userRating = authorRating,
                            siteMetaJson = extras
                        )
                    }
                }
            }.getOrDefault(emptyList())
            if (parsed.isNotEmpty()) return@runCatching parsed
        }
        emptyList()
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
                            val helpfulObj = node.optJSONObject("helpfulness")
                            val upVotes = helpfulObj?.optLong("upVotes", 0L)?.coerceAtLeast(0L) ?: 0L
                            val downVotes = helpfulObj?.optLong("downVotes", 0L)?.coerceAtLeast(0L)
                            val authorRating = node.optDouble("authorRating", Double.NaN)
                                .takeIf { !it.isNaN() && it in 1.0..10.0 }
                            val extras = SiteSchemaIds.encodeMetaJson(
                                buildMap {
                                    if (summaryText.isNotBlank()) put("headline", summaryText.take(120))
                                    if (upVotes > 0L) put("helpfulUp", upVotes.toString())
                                    if (downVotes != null && downVotes > 0L) put("helpfulDown", downVotes.toString())
                                    if (downVotes != null && (upVotes + downVotes) > 0L) put("helpfulTotal", (upVotes + downVotes).toString())
                                    if (authorRating != null) put("authorRating", authorRating.toString())
                                    if (revId.isNotBlank()) put("reviewId", revId)
                                }
                            )
                            collected.add(
                                AggregatedCommentEntity(
                                    id = ScraperUtils.hashId("imdb.com", reviewUrl, author, combined),
                                    mediaTitle = mediaTitle,
                                    episodeLabel = episodeLabel,
                                    author = author.take(40),
                                    content = combined.take(800),
                                    sourceName = "IMDb Reviews",
                                    sourceDomain = "imdb.com",
                                    sourceGroup = SourceGroups.COMMUNITY,
                                    commentUrl = reviewUrl,
                                    commentTimestamp = ScraperUtils.parseIsoTimestamp(dateStr),
                                    hasSpoiler = spoiler,
                                    siteId = "imdb",
                                    rawDateText = dateStr.take(60),
                                    likesCount = upVotes,
                                    userRating = authorRating,
                                    siteMetaJson = extras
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

    fun fetchJikanMalReviews(title: String, episodeLabel: String): List<AggregatedCommentEntity> =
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
                    val date = ScraperUtils.parseIsoTimestamp(obj.optString("date", ""))
                    val spoiler = obj.optBoolean("is_spoiler", false)
                    AggregatedCommentEntity(
                        id = ScraperUtils.hashId("myanimelist.net", url, user, body),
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

    fun fetchAniListReviews(title: String, episodeLabel: String): List<AggregatedCommentEntity> =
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
                        id = ScraperUtils.hashId("anilist.co", siteUrl, user, text),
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
}
