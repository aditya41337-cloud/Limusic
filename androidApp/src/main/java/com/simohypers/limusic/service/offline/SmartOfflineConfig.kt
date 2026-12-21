package com.simohypers.limusic.service.offline

import com.simohypers.limusic.common.QUALITY
import com.simohypers.limusic.domain.manager.DataStoreManager
import kotlinx.coroutines.flow.first

/**
 * Persists Smart Offline preferences using the existing generic DataStoreManager string keys
 * so no upstream DataStore interface edits (or merge conflicts) are required.
 */
object SmartOfflineConfig {
    const val KEY_ENABLED = "smart_offline_enabled"
    const val KEY_SONG_COUNT = "smart_offline_song_count"
    const val KEY_QUALITY = "smart_offline_quality" // general | medium | high
    const val KEY_WIFI_ONLY = "smart_offline_wifi_only"
    const val KEY_SOURCE = "smart_offline_source" // both | liked | most_played
    const val KEY_CHARGING_ONLY = "smart_offline_charging_only"
    const val KEY_QUEUE_PREFETCH = "smart_offline_queue_prefetch"
    const val KEY_MANAGED_IDS = "smart_offline_managed_ids"
    const val KEY_LAST_SYNC_COUNT = "smart_offline_last_sync_count"
    const val KEY_LIVE_LYRICS = "smart_offline_live_lyrics"
    const val KEY_SYNC_NOW_NONCE = "smart_offline_sync_now_nonce"

    const val SOURCE_BOTH = "both"
    const val SOURCE_LIKED = "liked"
    const val SOURCE_MOST_PLAYED = "most_played"

    const val QUALITY_GENERAL = "general"
    const val QUALITY_MEDIUM = "medium"
    const val QUALITY_HIGH = "high"

    const val DEFAULT_SONG_COUNT = 50
    const val MIN_SONG_COUNT = 10
    const val MAX_SONG_COUNT = 100

    data class Settings(
        val enabled: Boolean,
        val songCount: Int,
        val qualityTier: String,
        val wifiOnly: Boolean,
        val source: String,
        val chargingOnly: Boolean,
        val queuePrefetch: Boolean,
    )

    suspend fun read(ds: DataStoreManager): Settings {
        val enabled = ds.getString(KEY_ENABLED).first() == DataStoreManager.TRUE
        val count = ds.getString(KEY_SONG_COUNT).first()?.toIntOrNull()?.coerceIn(MIN_SONG_COUNT, MAX_SONG_COUNT) ?: DEFAULT_SONG_COUNT
        val quality = ds.getString(KEY_QUALITY).first()?.takeIf { it == QUALITY_GENERAL || it == QUALITY_MEDIUM || it == QUALITY_HIGH } ?: QUALITY_MEDIUM
        val wifiOnly = ds.getString(KEY_WIFI_ONLY).first()?.let { it == DataStoreManager.TRUE } ?: true
        val source = ds.getString(KEY_SOURCE).first()?.takeIf { it == SOURCE_BOTH || it == SOURCE_LIKED || it == SOURCE_MOST_PLAYED } ?: SOURCE_BOTH
        val chargingOnly = ds.getString(KEY_CHARGING_ONLY).first() == DataStoreManager.TRUE
        val queuePrefetch = ds.getString(KEY_QUEUE_PREFETCH).first()?.let { it == DataStoreManager.TRUE } ?: true
        return Settings(enabled, count, quality, wifiOnly, source, chargingOnly, queuePrefetch)
    }

    suspend fun readManagedIds(ds: DataStoreManager): Set<String> =
        ds.getString(KEY_MANAGED_IDS).first()
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?: emptySet()

    suspend fun writeManagedIds(ds: DataStoreManager, ids: Set<String>) {
        ds.putString(KEY_MANAGED_IDS, ids.joinToString(","))
    }

    /** Maps the 3-step UI quality slider to Limusic's QUALITY.items label. */
    fun toDownloadQualityLabel(tier: String): String =
        when (tier) {
            QUALITY_GENERAL -> QUALITY.items[0].toString()
            QUALITY_HIGH -> QUALITY.items[2].toString()
            else -> QUALITY.items[1].toString()
        }

    /** Approximate storage in MB for an average ~3.5-minute song. */
    fun estimateStorageMb(songCount: Int, tier: String): Int {
        val perSongMb = when (tier) {
            QUALITY_GENERAL -> 1.8
            QUALITY_HIGH -> 6.8
            else -> 3.5
        }
        return (songCount.coerceAtLeast(0) * perSongMb).toInt()
    }
}
