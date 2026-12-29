package com.example.data.network

import com.example.data.local.ScrapingTargetDao
import com.example.data.local.ScrapingTargetEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request

data class DomainCheckSummary(
    val totalChecked: Int,
    val activeCount: Int,
    val cloudflareCount: Int,
    val updatedDomainsCount: Int,
    val offlineCount: Int
)

class DomainHealthChecker(private val targetDao: ScrapingTargetDao) {
    private val client = CloudflareCookieStore.okHttpClient

    suspend fun checkAndAutoUpdateAll(): DomainCheckSummary = withContext(Dispatchers.IO) {
        val targets = targetDao.getAllOnce()
        val updatedTargets = coroutineScope {
            targets.map { target ->
                async { probeTarget(target) }
            }.awaitAll()
        }

        var updatedDomainsCount = 0
        var activeCount = 0
        var cloudflareCount = 0
        var offlineCount = 0

        updatedTargets.forEach { (original, updated) ->
            if (original.activeDomain != updated.activeDomain) {
                updatedDomainsCount++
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
            offlineCount = offlineCount
        )
    }

    suspend fun probeSingleTarget(target: ScrapingTargetEntity): ScrapingTargetEntity =
        withContext(Dispatchers.IO) {
            val (_, updated) = probeTarget(target)
            targetDao.upsert(updated)
            updated
        }

    private fun probeTarget(target: ScrapingTargetEntity): Pair<ScrapingTargetEntity, ScrapingTargetEntity> {
        val candidates = buildList {
            add(target.activeDomain)
            target.candidateDomainsCsv.split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() && it != target.activeDomain }
                .forEach { add(it) }
        }

        val now = System.currentTimeMillis()
        for (candidate in candidates) {
            val cleanHost = candidate.removePrefix("https://").removePrefix("http://").substringBefore("/")
            val url = "https://$cleanHost"
            val start = System.currentTimeMillis()
            val result = runCatching {
                val request = Request.Builder().url(url).get().build()
                client.newCall(request).execute().use { response ->
                    val latency = System.currentTimeMillis() - start
                    val finalHost = response.request.url.host
                    val bodySnippet = response.body?.string()?.take(8000).orEmpty()
                    if (CloudflareCookieStore.isSeizedOrErrorPage(response.request.url.toString(), bodySnippet)) {
                        return@use null
                    }
                    val isCf = CloudflareCookieStore.isCloudflareChallenge(
                        response.code,
                        response.headers,
                        bodySnippet
                    )
                    val hasCookie = CloudflareCookieStore.hasClearanceCookie(finalHost)
                    val redirected = !finalHost.equals(cleanHost, ignoreCase = true)

                    when {
                        isCf && !hasCookie -> {
                            target.copy(
                                activeDomain = finalHost,
                                protectionType = "CLOUDFLARE",
                                status = "CLOUDFLARE",
                                hasValidCfCookie = false,
                                latencyMs = latency,
                                lastCheckedAt = now
                            )
                        }
                        response.isSuccessful || isCf -> {
                            target.copy(
                                activeDomain = finalHost,
                                status = if (redirected || finalHost != target.activeDomain) "REDIRECTED" else "ACTIVE",
                                hasValidCfCookie = hasCookie,
                                latencyMs = latency,
                                lastCheckedAt = now
                            )
                        }
                        else -> null
                    }
                }
            }.getOrNull()

            if (result != null) {
                return target to result
            }
        }

        return target to target.copy(
            status = "OFFLINE",
            latencyMs = 0L,
            lastCheckedAt = now
        )
    }
}
