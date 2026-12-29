package com.example.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.PreferencesRepository
import com.example.data.local.YorumlarDatabase
import com.example.data.network.CommentScraperEngine
import com.example.data.network.DomainHealthChecker
import com.example.i18n.AppLanguage
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class CommentMonitorWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = YorumlarDatabase.getInstance(applicationContext)
        val prefs = PreferencesRepository(applicationContext).preferences.first()
        val domainChecker = DomainHealthChecker(db.scrapingTargetDao())
        val scraper = CommentScraperEngine()

        val domainSummary = runCatching { domainChecker.checkAndAutoUpdateAll() }.getOrNull()
        val targets = db.scrapingTargetDao().getEnabledOnce()
        val trackedMedia = db.mediaLibraryDao().getTrackedOnce()

        var newlyInsertedTotal = 0
        val updatedTitles = mutableListOf<String>()

        for (media in trackedMedia.take(5)) {
            val result = scraper.scanTargetsForMedia(
                title = media.title,
                episodeLabel = media.lastEpisodeLabel.orEmpty(),
                targets = targets,
                traktClientId = prefs.traktClientId,
                tmdbApiKey = prefs.tmdbApiKey,
                imdbId = media.imdbId
            )
            if (result.comments.isNotEmpty()) {
                val insertedRowIds = db.commentDao().insertIgnore(result.comments)
                val newCount = insertedRowIds.count { it != -1L }
                if (newCount > 0) {
                    newlyInsertedTotal += newCount
                    updatedTitles.add("${media.title} (+$newCount)")
                }
            }
        }

        if (prefs.notificationsEnabled) {
            val isTr = prefs.language == AppLanguage.TR
            if (newlyInsertedTotal > 0) {
                val title = if (isTr) {
                    "$newlyInsertedTotal yeni yorum bulundu"
                } else {
                    "$newlyInsertedTotal new comments found"
                }
                val body = updatedTitles.joinToString(" • ")
                NotificationHelper.sendCommentAlert(applicationContext, title, body)
            } else if (domainSummary != null && domainSummary.updatedDomainsCount > 0) {
                val title = if (isTr) {
                    "${domainSummary.updatedDomainsCount} alan adı otomatik güncellendi"
                } else {
                    "${domainSummary.updatedDomainsCount} active domains updated"
                }
                val body = if (isTr) {
                    "Aktif kaynaklar: ${domainSummary.activeCount}/${domainSummary.totalChecked}"
                } else {
                    "Active sources: ${domainSummary.activeCount}/${domainSummary.totalChecked}"
                }
                NotificationHelper.sendCommentAlert(applicationContext, title, body)
            }
        }

        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "yorumlar_periodic_monitor"

        fun schedule(context: Context, intervalHours: Int) {
            val safeHours = intervalHours.coerceIn(1, 24).toLong()
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<CommentMonitorWorker>(safeHours, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            runCatching {
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
            }
        }
    }
}
