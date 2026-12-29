package com.example.data.cloud

import android.content.Context
import com.example.R
import com.example.data.local.AggregatedCommentEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SharedCommentRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    // Convenience constructor resolving the provisioned custom database ID
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing shared comments.")

    fun currentUserIdOrNull(): String? = auth.currentUser?.uid?.takeIf { it.isNotBlank() }

    /**
     * Real-time shared comments stream for one site and title.
     * Matches `allow list` rules strictly via `whereEqualTo("visibility", "shared")`.
     */
    fun observeSiteCommentsForMedia(
        siteId: String,
        mediaTitle: String,
        imdbId: String? = null
    ): Flow<List<ParsedSiteComment>> = flow {
        requireUserId()
        val safeSiteId = SiteSchemaIds.normalizeSiteId(siteId, siteId, siteId)
        val mediaKey = SiteSchemaIds.normalizeMediaKey(mediaTitle, imdbId)
        val path = "site_comments/$safeSiteId/entries"
        emitAll(
            db.collection("site_comments")
                .document(safeSiteId)
                .collection("entries")
                .whereEqualTo("visibility", "shared")
                .whereEqualTo("mediaKey", mediaKey)
                .limit(30)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        SiteCommentReader.readSnapshot(doc)
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser != null) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Pulls shared comments across all specified site partitions for a movie/show and
     * normalizes every site's different layout fields via [SiteCommentReader].
     */
    suspend fun fetchSharedCommentsAcrossSites(
        siteIds: List<String>,
        mediaTitle: String,
        imdbId: String? = null,
        perSiteLimit: Long = 20L
    ): Result<List<ParsedSiteComment>> {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            return Result.failure(IllegalStateException("Google Sign-In required"))
        }
        val mediaKey = SiteSchemaIds.normalizeMediaKey(mediaTitle, imdbId)
        val normalizedSites = siteIds
            .map { SiteSchemaIds.normalizeSiteId(it, it, it) }
            .distinct()
            .ifEmpty { SiteSchemaIds.KNOWN_SITE_IDS }

        return try {
            val allParsed = coroutineScope {
                normalizedSites.map { siteId ->
                    async {
                        val path = "site_comments/$siteId/entries"
                        try {
                            val snap = db.collection("site_comments")
                                .document(siteId)
                                .collection("entries")
                                .whereEqualTo("visibility", "shared")
                                .whereEqualTo("mediaKey", mediaKey)
                                .limit(perSiteLimit)
                                .get()
                                .await()
                            snap.documents.mapNotNull { doc ->
                                SiteCommentReader.readSnapshot(doc)
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            handleFirestoreError(e, OperationType.LIST, path)
                            emptyList()
                        }
                    }
                }.awaitAll().flatten()
            }
            val unique = allParsed
                .distinctBy { "${it.siteId}:${it.id}" }
                .sortedByDescending { it.timestampMs }
            Result.success(unique)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "site_comments")
            Result.failure(e)
        }
    }

    /**
     * Uploads comments into their respective `/site_comments/{siteId}/entries/{entryId}` partition.
     * Existing entries contributed by another user are skipped so `createdAt` and ownership remain intact.
     */
    suspend fun uploadComments(
        comments: List<AggregatedCommentEntity>,
        imdbIdByTitle: Map<String, String> = emptyMap()
    ): Result<Int> {
        if (comments.isEmpty()) return Result.success(0)
        return try {
            val uid = requireUserId()
            var uploadedCount = 0
            val uniqueComments = comments.distinctBy { it.id }.take(60)
            for (comment in uniqueComments) {
                val matchedImdb = imdbIdByTitle[comment.mediaTitle.lowercase()]
                val (keyPair, payload) = comment.toSiteCommentCreateMap(
                    contributorUid = uid,
                    imdbId = matchedImdb
                )
                val (siteId, entryId) = keyPair
                val docRef = db.collection("site_comments")
                    .document(siteId)
                    .collection("entries")
                    .document(entryId)
                try {
                    val existing = docRef.get().await()
                    if (!existing.exists()) {
                        docRef.set(payload).await()
                        uploadedCount++
                    } else if (existing.getString("contributorUid") == uid) {
                        val updatePayload = buildUpdateMap(payload)
                        docRef.update(updatePayload).await()
                        uploadedCount++
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    handleFirestoreError(e, OperationType.WRITE, docRef.path)
                }
            }
            if (uploadedCount > 0) {
                syncUserProfile(
                    displayName = auth.currentUser?.displayName.orEmpty().ifBlank { "Yorumlar Reader" },
                    incrementSharedBy = uploadedCount.toLong()
                )
            }
            Result.success(uploadedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "site_comments")
            Result.failure(e)
        }
    }

    suspend fun deleteOwnComment(siteId: String, entryId: String): Result<Unit> {
        val safeSiteId = SiteSchemaIds.normalizeSiteId(siteId, siteId, siteId)
        val path = "site_comments/$safeSiteId/entries/$entryId"
        return try {
            requireUserId()
            require(entryId.isNotBlank()) { "Entry ID must not be blank" }
            db.collection("site_comments")
                .document(safeSiteId)
                .collection("entries")
                .document(entryId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /** Owner-isolated contributor profile sync under `/users/{uid}` (no PII email/phone). */
    suspend fun syncUserProfile(
        displayName: String,
        incrementSharedBy: Long = 0L
    ): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val safeName = displayName.trim().ifBlank { "Yorumlar Reader" }.take(80)
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "contributorHandle" to safeName.lowercase().replace(Regex("[^a-z0-9]"), "").take(24),
                        "totalSharedCount" to incrementSharedBy.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val updates = linkedMapOf<String, Any>(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (incrementSharedBy > 0L) {
                    updates["totalSharedCount"] = FieldValue.increment(incrementSharedBy)
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun getOwnProfile(): Result<UserProfile?> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val snap = docRef.get().await()
            val profile = if (snap.exists()) {
                snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    private fun buildUpdateMap(createPayload: Map<String, Any>): Map<String, Any> {
        val allowed = setOf(
            "bodyText", "rawUsername", "rawDateText", "commentTimestampMs",
            "likesCount", "repliesCount", "userRating", "spoilerFlag",
            "sentimentLabel", "moodTag", "siteSpecificFields"
        )
        return createPayload
            .filterKeys { it in allowed }
            .toMutableMap()
            .apply { put("updatedAt", FieldValue.serverTimestamp()) }
    }
}
