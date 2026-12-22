package com.simohypers.limusic.ui.screen.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.mediaservice.handler.DownloadHandler
import com.simohypers.limusic.domain.repository.SongRepository
import com.simohypers.limusic.ui.component.SettingGroup
import com.simohypers.limusic.ui.component.SettingItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import kotlin.math.roundToInt

private const val KEY_ENABLED = "smart_offline_enabled"
private const val KEY_SONG_COUNT = "smart_offline_song_count"
private const val KEY_QUALITY = "smart_offline_quality"
private const val KEY_WIFI_ONLY = "smart_offline_wifi_only"
private const val KEY_SOURCE = "smart_offline_source"
private const val KEY_CHARGING_ONLY = "smart_offline_charging_only"
private const val KEY_QUEUE_PREFETCH = "smart_offline_queue_prefetch"
private const val KEY_MANAGED_IDS = "smart_offline_managed_ids"
private const val KEY_LAST_SYNC_COUNT = "smart_offline_last_sync_count"
private const val KEY_LIVE_LYRICS = "smart_offline_live_lyrics"
private const val KEY_SHAKE_TO_SKIP = "smart_offline_shake_to_skip"
private const val KEY_AUTO_EQ = "smart_offline_auto_eq"
private const val KEY_HEADSET_RESUME = "smart_offline_headset_resume"
private const val KEY_SYNC_LIKED_PLAYLISTS = "smart_offline_sync_liked_playlists"
private const val KEY_SLEEP_MODE = "smart_offline_sleep_timer_mode"
private const val KEY_DAILY_SECONDS = "smart_offline_daily_seconds"
private const val KEY_STREAK_DAYS = "smart_offline_streak_days"
private const val KEY_SYNC_NOW_NONCE = "smart_offline_sync_now_nonce"
private const val KEY_BACKUP_NOW_NONCE = "smart_offline_backup_now_nonce"

@Composable
internal fun SmartOfflineSettingsSection(
    onOpenDownloads: (() -> Unit)? = null,
) {
    val dataStore: DataStoreManager = koinInject()
    val downloadHandler: DownloadHandler = koinInject()
    val songRepository: SongRepository = koinInject()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val enabledRaw by dataStore.getString(KEY_ENABLED).collectAsStateWithLifecycle(initialValue = null)
    val countRaw by dataStore.getString(KEY_SONG_COUNT).collectAsStateWithLifecycle(initialValue = "50")
    val qualityRaw by dataStore.getString(KEY_QUALITY).collectAsStateWithLifecycle(initialValue = "medium")
    val wifiRaw by dataStore.getString(KEY_WIFI_ONLY).collectAsStateWithLifecycle(initialValue = DataStoreManager.TRUE)
    val sourceRaw by dataStore.getString(KEY_SOURCE).collectAsStateWithLifecycle(initialValue = "both")
    val chargingRaw by dataStore.getString(KEY_CHARGING_ONLY).collectAsStateWithLifecycle(initialValue = null)
    val prefetchRaw by dataStore.getString(KEY_QUEUE_PREFETCH).collectAsStateWithLifecycle(initialValue = DataStoreManager.TRUE)
    val readyRaw by dataStore.getString(KEY_LAST_SYNC_COUNT).collectAsStateWithLifecycle(initialValue = "0")
    val liveLyricsRaw by dataStore.getString(KEY_LIVE_LYRICS).collectAsStateWithLifecycle(initialValue = null)
    val shakeRaw by dataStore.getString(KEY_SHAKE_TO_SKIP).collectAsStateWithLifecycle(initialValue = null)
    val autoEqRaw by dataStore.getString(KEY_AUTO_EQ).collectAsStateWithLifecycle(initialValue = null)
    val headsetRaw by dataStore.getString(KEY_HEADSET_RESUME).collectAsStateWithLifecycle(initialValue = null)
    val syncLikedPlRaw by dataStore.getString(KEY_SYNC_LIKED_PLAYLISTS).collectAsStateWithLifecycle(initialValue = null)
    val sleepModeRaw by dataStore.getString(KEY_SLEEP_MODE).collectAsStateWithLifecycle(initialValue = "off")
    val dailySecRaw by dataStore.getString(KEY_DAILY_SECONDS).collectAsStateWithLifecycle(initialValue = "0")
    val streakRaw by dataStore.getString(KEY_STREAK_DAYS).collectAsStateWithLifecycle(initialValue = "0")
    val normalizeRaw by dataStore.normalizeVolume.collectAsStateWithLifecycle(initialValue = DataStoreManager.FALSE)

    val downloadedIds by songRepository.downloadedVideoIds().collectAsStateWithLifecycle(initialValue = emptySet())
    val likedSongs by songRepository.getLikedSongs().collectAsStateWithLifecycle(initialValue = emptyList())
    val mostPlayed by songRepository.getMostPlayedSongs().collectAsStateWithLifecycle(initialValue = emptyList())

    var selectedVibe by remember { mutableStateOf("all") }
    var shareCardText by remember { mutableStateOf<String?>(null) }

    val enabled = enabledRaw == DataStoreManager.TRUE
    val songCount = (countRaw?.toIntOrNull() ?: 50).coerceIn(10, 100)
    val qualityTier = when (qualityRaw) {
        "general", "medium", "high" -> qualityRaw!!
        else -> "medium"
    }
    val qualityIndex = when (qualityTier) {
        "general" -> 0f
        "high" -> 2f
        else -> 1f
    }
    val qualityLabel = when (qualityTier) {
        "general" -> "General (~66 kbps)"
        "high" -> "High (~256 kbps)"
        else -> "Medium (~129 kbps)"
    }
    val estimatedMb = (songCount * when (qualityTier) {
        "general" -> 1.8
        "high" -> 6.8
        else -> 3.5
    }).roundToInt()

    val wifiOnly = wifiRaw?.let { it == DataStoreManager.TRUE } ?: true
    val source = when (sourceRaw) {
        "both", "liked", "most_played" -> sourceRaw!!
        else -> "both"
    }
    val chargingOnly = chargingRaw == DataStoreManager.TRUE
    val queuePrefetch = prefetchRaw?.let { it == DataStoreManager.TRUE } ?: true
    val lastSyncCount = readyRaw?.toIntOrNull() ?: 0
    val liveLyrics = liveLyricsRaw == DataStoreManager.TRUE
    val shakeToSkip = shakeRaw == DataStoreManager.TRUE
    val autoEq = autoEqRaw == DataStoreManager.TRUE
    val headsetResume = headsetRaw == DataStoreManager.TRUE
    val syncLikedPlaylists = syncLikedPlRaw == DataStoreManager.TRUE
    val sleepMode = sleepModeRaw ?: "off"
    val dailyMinutes = ((dailySecRaw?.toLongOrNull() ?: 0L) / 60L).toInt()
    val streakDays = streakRaw?.toIntOrNull() ?: 0
    val normalizeVolume = normalizeRaw == DataStoreManager.TRUE

    val vibePool = remember(mostPlayed, likedSongs, selectedVibe) {
        val merged = (mostPlayed + likedSongs).distinctBy { it.videoId }
        when (selectedVibe) {
            "chill" -> merged.filter { it.durationSeconds in 210..420 || it.title.contains("lofi", ignoreCase = true) || it.title.contains("slow", ignoreCase = true) }
            "energetic" -> merged.filter { it.durationSeconds in 90..209 || it.title.contains("remix", ignoreCase = true) || it.title.contains("fast", ignoreCase = true) }
            "focus" -> merged.filter { it.durationSeconds >= 240 || it.title.contains("instrumental", ignoreCase = true) || it.title.contains("theme", ignoreCase = true) }
            else -> merged
        }.take(3)
    }

    SettingGroup(title = "Smart Offline") {
        SettingItem(
            title = "Smart Offline",
            subtitle = "Auto-download your favorite songs for offline listening",
            smallSubtitle = true,
            switch = (enabled to { checked ->
                scope.launch {
                    dataStore.putString(KEY_ENABLED, if (checked) DataStoreManager.TRUE else DataStoreManager.FALSE)
                }
            }),
        )

        AnimatedVisibility(visible = enabled) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                // 1. Song count slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Songs to keep offline",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "$songCount songs",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = songCount.toFloat(),
                    onValueChange = { v ->
                        val snapped = ((v / 5f).roundToInt() * 5).coerceIn(10, 100)
                        scope.launch {
                            dataStore.putString(KEY_SONG_COUNT, snapped.toString())
                        }
                    },
                    valueRange = 10f..100f,
                    steps = 17,
                )

                Spacer(modifier = Modifier.height(6.dp))

                // 2. Quality slider (General / Medium / High)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Offline audio quality",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = qualityLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = qualityIndex,
                    onValueChange = { v ->
                        val next = when (v.roundToInt()) {
                            0 -> "general"
                            2 -> "high"
                            else -> "medium"
                        }
                        scope.launch {
                            dataStore.putString(KEY_QUALITY, next)
                        }
                    },
                    valueRange = 0f..2f,
                    steps = 1,
                )

                Spacer(modifier = Modifier.height(6.dp))

                // 3. Source selector chips
                Text(
                    text = "Track source",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = source == "both",
                        onClick = { scope.launch { dataStore.putString(KEY_SOURCE, "both") } },
                        label = { Text("Both") },
                    )
                    FilterChip(
                        selected = source == "most_played",
                        onClick = { scope.launch { dataStore.putString(KEY_SOURCE, "most_played") } },
                        label = { Text("Most Played") },
                    )
                    FilterChip(
                        selected = source == "liked",
                        onClick = { scope.launch { dataStore.putString(KEY_SOURCE, "liked") } },
                        label = { Text("Liked") },
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // 4. Quick Sleep Timer presets
                Text(
                    text = "Sleep timer",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("off" to "Off", "15" to "15m", "30" to "30m", "45" to "45m", "track" to "Track").forEach { (key, label) ->
                        FilterChip(
                            selected = sleepMode == key,
                            onClick = { scope.launch { dataStore.putString(KEY_SLEEP_MODE, key) } },
                            label = { Text(label) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                SettingItem(
                    title = "Wi-Fi only",
                    subtitle = "Sync smart downloads only on unmetered Wi-Fi",
                    smallSubtitle = true,
                    switch = (wifiOnly to { checked ->
                        scope.launch {
                            dataStore.putString(KEY_WIFI_ONLY, if (checked) DataStoreManager.TRUE else DataStoreManager.FALSE)
                        }
                    }),
                )

                SettingItem(
                    title = "Only while charging",
                    subtitle = "Wait for a charger before running background sync",
                    smallSubtitle = true,
                    switch = (chargingOnly to { checked ->
                        scope.launch {
                            dataStore.putString(KEY_CHARGING_ONLY, if (checked) DataStoreManager.TRUE else DataStoreManager.FALSE)
                        }
                    }),
                )

                SettingItem(
                    title = "Auto-download liked playlists on Wi-Fi",
                    subtitle = "Keep liked tracks synced whenever Wi-Fi is available",
                    smallSubtitle = true,
                    switch = (syncLikedPlaylists to { checked ->
                        scope.launch {
                            dataStore.putString(KEY_SYNC_LIKED_PLAYLISTS, if (checked) DataStoreManager.TRUE else DataStoreManager.FALSE)
                            dataStore.setDownloadLiked(checked)
                        }
                    }),
                )

                SettingItem(
                    title = "Prefetch next 10 in queue",
                    subtitle = "Keep upcoming songs cached if internet drops",
                    smallSubtitle = true,
                    switch = (queuePrefetch to { checked ->
                        scope.launch {
                            dataStore.putString(KEY_QUEUE_PREFETCH, if (checked) DataStoreManager.TRUE else DataStoreManager.FALSE)
                        }
                    }),
                )

                SettingItem(
                    title = "Live lyrics on Origin Island",
                    subtitle = "Show cached synced lyric line in media subtitle",
                    smallSubtitle = true,
                    switch = (liveLyrics to { checked ->
                        scope.launch {
                            dataStore.putString(KEY_LIVE_LYRICS, if (checked) DataStoreManager.TRUE else DataStoreManager.FALSE)
                        }
                    }),
                )

                SettingItem(
                    title = "Auto-pause / resume on headphones",
                    subtitle = "Pause when disconnected and resume when reconnected",
                    smallSubtitle = true,
                    switch = (headsetResume to { checked ->
                        scope.launch {
                            dataStore.putString(KEY_HEADSET_RESUME, if (checked) DataStoreManager.TRUE else DataStoreManager.FALSE)
                        }
                    }),
                )

                SettingItem(
                    title = "Shake to skip",
                    subtitle = "Shake phone while playing to skip to the next song",
                    smallSubtitle = true,
                    switch = (shakeToSkip to { checked ->
                        scope.launch {
                            dataStore.putString(KEY_SHAKE_TO_SKIP, if (checked) DataStoreManager.TRUE else DataStoreManager.FALSE)
                        }
                    }),
                )

                SettingItem(
                    title = "Per-device Auto EQ",
                    subtitle = "Save & restore EQ curve per Bluetooth, wired, USB, or speaker",
                    smallSubtitle = true,
                    switch = (autoEq to { checked ->
                        scope.launch {
                            dataStore.putString(KEY_AUTO_EQ, if (checked) DataStoreManager.TRUE else DataStoreManager.FALSE)
                        }
                    }),
                )

                SettingItem(
                    title = "Normalize volume",
                    subtitle = "Keep loudness consistent across different tracks",
                    smallSubtitle = true,
                    switch = (normalizeVolume to { checked ->
                        scope.launch {
                            dataStore.setNormalizeVolume(checked)
                        }
                    }),
                )

                if (onOpenDownloads != null) {
                    SettingItem(
                        title = "View downloaded songs",
                        subtitle = "${downloadedIds.size} songs ready on this phone",
                        smallSubtitle = true,
                        onClick = onOpenDownloads,
                    )
                }

                SettingItem(
                    title = "Sync now",
                    subtitle = "Download missing songs and bundle synced lyrics offline",
                    smallSubtitle = true,
                    onClick = {
                        scope.launch {
                            val nextNonce = kotlin.random.Random.nextLong(1L, Long.MAX_VALUE).toString()
                            dataStore.putString(KEY_SYNC_NOW_NONCE, nextNonce)
                        }
                    },
                )

                SettingItem(
                    title = "Backup settings & library now",
                    subtitle = "Saves a backup zip to Downloads that survives reinstalls",
                    smallSubtitle = true,
                    onClick = {
                        scope.launch {
                            val nextNonce = kotlin.random.Random.nextLong(1L, Long.MAX_VALUE).toString()
                            dataStore.putString(KEY_BACKUP_NOW_NONCE, nextNonce)
                        }
                    },
                )

                SettingItem(
                    title = "Share Mini-Wrapped card",
                    subtitle = "Copy a formatted summary card of your top tracks",
                    smallSubtitle = true,
                    onClick = {
                        val topLines = mostPlayed.take(3).mapIndexed { i, song ->
                            val artist = song.artistName?.joinToString(", ").orEmpty()
                            "${i + 1}. ${song.title}${if (artist.isNotBlank()) " — $artist" else ""}"
                        }.joinToString("\n")
                        shareCardText = buildString {
                            appendLine("Limusic Mini-Wrapped")
                            appendLine("${likedSongs.size} liked • ${downloadedIds.size} offline • $dailyMinutes min today • ${streakDays}d streak")
                            if (topLines.isNotBlank()) {
                                appendLine()
                                append(topLines)
                            }
                        }
                    },
                )

                SettingItem(
                    title = "Clear smart downloads",
                    subtitle = "Removes only auto-downloaded songs (keeps manual playlists)",
                    smallSubtitle = true,
                    onClick = {
                        scope.launch {
                            val managed = dataStore.getString(KEY_MANAGED_IDS).first()
                                ?.split(',')
                                ?.map { it.trim() }
                                ?.filter { it.isNotEmpty() }
                                ?: emptyList()
                            if (managed.isNotEmpty()) {
                                downloadHandler.releaseDownloads(managed)
                            }
                            dataStore.putString(KEY_MANAGED_IDS, "")
                            dataStore.putString(KEY_LAST_SYNC_COUNT, "0")
                        }
                    },
                )

                // Vibe Queue quick filter + daily minutes & streak
                if (mostPlayed.isNotEmpty() || likedSongs.isNotEmpty() || dailyMinutes > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Vibe Queue • $dailyMinutes min today • ${streakDays}d streak • ${downloadedIds.size} offline",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("all" to "All", "chill" to "Chill", "energetic" to "Energetic", "focus" to "Focus").forEach { (key, label) ->
                            FilterChip(
                                selected = selectedVibe == key,
                                onClick = { selectedVibe = key },
                                label = { Text(label) },
                            )
                        }
                    }
                    vibePool.forEachIndexed { index, song ->
                        val artist = song.artistName?.joinToString(", ").orEmpty()
                        Text(
                            text = "${index + 1}. ${song.title}${if (artist.isNotBlank()) " — $artist" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier.alpha(0.75f),
                        )
                    }
                }

                // Faded estimated storage footer
                Text(
                    text = "Estimated storage: ~$estimatedMb MB • ${downloadedIds.size} on phone • last sync $lastSyncCount / $songCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .alpha(0.55f)
                        .padding(top = 6.dp, bottom = 4.dp),
                )
            }
        }
    }

    if (shareCardText != null) {
        AlertDialog(
            onDismissRequest = { shareCardText = null },
            title = { Text("Shareable Card") },
            text = { Text(shareCardText.orEmpty()) },
            confirmButton = {
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(shareCardText.orEmpty()))
                        shareCardText = null
                    },
                ) {
                    Text("Copy")
                }
            },
            dismissButton = {
                TextButton(onClick = { shareCardText = null }) {
                    Text("Close")
                }
            },
        )
    }
}
