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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Updates the active MediaItem's `artist` line with the current synced lyric line when
 * "Live lyrics on Origin Island" (`smart_offline_live_lyrics`) is enabled.
 * Uses `artist` (not `subtitle`) because Android notification shade & Origin Island render `artist`.
 */
@UnstableApi
class LiveLyricsTickerHelper(
    private val scope: CoroutineScope,
    private val dataStoreManager: DataStoreManager,
    private val lyricsCanvasRepository: LyricsCanvasRepository,
) {
    private var tickJob: Job? = null
    private var toggleJob: Job? = null
    private var enabled: Boolean = false
    private var cachedVideoId: String? = null
    private var cachedTimedLines: List<Pair<Long, String>> = emptyList()
    private var originalArtist: CharSequence? = null
    private var lastShownLine: String? = null

    fun attach(player: Player): Player.Listener {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                resetTrack(player)
                if (enabled && player.isPlaying) restartTicker(player)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && enabled) {
                    restartTicker(player)
                } else {
                    tickJob?.cancel()
                    tickJob = null
                    restoreArtist(player)
                }
            }
        }
        player.addListener(listener)

        toggleJob = scope.launch {
            dataStoreManager.getString(KEY_LIVE_LYRICS)
                .map { it == DataStoreManager.TRUE }
                .distinctUntilChanged()
                .collect { on ->
                    enabled = on
                    if (on && player.isPlaying) {
                        restartTicker(player)
                    } else {
                        tickJob?.cancel()
                        tickJob = null
                        restoreArtist(player)
                    }
                }
        }
        return listener
    }

    fun stop() {
        tickJob?.cancel()
        tickJob = null
        toggleJob?.cancel()
        toggleJob = null
    }

    private fun resetTrack(player: Player) {
        cachedVideoId = null
        cachedTimedLines = emptyList()
        originalArtist = player.currentMediaItem?.mediaMetadata?.artist
        lastShownLine = null
    }

    private fun restartTicker(player: Player) {
        tickJob?.cancel()
        tickJob = scope.launch {
            while (isActive && enabled && player.isPlaying) {
                val item = player.currentMediaItem
                val videoId = item?.mediaId
                if (item == null || videoId.isNullOrBlank()) {
                    delay(POLL_MS)
                    continue
                }

                if (cachedVideoId != videoId) {
                    cachedVideoId = videoId
                    originalArtist = item.mediaMetadata.artist
                    lastShownLine = null
                    cachedTimedLines = loadTimedLines(videoId)
                }

                if (cachedTimedLines.isNotEmpty() && player.playbackState == Player.STATE_READY) {
                    val line = findCurrentLine(cachedTimedLines, player.currentPosition)
                    if (line != null && line != lastShownLine) {
                        lastShownLine = line
                        applyArtistLine(player, item, line)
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

    private fun applyArtistLine(player: Player, item: MediaItem, line: String) {
        try {
            val idx = player.currentMediaItemIndex
            if (idx < 0 || idx >= player.mediaItemCount) return
            val current = player.getMediaItemAt(idx)
            if (current.mediaId != item.mediaId) return
            if (current.mediaMetadata.artist?.toString() == line) return

            val updatedMetadata = current.mediaMetadata.buildUpon()
                .setArtist(line)
                .build()
            val updatedItem = current.buildUpon()
                .setMediaMetadata(updatedMetadata)
                .build()
            player.replaceMediaItem(idx, updatedItem)
        } catch (e: Exception) {
            Logger.w(TAG, "Skipped live lyric update: ${e.message}")
        }
    }

    private fun restoreArtist(player: Player) {
        val prev = originalArtist ?: return
        val item = player.currentMediaItem ?: return
        if (lastShownLine == null) return
        lastShownLine = null
        try {
            val idx = player.currentMediaItemIndex
            if (idx < 0 || idx >= player.mediaItemCount) return
            val current = player.getMediaItemAt(idx)
            if (current.mediaId != item.mediaId) return
            val updatedMetadata = current.mediaMetadata.buildUpon()
                .setArtist(prev)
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
