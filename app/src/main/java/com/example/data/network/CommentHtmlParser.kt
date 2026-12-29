package com.example.data.network

import com.example.data.cloud.SiteSchemaIds
import com.example.data.local.AggregatedCommentEntity
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.util.Locale

internal class CommentHtmlParser(private val client: OkHttpClient) {

    fun parseCommentsFromHtml(
        doc: Document,
        pageUrl: String,
        mediaTitle: String,
        episodeLabel: String,
        sourceName: String,
        sourceDomain: String,
        sourceGroup: String
    ): List<AggregatedCommentEntity> {
        val results = mutableListOf<AggregatedCommentEntity>()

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

        val selectors = listOf(
            "li.film-detail",
            ".film-detail-content",
            "#entry-item-list > li",
            ".review-container",
            "article.user-review-item",
            ".review_container .card",
            ".review_container .content",
            ".audience-reviews__item",
            "review-card",
            "review-speech-balloon",
            ".review-row",
            ".c-siteReview",
            ".review-card",
            ".review-card-review-holder",
            ".review-item",
            ".content-txt.review-card-content",
            ".wpd-comment",
            ".wc-comment",
            ".comments-list .comment-item",
            ".comments-container .comment-item",
            ".comment-item",
            ".ui.comments .comment",
            "#comments-list > li",
            "#comments-list .comment",
            ".comment-box",
            ".yorum-box",
            ".yorum-satir",
            ".yorum-kutu",
            ".yorum-alani .yorum",
            ".yorumlar-listesi .yorum",
            ".dizi-yorum",
            ".film-yorum",
            "#yorumlar .comment",
            "#comments .comment-list > li",
            "ol.commentlist > li",
            "#comments .comment",
            ".yorum-listesi .yorum-item",
            ".yorum-item",
            ".dizi-yorum-item",
            ".post-comment",
            ".episode-comment",
            ".comment-entry",
            ".single-comment",
            ".comment-row",
            ".commentlist .depth-1",
            ".yorum-listesi li",
            ".yorumlar .yorum",
            ".comment-body",
            "[data-comment-id]",
            "[itemprop=review]",
            ".user-comment",
            "article.comment"
        )

        val cleanDoc = doc.clone()
        cleanDoc.select(
            "form, #respond, .comment-respond, .comment-form, .comment-notes, " +
                ".comment-form-cookies-consent, .logged-in-as, .must-log-in, .no-comments, " +
                ".comments-closed, .form-allowed-tags, nav, header, footer, aside, script, style, " +
                "noscript, .cookie-banner, .cookie-notice, .cookies-notice, .cookie-popup, .cookie-bar, " +
                ".cookie-modal, #cookie-law-info-bar, .cc-window, .fc-consent-root, #onetrust-consent-sdk, " +
                ".gdpr, .gdpr-banner, [class*=cookie-banner], [id*=cookie-banner], " +
                "[class*=consent-banner], [class*=consent-modal], [id*=consent-modal], " +
                "[class*=captcha], [id*=captcha], .paywall, .privacy-notice"
        ).remove()

        val rawCandidates = selectors.asSequence()
            .flatMap { cleanDoc.select(it).asSequence() }
            .distinct()
            .take(120)
            .toList()

        // Avoid double-parsing inner child nodes (e.g. .comment-body inside .comment-item)
        // by keeping the outermost matched comment element that owns author/date/rating metadata.
        val candidateSet = rawCandidates.toHashSet()
        val candidates = rawCandidates.filterNot { el ->
            el.parents().any { it in candidateSet }
        }.take(80)

        for (el in candidates) {
            val rawAuthor = el.selectFirst(
                ".comment-author, .author-name, .user-name, .yorum-yazar, " +
                    ".wpd-comment-author, .wc-comment-author, .c-siteReviewHeader_username, " +
                    ".display-name-link, .audience-reviews__name, .entry-author, " +
                    ".name, .fn, .author, .username, [slot=name], [data-qa=review-critic-link], " +
                    ".meta-title-link, [itemprop=author], .comment-meta a, h3 a"
            )?.text()?.trim().orEmpty()
            val author = rawAuthor
                .takeIf { it.isNotBlank() && it.length <= 48 && !isInvalidAuthorLabel(it) }
                ?: "Anonim"

            val hasDomSpoilerFlag = el.hasClass("spoiler") ||
                el.selectFirst(
                    ".contains-spoilers, .spoiler-warning, .spoiler-alert, .spoiler-notice, " +
                        ".hidden-spoilers, .spoiler-content, .spoiler-text, .spoiler-box, details, [data-spoiler]"
                ) != null

            val elClean = el.clone()
            elClean.select(
                ".contains-spoilers, .spoiler-warning, .spoiler-alert, .spoiler-notice, " +
                    ".spoiler-toggle, .spoiler-btn, .spoiler-header, .warning-spoilers, " +
                    ".comment-actions, .comment-footer, .comment-reply, .reply-btn, .vote-count, " +
                    ".comment-meta, .comment-header, .comment-author, .comment-date, " +
                    "summary, [class*=spoiler-warn], [class*=spoiler-alert], [class*=spoiler-notice]"
            ).remove()

            val bodyContainer = elClean.selectFirst(
                ".hidden-spoilers, .spoiler-content, .spoiler-text, .spoiler-body, .spoiler-box, " +
                    ".comment-text, .yorum-metin, .yorum-metni, .yorum-icerik, " +
                    ".body-text, .collapsible-text, .ipc-html-content-inner-div, " +
                    ".text.show-more__control, .audience-reviews__review, [slot=content], [data-qa=review-text], " +
                    ".review-text, .c-siteReview_quote, .review-card-content, .wpd-comment-text, " +
                    ".wc-comment-text, [itemprop=reviewBody], .comment-content, .content, .teaser"
            )
            var rawText = when {
                bodyContainer != null -> {
                    val paras = bodyContainer.select("p")
                        .map { it.text().trim() }
                        .filter { it.isNotBlank() }
                    if (paras.size > 1) paras.joinToString(" ") else bodyContainer.text().trim()
                }
                else -> {
                    elClean.select("p")
                        .map { it.text().trim() }
                        .filter { it.length >= 12 && !isNoiseOrBoilerplateComment(it) }
                        .joinToString(" ")
                        .ifBlank { elClean.ownText().trim() }
                }
            }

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
                    ".comment-date, .comment-time, .yorum-tarih, .yorum-saat, " +
                    ".tarih, .meta-date, .ago, .timestamp, .date, [data-time], [itemprop=datePublished]"
            )?.let { it.attr("datetime").ifBlank { it.attr("data-time") }.ifBlank { it.text() } }.orEmpty()

            val timestamp = ScraperUtils.parseFlexibleTimestamp(timeText)
            val spoiler = hasDomSpoilerFlag || text.contains("spoiler", ignoreCase = true)
            val resolvedSiteId = SiteSchemaIds.normalizeSiteId("", sourceDomain, sourceName)
            val extrasMap = linkedMapOf<String, String>()
            var parsedRating: Double? = null
            var parsedLikes = 0L

            // Letterboxd-specific rating (rated-N where N is 1..10 half-stars), rewatch badge, and likes count
            val ratingEl = el.selectFirst(".rating[class*=rated-]")
            if (ratingEl != null) {
                val ratedNum = Regex("rated-(\\d{1,2})").find(ratingEl.className())?.groupValues?.get(1)?.toDoubleOrNull()
                if (ratedNum != null && ratedNum in 1.0..10.0) {
                    parsedRating = ratedNum
                    extrasMap["ratedValue"] = ratedNum.toString()
                    val textStars = ratingEl.text().trim()
                    if (textStars.isNotBlank()) extrasMap["ratingText"] = textStars.take(20)
                }
            }
            if (parsedRating == null) {
                val genericRatingText = el.selectFirst(
                    "[itemprop=ratingValue], .stareval-note, .c-siteReviewHeader_reviewScore, " +
                        ".ipl-rating-star__rating, .rating, .score"
                )?.let { it.attr("content").ifBlank { it.text() } }?.trim().orEmpty()
                if (genericRatingText.isNotBlank()) {
                    extrasMap["ratingText"] = genericRatingText.take(24)
                    val scoreNum = genericRatingText.replace(",", ".").let { s ->
                        Regex("(\\d+(?:\\.\\d+)?)").find(s)?.groupValues?.get(1)?.toDoubleOrNull()
                    }
                    if (scoreNum != null) {
                        when {
                            resolvedSiteId == "metacritic" -> {
                                extrasMap["score"] = scoreNum.toString()
                                parsedRating = if (scoreNum > 10.0) (scoreNum / 10.0).coerceIn(0.0, 10.0) else scoreNum.coerceIn(0.0, 10.0)
                            }
                            resolvedSiteId == "beyazperde" || resolvedSiteId == "rottentomatoes" -> {
                                if (scoreNum in 0.0..5.0) parsedRating = (scoreNum * 2.0).coerceIn(0.0, 10.0)
                                else if (scoreNum in 0.0..10.0) parsedRating = scoreNum
                            }
                            scoreNum in 0.0..10.0 -> parsedRating = scoreNum
                            scoreNum in 10.0..100.0 -> parsedRating = (scoreNum / 10.0).coerceIn(0.0, 10.0)
                        }
                    }
                }
            }
            val likesRaw = el.selectFirst(
                ".like-link-target[data-count], [data-like-count], .likes-count, .helpful-count, .vote-count, .fav-count"
            )?.let { it.attr("data-count").ifBlank { it.attr("data-like-count") }.ifBlank { it.text() } }.orEmpty()
            val likesNum = Regex("(\\d+)").find(likesRaw.replace(",", "").replace(".", ""))?.groupValues?.get(1)?.toLongOrNull()
            if (likesNum != null && likesNum > 0L) {
                parsedLikes = likesNum
                extrasMap["likes"] = likesNum.toString()
            }
            if (el.selectFirst(".icon-rewatch") != null) {
                extrasMap["rewatch"] = "true"
            }
            if (el.selectFirst("[data-qa=verified-badge], .verified-badge") != null) {
                extrasMap["verified"] = "true"
            }
            val authorHref = el.selectFirst("a.avatar[href], a.name[href], a.display-name-link[href], .entry-author[href]")
                ?.absUrl("href").orEmpty()
            if (authorHref.isNotBlank()) extrasMap["authorUrl"] = authorHref.take(200)

            results.add(
                AggregatedCommentEntity(
                    id = ScraperUtils.hashId(sourceDomain, pageUrl, author, text),
                    mediaTitle = mediaTitle,
                    episodeLabel = episodeLabel.ifBlank { "Genel" },
                    author = author.take(40),
                    content = text.take(800),
                    sourceName = sourceName,
                    sourceDomain = sourceDomain,
                    sourceGroup = sourceGroup,
                    commentUrl = pageUrl,
                    commentTimestamp = timestamp,
                    hasSpoiler = spoiler,
                    siteId = resolvedSiteId,
                    rawDateText = timeText.trim().take(60),
                    likesCount = parsedLikes,
                    userRating = parsedRating,
                    siteMetaJson = SiteSchemaIds.encodeMetaJson(extrasMap)
                )
            )
        }

        if (results.isEmpty()) {
            val resolvedSiteId = SiteSchemaIds.normalizeSiteId("", sourceDomain, sourceName)
            val broadNodes = cleanDoc.select(
                ".comment-list p, ol.commentlist p, .comments-list p, .yorum-listesi p, .yorumlar p, " +
                    "[class*=comment-body] p, [class*=comment-content] p, [class*=comment-text] p, " +
                    "[class*=review-body] p, [class*=yorum-metin] p"
            ).take(25)
            for (p in broadNodes) {
                val text = cleanCommentText(p.text())
                if (text.length < 25) continue
                if (isNoiseOrBoilerplateComment(text)) continue
                results.add(
                    AggregatedCommentEntity(
                        id = ScraperUtils.hashId(sourceDomain, pageUrl, "İzleyici", text),
                        mediaTitle = mediaTitle,
                        episodeLabel = episodeLabel.ifBlank { "Genel" },
                        author = "İzleyici",
                        content = text.take(800),
                        sourceName = sourceName,
                        sourceDomain = sourceDomain,
                        sourceGroup = sourceGroup,
                        commentUrl = pageUrl,
                        commentTimestamp = System.currentTimeMillis(),
                        hasSpoiler = text.contains("spoiler", ignoreCase = true),
                        siteId = resolvedSiteId
                    )
                )
            }
        }

        return ScraperUtils.deduplicateComments(results)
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
                                .ifBlank { node.optString("reviewText", "") }
                                .ifBlank { node.optString("commentText", "") }
                                .ifBlank { node.optString("commentBody", "") }
                            if (rawBody.length >= 25) {
                                val cleaned = cleanCommentText(Jsoup.parse(rawBody).text())
                                if (cleaned.length >= 25 && !isNoiseOrBoilerplateComment(cleaned)) {
                                    val author = node.optString("displayName", "")
                                        .ifBlank { node.optString("authorName", "") }
                                        .ifBlank { node.optString("criticName", "") }
                                        .ifBlank { node.optString("author", "") }
                                        .ifBlank { node.optString("username", "") }
                                        .ifBlank { node.optJSONObject("user")?.optString("displayName").orEmpty() }
                                        .ifBlank { "İzleyici" }
                                    val dateStr = node.optString("creationDate", "")
                                        .ifBlank { node.optString("createdAt", "") }
                                        .ifBlank { node.optString("date", "") }
                                    val ratingVal = node.optDouble("score", node.optDouble("rating", Double.NaN))
                                        .takeIf { !it.isNaN() && it > 0.0 }
                                    val normRating = ratingVal?.let { if (it > 10.0) (it / 10.0).coerceIn(0.0, 10.0) else it.coerceIn(0.0, 10.0) }
                                    val extras = SiteSchemaIds.encodeMetaJson(
                                        buildMap {
                                            if (ratingVal != null) put("score", ratingVal.toString())
                                            if (node.optBoolean("isVerified", false)) put("verified", "true")
                                        }
                                    )
                                    found.add(
                                        AggregatedCommentEntity(
                                            id = ScraperUtils.hashId(sourceDomain, pageUrl, author, cleaned),
                                            mediaTitle = mediaTitle,
                                            episodeLabel = episodeLabel,
                                            author = author.take(40),
                                            content = cleaned.take(800),
                                            sourceName = sourceName,
                                            sourceDomain = sourceDomain,
                                            sourceGroup = sourceGroup,
                                            commentUrl = pageUrl,
                                            commentTimestamp = ScraperUtils.parseFlexibleTimestamp(dateStr),
                                            hasSpoiler = cleaned.contains("spoiler", ignoreCase = true) ||
                                                node.optBoolean("isSpoiler", false),
                                            siteId = SiteSchemaIds.normalizeSiteId("", sourceDomain, sourceName),
                                            rawDateText = dateStr.take(60),
                                            userRating = normRating,
                                            siteMetaJson = extras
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
                                    val ratingObj = node.optJSONObject("reviewRating")
                                    val rawRating = ratingObj?.optString("ratingValue", "")?.replace(",", ".")?.toDoubleOrNull()
                                    val bestRating = ratingObj?.optString("bestRating", "")?.replace(",", ".")?.toDoubleOrNull() ?: 10.0
                                    val normRating = rawRating?.takeIf { bestRating > 0.0 }?.let { ((it / bestRating) * 10.0).coerceIn(0.0, 10.0) }
                                    val extras = SiteSchemaIds.encodeMetaJson(
                                        buildMap {
                                            if (rawRating != null) put("ratingText", "$rawRating/${bestRating.toInt()}")
                                        }
                                    )
                                    found.add(
                                        AggregatedCommentEntity(
                                            id = ScraperUtils.hashId(sourceDomain, pageUrl, author, body),
                                            mediaTitle = mediaTitle,
                                            episodeLabel = episodeLabel,
                                            author = author.take(40),
                                            content = cleanBody.take(800),
                                            sourceName = sourceName,
                                            sourceDomain = sourceDomain,
                                            sourceGroup = sourceGroup,
                                            commentUrl = pageUrl,
                                            commentTimestamp = ScraperUtils.parseIsoTimestamp(dateStr),
                                            hasSpoiler = body.contains("spoiler", ignoreCase = true),
                                            siteId = SiteSchemaIds.normalizeSiteId("", sourceDomain, sourceName),
                                            rawDateText = dateStr.take(60),
                                            userRating = normRating,
                                            siteMetaJson = extras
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

    companion object {
        private val INVALID_AUTHORS = setOf(
            "spoiler", "spoiler!", "cevapla", "yanıtla", "reply", "beğen", "like",
            "yorum", "yorumlar", "comment", "comments", "tarih", "date", "giriş yap",
            "kayıt ol", "uyarı", "warning", "dikkat", "oku", "read more"
        )

        private fun isInvalidAuthorLabel(raw: String): Boolean {
            val lower = raw.trim().lowercase(Locale.forLanguageTag("tr-TR"))
            return lower in INVALID_AUTHORS || lower.startsWith("bu yorum") || lower.startsWith("cevapla")
        }

        fun hasWordPressSignals(doc: Document): Boolean {
            if (doc.selectFirst("link[rel='https://api.w.org/'], meta[name=generator][content*=WordPress]") != null) {
                return true
            }
            val htmlHead = doc.head()?.html().orEmpty().lowercase(Locale.US)
            return htmlHead.contains("/wp-content/") || htmlHead.contains("/wp-json/")
        }

        fun findNextCommentsPageUrl(doc: Document, currentUrl: String, allowedHost: String): String? {
            val allowedRoot = ScraperUtils.rootDomainOf(allowedHost)
            val currentClean = currentUrl.substringBefore("#")

            fun isValidNext(candidate: String): Boolean {
                if (candidate.isBlank() || candidate == currentClean) return false
                if (!candidate.startsWith("http")) return false
                val host = runCatching { java.net.URI(candidate).host.orEmpty() }.getOrDefault("")
                if (allowedRoot.isNotBlank() && host.isNotBlank() && ScraperUtils.rootDomainOf(host) != allowedRoot) {
                    return false
                }
                return true
            }

            // 1. Explicit comment pagination controls inside comment areas
            val commentNext = doc.select(
                "#comments a.next, #comments .nav-next a, .comments-container a.next, " +
                    ".comments-pagination a.next, .comment-navigation a.next, " +
                    ".comments-list + .pagination a.next, a[href*=comment-page-], a[href*=cpage=]"
            ).map { it.absUrl("href").substringBefore("#") }
                .firstOrNull { isValidNext(it) }
            if (commentNext != null) return commentNext

            // 2. Rel=next / pagination links explicitly carrying page/sayfa query params
            val relNext = doc.selectFirst("a[rel=next][href]")?.absUrl("href")?.substringBefore("#").orEmpty()
            if (isValidNext(relNext) && Regex("(?i)(page=|sayfa=|comment-page-|cpage=|/page/\\d+)").containsMatchIn(relNext)) {
                return relNext
            }

            // 3. Numbered pagination inside comments section (e.g. page=2 after active page=1)
            val currentPageMatch = Regex("(?i)(?:page|sayfa|cpage)=(\\d+)").find(currentClean)
            val currentPage = currentPageMatch?.groupValues?.get(1)?.toIntOrNull() ?: 1
            val targetPage = currentPage + 1
            val numberedNext = doc.select(
                "#comments .pagination a[href], .comments-container .pagination a[href], " +
                    ".yorumlar .pagination a[href], .comment-pagination a[href]"
            ).map { it.absUrl("href").substringBefore("#") }
                .firstOrNull { href ->
                    isValidNext(href) && Regex("(?i)(?:page|sayfa|cpage)=$targetPage(?:\\b|&|$)").containsMatchIn(href)
                }
            return numberedNext
        }

        fun cleanCommentText(raw: String): String {
            if (raw.isBlank()) return ""
            return raw
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace(Regex(">!([^!]+)!<"), "$1")
                .replace(Regex("\\[([^\\]]+)]\\(https?://[^)]+\\)"), "$1")
                .replace(Regex("https?://\\S+"), "")
                .replace(Regex("[*_~`#]{1,3}"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        private val NOISE_PHRASES = listOf(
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
            val lower = clean.lowercase(Locale.forLanguageTag("tr-TR"))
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
            val lower = clean.lowercase(Locale.forLanguageTag("tr-TR"))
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
