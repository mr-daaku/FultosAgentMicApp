package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.link.AuthCrypto
import com.example.link.ConnectionEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.fultosDataStore by preferencesDataStore(name = "fultos_prefs")

class SettingsRepository(private val context: Context) {

    val settingsFlow: Flow<FultosSettings> = context.fultosDataStore.data.map { prefs ->
        val modeName = prefs[KEY_VOICE_MODE] ?: VoiceMode.HOLD.name
        val langName = prefs[KEY_VOICE_LANG] ?: VoiceLanguage.AUTO.name
        val qualityVal = prefs[KEY_SCREEN_QUALITY] ?: ScreenQuality.MEDIUM.value

        FultosSettings(
            serverIp = prefs[KEY_SERVER_IP].orEmpty(),
            port = prefs[KEY_PORT] ?: 8766,
            pairingKey = prefs[KEY_PAIRING_KEY].orEmpty(),
            devId = prefs[KEY_DEV_ID].orEmpty(),
            voiceMode = VoiceMode.entries.firstOrNull { it.name == modeName && it != VoiceMode.AUTO } ?: VoiceMode.HOLD,
            voiceLanguage = VoiceLanguage.entries.firstOrNull { it.name == langName } ?: VoiceLanguage.AUTO,
            screenQuality = ScreenQuality.entries.firstOrNull { it.value == qualityVal } ?: ScreenQuality.MEDIUM,
            screenFps = prefs[KEY_SCREEN_FPS] ?: 8,
            screenMaxWidth = prefs[KEY_SCREEN_MAX_W] ?: 1280,
            monitorId = prefs[KEY_MONITOR_ID] ?: 1,
            pauseInBackground = prefs[KEY_PAUSE_BG] ?: true,
            events = decodeEvents(prefs[KEY_EVENTS].orEmpty()),
        )
    }

    suspend fun ensureDevId(): String {
        var resolved = ""
        context.fultosDataStore.edit { prefs ->
            val existing = prefs[KEY_DEV_ID]
            if (existing.isNullOrBlank()) {
                val created = UUID.randomUUID().toString()
                prefs[KEY_DEV_ID] = created
                resolved = created
            } else {
                resolved = existing
            }
        }
        return resolved
    }

    suspend fun saveConnection(ip: String, port: Int, key: String) {
        context.fultosDataStore.edit { prefs ->
            prefs[KEY_SERVER_IP] = ip.trim()
            prefs[KEY_PORT] = port
            prefs[KEY_PAIRING_KEY] = AuthCrypto.formatKeyForDisplay(key)
        }
    }

    suspend fun forgetSavedKey() {
        context.fultosDataStore.edit { prefs ->
            prefs.remove(KEY_PAIRING_KEY)
        }
    }

    suspend fun saveVoice(mode: VoiceMode, lang: VoiceLanguage) {
        val safeMode = if (mode == VoiceMode.AUTO) VoiceMode.HOLD else mode
        context.fultosDataStore.edit { prefs ->
            prefs[KEY_VOICE_MODE] = safeMode.name
            prefs[KEY_VOICE_LANG] = lang.name
        }
    }

    suspend fun saveScreen(
        quality: ScreenQuality,
        fps: Int,
        maxWidth: Int,
        monitorId: Int,
        pauseInBackground: Boolean,
    ) {
        context.fultosDataStore.edit { prefs ->
            prefs[KEY_SCREEN_QUALITY] = quality.value
            prefs[KEY_SCREEN_FPS] = fps
            prefs[KEY_SCREEN_MAX_W] = maxWidth
            prefs[KEY_MONITOR_ID] = monitorId
            prefs[KEY_PAUSE_BG] = pauseInBackground
        }
    }

    suspend fun appendConnectionEvent(event: ConnectionEvent) {
        context.fultosDataStore.edit { prefs ->
            val current = decodeEvents(prefs[KEY_EVENTS].orEmpty())
            val updated = (listOf(event) + current).take(MAX_EVENTS)
            prefs[KEY_EVENTS] = encodeEvents(updated)
        }
    }

    private fun encodeEvents(items: List<ConnectionEvent>): String =
        items.joinToString("\n") { ev ->
            val safeSummary = ev.summary.replace("|", "/").replace("\n", " ")
            "${ev.timestampMs}|${if (ev.isError) 1 else 0}|$safeSummary"
        }

    private fun decodeEvents(raw: String): List<ConnectionEvent> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull { line ->
                val parts = line.split("|", limit = 3)
                if (parts.size < 3) return@mapNotNull null
                val ts = parts[0].toLongOrNull() ?: return@mapNotNull null
                val isErr = parts[1] == "1"
                ConnectionEvent(ts, parts[2], isErr)
            }
            .take(MAX_EVENTS)
            .toList()
    }

    companion object {
        private const val MAX_EVENTS = 10
        private val KEY_SERVER_IP: Preferences.Key<String> = stringPreferencesKey("server_ip")
        private val KEY_PORT: Preferences.Key<Int> = intPreferencesKey("port")
        private val KEY_PAIRING_KEY: Preferences.Key<String> = stringPreferencesKey("pairing_key")
        private val KEY_DEV_ID: Preferences.Key<String> = stringPreferencesKey("dev_id")
        private val KEY_VOICE_MODE: Preferences.Key<String> = stringPreferencesKey("voice_mode")
        private val KEY_VOICE_LANG: Preferences.Key<String> = stringPreferencesKey("voice_lang")
        private val KEY_SCREEN_QUALITY: Preferences.Key<Int> = intPreferencesKey("screen_quality")
        private val KEY_SCREEN_FPS: Preferences.Key<Int> = intPreferencesKey("screen_fps")
        private val KEY_SCREEN_MAX_W: Preferences.Key<Int> = intPreferencesKey("screen_max_w")
        private val KEY_MONITOR_ID: Preferences.Key<Int> = intPreferencesKey("monitor_id")
        private val KEY_PAUSE_BG: Preferences.Key<Boolean> = booleanPreferencesKey("pause_bg")
        private val KEY_EVENTS: Preferences.Key<String> = stringPreferencesKey("events")
    }
}
