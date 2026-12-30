package com.example.data.network

import com.example.data.cloud.SiteSchemaIds
import com.example.data.local.ScrapingTargetEntity
import com.example.data.local.SourceGroups
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

object SiteFetchModes {
    const val STATIC_HTML = "STATIC_HTML"
    const val WEBVIEW_CLICK_AND_SCROLL = "WEBVIEW_CLICK_AND_SCROLL"
    const val AJAX_GET = "AJAX_GET"
    const val AJAX_POST = "AJAX_POST"
    const val WP_REST = "WP_REST"
    const val DISQUS = "DISQUS"

    val ALL = setOf(
        STATIC_HTML,
        WEBVIEW_CLICK_AND_SCROLL,
        AJAX_GET,
        AJAX_POST,
        WP_REST,
        DISQUS
    )
}

data class SiteConfigSpec(
    val siteId: String,
    val name: String,
    val sourceGroup: String = SourceGroups.STREAMING,
    val categories: List<String> = emptyList(),
    val activeDomain: String,
    val candidateDomains: List<String> = emptyList(),
    val protectionType: String = "NONE",
    val defaultEnabled: Boolean = true,
    val fetchMode: String = SiteFetchModes.STATIC_HTML,
    val searchMethod: String = "GET",
    val searchPathTemplate: String = "/?s={query}",
    val searchFormParam: String = "s",
    val resultLinkSelector: String = "",
    val episodeLinkSelector: String = "",
    val clickBeforeParseSelector: String = "",
    val ajaxUrlTemplate: String = "",
    val ajaxPostIdRegex: String = "",
    val commentItemSelector: String = "",
    val authorSelector: String = "",
    val bodySelector: String = "",
    val dateSelector: String = "",
    val dateAttr: String = "",
    val likesSelector: String = "",
    val likesAttr: String = "",
    val ratingSelector: String = "",
    val spoilerSelector: String = "",
    val nextPageSelector: String = "",
    val stripSelectors: List<String> = emptyList(),
    val minCommentLength: Int = 12,
    val configVersion: Int = 1,
    val notes: String = ""
) {
    fun toScrapingTargetEntity(): ScrapingTargetEntity {
        val cleanActive = sanitizeHost(activeDomain)
        val mergedCandidates = (listOf(cleanActive) + candidateDomains.map(::sanitizeHost))
            .filter { it.isNotBlank() }
            .distinct()
        return ScrapingTargetEntity(
            id = siteId,
            name = name.ifBlank { cleanActive },
            activeDomain = cleanActive,
            candidateDomainsCsv = mergedCandidates.joinToString(","),
            searchPathTemplate = searchPathTemplate.ifBlank { "/?s={query}" },
            categoriesCsv = categories.filter { it.isNotBlank() }.joinToString(","),
            sourceGroup = normalizeGroup(sourceGroup),
            protectionType = normalizeProtection(protectionType),
            status = "UNKNOWN",
            isEnabled = defaultEnabled,
            isCustom = false
        )
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("siteId", siteId)
        put("name", name)
        put("sourceGroup", normalizeGroup(sourceGroup))
        put("categories", JSONArray(categories))
        put("activeDomain", sanitizeHost(activeDomain))
        put("candidateDomains", JSONArray(candidateDomains.map(::sanitizeHost).filter { it.isNotBlank() }.distinct()))
        put("protectionType", normalizeProtection(protectionType))
        put("defaultEnabled", defaultEnabled)
        put("fetchMode", normalizeFetchMode(fetchMode))
        put("searchMethod", if (searchMethod.equals("POST", ignoreCase = true)) "POST" else "GET")
        put("searchPathTemplate", searchPathTemplate)
        put("searchFormParam", searchFormParam)
        put("resultLinkSelector", resultLinkSelector)
        put("episodeLinkSelector", episodeLinkSelector)
        put("clickBeforeParseSelector", clickBeforeParseSelector)
        put("ajaxUrlTemplate", ajaxUrlTemplate)
        put("ajaxPostIdRegex", ajaxPostIdRegex)
        put("commentItemSelector", commentItemSelector)
        put("authorSelector", authorSelector)
        put("bodySelector", bodySelector)
        put("dateSelector", dateSelector)
        put("dateAttr", dateAttr)
        put("likesSelector", likesSelector)
        put("likesAttr", likesAttr)
        put("ratingSelector", ratingSelector)
        put("spoilerSelector", spoilerSelector)
        put("nextPageSelector", nextPageSelector)
        put("stripSelectors", JSONArray(stripSelectors))
        put("minCommentLength", minCommentLength.coerceIn(6, 100))
        put("configVersion", configVersion.coerceAtLeast(1))
        put("notes", notes)
    }

    companion object {
        fun sanitizeHost(raw: String): String {
            val cleaned = raw.trim()
                .lowercase(Locale.US)
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore("/")
                .substringBefore("?")
                .substringBefore("#")
                .trim()
            if (cleaned.isBlank() || !cleaned.contains(".") || cleaned.contains(" ") || cleaned.length > 120) {
                return ""
            }
            if (cleaned == "localhost" || cleaned.startsWith("127.") || cleaned.startsWith("10.")) {
                return ""
            }
            return cleaned
        }

        fun normalizeGroup(raw: String): String = when (raw.trim().uppercase(Locale.US)) {
            SourceGroups.COMMUNITY -> SourceGroups.COMMUNITY
            SourceGroups.CUSTOM -> SourceGroups.CUSTOM
            else -> SourceGroups.STREAMING
        }

        fun normalizeProtection(raw: String): String =
            if (raw.trim().equals("CLOUDFLARE", ignoreCase = true)) "CLOUDFLARE" else "NONE"

        fun normalizeFetchMode(raw: String): String {
            val upper = raw.trim().uppercase(Locale.US)
            return if (upper in SiteFetchModes.ALL) upper else SiteFetchModes.STATIC_HTML
        }

        fun fromJson(obj: JSONObject, fallbackSiteId: String = ""): SiteConfigSpec? {
            val rawId = obj.optString("siteId", fallbackSiteId).trim().lowercase(Locale.US)
            val safeId = SiteSchemaIds.normalizeSiteId(rawId, rawId, rawId)
            if (safeId.isBlank() || safeId == "generic_site") {
                if (!rawId.matches(Regex("^[a-z0-9_\\-]{1,48}$"))) return null
            }
            val finalId = if (rawId.matches(Regex("^[a-z0-9_\\-]{1,48}$"))) rawId else safeId
            val active = sanitizeHost(obj.optString("activeDomain", ""))
            if (active.isBlank()) return null

            val candidates = parseStringArray(obj.optJSONArray("candidateDomains"))
                .map(::sanitizeHost)
                .filter { it.isNotBlank() }
                .let { list -> (listOf(active) + list).distinct() }

            val categories = parseStringArray(obj.optJSONArray("categories"))
            val stripSelectors = parseStringArray(obj.optJSONArray("stripSelectors"))

            return SiteConfigSpec(
                siteId = finalId,
                name = obj.optString("name", active).trim().take(80).ifBlank { active },
                sourceGroup = normalizeGroup(obj.optString("sourceGroup", SourceGroups.STREAMING)),
                categories = categories,
                activeDomain = active,
                candidateDomains = candidates,
                protectionType = normalizeProtection(obj.optString("protectionType", "NONE")),
                defaultEnabled = obj.optBoolean("defaultEnabled", true),
                fetchMode = normalizeFetchMode(obj.optString("fetchMode", SiteFetchModes.STATIC_HTML)),
                searchMethod = if (obj.optString("searchMethod", "GET").equals("POST", true)) "POST" else "GET",
                searchPathTemplate = obj.optString("searchPathTemplate", "/?s={query}").trim().take(240)
                    .ifBlank { "/?s={query}" },
                searchFormParam = obj.optString("searchFormParam", "s").trim().take(40).ifBlank { "s" },
                resultLinkSelector = obj.optString("resultLinkSelector", "").trim().take(320),
                episodeLinkSelector = obj.optString("episodeLinkSelector", "").trim().take(320),
                clickBeforeParseSelector = obj.optString("clickBeforeParseSelector", "").trim().take(240),
                ajaxUrlTemplate = obj.optString("ajaxUrlTemplate", "").trim().take(320),
                ajaxPostIdRegex = obj.optString("ajaxPostIdRegex", "").trim().take(200),
                commentItemSelector = obj.optString("commentItemSelector", "").trim().take(480),
                authorSelector = obj.optString("authorSelector", "").trim().take(360),
                bodySelector = obj.optString("bodySelector", "").trim().take(360),
                dateSelector = obj.optString("dateSelector", "").trim().take(360),
                dateAttr = obj.optString("dateAttr", "").trim().take(80),
                likesSelector = obj.optString("likesSelector", "").trim().take(360),
                likesAttr = obj.optString("likesAttr", "").trim().take(80),
                ratingSelector = obj.optString("ratingSelector", "").trim().take(360),
                spoilerSelector = obj.optString("spoilerSelector", "").trim().take(360),
                nextPageSelector = obj.optString("nextPageSelector", "").trim().take(360),
                stripSelectors = stripSelectors,
                minCommentLength = obj.optInt("minCommentLength", 12).coerceIn(6, 100),
                configVersion = obj.optInt("configVersion", 1).coerceAtLeast(1),
                notes = obj.optString("notes", "").trim().take(240)
            )
        }

        private fun parseStringArray(arr: JSONArray?): List<String> {
            if (arr == null) return emptyList()
            val out = ArrayList<String>(arr.length())
            for (i in 0 until minOf(arr.length(), 40)) {
                val item = arr.optString(i, "").trim()
                if (item.isNotBlank()) out.add(item)
            }
            return out
        }
    }
}

data class SiteConfigIndexEntry(
    val siteId: String,
    val file: String,
    val name: String = "",
    val sourceGroup: String = SourceGroups.STREAMING,
    val activeDomain: String = "",
    val configVersion: Int = 1
)

data class SiteConfigIndexManifest(
    val schemaVersion: Int = 1,
    val version: String = "1",
    val repo: String = "amorfati3272/yorumlar",
    val entries: List<SiteConfigIndexEntry> = emptyList()
) {
    companion object {
        fun fromJsonString(raw: String): SiteConfigIndexManifest? = runCatching {
            val obj = JSONObject(raw)
            val arr = obj.optJSONArray("sites") ?: return@runCatching null
            val entries = ArrayList<SiteConfigIndexEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val siteId = item.optString("siteId", "").trim().lowercase(Locale.US)
                if (siteId.isBlank() || !siteId.matches(Regex("^[a-z0-9_\\-]{1,48}$"))) continue
                val sourceGroup = item.optString("sourceGroup", SourceGroups.STREAMING)
                val defaultFolder = if (sourceGroup.equals(SourceGroups.COMMUNITY, ignoreCase = true)) {
                    "community"
                } else {
                    "sites"
                }
                val defaultFile = "$defaultFolder/$siteId.json"
                val file = item.optString("file", defaultFile).trim()
                    .removePrefix("/")
                entries.add(
                    SiteConfigIndexEntry(
                        siteId = siteId,
                        file = if (file.isBlank() || file.contains("..")) defaultFile else file,
                        name = item.optString("name", ""),
                        sourceGroup = sourceGroup,
                        activeDomain = item.optString("activeDomain", ""),
                        configVersion = item.optInt("configVersion", 1).coerceAtLeast(1)
                    )
                )
            }
            SiteConfigIndexManifest(
                schemaVersion = obj.optInt("schemaVersion", 1),
                version = obj.optString("version", "1"),
                repo = obj.optString("repo", "amorfati3272/yorumlar"),
                entries = entries
            )
        }.getOrNull()
    }
}
