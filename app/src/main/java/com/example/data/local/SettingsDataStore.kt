package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import com.example.ui.theme.ArabicFontOption
import com.example.ui.theme.ShamTypographyPrefs
import com.example.utils.GuestSessionPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private object ShamDataStoreRegistry {
    private val stores = ConcurrentHashMap<String, DataStore<Preferences>>()

    fun getOrCreate(context: Context): DataStore<Preferences> {
        val appCtx = context.applicationContext
        val key = runCatching { appCtx.filesDir.canonicalPath }.getOrElse { appCtx.filesDir.absolutePath }
        return stores[key] ?: synchronized(this) {
            stores.getOrPut(key) {
                PreferenceDataStoreFactory.create(
                    produceFile = { appCtx.preferencesDataStoreFile("sham_ai_settings") }
                )
            }
        }
    }
}

data class ShamSettingsState(
    val typography: ShamTypographyPrefs = ShamTypographyPrefs(),
    val selectedModelKey: String = "SHAM",
    val activeExternalProviderId: String = "",
    val voiceBackgroundEnabled: Boolean = false,
    val merchantModeEnabled: Boolean = false,
    val guestModeAccepted: Boolean = false,
    val guestSessionId: String = "",
    val guestSessionMessageCount: Int = 0,
    val guestMessageTimestampsCsv: String = "",
    val autoCheckUpdates: Boolean = true,
    val lastSyncTimestamp: Long = 0L,
    val hideNotificationPreview: Boolean = false,
    val deviceSessionUid: String = "",
    val deviceSessionEpoch: Long = -1L,
    val preferOfflineLocalMode: Boolean = false,
    val exportWatermarkEnabled: Boolean = false,
    val mapDarkMode: Boolean = true,
    val mapStyleKey: String = "standard",
    val mapOfflineOnly: Boolean = false
)

class SettingsDataStore(private val context: Context) {
    private val dataStore = ShamDataStoreRegistry.getOrCreate(context)

    private object Keys {
        val FONT_KEY = stringPreferencesKey("font_family_key")
        val APPLY_TO_ALL = booleanPreferencesKey("apply_font_to_all")
        val APPLY_THULUTH_CHATS = booleanPreferencesKey("apply_thuluth_to_chats")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val FONT_WEIGHT = intPreferencesKey("font_weight_level")
        val MODEL_KEY = stringPreferencesKey("selected_model_key")
        val ACTIVE_EXTERNAL_PROVIDER_ID = stringPreferencesKey("active_external_provider_id")
        val VOICE_BG = booleanPreferencesKey("voice_bg_enabled")
        val MERCHANT_MODE = booleanPreferencesKey("merchant_mode_enabled")
        val GUEST_ACCEPTED = booleanPreferencesKey("guest_mode_accepted")
        val GUEST_SESSION_ID = stringPreferencesKey("guest_session_id")
        val GUEST_MESSAGE_COUNT = intPreferencesKey("guest_session_message_count")
        val GUEST_TIMESTAMPS_CSV = stringPreferencesKey("guest_message_timestamps_csv")
        val AUTO_UPDATE = booleanPreferencesKey("auto_check_updates")
        val LAST_SYNC = longPreferencesKey("last_sync_timestamp")
        val HIDE_NOTIFY_PREVIEW = booleanPreferencesKey("hide_notification_preview")
        val DEVICE_SESSION_UID = stringPreferencesKey("device_session_uid")
        val DEVICE_SESSION_EPOCH = longPreferencesKey("device_session_epoch")
        val PREFER_OFFLINE_LOCAL = booleanPreferencesKey("prefer_offline_local_mode")
        val EXPORT_WATERMARK = booleanPreferencesKey("export_watermark_enabled")
        val MAP_DARK_MODE = booleanPreferencesKey("map_dark_mode")
        val MAP_STYLE_KEY = stringPreferencesKey("map_style_key")
        val MAP_OFFLINE_ONLY = booleanPreferencesKey("map_offline_only")
    }

    val settingsFlow: Flow<ShamSettingsState> = dataStore.data.map { prefs ->
        val font = ArabicFontOption.fromKey(prefs[Keys.FONT_KEY])
        ShamSettingsState(
            typography = ShamTypographyPrefs(
                selectedFont = font,
                applyToAllText = prefs[Keys.APPLY_TO_ALL] ?: false,
                applyThuluthToChats = prefs[Keys.APPLY_THULUTH_CHATS] ?: false,
                fontScale = (prefs[Keys.FONT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.4f),
                fontWeightLevel = (prefs[Keys.FONT_WEIGHT] ?: 400).coerceIn(300, 700)
            ),
            selectedModelKey = prefs[Keys.MODEL_KEY] ?: "SHAM",
            activeExternalProviderId = prefs[Keys.ACTIVE_EXTERNAL_PROVIDER_ID] ?: "",
            voiceBackgroundEnabled = prefs[Keys.VOICE_BG] ?: false,
            merchantModeEnabled = prefs[Keys.MERCHANT_MODE] ?: false,
            guestModeAccepted = prefs[Keys.GUEST_ACCEPTED] ?: false,
            guestSessionId = prefs[Keys.GUEST_SESSION_ID] ?: "",
            guestSessionMessageCount = prefs[Keys.GUEST_MESSAGE_COUNT] ?: 0,
            guestMessageTimestampsCsv = prefs[Keys.GUEST_TIMESTAMPS_CSV] ?: "",
            autoCheckUpdates = prefs[Keys.AUTO_UPDATE] ?: true,
            lastSyncTimestamp = prefs[Keys.LAST_SYNC] ?: 0L,
            hideNotificationPreview = prefs[Keys.HIDE_NOTIFY_PREVIEW] ?: false,
            deviceSessionUid = prefs[Keys.DEVICE_SESSION_UID] ?: "",
            deviceSessionEpoch = prefs[Keys.DEVICE_SESSION_EPOCH] ?: -1L,
            preferOfflineLocalMode = prefs[Keys.PREFER_OFFLINE_LOCAL] ?: false,
            exportWatermarkEnabled = prefs[Keys.EXPORT_WATERMARK] ?: false,
            mapDarkMode = prefs[Keys.MAP_DARK_MODE] ?: true,
            mapStyleKey = prefs[Keys.MAP_STYLE_KEY] ?: "standard",
            mapOfflineOnly = prefs[Keys.MAP_OFFLINE_ONLY] ?: false
        )
    }

    suspend fun ensureGuestSessionId(): String {
        val current = dataStore.data.first()[Keys.GUEST_SESSION_ID].orEmpty()
        if (current.isNotBlank()) return current
        val created = UUID.randomUUID().toString()
        dataStore.edit {
            val existing = it[Keys.GUEST_SESSION_ID].orEmpty()
            if (existing.isBlank()) {
                it[Keys.GUEST_SESSION_ID] = created
            }
        }
        return dataStore.data.first()[Keys.GUEST_SESSION_ID].orEmpty().ifBlank { created }
    }

    suspend fun recordGuestTextMessageSent(nowMillis: Long = System.currentTimeMillis()) {
        dataStore.edit {
            if (it[Keys.GUEST_SESSION_ID].isNullOrBlank()) {
                it[Keys.GUEST_SESSION_ID] = UUID.randomUUID().toString()
            }
            val currentCount = it[Keys.GUEST_MESSAGE_COUNT] ?: 0
            val timestamps = GuestSessionPolicy.parseTimestampsCsv(it[Keys.GUEST_TIMESTAMPS_CSV].orEmpty())
            val pruned = GuestSessionPolicy.recordTimestampAndPrune(nowMillis, timestamps)
            it[Keys.GUEST_MESSAGE_COUNT] = currentCount + 1
            it[Keys.GUEST_TIMESTAMPS_CSV] = GuestSessionPolicy.serializeTimestampsCsv(pruned)
            it[Keys.GUEST_ACCEPTED] = true
        }
    }

    suspend fun resetAndRotateGuestSession(): String {
        val nextId = UUID.randomUUID().toString()
        dataStore.edit {
            it[Keys.GUEST_SESSION_ID] = nextId
            it[Keys.GUEST_MESSAGE_COUNT] = 0
            it[Keys.GUEST_TIMESTAMPS_CSV] = ""
            it[Keys.GUEST_ACCEPTED] = false
        }
        return nextId
    }

    suspend fun setFontOption(font: ArabicFontOption) {
        dataStore.edit {
            it[Keys.FONT_KEY] = font.key
            it[Keys.APPLY_TO_ALL] = true
            if (font != ArabicFontOption.THULUTH) {
                it[Keys.APPLY_THULUTH_CHATS] = false
            }
        }
    }

    suspend fun setApplyFontToAll(enabled: Boolean) {
        dataStore.edit { it[Keys.APPLY_TO_ALL] = enabled }
    }

    suspend fun setApplyThuluthToChats(enabled: Boolean) {
        dataStore.edit { it[Keys.APPLY_THULUTH_CHATS] = enabled }
    }

    suspend fun setFontScale(scale: Float) {
        dataStore.edit { it[Keys.FONT_SCALE] = scale.coerceIn(0.85f, 1.4f) }
    }

    suspend fun setFontWeightLevel(weight: Int) {
        dataStore.edit { it[Keys.FONT_WEIGHT] = weight.coerceIn(300, 700) }
    }

    suspend fun restoreDefaultFont() {
        dataStore.edit {
            it[Keys.FONT_KEY] = ArabicFontOption.THULUTH.key
            it[Keys.APPLY_TO_ALL] = false
            it[Keys.APPLY_THULUTH_CHATS] = false
            it[Keys.FONT_SCALE] = 1.0f
            it[Keys.FONT_WEIGHT] = 400
        }
    }

    suspend fun setSelectedModel(modelKey: String) {
        dataStore.edit {
            it[Keys.MODEL_KEY] = modelKey
            it[Keys.ACTIVE_EXTERNAL_PROVIDER_ID] = ""
        }
    }

    suspend fun setActiveExternalProviderId(providerId: String) {
        dataStore.edit { it[Keys.ACTIVE_EXTERNAL_PROVIDER_ID] = providerId.trim() }
    }

    suspend fun setVoiceBackgroundEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.VOICE_BG] = enabled }
    }

    suspend fun setMerchantModeEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.MERCHANT_MODE] = enabled }
    }

    suspend fun setGuestModeAccepted(accepted: Boolean) {
        dataStore.edit { it[Keys.GUEST_ACCEPTED] = accepted }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_UPDATE] = enabled }
    }

    suspend fun setLastSyncTimestamp(ts: Long) {
        dataStore.edit { it[Keys.LAST_SYNC] = ts }
    }

    suspend fun setHideNotificationPreview(enabled: Boolean) {
        dataStore.edit { it[Keys.HIDE_NOTIFY_PREVIEW] = enabled }
        context.applicationContext
            .getSharedPreferences("sham_notify_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("hide_preview_global", enabled)
            .apply()
    }

    suspend fun setDeviceSessionEpoch(uid: String, epoch: Long) {
        dataStore.edit {
            it[Keys.DEVICE_SESSION_UID] = uid
            it[Keys.DEVICE_SESSION_EPOCH] = epoch
        }
    }

    suspend fun clearDeviceSessionEpoch() {
        dataStore.edit {
            it[Keys.DEVICE_SESSION_UID] = ""
            it[Keys.DEVICE_SESSION_EPOCH] = -1L
        }
    }

    suspend fun setPreferOfflineLocalMode(enabled: Boolean) {
        dataStore.edit { it[Keys.PREFER_OFFLINE_LOCAL] = enabled }
    }

    suspend fun setExportWatermarkEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.EXPORT_WATERMARK] = enabled }
    }

    suspend fun setMapDarkMode(dark: Boolean) {
        dataStore.edit { it[Keys.MAP_DARK_MODE] = dark }
    }

    suspend fun setMapStyleKey(styleKey: String) {
        dataStore.edit { it[Keys.MAP_STYLE_KEY] = styleKey }
    }

    suspend fun setMapOfflineOnly(enabled: Boolean) {
        dataStore.edit { it[Keys.MAP_OFFLINE_ONLY] = enabled }
    }
}
