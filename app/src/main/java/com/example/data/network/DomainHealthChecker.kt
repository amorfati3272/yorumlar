package com.example.data.network

import com.example.data.local.ScrapingTargetDao
import com.example.data.local.ScrapingTargetEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class DomainCheckSummary(
    val totalChecked: Int,
    val activeCount: Int,
    val cloudflareCount: Int,
    val updatedDomainsCount: Int,
    val offlineCount: Int,
    val mirrorsFoundCount: Int = 0
)

class DomainHealthChecker(private val targetDao: ScrapingTargetDao) {
    private val client = CloudflareCookieStore.okHttpClient

    suspend fun checkAndAutoUpdateAll(
        findNewMirrors: Boolean = true,
        targetIds: Set<String>? = null
    ): DomainCheckSummary =
        withContext(Dispatchers.IO) {
            val allTargets = targetDao.getAllOnce()
            val targets = if (targetIds.isNullOrEmpty()) {
                allTargets
            } else {
                allTargets.filter { it.id in targetIds }.ifEmpty { allTargets }
            }
            val gate = Semaphore(permits = 6)
            val updatedTargets = coroutineScope {
                targets.map { target ->
                    async {
                        gate.withPermit { probeTarget(target, findNewMirrors = findNewMirrors) }
                    }
                }.awaitAll()
            }

            var updatedDomainsCount = 0
            var mirrorsFoundCount = 0
            var activeCount = 0
            var cloudflareCount = 0
            var offlineCount = 0

            updatedTargets.forEach { (original, updated, foundMirror) ->
                if (original.activeDomain != updated.activeDomain) {
                    updatedDomainsCount++
                    if (foundMirror) mirrorsFoundCount++
                }
                when (updated.status) {
                    "ACTIVE", "REDIRECTED" -> activeCount++
                    "CLOUDFLARE" -> cloudflareCount++
                    else -> offlineCount++
                }
                targetDao.upsert(updated)
            }

            DomainCheckSummary(
                totalChecked = updatedTargets.size,
                activeCount = activeCount,
                cloudflareCount = cloudflareCount,
                updatedDomainsCount = updatedDomainsCount,
                offlineCount = offlineCount,
                mirrorsFoundCount = mirrorsFoundCount
            )
        }

    suspend fun probeSingleTarget(
        target: ScrapingTargetEntity,
        findNewMirrors: Boolean = true
    ): ScrapingTargetEntity = withContext(Dispatchers.IO) {
        val (_, updated, _) = probeTarget(target, findNewMirrors = findNewMirrors)
        targetDao.upsert(updated)
        updated
    }

    private suspend fun probeTarget(
        target: ScrapingTargetEntity,
        findNewMirrors: Boolean
    ): Triple<ScrapingTargetEntity, ScrapingTargetEntity, Boolean> {
        val knownCandidates = buildList {
            add(cleanHost(target.activeDomain))
            target.candidateDomainsCsv.split(",")
                .map(::cleanHost)
                .filter { it.isNotBlank() && !contains(it) }
                .forEach { add(it) }
        }.filter { it.isNotBlank() }

        val now = System.currentTimeMillis()
        for (candidate in knownCandidates) {
            val result = probeSingleHost(target, candidate, now, requireBrandMatch = false)
            if (result != null) {
                return Triple(target, result, false)
            }
        }

        if (findNewMirrors && isRotatableTarget(target, knownCandidates.firstOrNull().orEmpty())) {
            val baseHost = knownCandidates.firstOrNull().orEmpty()
            val generated = generateMirrorCandidates(
                activeDomain = baseHost,
                existingCsv = target.candidateDomainsCsv
            )
            val searched = searchMirrorDomains(
                client = client,
                siteName = target.name,
                baseDomain = baseHost,
                alreadyKnown = (knownCandidates + generated).toSet()
            )
            val mirrorQueue = (searched + generated).distinct().take(10)
            for (mirrorHost in mirrorQueue) {
                val result = probeSingleHost(target, mirrorHost, now, requireBrandMatch = true)
                if (result != null) {
                    val updatedCsv = (knownCandidates + result.activeDomain)
                        .filter { it.isNotBlank() }
                        .distinct()
                        .joinToString(",")
                    return Triple(target, result.copy(candidateDomainsCsv = updatedCsv), true)
                }
            }
        }

        return Triple(
            target,
            target.copy(
                status = "OFFLINE",
                latencyMs = 0L,
                lastCheckedAt = now
            ),
            false
        )
    }

    private suspend fun probeSingleHost(
        target: ScrapingTargetEntity,
        rawCandidate: String,
        now: Long,
        requireBrandMatch: Boolean
    ): ScrapingTargetEntity? {
        val host = cleanHost(rawCandidate)
        if (host.isBlank()) return null
        val url = "https://$host"
        val start = System.currentTimeMillis()
        val okOutcome = runCatching {
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                val latency = System.currentTimeMillis() - start
                val finalUrl = response.request.url.toString()
                val finalHost = cleanHost(response.request.url.host)
                val bodySnippet = response.body?.string()?.take(10_000).orEmpty()
                if (CloudflareCookieStore.isSeizedOrErrorPage(finalUrl, bodySnippet)) {
                    return@use null
                }
                if (requireBrandMatch && !matchesBrandStem(target.activeDomain, target.name, finalHost, bodySnippet)) {
                    return@use null
                }
                val isCf = CloudflareCookieStore.isCloudflareChallenge(
                    response.code,
                    response.headers,
                    bodySnippet
                )
                val hasCookie = CloudflareCookieStore.hasClearanceCookie(finalHost)
                val redirected = !finalHost.equals(host, ignoreCase = true)
                Triple(finalHost, latency, Triple(isCf, hasCookie, redirected to response.isSuccessful))
            }
        }.getOrNull() ?: return null

        val (finalHost, latency, flags) = okOutcome
        val (isCf, hasCookie, statusPair) = flags
        val (redirected, isSuccessful) = statusPair

        if (isCf && !hasCookie) {
            if (requireBrandMatch && !finalHost.contains(extractBrandStem(target.activeDomain), ignoreCase = true)) {
                return null
            }
            if (WebViewHtmlFetcher.isAvailable()) {
                when (val wvRes = WebViewHtmlFetcher.fetchHtml(
                    url = "https://$finalHost",
                    timeoutMs = 5_000L,
                    fastBailOnTurnstileMs = 2_400L
                )) {
                    is WebViewFetchResult.Success -> {
                        val wvHost = cleanHost(runCatching { java.net.URI(wvRes.finalUrl).host.orEmpty() }.getOrDefault(finalHost))
                            .ifBlank { finalHost }
                        return target.copy(
                            activeDomain = wvHost,
                            status = if (!wvHost.equals(target.activeDomain, ignoreCase = true)) "REDIRECTED" else "ACTIVE",
                            hasValidCfCookie = true,
                            latencyMs = System.currentTimeMillis() - start,
                            lastCheckedAt = now
                        )
                    }
                    is WebViewFetchResult.Failure -> return null
                    else -> Unit
                }
            }
            return target.copy(
                activeDomain = finalHost,
                protectionType = "CLOUDFLARE",
                status = "CLOUDFLARE",
                hasValidCfCookie = false,
                latencyMs = latency,
                lastCheckedAt = now
            )
        }

        if (isSuccessful || isCf) {
            return target.copy(
                activeDomain = finalHost,
                status = if (redirected || !finalHost.equals(target.activeDomain, ignoreCase = true)) "REDIRECTED" else "ACTIVE",
                hasValidCfCookie = hasCookie || target.hasValidCfCookie,
                latencyMs = latency,
                lastCheckedAt = now
            )
        }
        return null
    }

    companion object {
        fun searchMirrorDomains(
            client: OkHttpClient,
            siteName: String,
            baseDomain: String,
            alreadyKnown: Set<String>
        ): List<String> {
            val stem = extractBrandStem(baseDomain)
            if (stem.length < 4) return emptyList()
            val query = "${siteName.ifBlank { stem }} güncel adres"
            val urls = SiteDiscoveryScanner.fetchDuckDuckGoResultUrls(client, query, maxResults = 8)
            return urls.mapNotNull { url ->
                val host = cleanHost(runCatching { java.net.URI(url).host.orEmpty() }.getOrDefault(""))
                if (host.isBlank() || host in alreadyKnown) return@mapNotNull null
                if (SiteDiscoveryScanner.isIgnoredDiscoveryHost(host)) return@mapNotNull null
                if (!host.contains(stem, ignoreCase = true)) return@mapNotNull null
                host
            }.distinct().take(4)
        }

        fun findLiveMirrorHost(
            client: OkHttpClient,
            target: ScrapingTargetEntity,
            excludeHosts: Set<String> = emptySet(),
            maxProbes: Int = 5
        ): String? {
            val baseHost = cleanHost(target.activeDomain)
            if (!isRotatableTarget(target, baseHost)) return null
            val generated = generateMirrorCandidates(
                activeDomain = baseHost,
                existingCsv = target.candidateDomainsCsv,
                maxCandidates = 6
            )
            val searched = searchMirrorDomains(
                client = client,
                siteName = target.name,
                baseDomain = baseHost,
                alreadyKnown = excludeHosts + generated + baseHost
            )
            val queue = (searched + generated).filter { it !in excludeHosts }.distinct().take(maxProbes)
            for (host in queue) {
                val liveHost = runCatching {
                    val req = Request.Builder().url("https://$host").get().build()
                    client.newCall(req).execute().use { res ->
                        val finalUrl = res.request.url.toString()
                        val finalHost = cleanHost(res.request.url.host)
                        val body = res.body?.string()?.take(8_000).orEmpty()
                        if (CloudflareCookieStore.isSeizedOrErrorPage(finalUrl, body)) return@use null
                        if (!matchesBrandStem(target.activeDomain, target.name, finalHost, body)) return@use null
                        val isCf = CloudflareCookieStore.isCloudflareChallenge(res.code, res.headers, body)
                        if (res.isSuccessful || isCf) finalHost else null
                    }
                }.getOrNull()
                if (!liveHost.isNullOrBlank()) return liveHost
            }
            return null
        }

        private val NON_ROTATING_HOSTS = setOf(
            "imdb.com", "reddit.com", "letterboxd.com", "trakt.tv",
            "themoviedb.org", "rottentomatoes.com", "metacritic.com",
            "myanimelist.net", "anilist.co", "justwatch.com",
            "beyazperde.com", "sinemalar.com", "eksisozluk.com",
            "boxofficeturkiye.com", "sinematurk.com"
        )

        private val ROTATING_TLDS = listOf(
            "org", "to", "pro", "tv", "cc", "vip", "news", "is", "net", "com", "co", "io", "pw", "me"
        )

        private val TRAILING_NUM_REGEX = Regex("^(.*?)(\\d{1,3})$")
        private val TITLE_RX = Regex("(?is)<title[^>]*>(.*?)</title>")

        fun cleanHost(raw: String): String =
            raw.trim()
                .lowercase()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore("/")
                .substringBefore("?")
                .removePrefix("www.")

        fun isRotatableTarget(target: ScrapingTargetEntity, host: String): Boolean {
            if (target.categoriesCsv.contains("Global", ignoreCase = true)) return false
            val root = ScraperUtils.rootDomainOf(cleanHost(host))
            return root.isNotBlank() && root !in NON_ROTATING_HOSTS
        }

        fun extractBrandStem(domain: String): String {
            val cleaned = cleanHost(domain)
            val label = cleaned.substringBefore(".")
            val stripped = TRAILING_NUM_REGEX.matchEntire(label)?.groupValues?.get(1).orEmpty()
            return if (stripped.length >= 4) stripped else label
        }

        fun generateMirrorCandidates(
            activeDomain: String,
            existingCsv: String = "",
            maxCandidates: Int = 8
        ): List<String> {
            val cleaned = cleanHost(activeDomain)
            if (cleaned.isBlank() || !cleaned.contains(".")) return emptyList()
            val label = cleaned.substringBefore(".")
            val tld = cleaned.substringAfter(".")
            val existing = buildSet {
                add(cleaned)
                existingCsv.split(",").map(::cleanHost).filter { it.isNotBlank() }.forEach { add(it) }
            }

            val candidates = linkedSetOf<String>()
            val numMatch = TRAILING_NUM_REGEX.matchEntire(label)
            if (numMatch != null) {
                val prefix = numMatch.groupValues[1]
                val num = numMatch.groupValues[2].toIntOrNull()
                if (prefix.length >= 4 && num != null) {
                    for (delta in 1..4) {
                        val next = "$prefix${num + delta}.$tld"
                        if (next !in existing) candidates.add(next)
                    }
                    val bare = "$prefix.$tld"
                    if (bare !in existing) candidates.add(bare)
                }
            }

            val stem = extractBrandStem(cleaned)
            if (stem.length >= 4) {
                for (altTld in ROTATING_TLDS) {
                    if (altTld.equals(tld, ignoreCase = true)) continue
                    val alt = "$stem.$altTld"
                    if (alt !in existing) candidates.add(alt)
                    if (candidates.size >= maxCandidates) break
                }
            }

            return candidates.take(maxCandidates)
        }

        fun matchesBrandStem(
            originalDomain: String,
            siteName: String,
            finalHost: String,
            bodySnippet: String
        ): Boolean {
            val stem = extractBrandStem(originalDomain)
            if (stem.length >= 4 && finalHost.contains(stem, ignoreCase = true)) return true
            val title = TITLE_RX.find(bodySnippet.take(8_000))?.groupValues?.get(1).orEmpty()
            val cleanName = siteName.trim().lowercase().replace(Regex("[^a-z0-9çğıöşü]"), "")
            val cleanTitle = title.lowercase().replace(Regex("[^a-z0-9çğıöşü]"), "")
            if (cleanName.length >= 4 && cleanTitle.contains(cleanName)) return true
            if (stem.length >= 4 && cleanTitle.contains(stem)) return true
            return false
        }
    }
}

