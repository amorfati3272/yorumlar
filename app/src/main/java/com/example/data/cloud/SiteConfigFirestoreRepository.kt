package com.example.data.cloud

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.data.network.SiteConfigSpec
import com.example.data.network.SiteFetchModes
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class SiteConfigRecord(
    @DocumentId val id: String = "",
    val siteId: String = "",
    val name: String = "",
    val sourceGroup: String = "STREAMING",
    val categories: List<String> = emptyList(),
    val activeDomain: String = "",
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
    val notes: String = "",
    val contributorUid: String = "",
    val visibility: String = "public",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toSpec(): SiteConfigSpec? {
        val cleanId = siteId.ifBlank { id }.trim().lowercase()
        val cleanDomain = SiteConfigSpec.sanitizeHost(activeDomain)
        if (cleanId.isBlank() || cleanDomain.isBlank()) return null
        return SiteConfigSpec(
            siteId = cleanId,
            name = name.ifBlank { cleanDomain },
            sourceGroup = SiteConfigSpec.normalizeGroup(sourceGroup),
            categories = categories.filter { it.isNotBlank() }.take(12),
            activeDomain = cleanDomain,
            candidateDomains = candidateDomains.map { SiteConfigSpec.sanitizeHost(it) }
                .filter { it.isNotBlank() }
                .let { (listOf(cleanDomain) + it).distinct() },
            protectionType = SiteConfigSpec.normalizeProtection(protectionType),
            defaultEnabled = defaultEnabled,
            fetchMode = SiteConfigSpec.normalizeFetchMode(fetchMode),
            searchMethod = if (searchMethod.equals("POST", true)) "POST" else "GET",
            searchPathTemplate = searchPathTemplate.ifBlank { "/?s={query}" },
            searchFormParam = searchFormParam.ifBlank { "s" },
            resultLinkSelector = resultLinkSelector,
            episodeLinkSelector = episodeLinkSelector,
            clickBeforeParseSelector = clickBeforeParseSelector,
            ajaxUrlTemplate = ajaxUrlTemplate,
            ajaxPostIdRegex = ajaxPostIdRegex,
            commentItemSelector = commentItemSelector,
            authorSelector = authorSelector,
            bodySelector = bodySelector,
            dateSelector = dateSelector,
            dateAttr = dateAttr,
            likesSelector = likesSelector,
            likesAttr = likesAttr,
            ratingSelector = ratingSelector,
            spoilerSelector = spoilerSelector,
            nextPageSelector = nextPageSelector,
            stripSelectors = stripSelectors.filter { it.isNotBlank() }.take(30),
            minCommentLength = minCommentLength.coerceIn(6, 100),
            configVersion = configVersion.coerceAtLeast(1),
            notes = notes
        )
    }
}

class SiteConfigFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Google Sign-In required to access Firestore site configs.")

    /**
     * Fetches public `/site_configs/{siteId}` entries matching Firestore security rules
     * (`whereEqualTo("visibility", "public")`).
     */
    suspend fun fetchPublicSiteConfigs(limitCount: Long = 150L): Result<List<SiteConfigSpec>> {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            return Result.failure(IllegalStateException("Google Sign-In required"))
        }
        return try {
            val snap = db.collection("site_configs")
                .whereEqualTo("visibility", "public")
                .limit(limitCount)
                .get()
                .await()
            val specs = snap.documents.mapNotNull { doc ->
                runCatching { doc.toObject(SiteConfigRecord::class.java)?.toSpec() }.getOrNull()
            }
            Result.success(specs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "site_configs")
            Result.failure(e)
        }
    }

    /**
     * Publishes or updates a user-contributed site config at `/site_configs/{siteId}` when owned by caller
     * or newly contributed.
     */
    suspend fun publishSiteConfig(spec: SiteConfigSpec): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val safeSiteId = spec.siteId.trim().lowercase()
        val path = "site_configs/$safeSiteId"
        return try {
            val docRef = db.collection("site_configs").document(safeSiteId)
            val existing = docRef.get().await()
            val cleanDomain = SiteConfigSpec.sanitizeHost(spec.activeDomain)
            val safeCandidates = (listOf(cleanDomain) + spec.candidateDomains.map { SiteConfigSpec.sanitizeHost(it) })
                .filter { it.isNotBlank() }
                .distinct()
                .take(20)
            val safeCats = spec.categories.filter { it.isNotBlank() }.take(12)
            val safeStrip = spec.stripSelectors.filter { it.isNotBlank() }.take(30)

            if (!existing.exists()) {
                val payload = mapOf(
                    "siteId" to safeSiteId,
                    "name" to spec.name.ifBlank { cleanDomain }.take(80),
                    "sourceGroup" to SiteConfigSpec.normalizeGroup(spec.sourceGroup),
                    "categories" to safeCats,
                    "activeDomain" to cleanDomain,
                    "candidateDomains" to safeCandidates,
                    "protectionType" to SiteConfigSpec.normalizeProtection(spec.protectionType),
                    "defaultEnabled" to spec.defaultEnabled,
                    "fetchMode" to SiteConfigSpec.normalizeFetchMode(spec.fetchMode),
                    "searchMethod" to (if (spec.searchMethod.equals("POST", true)) "POST" else "GET"),
                    "searchPathTemplate" to spec.searchPathTemplate.ifBlank { "/?s={query}" }.take(240),
                    "searchFormParam" to spec.searchFormParam.ifBlank { "s" }.take(40),
                    "resultLinkSelector" to spec.resultLinkSelector.take(320),
                    "episodeLinkSelector" to spec.episodeLinkSelector.take(320),
                    "clickBeforeParseSelector" to spec.clickBeforeParseSelector.take(240),
                    "ajaxUrlTemplate" to spec.ajaxUrlTemplate.take(320),
                    "ajaxPostIdRegex" to spec.ajaxPostIdRegex.take(200),
                    "commentItemSelector" to spec.commentItemSelector.take(480),
                    "authorSelector" to spec.authorSelector.take(360),
                    "bodySelector" to spec.bodySelector.take(360),
                    "dateSelector" to spec.dateSelector.take(360),
                    "dateAttr" to spec.dateAttr.take(80),
                    "likesSelector" to spec.likesSelector.take(360),
                    "likesAttr" to spec.likesAttr.take(80),
                    "ratingSelector" to spec.ratingSelector.take(360),
                    "spoilerSelector" to spec.spoilerSelector.take(360),
                    "nextPageSelector" to spec.nextPageSelector.take(360),
                    "stripSelectors" to safeStrip,
                    "minCommentLength" to spec.minCommentLength.coerceIn(6, 100),
                    "configVersion" to spec.configVersion.coerceAtLeast(1),
                    "notes" to spec.notes.take(240),
                    "contributorUid" to uid,
                    "visibility" to "public",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else if (existing.getString("contributorUid") == uid) {
                val updateMap = mapOf(
                    "name" to spec.name.ifBlank { cleanDomain }.take(80),
                    "categories" to safeCats,
                    "activeDomain" to cleanDomain,
                    "candidateDomains" to safeCandidates,
                    "protectionType" to SiteConfigSpec.normalizeProtection(spec.protectionType),
                    "fetchMode" to SiteConfigSpec.normalizeFetchMode(spec.fetchMode),
                    "searchMethod" to (if (spec.searchMethod.equals("POST", true)) "POST" else "GET"),
                    "searchPathTemplate" to spec.searchPathTemplate.ifBlank { "/?s={query}" }.take(240),
                    "searchFormParam" to spec.searchFormParam.ifBlank { "s" }.take(40),
                    "resultLinkSelector" to spec.resultLinkSelector.take(320),
                    "episodeLinkSelector" to spec.episodeLinkSelector.take(320),
                    "clickBeforeParseSelector" to spec.clickBeforeParseSelector.take(240),
                    "ajaxUrlTemplate" to spec.ajaxUrlTemplate.take(320),
                    "ajaxPostIdRegex" to spec.ajaxPostIdRegex.take(200),
                    "commentItemSelector" to spec.commentItemSelector.take(480),
                    "authorSelector" to spec.authorSelector.take(360),
                    "bodySelector" to spec.bodySelector.take(360),
                    "dateSelector" to spec.dateSelector.take(360),
                    "dateAttr" to spec.dateAttr.take(80),
                    "likesSelector" to spec.likesSelector.take(360),
                    "likesAttr" to spec.likesAttr.take(80),
                    "ratingSelector" to spec.ratingSelector.take(360),
                    "spoilerSelector" to spec.spoilerSelector.take(360),
                    "nextPageSelector" to spec.nextPageSelector.take(360),
                    "stripSelectors" to safeStrip,
                    "minCommentLength" to spec.minCommentLength.coerceIn(6, 100),
                    "configVersion" to spec.configVersion.coerceAtLeast(1),
                    "notes" to spec.notes.take(240),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
