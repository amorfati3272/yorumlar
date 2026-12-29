package com.example.ui.viewmodel

import android.util.Log
import com.example.data.local.ScrapingTargetDao
import com.example.data.local.ScrapingTargetEntity
import com.example.data.local.SourceGroups
import com.example.data.local.UserPreferences
import com.example.data.local.YorumlarDatabase
import com.example.data.network.DomainCheckSummary
import com.example.data.network.DomainHealthChecker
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
    private val preferences: StateFlow<UserPreferences>,
    private val setStatusMessage: (String?) -> Unit
) {
    private val _isCheckingDomains = MutableStateFlow(false)
    val isCheckingDomains: StateFlow<Boolean> = _isCheckingDomains.asStateFlow()

    private val _domainSummary = MutableStateFlow<DomainCheckSummary?>(null)
    val domainSummary: StateFlow<DomainCheckSummary?> = _domainSummary.asStateFlow()

    suspend fun bootstrapTargets(applyCommunityDefaultsOnce: Boolean = false) {
        targetDao.deleteByIds(YorumlarDatabase.removedScamTargetIds)
        targetDao.insertAllIgnore(YorumlarDatabase.defaultTargets())
        val communityIds = setOf(
            "beyazperde", "sinemalar", "sinematurk", "eksisozluk", "boxofficeturkiye",
            "filmloverss", "kayiprihtim", "22dakika", "raninitv", "altyazi", "episodedergi"
        )
        targetDao.getAllOnce().forEach { t ->
            if (t.id in communityIds && t.sourceGroup != SourceGroups.COMMUNITY) {
                targetDao.upsert(t.copy(sourceGroup = SourceGroups.COMMUNITY))
            } else if (t.id == "sezonlukdizi" && (t.activeDomain.contains("sezonlukdizi6") || t.activeDomain.contains("sezonlukdizi7"))) {
                targetDao.upsert(
                    t.copy(
                        activeDomain = "sezonlukdizi.cc",
                        candidateDomainsCsv = "sezonlukdizi.cc,sezonlukdizi.vip",
                        status = "UNKNOWN"
                    )
                )
            }
        }
        if (applyCommunityDefaultsOnce) {
            targetDao.applyTraktLetterboxdCommunityDefaults()
        }
    }

    fun checkAllDomains() {
        scope.launch {
            _isCheckingDomains.value = true
            try {
                val summary = domainChecker.checkAndAutoUpdateAll()
                _domainSummary.value = summary
                val isTr = preferences.value.language == AppLanguage.TR
                setStatusMessage(
                    if (isTr) "Alan adları denetlendi: ${summary.activeCount} aktif, ${summary.cloudflareCount} Cloudflare, ${summary.updatedDomainsCount} güncellendi"
                    else "Checked domains: ${summary.activeCount} active, ${summary.cloudflareCount} Cloudflare, ${summary.updatedDomainsCount} updated"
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
}
