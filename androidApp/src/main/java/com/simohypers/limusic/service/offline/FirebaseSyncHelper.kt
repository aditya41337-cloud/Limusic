package com.simohypers.limusic.service.offline

import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.logger.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Syncs Smart Offline & Playback Extras settings via Firebase Firestore REST API.
 * Requires the user's own Firebase Project ID, Web API Key, and Sync Code (no secrets hardcoded).
 */
class FirebaseSyncHelper(
    private val dataStoreManager: DataStoreManager,
) {
    private val syncKeys = listOf(
        "smart_offline_enabled",
        "smart_offline_song_count",
        "smart_offline_quality",
        "smart_offline_wifi_only",
        "smart_offline_source",
        "smart_offline_charging_only",
        "smart_offline_queue_prefetch",
        "smart_offline_sync_liked_playlists",
        "smart_offline_played_cache_mode",
        "smart_offline_live_lyrics",
        "smart_offline_shake_to_skip",
        "smart_offline_auto_eq",
        "smart_offline_headset_resume",
        "smart_offline_daily_day",
        "smart_offline_daily_seconds",
        "smart_offline_streak_days",
    )

    suspend fun upload(): String = withContext(Dispatchers.IO) {
        val (projectId, apiKey, syncCode) = readConfig() ?: return@withContext "Enter Firebase Project ID, API Key & Sync Code"
        val url = endpoint(projectId, syncCode, apiKey)
        val payload = JSONObject()
        val fields = JSONObject()
        for (key in syncKeys) {
            val value = dataStoreManager.getString(key).first() ?: continue
            fields.put(key, JSONObject().put("stringValue", value))
        }
        fields.put("updated_at", JSONObject().put("stringValue", System.currentTimeMillis().toString()))
        payload.put("fields", fields)

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "PATCH"
            connectTimeout = 8000
            readTimeout = 8000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code in 200..299) {
                "Uploaded settings to Firebase"
            } else {
                Logger.w(TAG, "Firebase upload failed HTTP $code")
                "Upload failed (HTTP $code)"
            }
        } catch (e: Exception) {
            "Upload error: ${e.message}"
        } finally {
            conn.disconnect()
        }
    }

    suspend fun restore(): String = withContext(Dispatchers.IO) {
        val (projectId, apiKey, syncCode) = readConfig() ?: return@withContext "Enter Firebase Project ID, API Key & Sync Code"
        val url = endpoint(projectId, syncCode, apiKey)
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext "Restore failed (HTTP $code)"
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val fields = JSONObject(body).optJSONObject("fields") ?: return@withContext "No backup found"
            var count = 0
            for (key in syncKeys) {
                val obj = fields.optJSONObject(key) ?: continue
                val value = obj.optString("stringValue", "")
                dataStoreManager.putString(key, value)
                count++
            }
            "Restored $count setting(s) from Firebase"
        } catch (e: Exception) {
            "Restore error: ${e.message}"
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun readConfig(): Triple<String, String, String>? {
        val projectId = dataStoreManager.getString(KEY_PROJECT_ID).first()?.trim().orEmpty()
        val apiKey = dataStoreManager.getString(KEY_API_KEY).first()?.trim().orEmpty()
        val syncCode = dataStoreManager.getString(KEY_SYNC_CODE).first()?.trim().orEmpty()
            .replace(Regex("[^a-zA-Z0-9_-]"), "")
        if (projectId.isEmpty() || apiKey.isEmpty() || syncCode.isEmpty()) return null
        return Triple(projectId, apiKey, syncCode)
    }

    private fun endpoint(projectId: String, syncCode: String, apiKey: String): String =
        "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents/limusic_backup/$syncCode?key=$apiKey"

    companion object {
        private const val TAG = "FirebaseSyncHelper"
        const val KEY_PROJECT_ID = "firebase_project_id"
        const val KEY_API_KEY = "firebase_api_key"
        const val KEY_SYNC_CODE = "firebase_sync_code"
        const val KEY_ACTION_NONCE = "firebase_action_nonce" // "upload:<n>" | "restore:<n>"
        const val KEY_STATUS = "firebase_sync_status"
    }
}
