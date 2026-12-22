package com.simohypers.limusic.ui.screen.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.common.Config
import com.simohypers.limusic.domain.data.entities.SongEntity
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.mediaservice.handler.DownloadHandler
import com.simohypers.limusic.domain.repository.CacheRepository
import com.simohypers.limusic.domain.repository.SongRepository
import com.simohypers.limusic.ui.component.SettingGroup
import com.simohypers.limusic.ui.component.SettingItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import kotlin.math.roundToInt
import kotlin.random.Random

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
private const val KEY_PLAYED_CACHE_MODE = "smart_offline_played_cache_mode"
private const val KEY_PLAYED_HISTORY = "smart_offline_played_history"
private const val KEY_SLEEP_MODE = "smart_offline_sleep_timer_mode"
private const val KEY_DAILY_SECONDS = "smart_offline_daily_seconds"
private const val KEY_STREAK_DAYS = "smart_offline_streak_days"
private const val KEY_SYNC_NOW_NONCE = "smart_offline_sync_now_nonce"
private const val KEY_BACKUP_NOW_NONCE = "smart_offline_backup_now_nonce"
private const val KEY_FB_PROJECT_ID = "firebase_project_id"
private const val KEY_FB_API_KEY = "firebase_api_key"
private const val KEY_FB_SYNC_CODE = "firebase_sync_code"
private const val KEY_FB_ACTION_NONCE = "firebase_action_nonce"
private const val KEY_FB_STATUS = "firebase_sync_status"

@Composable
internal fun SmartOfflineSettingsSection(
    onOpenDownloads: (() -> Unit)? = null,
) {
    val dataStore: DataStoreManager = koinInject()
    val downloadHandler: DownloadHandler = koinInject()
    val songRepository: SongRepository = koinInject()
    val cacheRepository: CacheRepository = koinInject()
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
    val playedModeRaw by dataStore.getString(KEY_PLAYED_CACHE_MODE).collectAsStateWithLifecycle(initialValue = "10")
    val playedHistoryRaw by dataStore.getString(KEY_PLAYED_HISTORY).collectAsStateWithLifecycle(initialValue = null)
    val sleepModeRaw by dataStore.getString(KEY_SLEEP_MODE).collectAsStateWithLifecycle(initialValue = "off")
    val dailySecRaw by dataStore.getString(KEY_DAILY_SECONDS).collectAsStateWithLifecycle(initialValue = "0")
    val streakRaw by dataStore.getString(KEY_STREAK_DAYS).collectAsStateWithLifecycle(initialValue = "0")
    val fbStatusRaw by dataStore.getString(KEY_FB_STATUS).collectAsStateWithLifecycle(initialValue = null)

    val downloadedIds by songRepository.downloadedVideoIds().collectAsStateWithLifecycle(initialValue = emptySet())
    val downloadedSongs by songRepository.getDownloadedSongs().collectAsStateWithLifecycle(initialValue = emptyList())
    val likedSongs by songRepository.getLikedSongs().collectAsStateWithLifecycle(initialValue = emptyList())
    val mostPlayed by songRepository.getMostPlayedSongs().collectAsStateWithLifecycle(initialValue = emptyList())

    var selectedVibe by remember { mutableStateOf("all") }
    var showOfflineDialog by remember { mutableStateOf(false) }
    var offlineQuery by remember { mutableStateOf("") }
    var offlineTab by remember { mutableStateOf("all") }
    var cachedSongs by remember { mutableStateOf<List<SongEntity>>(emptyList()) }

    var showFirebaseDialog by remember { mutableStateOf(false) }
    var fbProjectInput by remember { mutableStateOf("") }
    var fbApiKeyInput by remember { mutableStateOf("") }
    var fbSyncCodeInput by remember { mutableStateOf("") }

    LaunchedEffect(showOfflineDialog, playedHistoryRaw) {
        if (showOfflineDialog) {
            val cacheKeys = try {
                cacheRepository.getAllCacheKeys(Config.PLAYER_CACHE)
            } catch (_: Exception) {
                emptyList()
            }
            val playedIds = playedHistoryRaw
                ?.split(',')
                ?.mapNotNull { it.substringBefore(':').trim().takeIf { id -> id.isNotEmpty() } }
                ?: emptyList()
            val combinedIds = (playedIds + cacheKeys).distinct().filter { it !in downloadedIds }
            cachedSongs = if (combinedIds.isNotEmpty()) {
                try {
                    songRepository.getSongsByListVideoId(combinedIds).first()
                } catch (_: Exception) {
                    emptyList()
                }
            } else {
                emptyList()
            }
        }
    }

    LaunchedEffect(showFirebaseDialog) {
        if (showFirebaseDialog) {
            fbProjectInput = dataStore.getString(KEY_FB_PROJECT_ID).first().orEmpty()
            fbApiKeyInput = dataStore.getString(KEY_FB_API_KEY).first().orEmpty()
            fbSyncCodeInput = dataStore.getString(KEY_FB_SYNC_CODE).first().orEmpty()
        }
    }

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
    val estTotalMinutes = (songCount * 3.5).roundToInt()
    val estHours = estTotalMinutes / 60
    val estMins = estTotalMinutes % 60
    val estPlaybackText = if (estHours > 0) "~${estHours}h ${estMins}m playback" else "~${estMins}m playback"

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
    val playedMode = playedModeRaw ?: "10"
    val sleepMode = sleepModeRaw ?: "off"
    val dailyMinutes = ((dailySecRaw?.toLongOrNull() ?: 0L) / 60L).toInt()
    val streakDays = streakRaw?.toIntOrNull() ?: 0

    val vibePool = remember(mostPlayed, likedSongs, selectedVibe) {
        val merged = (mostPlayed + likedSongs).distinctBy { it.videoId }
        when (selectedVibe) {
            "chill" -> merged.filter { it.durationSeconds in 210..420 || it.title.contains("lofi", ignoreCase = true) || it.title.contains("slow", ignoreCase = true) }
            "energetic" -> merged.filter { it.durationSeconds in 90..209 || it.title.contains("remix", ignoreCase = true) || it.title.contains("fast", ignoreCase = true) }
            "focus" -> merged.filter { it.durationSeconds >= 240 || it.title.contains("instrumental", ignoreCase = true) || it.title.contains("theme", ignoreCase = true) }
            else -> merged
        }.take(3)
    }

    // Group 1: Smart Offline
    SettingGroup(title = "Smart Offline") {
        SettingItem(
            title = "Smart Offline",
            subtitle = "App auto-picks songs based on your listening preference",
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
                // Slider 1: Quality
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Audio quality",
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

                // Slider 2: Quantity
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Number of songs",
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

                // Faded playback time & storage estimate directly beneath the 2 sliders
                Text(
                    text = "$estPlaybackText • ~$estimatedMb MB • ${downloadedIds.size} on phone • last sync $lastSyncCount / $songCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .alpha(0.55f)
                        .padding(top = 2.dp, bottom = 8.dp),
                )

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

                Text(
                    text = "Save played songs in cache",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("off" to "Off", "5" to "Last 5", "10" to "Last 10", "day" to "Full day").forEach { (key, label) ->
                        FilterChip(
                            selected = playedMode == key,
                            onClick = { scope.launch { dataStore.putString(KEY_PLAYED_CACHE_MODE, key) } },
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
                    title = "Auto-download liked music",
                    subtitle = "Keep liked tracks downloaded automatically",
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
                    title = "Offline Music (Downloaded + Cached)",
                    subtitle = "Browse & search all downloaded and recently played songs",
                    smallSubtitle = true,
                    onClick = { showOfflineDialog = true },
                )

                if (onOpenDownloads != null) {
                    SettingItem(
                        title = "Open Library → Downloads",
                        subtitle = "${downloadedIds.size} downloaded songs ready to play",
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
                            val nextNonce = Random.nextLong(1L, Long.MAX_VALUE).toString()
                            dataStore.putString(KEY_SYNC_NOW_NONCE, nextNonce)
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
            }
        }
    }

    // Group 2: Playback & Extras (always visible, outside Smart Offline)
    SettingGroup(title = "Playback & Extras") {
        SettingItem(
            title = "Live lyrics on Origin Island",
            subtitle = "Show cached synced lyric line in artist field on notifications",
            smallSubtitle = true,
            switch = (liveLyrics to { checked ->
                scope.launch {
                    dataStore.putString(KEY_LIVE_LYRICS, if (checked) DataStoreManager.TRUE else DataStoreManager.FALSE)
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
            title = "Auto-pause / resume on headphones",
            subtitle = "Pause when disconnected and resume when reconnected",
            smallSubtitle = true,
            switch = (headsetResume to { checked ->
                scope.launch {
                    dataStore.putString(KEY_HEADSET_RESUME, if (checked) DataStoreManager.TRUE else DataStoreManager.FALSE)
                }
            }),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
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
        }

        SettingItem(
            title = "Backup settings & library now",
            subtitle = "Saves a backup zip to Downloads that survives reinstalls",
            smallSubtitle = true,
            onClick = {
                scope.launch {
                    val nextNonce = Random.nextLong(1L, Long.MAX_VALUE).toString()
                    dataStore.putString(KEY_BACKUP_NOW_NONCE, nextNonce)
                }
            },
        )

        SettingItem(
            title = "Firebase cloud backup",
            subtitle = fbStatusRaw ?: "Configure your Firebase project to upload/restore settings",
            smallSubtitle = true,
            onClick = { showFirebaseDialog = true },
        )

        if (mostPlayed.isNotEmpty() || likedSongs.isNotEmpty() || dailyMinutes > 0) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "Vibe Queue • $dailyMinutes min today • ${streakDays}d streak",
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
        }
    }

    // Offline Music Browser & Search Dialog (Downloaded + Cached)
    if (showOfflineDialog) {
        val dlList = downloadedSongs.orEmpty()
        val combined = remember(dlList, cachedSongs, offlineQuery, offlineTab) {
            val tagged = buildList {
                if (offlineTab == "all" || offlineTab == "downloaded") {
                    dlList.forEach { add(it to "Downloaded") }
                }
                if (offlineTab == "all" || offlineTab == "cached") {
                    cachedSongs.forEach { add(it to "Cached") }
                }
            }
            val q = offlineQuery.trim()
            if (q.isEmpty()) {
                tagged
            } else {
                tagged.filter { (song, _) ->
                    song.title.contains(q, ignoreCase = true) ||
                        (song.artistName?.any { it.contains(q, ignoreCase = true) } == true)
                }
            }
        }

        AlertDialog(
            onDismissRequest = { showOfflineDialog = false },
            title = { Text("Offline Music") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = offlineQuery,
                        onValueChange = { offlineQuery = it },
                        singleLine = true,
                        label = { Text("Search offline songs") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = offlineTab == "all",
                            onClick = { offlineTab = "all" },
                            label = { Text("All") },
                        )
                        FilterChip(
                            selected = offlineTab == "downloaded",
                            onClick = { offlineTab = "downloaded" },
                            label = { Text("Downloaded") },
                        )
                        FilterChip(
                            selected = offlineTab == "cached",
                            onClick = { offlineTab = "cached" },
                            label = { Text("Cached") },
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    if (combined.isEmpty()) {
                        Text(
                            text = "No matching offline songs found.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.alpha(0.7f),
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
                            items(combined) { (song, badge) ->
                                val artist = song.artistName?.joinToString(", ").orEmpty()
                                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    Text(
                                        text = "${song.title} ($badge)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                    )
                                    if (artist.isNotBlank()) {
                                        Text(
                                            text = artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            modifier = Modifier.alpha(0.7f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (onOpenDownloads != null) {
                    TextButton(
                        onClick = {
                            showOfflineDialog = false
                            onOpenDownloads()
                        },
                    ) {
                        Text("Open Downloads")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showOfflineDialog = false }) {
                    Text("Close")
                }
            },
        )
    }

    // Firebase Cloud Backup Dialog
    if (showFirebaseDialog) {
        AlertDialog(
            onDismissRequest = { showFirebaseDialog = false },
            title = { Text("Firebase Cloud Backup") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = fbProjectInput,
                        onValueChange = { fbProjectInput = it },
                        singleLine = true,
                        label = { Text("Firebase Project ID") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = fbApiKeyInput,
                        onValueChange = { fbApiKeyInput = it },
                        singleLine = true,
                        label = { Text("Web API Key") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = fbSyncCodeInput,
                        onValueChange = { fbSyncCodeInput = it },
                        singleLine = true,
                        label = { Text("Personal Sync Code") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!fbStatusRaw.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = fbStatusRaw.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            dataStore.putString(KEY_FB_PROJECT_ID, fbProjectInput.trim())
                            dataStore.putString(KEY_FB_API_KEY, fbApiKeyInput.trim())
                            dataStore.putString(KEY_FB_SYNC_CODE, fbSyncCodeInput.trim())
                            dataStore.putString(KEY_FB_ACTION_NONCE, "upload:${Random.nextLong(1L, Long.MAX_VALUE)}")
                        }
                    },
                ) {
                    Text("Upload")
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            scope.launch {
                                dataStore.putString(KEY_FB_PROJECT_ID, fbProjectInput.trim())
                                dataStore.putString(KEY_FB_API_KEY, fbApiKeyInput.trim())
                                dataStore.putString(KEY_FB_SYNC_CODE, fbSyncCodeInput.trim())
                                dataStore.putString(KEY_FB_ACTION_NONCE, "restore:${Random.nextLong(1L, Long.MAX_VALUE)}")
                            }
                        },
                    ) {
                        Text("Restore")
                    }
                    TextButton(onClick = { showFirebaseDialog = false }) {
                        Text("Close")
                    }
                }
            },
        )
    }
}
