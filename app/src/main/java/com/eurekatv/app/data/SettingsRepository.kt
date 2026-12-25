package com.eurekatv.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.eurekatv.app.model.AppSettings
import com.eurekatv.app.model.GeminiModelOption
import com.eurekatv.app.model.OverlayCorner
import com.eurekatv.app.model.RemoteShortcut
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "eurekatv_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val MODEL_ID = stringPreferencesKey("model_id")
        val DEMO_MODE = booleanPreferencesKey("demo_mode_enabled")
        val AUTO_POPUP = booleanPreferencesKey("auto_popup_on_content_change")
        val VISUAL_CAPTURE = booleanPreferencesKey("visual_capture_enabled")
        val SPOILER_FREE = booleanPreferencesKey("spoiler_free_mode")
        val OVERLAY_CORNER = stringPreferencesKey("overlay_corner")
        val DISPLAY_DURATION_SEC = intPreferencesKey("display_duration_sec")
        val REMOTE_SHORTCUT = stringPreferencesKey("remote_shortcut")
        val AUTO_START_BOOT = booleanPreferencesKey("auto_start_on_boot")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            geminiApiKey = prefs[Keys.GEMINI_API_KEY] ?: "",
            modelId = prefs[Keys.MODEL_ID] ?: GeminiModelOption.GEMINI_HELIUM.modelId,
            demoModeEnabled = prefs[Keys.DEMO_MODE] ?: true,
            autoPopupOnContentChange = prefs[Keys.AUTO_POPUP] ?: true,
            visualCaptureEnabled = prefs[Keys.VISUAL_CAPTURE] ?: true,
            spoilerFreeMode = prefs[Keys.SPOILER_FREE] ?: true,
            overlayCorner = prefs[Keys.OVERLAY_CORNER]
                ?.let { name -> OverlayCorner.entries.firstOrNull { it.name == name } }
                ?: OverlayCorner.TOP_RIGHT,
            displayDurationSec = (prefs[Keys.DISPLAY_DURATION_SEC] ?: 12).coerceIn(5, 30),
            remoteShortcut = prefs[Keys.REMOTE_SHORTCUT]
                ?.let { name -> RemoteShortcut.entries.firstOrNull { it.name == name } }
                ?: RemoteShortcut.DOUBLE_PRESS_INFO,
            autoStartOnBoot = prefs[Keys.AUTO_START_BOOT] ?: false
        )
    }

    suspend fun getCurrentSettings(): AppSettings = settingsFlow.first()

    suspend fun updateApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.GEMINI_API_KEY] = trimmed
            if (trimmed.length >= 16) {
                prefs[Keys.DEMO_MODE] = false
            }
        }
    }

    suspend fun updateModel(model: GeminiModelOption) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.MODEL_ID] = model.modelId
        }
    }

    suspend fun setDemoMode(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DEMO_MODE] = enabled
        }
    }

    suspend fun setAutoPopup(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AUTO_POPUP] = enabled
        }
    }

    suspend fun setVisualCapture(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.VISUAL_CAPTURE] = enabled
        }
    }

    suspend fun setSpoilerFree(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SPOILER_FREE] = enabled
        }
    }

    suspend fun setOverlayCorner(corner: OverlayCorner) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.OVERLAY_CORNER] = corner.name
        }
    }

    suspend fun setDisplayDurationSec(seconds: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DISPLAY_DURATION_SEC] = seconds.coerceIn(5, 30)
        }
    }

    suspend fun setRemoteShortcut(shortcut: RemoteShortcut) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.REMOTE_SHORTCUT] = shortcut.name
        }
    }

    suspend fun setAutoStartOnBoot(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AUTO_START_BOOT] = enabled
        }
    }
}
