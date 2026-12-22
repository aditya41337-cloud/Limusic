package com.simohypers.limusic.service.offline

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.simohypers.limusic.service.backup.AutoBackupWorker
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.mediaservice.handler.DownloadHandler
import com.simohypers.limusic.logger.Logger
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.concurrent.TimeUnit

class SmartOfflineScheduler(
    private val context: Context,
    private val dataStoreManager: DataStoreManager,
) {
    private val workManager = WorkManager.getInstance(context)

    suspend fun observeAndSchedule() {
        combine(
            dataStoreManager.getString(SmartOfflineConfig.KEY_ENABLED),
            dataStoreManager.getString(SmartOfflineConfig.KEY_WIFI_ONLY),
            dataStoreManager.getString(SmartOfflineConfig.KEY_CHARGING_ONLY),
        ) { enabled, wifiOnly, chargingOnly ->
            Triple(
                enabled == DataStoreManager.TRUE,
                wifiOnly?.let { it == DataStoreManager.TRUE } ?: true,
                chargingOnly == DataStoreManager.TRUE,
            )
        }.distinctUntilChanged().collect { (enabled, wifiOnly, chargingOnly) ->
            if (enabled) {
                schedulePeriodic(wifiOnly, chargingOnly)
            } else {
                workManager.cancelUniqueWork(WORK_NAME)
            }
        }
    }

    suspend fun observeSyncNow() {
        var firstEmission = true
        dataStoreManager.getString(SmartOfflineConfig.KEY_SYNC_NOW_NONCE).distinctUntilChanged().collect { nonce ->
            if (firstEmission) {
                firstEmission = false
                return@collect
            }
            if (!nonce.isNullOrBlank()) {
                val settings = SmartOfflineConfig.read(dataStoreManager)
                if (settings.enabled) {
                    runNow(context, wifiOnly = settings.wifiOnly, chargingOnly = settings.chargingOnly)
                }
            }
        }
    }

    private fun buildConstraints(wifiOnly: Boolean, chargingOnly: Boolean): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .setRequiresStorageNotLow(true)
            .setRequiresCharging(chargingOnly)
            .build()

    private fun schedulePeriodic(wifiOnly: Boolean, chargingOnly: Boolean) {
        Logger.d(TAG, "Scheduling SmartOfflineWorker (wifiOnly=$wifiOnly, chargingOnly=$chargingOnly)")
        val request = PeriodicWorkRequestBuilder<SmartOfflineWorker>(6L, TimeUnit.HOURS)
            .setConstraints(buildConstraints(wifiOnly, chargingOnly))
            .addTag(WORK_TAG)
            .build()
        workManager.enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    /** Triggers a one-shot local backup zip via the existing AutoBackupWorker. */
    suspend fun observeBackupNow() {
        var firstEmission = true
        dataStoreManager.getString("smart_offline_backup_now_nonce")
            .distinctUntilChanged()
            .collect { nonce ->
                if (firstEmission) {
                    firstEmission = false
                    return@collect
                }
                if (!nonce.isNullOrBlank()) {
                    try {
                        dataStoreManager.setAutoBackupEnabled(true)
                        dataStoreManager.setAutoBackupLastTime(0L)
                        val req = OneTimeWorkRequestBuilder<AutoBackupWorker>().build()
                        workManager.enqueueUniqueWork(
                            "smart_offline_backup_now",
                            ExistingWorkPolicy.REPLACE,
                            req,
                        )
                    } catch (e: Exception) {
                        Logger.w(TAG, "Backup now enqueue failed: ${e.message}")
                    }
                }
            }
    }

    suspend fun observeFirebaseActions() {
        var firstEmission = true
        val helper = FirebaseSyncHelper(dataStoreManager)
        dataStoreManager.getString(FirebaseSyncHelper.KEY_ACTION_NONCE)
            .distinctUntilChanged()
            .collect { raw ->
                if (firstEmission) {
                    firstEmission = false
                    return@collect
                }
                if (raw.isNullOrBlank()) return@collect
                val msg = when {
                    raw.startsWith("upload:") -> helper.upload()
                    raw.startsWith("restore:") -> helper.restore()
                    else -> return@collect
                }
                dataStoreManager.putString(FirebaseSyncHelper.KEY_STATUS, msg)
            }
    }

    companion object {
        private const val TAG = "SmartOfflineScheduler"
        const val WORK_NAME = "SmartOfflineWorker"
        const val WORK_TAG = "smart_offline"

        fun runNow(context: Context, wifiOnly: Boolean = true, chargingOnly: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<SmartOfflineWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .addTag(WORK_TAG)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "${WORK_NAME}_now",
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        /** Removes only auto-managed smart downloads without deleting manually downloaded playlists. */
        suspend fun clearSmartDownloads(
            dataStoreManager: DataStoreManager,
            downloadHandler: DownloadHandler,
        ) {
            val managed = SmartOfflineConfig.readManagedIds(dataStoreManager)
            if (managed.isNotEmpty()) {
                downloadHandler.releaseDownloads(managed.toList())
            }
            SmartOfflineConfig.writeManagedIds(dataStoreManager, emptySet())
            dataStoreManager.putString(SmartOfflineConfig.KEY_LAST_SYNC_COUNT, "0")
        }
    }
}
