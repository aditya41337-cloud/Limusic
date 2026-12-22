package com.simohypers.limusic.media3.service

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.simohypers.limusic.domain.data.entities.LyricsEntity
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.repository.LyricsCanvasRepository
import com.simohypers.limusic.logger.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Updates the active MediaItem's subtitle with the current synced lyric line when
 * "Live lyrics on Origin Island" (`smart_offline_live_lyrics`) is enabled.
 * Reads only locally saved/cached lyrics so it works offline with zero extra network load.
 */
@UnstableApi
class LiveLyricsTickerHelper(
    private val scope: CoroutineScope,
    private val dataStoreManager: DataStoreManager,
    private val lyricsCanvasRepository: LyricsCanvasRepository,
) {
    private var tickJob: Job? = null
    private var cachedVideoId: String? = null
    private var cachedTimedLines: List<Pair<Long, String>> = emptyList()
    private var originalSubtitle: CharSequence? = null
    private var lastShownLine: String? = null

    fun attach(player: Player): Player.Listener {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                resetTrack(player)
                restartTicker(player)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    restartTicker(player)
                } else {
                    tickJob?.cancel()
                    tickJob = null
                    restoreSubtitle(player)
                }
            }
        }
        player.addListener(listener)
        if (player.isPlaying) {
            restartTicker(player)
        }
        return listener
    }

    fun stop() {
        tickJob?.cancel()
        tickJob = null
    }

    private fun resetTrack(player: Player) {
        cachedVideoId = null
        cachedTimedLines = emptyList()
        originalSubtitle = player.currentMediaItem?.mediaMetadata?.subtitle
        lastShownLine = null
    }

    private fun restartTicker(player: Player) {
        tickJob?.cancel()
        tickJob = scope.launch {
            val enabled = withContext(Dispatchers.IO) {
                dataStoreManager.getString(KEY_LIVE_LYRICS).first() == DataStoreManager.TRUE
            }
            if (!enabled) {
                restoreSubtitle(player)
                return@launch
            }

            while (isActive && player.isPlaying) {
                val item = player.currentMediaItem
                val videoId = item?.mediaId
                if (item == null || videoId.isNullOrBlank()) {
                    delay(POLL_MS)
                    continue
                }

                if (cachedVideoId != videoId) {
                    cachedVideoId = videoId
                    originalSubtitle = item.mediaMetadata.subtitle
                    lastShownLine = null
                    cachedTimedLines = loadTimedLines(videoId)
                }

                if (cachedTimedLines.isNotEmpty() && player.playbackState == Player.STATE_READY) {
                    val posMs = player.currentPosition
                    val line = findCurrentLine(cachedTimedLines, posMs)
                    if (line != null && line != lastShownLine) {
                        lastShownLine = line
                        applySubtitle(player, item, line)
                    }
                }
                delay(POLL_MS)
            }
        }
    }

    private suspend fun loadTimedLines(videoId: String): List<Pair<Long, String>> =
        withContext(Dispatchers.IO) {
            try {
                val entity: LyricsEntity = lyricsCanvasRepository.getSavedLyrics(videoId).first() ?: return@withContext emptyList()
                val offset = entity.offsetMs.toLong()
                entity.lines
                    ?.mapNotNull { line ->
                        val start = line.startTimeMs.toLongOrNull() ?: return@mapNotNull null
                        val words = line.words.trim()
                        if (words.isEmpty()) null else (start + offset).coerceAtLeast(0L) to words
                    }
                    ?.sortedBy { it.first }
                    ?: emptyList()
            } catch (e: Exception) {
                Logger.w(TAG, "Failed to read cached lyrics for $videoId: ${e.message}")
                emptyList()
            }
        }

    private fun findCurrentLine(lines: List<Pair<Long, String>>, posMs: Long): String? {
        var result: String? = null
        for ((startMs, text) in lines) {
            if (startMs <= posMs) result = text else break
        }
        return result
    }

    private fun applySubtitle(player: Player, item: MediaItem, subtitle: String) {
        try {
            val idx = player.currentMediaItemIndex
            if (idx < 0 || idx >= player.mediaItemCount) return
            val current = player.getMediaItemAt(idx)
            if (current.mediaId != item.mediaId) return
            if (current.mediaMetadata.subtitle?.toString() == subtitle) return

            val updatedMetadata = current.mediaMetadata.buildUpon()
                .setSubtitle(subtitle)
                .build()
            val updatedItem = current.buildUpon()
                .setMediaMetadata(updatedMetadata)
                .build()
            player.replaceMediaItem(idx, updatedItem)
        } catch (e: Exception) {
            Logger.w(TAG, "Skipped live lyric update: ${e.message}")
        }
    }

    private fun restoreSubtitle(player: Player) {
        val prev = originalSubtitle
        val item = player.currentMediaItem ?: return
        if (lastShownLine == null) return
        lastShownLine = null
        try {
            val idx = player.currentMediaItemIndex
            if (idx < 0 || idx >= player.mediaItemCount) return
            val current = player.getMediaItemAt(idx)
            if (current.mediaId != item.mediaId) return
            val updatedMetadata = current.mediaMetadata.buildUpon()
                .setSubtitle(prev)
                .build()
            val updatedItem = current.buildUpon()
                .setMediaMetadata(updatedMetadata)
                .build()
            player.replaceMediaItem(idx, updatedItem)
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val TAG = "LiveLyricsTickerHelper"
        private const val KEY_LIVE_LYRICS = "smart_offline_live_lyrics"
        private const val POLL_MS = 750L
    }
}
