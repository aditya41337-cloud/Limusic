package com.simohypers.limusic.service.offline

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.simohypers.limusic.domain.data.entities.SongEntity
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.mediaservice.handler.DownloadHandler
import com.simohypers.limusic.domain.data.model.lyrics.LyricsSource
import com.simohypers.limusic.domain.repository.LyricsCanvasRepository
import com.simohypers.limusic.domain.repository.SongRepository
import com.simohypers.limusic.logger.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Periodically syncs the user's top N liked/most-played songs into Limusic's existing
 * DOWNLOAD_CACHE (via DownloadHandler), keeping smart-managed track IDs separate from
 * manually downloaded playlists/albums.
 */
class SmartOfflineWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params),
    KoinComponent {

    private val dataStoreManager: DataStoreManager by inject()
    private val songRepository: SongRepository by inject()
    private val downloadHandler: DownloadHandler by inject()
    private val lyricsCanvasRepository: LyricsCanvasRepository by inject()

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val settings = SmartOfflineConfig.read(dataStoreManager)
            if (!settings.enabled) {
                Logger.d(TAG, "Smart Offline disabled, skipping sync")
                return@withContext Result.success()
            }

            // Apply chosen Smart Offline quality before queuing new downloads
            dataStoreManager.setDownloadQuality(
                SmartOfflineConfig.toDownloadQualityLabel(settings.qualityTier),
            )

            val liked = if (settings.source == SmartOfflineConfig.SOURCE_BOTH || settings.source == SmartOfflineConfig.SOURCE_LIKED) {
                songRepository.getLikedSongs().first()
            } else {
                emptyList()
            }
            val mostPlayed = if (settings.source == SmartOfflineConfig.SOURCE_BOTH || settings.source == SmartOfflineConfig.SOURCE_MOST_PLAYED) {
                songRepository.getMostPlayedSongs().first()
            } else {
                emptyList()
            }

            // Build deduplicated target pool: most-played first, then liked
            val merged = LinkedHashMap<String, SongEntity>()
            for (song in mostPlayed) {
                if (song.videoId.isNotBlank()) merged.putIfAbsent(song.videoId, song)
            }
            for (song in liked) {
                if (song.videoId.isNotBlank()) merged.putIfAbsent(song.videoId, song)
            }

            val targets = merged.values.take(settings.songCount)
            val targetIds = targets.map { it.videoId }.toSet()

            // Remove smart-managed songs that fell out of the top N (releaseDownloads preserves manual playlists)
            val previousManaged = SmartOfflineConfig.readManagedIds(dataStoreManager)
            val toPrune = (previousManaged - targetIds).toList()
            if (toPrune.isNotEmpty()) {
                Logger.i(TAG, "Pruning ${toPrune.size} rotated smart-offline tracks")
                downloadHandler.releaseDownloads(toPrune)
            }

            // Queue any missing tracks in the target pool
            val alreadyDownloaded = songRepository.downloadedVideoIds().first()
            val toDownload = targets.filter { it.videoId !in alreadyDownloaded }
            if (toDownload.isNotEmpty()) {
                Logger.i(TAG, "Queueing ${toDownload.size} smart-offline tracks (target=${settings.songCount})")
                downloadHandler.downloadTracks(toDownload)
            }

            // Track only the smart-pool ids we own so turning off or shrinking never touches manual downloads
            val manuallyKept = songRepository.keptVideoIds()
            val updatedManaged = (targetIds - manuallyKept)
            SmartOfflineConfig.writeManagedIds(dataStoreManager, updatedManaged)

            // Quietly bundle synced lyrics offline for target songs (failures never fail the sync)
            val defaultOrder = LyricsSource.entries.map { it to true }
            var bundledLyrics = 0
            for (song in targets) {
                if (song.videoId.isBlank()) continue
                try {
                    val saved = lyricsCanvasRepository.getSavedLyrics(song.videoId).first()
                    if (saved == null || saved.lines.isNullOrEmpty()) {
                        val artist = song.artistName?.joinToString(", ").orEmpty()
                        val fetched = lyricsCanvasRepository.getLyrics(
                            videoId = song.videoId,
                            title = song.title,
                            artist = artist,
                            album = song.albumName,
                            durationSeconds = song.durationSeconds,
                            order = defaultOrder,
                        )
                        if (fetched != null && !fetched.lines.isNullOrEmpty()) {
                            bundledLyrics++
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Ignore per-song lyrics errors
                }
            }
            if (bundledLyrics > 0) {
                Logger.i(TAG, "Bundled offline lyrics for $bundledLyrics song(s)")
            }

            val readyCount = targetIds.count { it in alreadyDownloaded }
            dataStoreManager.putString(SmartOfflineConfig.KEY_LAST_SYNC_COUNT, readyCount.toString())

            Logger.i(TAG, "Smart Offline sync complete: $readyCount/${targetIds.size} ready")
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.e(TAG, "Smart Offline sync failed: ${e.message}")
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "SmartOfflineWorker"
    }
}
