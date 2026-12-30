package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import com.example.data.cloud.SharedCommentRepository
import com.example.data.cloud.SiteConfigFirestoreRepository
import com.example.data.cloud.SiteSchemaIds
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.CommentDao
import com.example.data.local.MediaItemEntity
import com.example.data.local.ScrapingTargetDao
import com.example.data.local.UserPreferences
import com.example.data.network.SiteConfigRegistry
import com.example.data.network.SiteConfigSourceLabels
import com.example.i18n.AppLanguage
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val CLOUD_CTRL_TAG = "CloudSyncController"

data class CloudSyncUiState(
    val isSignedIn: Boolean = false,
    val userDisplayName: String = "",
    val isSyncing: Boolean = false,
    val sharedCount: Long = 0L,
    val lastSyncedCount: Int = 0,
    val lastError: String? = null
)

internal class CloudSyncController(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val commentDao: CommentDao,
    private val mediaLibrary: StateFlow<List<MediaItemEntity>>,
    private val preferences: StateFlow<UserPreferences>,
    private val setStatusMessage: (String?) -> Unit
) {
    private val _uiState = MutableStateFlow(CloudSyncUiState())
    val uiState: StateFlow<CloudSyncUiState> = _uiState.asStateFlow()

    @Volatile
    private var repository: SharedCommentRepository? = null

    @Volatile
    private var siteConfigRepo: SiteConfigFirestoreRepository? = null

    private var authListener: FirebaseAuth.AuthStateListener? = null
    private var firebaseAuth: FirebaseAuth? = null

    init {
        attachAuthListener()
    }

    private fun attachAuthListener() {
        runCatching {
            val auth = Firebase.auth
            firebaseAuth = auth
            val listener = FirebaseAuth.AuthStateListener { fa ->
                val user = fa.currentUser
                if (user != null) {
                    val name = user.displayName.orEmpty().ifBlank { "Reader" }
                    _uiState.update {
                        it.copy(
                            isSignedIn = true,
                            userDisplayName = name,
                            lastError = null
                        )
                    }
                    refreshProfileInternal()
                } else {
                    _uiState.update {
                        CloudSyncUiState(isSignedIn = false)
                    }
                }
            }
            authListener = listener
            auth.addAuthStateListener(listener)
        }.onFailure { err ->
            Log.w(CLOUD_CTRL_TAG, "FirebaseAuth unavailable in this environment: ${err.message}")
        }
    }

    fun detach() {
        val listener = authListener ?: return
        runCatching { firebaseAuth?.removeAuthStateListener(listener) }
        authListener = null
    }

    private fun repoOrNull(): SharedCommentRepository? {
        val user = runCatching { firebaseAuth?.currentUser }.getOrNull() ?: return null
        if (user.uid.isBlank()) return null
        return repository ?: synchronized(this) {
            repository ?: runCatching {
                SharedCommentRepository(appContext)
            }.onFailure { err ->
                Log.e(CLOUD_CTRL_TAG, "Failed to initialize SharedCommentRepository", err)
            }.getOrNull()?.also { repository = it }
        }
    }

    private fun siteConfigRepoOrNull(): SiteConfigFirestoreRepository? {
        val user = runCatching { firebaseAuth?.currentUser }.getOrNull() ?: return null
        if (user.uid.isBlank()) return null
        return siteConfigRepo ?: synchronized(this) {
            siteConfigRepo ?: runCatching {
                SiteConfigFirestoreRepository(appContext)
            }.onFailure { err ->
                Log.e(CLOUD_CTRL_TAG, "Failed to initialize SiteConfigFirestoreRepository", err)
            }.getOrNull()?.also { siteConfigRepo = it }
        }
    }

    fun onCloudAuthSuccess() {
        val user = runCatching { firebaseAuth?.currentUser }.getOrNull()
        if (user != null) {
            val name = user.displayName.orEmpty().ifBlank { "Reader" }
            _uiState.update {
                it.copy(isSignedIn = true, userDisplayName = name, lastError = null)
            }
            refreshProfileInternal()
        }
    }

    fun setAuthError(message: String) {
        _uiState.update { it.copy(lastError = message) }
    }

    fun onSignedOut() {
        _uiState.value = CloudSyncUiState(isSignedIn = false)
    }

    fun refreshProfile() {
        refreshProfileInternal()
    }

    private fun refreshProfileInternal() {
        val repo = repoOrNull() ?: return
        scope.launch {
            try {
                val profileRes = repo.getOwnProfile()
                val existing = profileRes.getOrNull()
                if (existing != null) {
                    _uiState.update {
                        it.copy(
                            sharedCount = existing.totalSharedCount,
                            userDisplayName = existing.displayName.ifBlank { it.userDisplayName }
                        )
                    }
                } else {
                    val displayName = _uiState.value.userDisplayName.ifBlank { "Yorumlar Reader" }
                    repo.syncUserProfile(displayName = displayName, incrementSharedBy = 0L)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(CLOUD_CTRL_TAG, "Profile refresh skipped: ${e.message}")
            }
        }
    }

    suspend fun pullSharedCommentsForMedia(
        mediaTitle: String,
        imdbId: String? = null,
        siteIds: List<String> = SiteSchemaIds.KNOWN_SITE_IDS
    ): List<AggregatedCommentEntity> {
        val repo = repoOrNull() ?: return emptyList()
        return try {
            val result = repo.fetchSharedCommentsAcrossSites(
                siteIds = siteIds,
                mediaTitle = mediaTitle,
                imdbId = imdbId,
                perSiteLimit = 20L
            )
            val parsed = result.getOrNull().orEmpty()
            val entities = parsed.map { it.toAggregatedCommentEntity() }
            if (entities.isNotEmpty()) {
                commentDao.insertIgnore(entities)
            }
            entities
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(CLOUD_CTRL_TAG, "Shared pull failed for $mediaTitle: ${e.message}")
            emptyList()
        }
    }

    fun uploadBatchIfEnabled(
        comments: List<AggregatedCommentEntity>,
        imdbId: String? = null
    ) {
        if (comments.isEmpty()) return
        if (!preferences.value.cloudAutoSyncEnabled) return
        val repo = repoOrNull() ?: return
        scope.launch {
            try {
                val imdbMap = buildMap {
                    mediaLibrary.value.forEach { m ->
                        val id = m.imdbId
                        if (!id.isNullOrBlank()) put(m.title.lowercase(), id)
                    }
                    if (!imdbId.isNullOrBlank()) {
                        comments.forEach { put(it.mediaTitle.lowercase(), imdbId) }
                    }
                }
                val res = repo.uploadComments(comments, imdbMap)
                val count = res.getOrNull() ?: 0
                if (count > 0) {
                    _uiState.update {
                        it.copy(
                            lastSyncedCount = count,
                            sharedCount = it.sharedCount + count,
                            lastError = null
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(CLOUD_CTRL_TAG, "Auto-share upload failed: ${e.message}")
            }
        }
    }

    fun syncLocalCommentsNow() {
        val repo = repoOrNull()
        val isTr = preferences.value.language == AppLanguage.TR
        if (repo == null) {
            setStatusMessage(
                if (isTr) "Bulut eşitlemesi için Google ile giriş yapın"
                else "Sign in with Google to sync shared comments"
            )
            return
        }
        if (_uiState.value.isSyncing) return
        scope.launch {
            _uiState.update { it.copy(isSyncing = true, lastError = null) }
            try {
                val localComments = commentDao.getAllOnce().take(60)
                val imdbMap = mediaLibrary.value
                    .mapNotNull { m -> m.imdbId?.takeIf { it.isNotBlank() }?.let { m.title.lowercase() to it } }
                    .toMap()
                val res = repo.uploadComments(localComments, imdbMap)
                res.fold(
                    onSuccess = { uploaded ->
                        _uiState.update {
                            it.copy(
                                isSyncing = false,
                                lastSyncedCount = uploaded,
                                lastError = null
                            )
                        }
                        refreshProfileInternal()
                        setStatusMessage(
                            if (isTr) "$uploaded yorum paylaşılan veritabanıyla eşitlendi"
                            else "Synced $uploaded comments to the shared database"
                        )
                    },
                    onFailure = { err ->
                        val msg = err.localizedMessage ?: "Sync failed"
                        _uiState.update { it.copy(isSyncing = false, lastError = msg) }
                        setStatusMessage(msg)
                    }
                )
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isSyncing = false) }
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Sync failed"
                _uiState.update { it.copy(isSyncing = false, lastError = msg) }
                setStatusMessage(msg)
            }
        }
    }

    fun syncSiteConfigsFromFirestore(targetDao: ScrapingTargetDao, silent: Boolean = false) {
        val repo = siteConfigRepoOrNull()
        val isTr = preferences.value.language == AppLanguage.TR
        if (repo == null) {
            if (!silent) {
                setStatusMessage(
                    if (isTr) "Firestore kuralları için Google ile giriş yapın (girişsiz GitHub yedeğini kullanabilirsiniz)"
                    else "Sign in with Google for Firestore rules (or use login-free GitHub sync)"
                )
            }
            return
        }
        if (SiteConfigRegistry.state.value.isSyncing) return
        scope.launch {
            SiteConfigRegistry.setSyncing(true)
            try {
                val res = repo.fetchPublicSiteConfigs()
                res.fold(
                    onSuccess = { specs ->
                        if (specs.isEmpty()) {
                            SiteConfigRegistry.setSyncing(false)
                            if (!silent) {
                                setStatusMessage(
                                    if (isTr) "Firestore'da yayınlanmış kural bulunamadı; GitHub/yerel kurallar aktif"
                                    else "No published rules in Firestore yet; GitHub/local rules active"
                                )
                            }
                            return@fold
                        }
                        val report = SiteConfigRegistry.applyRemoteConfigs(
                            remoteSpecs = specs,
                            sourceLabel = SiteConfigSourceLabels.FIRESTORE,
                            targetDao = targetDao
                        )
                        if (!silent) {
                            setStatusMessage(
                                if (isTr) {
                                    "Firestore'dan ${specs.size} site kuralı alındı (${report.domainsChangedCount} alan adı güncellendi)"
                                } else {
                                    "Synced ${specs.size} site rules from Firestore (${report.domainsChangedCount} domains updated)"
                                }
                            )
                        }
                    },
                    onFailure = { err ->
                        val msg = err.localizedMessage ?: "Firestore rule sync failed"
                        SiteConfigRegistry.setSyncError(msg)
                        if (!silent) setStatusMessage(msg)
                    }
                )
            } catch (e: CancellationException) {
                SiteConfigRegistry.setSyncing(false, clearError = false)
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Firestore rule sync failed"
                SiteConfigRegistry.setSyncError(msg)
                if (!silent) setStatusMessage(msg)
            }
        }
    }
}
