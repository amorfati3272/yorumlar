package com.example.data.network

import android.content.Context
import android.util.Log
import com.example.data.cloud.SiteSchemaIds
import com.example.data.local.ScrapingTargetDao
import com.example.data.local.ScrapingTargetEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private const val REGISTRY_TAG = "SiteConfigRegistry"
private const val CACHE_FILE_NAME = "site_configs_cache.json"

object SiteConfigSourceLabels {
    const val BUNDLED = "BUNDLED"
    const val GITHUB = "GITHUB"
    const val FIRESTORE = "FIRESTORE"
}

data class SiteRegistryUiState(
    val loadedCount: Int = 0,
    val activeSource: String = SiteConfigSourceLabels.BUNDLED,
    val manifestVersion: String = "1",
    val lastSyncedAt: Long = 0L,
    val isSyncing: Boolean = false,
    val githubRepo: String = "amorfati3272/yorumlar",
    val lastError: String? = null
)

object SiteConfigRegistry {
    private val rulesById = ConcurrentHashMap<String, SiteConfigSpec>()
    private val rulesByRootDomain = ConcurrentHashMap<String, SiteConfigSpec>()

    @Volatile
    private var initialized = false

    @Volatile
    private var cacheFile: File? = null

    private val _state = MutableStateFlow(SiteRegistryUiState())
    val state: StateFlow<SiteRegistryUiState> = _state.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val appCtx = context.applicationContext ?: context
            cacheFile = File(appCtx.filesDir, CACHE_FILE_NAME)
            val bundled = loadBundledFromAssets(appCtx)
            putSpecsInternal(bundled.specs)

            var activeSource = SiteConfigSourceLabels.BUNDLED
            var manifestVersion = bundled.version
            var lastSyncedAt = 0L

            val cached = readCacheFile()
            if (cached != null && cached.specs.isNotEmpty()) {
                val merged = mergeHigherOrEqualPriority(bundled.specs, cached.specs)
                putSpecsInternal(merged)
                activeSource = cached.source.ifBlank { SiteConfigSourceLabels.GITHUB }
                manifestVersion = cached.version.ifBlank { manifestVersion }
                lastSyncedAt = cached.syncedAt
            }

            _state.value = _state.value.copy(
                loadedCount = rulesById.size,
                activeSource = activeSource,
                manifestVersion = manifestVersion,
                lastSyncedAt = lastSyncedAt
            )
            initialized = true
        }
    }

    fun getRule(targetId: String, domain: String = "", sourceName: String = ""): SiteConfigSpec? {
        val cleanId = targetId.trim().lowercase(Locale.US)
        if (cleanId.isNotBlank()) {
            rulesById[cleanId]?.let { return it }
        }
        val cleanHost = SiteConfigSpec.sanitizeHost(domain)
        if (cleanHost.isNotBlank()) {
            val root = ScraperUtils.rootDomainOf(cleanHost)
            rulesByRootDomain[root]?.let { return it }
        }
        val normalized = SiteSchemaIds.normalizeSiteId(cleanId, domain, sourceName)
        return rulesById[normalized]
    }

    fun getAllRules(): List<SiteConfigSpec> = rulesById.values.sortedBy { it.siteId }

    fun setSyncing(syncing: Boolean, clearError: Boolean = true) {
        _state.value = _state.value.copy(
            isSyncing = syncing,
            lastError = if (clearError) null else _state.value.lastError
        )
    }

    fun setSyncError(message: String) {
        _state.value = _state.value.copy(
            isSyncing = false,
            lastError = message
        )
    }

    suspend fun applyRemoteConfigs(
        remoteSpecs: List<SiteConfigSpec>,
        sourceLabel: String,
        manifestVersion: String = "",
        targetDao: ScrapingTargetDao? = null
    ): DomainMergeReport {
        val currentMap = LinkedHashMap(rulesById)
        val accepted = ArrayList<SiteConfigSpec>(remoteSpecs.size)
        for (spec in remoteSpecs) {
            currentMap[spec.siteId] = spec
            accepted.add(spec)
        }
        putSpecsInternal(currentMap.values.toList())
        val now = System.currentTimeMillis()
        val effectiveVersion = manifestVersion.ifBlank { _state.value.manifestVersion }
        writeCacheFile(
            source = sourceLabel,
            version = effectiveVersion,
            syncedAt = now,
            specs = currentMap.values.toList()
        )
        val mergeReport = if (targetDao != null) {
            syncSpecsIntoTargets(targetDao, accepted)
        } else {
            DomainMergeReport()
        }
        _state.value = _state.value.copy(
            loadedCount = rulesById.size,
            activeSource = sourceLabel,
            manifestVersion = effectiveVersion,
            lastSyncedAt = now,
            isSyncing = false,
            lastError = null
        )
        return mergeReport
    }

    data class DomainMergeReport(
        val updatedCount: Int = 0,
        val insertedCount: Int = 0,
        val domainsChangedCount: Int = 0
    )

    suspend fun syncSpecsIntoTargets(
        targetDao: ScrapingTargetDao,
        specs: List<SiteConfigSpec>
    ): DomainMergeReport {
        if (specs.isEmpty()) return DomainMergeReport()
        val existingById = targetDao.getAllOnce().associateBy { it.id }
        var updatedCount = 0
        var insertedCount = 0
        var domainsChangedCount = 0

        for (spec in specs) {
            val cleanRemoteDomain = SiteConfigSpec.sanitizeHost(spec.activeDomain)
            if (cleanRemoteDomain.isBlank()) continue
            val existing = existingById[spec.siteId]
            if (existing == null) {
                targetDao.upsert(spec.toScrapingTargetEntity())
                insertedCount++
                continue
            }
            if (existing.isCustom) continue

            val domainChanged = !DomainHealthChecker.cleanHost(existing.activeDomain)
                .equals(DomainHealthChecker.cleanHost(cleanRemoteDomain), ignoreCase = true)
            val mergedCandidates = buildList {
                add(cleanRemoteDomain)
                spec.candidateDomains.map { SiteConfigSpec.sanitizeHost(it) }
                    .filter { it.isNotBlank() && !contains(it) }
                    .forEach { add(it) }
                existing.candidateDomainsCsv.split(",")
                    .map { SiteConfigSpec.sanitizeHost(it) }
                    .filter { it.isNotBlank() && !contains(it) }
                    .forEach { add(it) }
            }.distinct().joinToString(",")

            val newCats = spec.categories.filter { it.isNotBlank() }.joinToString(",")
                .ifBlank { existing.categoriesCsv }
            val newProtection = SiteConfigSpec.normalizeProtection(spec.protectionType)
            val newSearchTemplate = spec.searchPathTemplate.ifBlank { existing.searchPathTemplate }
            val newGroup = SiteConfigSpec.normalizeGroup(spec.sourceGroup)

            val updated = existing.copy(
                name = spec.name.ifBlank { existing.name },
                activeDomain = cleanRemoteDomain,
                candidateDomainsCsv = mergedCandidates,
                searchPathTemplate = newSearchTemplate,
                categoriesCsv = newCats,
                sourceGroup = newGroup,
                protectionType = newProtection,
                status = if (domainChanged) "UNKNOWN" else existing.status,
                hasValidCfCookie = if (domainChanged) false else existing.hasValidCfCookie
                // Preserve existing.isEnabled untouched!
            )
            if (updated != existing) {
                targetDao.upsert(updated)
                updatedCount++
                if (domainChanged) domainsChangedCount++
            }
        }
        return DomainMergeReport(
            updatedCount = updatedCount,
            insertedCount = insertedCount,
            domainsChangedCount = domainsChangedCount
        )
    }

    /** Intended for deterministic JVM/Robolectric unit tests. */
    fun overrideRulesForTest(specs: List<SiteConfigSpec>, sourceLabel: String = SiteConfigSourceLabels.BUNDLED) {
        rulesById.clear()
        rulesByRootDomain.clear()
        putSpecsInternal(specs)
        _state.value = _state.value.copy(
            loadedCount = rulesById.size,
            activeSource = sourceLabel
        )
        initialized = true
    }

    private fun putSpecsInternal(specs: List<SiteConfigSpec>) {
        rulesById.clear()
        rulesByRootDomain.clear()
        for (spec in specs) {
            rulesById[spec.siteId] = spec
            val root = ScraperUtils.rootDomainOf(spec.activeDomain)
            if (root.isNotBlank()) rulesByRootDomain[root] = spec
            for (cand in spec.candidateDomains) {
                val candRoot = ScraperUtils.rootDomainOf(cand)
                if (candRoot.isNotBlank()) rulesByRootDomain.putIfAbsent(candRoot, spec)
            }
        }
    }

    private fun mergeHigherOrEqualPriority(
        bundled: List<SiteConfigSpec>,
        remote: List<SiteConfigSpec>
    ): List<SiteConfigSpec> {
        val map = LinkedHashMap<String, SiteConfigSpec>()
        bundled.forEach { map[it.siteId] = it }
        remote.forEach { r ->
            val b = map[r.siteId]
            if (b == null || r.configVersion >= b.configVersion || r.activeDomain != b.activeDomain) {
                map[r.siteId] = r
            }
        }
        return map.values.toList()
    }

    private data class LoadedBundle(
        val version: String,
        val specs: List<SiteConfigSpec>
    )

    private fun loadBundledFromAssets(context: Context): LoadedBundle {
        val specs = mutableListOf<SiteConfigSpec>()
        var manifestVersion = "1"
        runCatching {
            val assets = context.assets
            val indexRaw = runCatching {
                assets.open("index.json").bufferedReader().use { it.readText() }
            }.getOrNull()
            val manifest = indexRaw?.let { SiteConfigIndexManifest.fromJsonString(it) }
            if (manifest != null) {
                manifestVersion = manifest.version
                for (entry in manifest.entries) {
                    runCatching {
                        assets.open(entry.file).bufferedReader().use { it.readText() }
                    }.getOrNull()?.let { raw ->
                        runCatching {
                            SiteConfigSpec.fromJson(JSONObject(raw), fallbackSiteId = entry.siteId)
                        }.getOrNull()?.let { specs.add(it) }
                    }
                }
            } else {
                for (folder in listOf("sites", "community")) {
                    val files = assets.list(folder).orEmpty()
                    for (fileName in files) {
                        if (!fileName.endsWith(".json")) continue
                        val fallbackId = fileName.removeSuffix(".json")
                        runCatching {
                            assets.open("$folder/$fileName").bufferedReader().use { it.readText() }
                        }.getOrNull()?.let { raw ->
                            runCatching {
                                SiteConfigSpec.fromJson(JSONObject(raw), fallbackSiteId = fallbackId)
                            }.getOrNull()?.let { specs.add(it) }
                        }
                    }
                }
            }
        }.onFailure { err ->
            Log.w(REGISTRY_TAG, "Failed reading bundled site assets: ${err.message}")
        }
        return LoadedBundle(version = manifestVersion, specs = specs)
    }

    private data class CachedSnapshot(
        val source: String,
        val version: String,
        val syncedAt: Long,
        val specs: List<SiteConfigSpec>
    )

    private fun readCacheFile(): CachedSnapshot? {
        val file = cacheFile ?: return null
        if (!file.exists()) return null
        return runCatching {
            val root = JSONObject(file.readText())
            val arr = root.optJSONArray("specs") ?: return@runCatching null
            val list = ArrayList<SiteConfigSpec>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                SiteConfigSpec.fromJson(obj)?.let { list.add(it) }
            }
            CachedSnapshot(
                source = root.optString("source", SiteConfigSourceLabels.GITHUB),
                version = root.optString("version", "1"),
                syncedAt = root.optLong("syncedAt", 0L),
                specs = list
            )
        }.getOrNull()
    }

    private fun writeCacheFile(
        source: String,
        version: String,
        syncedAt: Long,
        specs: List<SiteConfigSpec>
    ) {
        val file = cacheFile ?: return
        runCatching {
            val root = JSONObject().apply {
                put("source", source)
                put("version", version)
                put("syncedAt", syncedAt)
                put("specs", JSONArray().apply {
                    specs.forEach { put(it.toJson()) }
                })
            }
            file.writeText(root.toString())
        }.onFailure { err ->
            Log.w(REGISTRY_TAG, "Failed writing site config cache: ${err.message}")
        }
    }
}
