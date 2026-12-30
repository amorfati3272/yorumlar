package com.example.ui.viewmodel

import android.util.Log
import com.example.data.local.ScrapingTargetDao
import com.example.data.local.ScrapingTargetEntity
import com.example.data.local.SourceGroups
import com.example.data.local.UserPreferences
import com.example.data.local.YorumlarDatabase
import com.example.data.network.DiscoveredSiteCandidate
import com.example.data.network.DiscoveryScope
import com.example.data.network.DiscoveryUiState
import com.example.data.network.DomainCheckSummary
import com.example.data.network.DomainHealthChecker
import com.example.data.network.SiteConfigGitHubClient
import com.example.data.network.SiteConfigRegistry
import com.example.data.network.SiteConfigSourceLabels
import com.example.data.network.SiteDiscoveryScanner
import com.example.data.network.SiteRegistryUiState
import com.example.i18n.AppLanguage
import com.example.ui.components.requiresCloudflareVerification
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val SRC_TAG = "SourceSettingsController"

internal class SourceSettingsController(
    private val scope: CoroutineScope,
    private val targetDao: ScrapingTargetDao,
    private val domainChecker: DomainHealthChecker,
    private val discoveryScanner: SiteDiscoveryScanner = SiteDiscoveryScanner(),
    private val gitHubClient: SiteConfigGitHubClient = SiteConfigGitHubClient(),
    private val preferences: StateFlow<UserPreferences>,
    private val setStatusMessage: (String?) -> Unit
) {
    private val _isCheckingDomains = MutableStateFlow(false)
    val isCheckingDomains: StateFlow<Boolean> = _isCheckingDomains.asStateFlow()

    private val _domainSummary = MutableStateFlow<DomainCheckSummary?>(null)
    val domainSummary: StateFlow<DomainCheckSummary?> = _domainSummary.asStateFlow()

    private val _discoveryState = MutableStateFlow(DiscoveryUiState())
    val discoveryState: StateFlow<DiscoveryUiState> = _discoveryState.asStateFlow()

    val siteRegistryState: StateFlow<SiteRegistryUiState> = SiteConfigRegistry.state

    suspend fun bootstrapTargets(applyCommunityDefaultsOnce: Boolean = false) {
        targetDao.deleteByIds(YorumlarDatabase.removedScamTargetIds)
        targetDao.insertAllIgnore(YorumlarDatabase.defaultTargets())
        val bundledTargets = SiteConfigRegistry.getAllRules().map { it.toScrapingTargetEntity() }
        if (bundledTargets.isNotEmpty()) {
            targetDao.insertAllIgnore(bundledTargets)
        }
        val communityIds = setOf(
            "beyazperde", "sinemalar", "sinematurk", "eksisozluk", "boxofficeturkiye",
            "filmloverss", "kayiprihtim", "22dakika", "raninitv", "altyazi", "episodedergi"
        )
        val legacyDomainMigrations = mapOf(
            "dizibox" to (setOf("dizibox.so", "dizibox.tv", "dizibox.de") to Pair("dizibox.live", "dizibox.live,diziboxizle.com,dizibox.so,dizibox.tv,dizibox.de,dizibox.plus")),
            "diziyou" to (setOf("www.diziyou.co", "diziyou.co", "diziyou.love") to Pair("diziyou.love", "diziyou.love,diziyou.to,www.diziyou.co,diziyou.tv,diziyou.org")),
            "dizigom" to (setOf("dizigom1.com", "dizigom.org", "dizigom.tv") to Pair("dizigom2.biz", "dizigom2.biz,dizigom1.com,dizigom.tv,dizigom.org,dizigom.co")),
            "roketdizi" to (setOf("roketdizi.live") to Pair("roketdizi.life", "roketdizi.life,roketdizi.live,roketdizi.net,roketdizi.tv")),
            "dizimag" to (setOf("dizimag.co") to Pair("dizimag.eu", "dizimag.eu,dizimag.you,dizimag.co,dizimag.tv")),
            "filmmodu" to (setOf("filmmodu.nl", "filmmodu.cc") to Pair("filmmodu.cc", "filmmodu.cc,filmmodu16.com,filmmodu17.com,filmmodu18.com,filmmodu.nl,filmmodu.org")),
            "fullhdfilmizlesene" to (setOf("www.fullhdfilmizlesene.de", "fullhdfilmizlesene.de", "fullhdfilmizlesene.us") to Pair("www.fullhdfilmizlesene.so", "www.fullhdfilmizlesene.so,www.fullhdfilmizlesene.tv,www.fullhdfilmizlesene.de,fullhdfilmizlesene.us,www.fullhdfilmizlesene.pw")),
            "hdfilmizle" to (setOf("hdfilmizle.to", "www.hdfilmizle.to") to Pair("hdfilmizle.co", "hdfilmizle.co,hdfilmizle.to,www.hdfilmizle.to,hdfilmizle.life,hdfilmizle.pro")),
            "filmmakinesi" to (setOf("filmmakinesi.to", "filmmakinesi.de") to Pair("filmmakinesi.to", "filmmakinesi.to,filmmakinesi.de,filmmakinesi.io,filmmakinesi.so")),
            "bicaps" to (setOf("bicaps.net", "bicaps.org") to Pair("bicaps.live", "bicaps.live,bicaps.co,bicaps.net,bicaps.org")),
            "setfilmizle" to (setOf("setfilmizle.de", "setfilmizle.ltd", "setfilmizle.net") to Pair("setfilmizle.ltd", "setfilmizle.ltd,setfilmizle.co,setfilmizle.tv,setfilmizle.de,setfilmizle.org")),
            "selcukflix" to (setOf("selcukflix.com", "selcukflix.app", "selcukflix.net") to Pair("selcukflix.app", "selcukflix.app,selcukflix.live,selcukflix.tv,selcukflix.vip,selcukflix.net")),
            "asyafanatikleri" to (setOf("asyafanatikleri.com", "asyafanatikleri.vip", "asyafanatikleri.net") to Pair("asyafanatikleri.vip", "asyafanatikleri.vip,webdramaturkey2.com,asyafanatikleri.com,asyafanatikleri.net")),
            "hdfilmcehennemi" to (setOf("www.hdfilmcehennemi.is") to Pair("www.hdfilmcehennemi.is", "www.hdfilmcehennemi.is,hdfilmcehennemi.land,hdfilmcehennemi2.biz,hdfilmcehennemi.cx,hdfilmcehennemi.nl,hdfilmcehennemi.sh"))
        )

        targetDao.getAllOnce().forEach { t ->
            val domainMigration = legacyDomainMigrations[t.id]
            when {
                t.id in communityIds && t.sourceGroup != SourceGroups.COMMUNITY -> {
                    targetDao.upsert(t.copy(sourceGroup = SourceGroups.COMMUNITY))
                }
                t.id == "sezonlukdizi" && (t.activeDomain.contains("sezonlukdizi6") || t.activeDomain.contains("sezonlukdizi7")) -> {
                    targetDao.upsert(
                        t.copy(
                            activeDomain = "sezonlukdizi.cc",
                            candidateDomainsCsv = "sezonlukdizi.cc,sezonlukdizi.vip",
                            status = "UNKNOWN"
                        )
                    )
                }
                domainMigration != null && t.activeDomain.lowercase() in domainMigration.first &&
                    t.candidateDomainsCsv != domainMigration.second.second -> {
                    val (newDomain, newCsv) = domainMigration.second
                    val domainChanged = !t.activeDomain.equals(newDomain, ignoreCase = true)
                    targetDao.upsert(
                        t.copy(
                            activeDomain = newDomain,
                            candidateDomainsCsv = newCsv,
                            status = if (domainChanged) "UNKNOWN" else t.status,
                            hasValidCfCookie = if (domainChanged) false else t.hasValidCfCookie
                        )
                    )
                }
            }
        }
        if (applyCommunityDefaultsOnce) {
            targetDao.applyTraktLetterboxdCommunityDefaults()
        }
    }

    fun checkAllDomains() {
        runDomainCheck(targetIds = null)
    }

    fun syncSiteConfigsFromGitHub(silent: Boolean = false) {
        if (SiteConfigRegistry.state.value.isSyncing) return
        scope.launch {
            SiteConfigRegistry.setSyncing(true)
            val isTr = preferences.value.language == AppLanguage.TR
            try {
                val res = gitHubClient.fetchAllSiteConfigs()
                res.fold(
                    onSuccess = { payload ->
                        val report = SiteConfigRegistry.applyRemoteConfigs(
                            remoteSpecs = payload.specs,
                            sourceLabel = SiteConfigSourceLabels.GITHUB,
                            manifestVersion = payload.manifestVersion,
                            targetDao = targetDao
                        )
                        if (!silent) {
                            setStatusMessage(
                                if (isTr) {
                                    "GitHub'dan ${payload.specs.size} site kuralı eşitlendi (${report.domainsChangedCount} alan adı güncellendi, ${report.insertedCount} yeni)"
                                } else {
                                    "Synced ${payload.specs.size} site rules from GitHub (${report.domainsChangedCount} domains updated, ${report.insertedCount} new)"
                                }
                            )
                        }
                    },
                    onFailure = { err ->
                        val msg = err.localizedMessage ?: "GitHub sync failed"
                        SiteConfigRegistry.setSyncError(msg)
                        if (!silent) setStatusMessage(msg)
                    }
                )
            } catch (e: CancellationException) {
                SiteConfigRegistry.setSyncing(false, clearError = false)
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "GitHub sync failed"
                Log.w(SRC_TAG, "GitHub sync failed", e)
                SiteConfigRegistry.setSyncError(msg)
                if (!silent) setStatusMessage(msg)
            }
        }
    }

    fun repairTargetsByNames(siteNames: List<String>) {
        if (_isCheckingDomains.value) return
        scope.launch {
            val all = targetDao.getAllOnce()
            val wantedNames = siteNames.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
            val matchedIds = all.filter { target ->
                target.name.trim().lowercase() in wantedNames ||
                    target.status.equals("OFFLINE", ignoreCase = true)
            }.map { it.id }.toSet()
            runDomainCheck(targetIds = matchedIds.takeIf { it.isNotEmpty() })
        }
    }

    private fun runDomainCheck(targetIds: Set<String>?) {
        if (_isCheckingDomains.value) return
        scope.launch {
            _isCheckingDomains.value = true
            try {
                val summary = domainChecker.checkAndAutoUpdateAll(
                    findNewMirrors = true,
                    targetIds = targetIds
                )
                _domainSummary.value = summary
                val isTr = preferences.value.language == AppLanguage.TR
                val mirrorSuffix = if (summary.mirrorsFoundCount > 0) {
                    if (isTr) ", ${summary.mirrorsFoundCount} yeni ayna bulundu"
                    else ", ${summary.mirrorsFoundCount} new mirror(s) found"
                } else ""
                setStatusMessage(
                    if (isTr) "Alan adları denetlendi: ${summary.activeCount} aktif, ${summary.cloudflareCount} Cloudflare, ${summary.updatedDomainsCount} güncellendi$mirrorSuffix"
                    else "Checked domains: ${summary.activeCount} active, ${summary.cloudflareCount} Cloudflare, ${summary.updatedDomainsCount} updated$mirrorSuffix"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(SRC_TAG, "Domain check failed", e)
                setStatusMessage(e.localizedMessage)
            } finally {
                _isCheckingDomains.value = false
            }
        }
    }

    fun toggleTargetEnabled(id: String, enabled: Boolean) {
        scope.launch {
            targetDao.setEnabled(id, enabled)
            if (enabled) {
                val target = targetDao.getAllOnce().find { it.id == id }
                if (target != null && target.requiresCloudflareVerification()) {
                    val isTr = preferences.value.language == AppLanguage.TR
                    setStatusMessage(
                        if (isTr) "${target.name} aktif — taramada kullanılması için doğrulama görevini tamamlayın"
                        else "${target.name} enabled — complete verification task to include in scans"
                    )
                }
            }
        }
    }

    fun setAllTargetsEnabled(targetIds: List<String>, enabled: Boolean) {
        if (targetIds.isEmpty()) return
        scope.launch {
            targetDao.setEnabledForIds(targetIds, enabled)
            if (enabled) {
                val all = targetDao.getAllOnce().filter { it.id in targetIds }
                val pendingCf = all.count { it.requiresCloudflareVerification() }
                if (pendingCf > 0) {
                    val isTr = preferences.value.language == AppLanguage.TR
                    setStatusMessage(
                        if (isTr) "${all.size} kaynak aktif ($pendingCf site doğrulama bekliyor)"
                        else "${all.size} sources active ($pendingCf awaiting verification)"
                    )
                }
            }
        }
    }

    fun addCustomTarget(name: String, domain: String, searchPath: String, sourceGroup: String) {
        val cleanDomain = domain.trim().removePrefix("https://").removePrefix("http://").trimEnd('/')
        if (cleanDomain.isBlank()) return
        scope.launch {
            val entity = ScrapingTargetEntity(
                id = "custom_${cleanDomain.hashCode()}",
                name = name.ifBlank { cleanDomain },
                activeDomain = cleanDomain,
                candidateDomainsCsv = cleanDomain,
                searchPathTemplate = searchPath.ifBlank { "/?s={query}" },
                categoriesCsv = if (sourceGroup == SourceGroups.COMMUNITY) "Topluluk,Özel" else "Özel",
                sourceGroup = sourceGroup,
                protectionType = "NONE",
                status = "UNKNOWN",
                isEnabled = true,
                isCustom = true
            )
            targetDao.upsert(entity)
            domainChecker.probeSingleTarget(entity)
        }
    }

    fun updateTargetDomain(id: String, newDomain: String) {
        val cleanDomain = newDomain.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('/')
        if (cleanDomain.isBlank()) return
        scope.launch {
            targetDao.updateDomain(id, cleanDomain)
            val updated = targetDao.getAllOnce().find { it.id == id }
            if (updated != null) {
                domainChecker.probeSingleTarget(updated)
            }
        }
    }

    fun deleteTarget(id: String) {
        scope.launch { targetDao.deleteById(id) }
    }

    fun discoverNewSites(discoveryScope: DiscoveryScope, seedTitle: String) {
        if (_discoveryState.value.isScanning) return
        scope.launch {
            _discoveryState.value = _discoveryState.value.copy(
                isScanning = true,
                scope = discoveryScope,
                errorMessage = null
            )
            val isTr = preferences.value.language == AppLanguage.TR
            try {
                val existing = targetDao.getAllOnce()
                val result = discoveryScanner.discoverActiveSites(
                    scope = discoveryScope,
                    seedTitle = seedTitle,
                    existingTargets = existing
                )
                val msg = when {
                    result.searchBlocked -> if (isTr) "Arama motoru geçici olarak yanıt vermedi. Biraz sonra tekrar deneyin." else "Search engine temporarily blocked or empty. Try again shortly."
                    result.candidates.isEmpty() -> if (isTr) "Yeni aktif aday site bulunamadı." else "No new active candidate sites found."
                    else -> null
                }
                _discoveryState.value = DiscoveryUiState(
                    isScanning = false,
                    scope = discoveryScope,
                    candidates = result.candidates,
                    lastResultSummary = result,
                    errorMessage = msg
                )
                if (result.candidates.isNotEmpty()) {
                    val withHits = result.candidates.count { it.parsedCommentCount > 0 }
                    setStatusMessage(
                        if (isTr) "${result.candidates.size} aday site bulundu ($withHits yorum doğrulandı)"
                        else "Found ${result.candidates.size} candidate site(s) ($withHits verified with comments)"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(SRC_TAG, "Site discovery failed", e)
                _discoveryState.value = _discoveryState.value.copy(
                    isScanning = false,
                    errorMessage = e.localizedMessage
                        ?: if (isTr) "Site keşfi başarısız oldu." else "Site discovery failed."
                )
            }
        }
    }

    fun addDiscoveredSite(candidate: DiscoveredSiteCandidate) {
        val cleanDomain = DomainHealthChecker.cleanHost(candidate.domain)
        if (cleanDomain.isBlank()) return
        scope.launch {
            val isCf = candidate.protectionType.equals("CLOUDFLARE", ignoreCase = true)
            val entity = ScrapingTargetEntity(
                id = "disc_${cleanDomain.hashCode()}",
                name = candidate.suggestedName.ifBlank { cleanDomain },
                activeDomain = cleanDomain,
                candidateDomainsCsv = cleanDomain,
                searchPathTemplate = candidate.searchPathTemplate.ifBlank { "/?s={query}" },
                categoriesCsv = candidate.categoriesCsv.ifBlank { "Keşif" },
                sourceGroup = candidate.sourceGroup,
                protectionType = if (isCf) "CLOUDFLARE" else "NONE",
                status = if (isCf) "CLOUDFLARE" else "ACTIVE",
                hasValidCfCookie = false,
                isEnabled = true,
                isCustom = true,
                lastCheckedAt = System.currentTimeMillis()
            )
            targetDao.upsert(entity)
            _discoveryState.value = _discoveryState.value.copy(
                candidates = _discoveryState.value.candidates.filterNot { it.domain == candidate.domain }
            )
            val isTr = preferences.value.language == AppLanguage.TR
            setStatusMessage(
                if (isTr) {
                    if (isCf) "${entity.name} eklendi — tarama için Cloudflare doğrulamasını tamamlayın"
                    else "${entity.name} eklendi ve aktif edildi"
                } else {
                    if (isCf) "${entity.name} added — complete Cloudflare verification to scan"
                    else "${entity.name} added and enabled"
                }
            )
        }
    }

    fun dismissDiscoveredSite(domain: String) {
        _discoveryState.value = _discoveryState.value.copy(
            candidates = _discoveryState.value.candidates.filterNot { it.domain == domain }
        )
    }
}
