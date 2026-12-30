package com.example.data.network

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

private const val GH_SYNC_TAG = "SiteConfigGitHubClient"

data class GitHubSiteSyncPayload(
    val manifestVersion: String,
    val specs: List<SiteConfigSpec>,
    val failedEntriesCount: Int
)

class SiteConfigGitHubClient(
    private val client: OkHttpClient = CloudflareCookieStore.okHttpClient,
    private val baseRawUrl: String = DEFAULT_RAW_BASE_URL
) {
    suspend fun fetchAllSiteConfigs(): Result<GitHubSiteSyncPayload> = withContext(Dispatchers.IO) {
        try {
            val normalizedBase = baseRawUrl.trimEnd('/')
            val indexUrl = "$normalizedBase/index.json"
            val indexBody = executeGetString(indexUrl)
                ?: return@withContext Result.failure(
                    IllegalStateException("Could not download sites/index.json from GitHub ($indexUrl)")
                )

            val manifest = SiteConfigIndexManifest.fromJsonString(indexBody)
                ?: return@withContext Result.failure(
                    IllegalStateException("Invalid sites/index.json format on GitHub")
                )

            val gate = Semaphore(permits = 8)
            var failed = 0
            val fetchedSpecs = coroutineScope {
                manifest.entries.map { entry ->
                    async {
                        gate.withPermit {
                            val cleanPath = entry.file.trimStart('/')
                            val fileUrl = "$normalizedBase/$cleanPath"
                            val raw = executeGetString(fileUrl)
                            if (raw.isNullOrBlank()) {
                                null
                            } else {
                                runCatching {
                                    SiteConfigSpec.fromJson(JSONObject(raw), fallbackSiteId = entry.siteId)
                                }.getOrNull()
                            }
                        }
                    }
                }.awaitAll()
            }

            val validSpecs = fetchedSpecs.filterNotNull()
            failed = manifest.entries.size - validSpecs.size
            if (validSpecs.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("No valid site config JSON files found on GitHub")
                )
            }

            Result.success(
                GitHubSiteSyncPayload(
                    manifestVersion = manifest.version,
                    specs = validSpecs,
                    failedEntriesCount = failed
                )
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(GH_SYNC_TAG, "GitHub site config sync failed: ${e.message}")
            Result.failure(e)
        }
    }

    private fun executeGetString(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("Cache-Control", "no-cache")
            .header("User-Agent", "YorumlarAndroid/1.0")
            .get()
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@use null
            res.body?.string()?.takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    companion object {
        const val DEFAULT_REPO = "amorfati3272/yorumlar"
        const val DEFAULT_BRANCH = "main"
        const val DEFAULT_RAW_BASE_URL = "https://raw.githubusercontent.com/$DEFAULT_REPO/$DEFAULT_BRANCH/sites"
    }
}
