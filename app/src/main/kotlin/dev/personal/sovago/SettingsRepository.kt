package dev.personal.sovago

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.personal.sovago.coregeo.VehicleProfile
import dev.personal.sovago.voicealert.AlertPreferences
import dev.personal.sovago.voicealert.AudioMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sovaDataStore: DataStore<Preferences> by preferencesDataStore(name = "sova_go_settings")

data class AppSettings(
    val vehicleProfile: VehicleProfile = VehicleProfile.CAR,
    val geoapifyApiKey: String = BuildConfig.DEFAULT_GEOAPIFY_API_KEY,
    val photonBaseUrl: String = "",
    val pmtilesReleaseUrl: String = BuildConfig.DEFAULT_PMTILES_RELEASE_URL,
    val alertsGeoJsonUrl: String = BuildConfig.DEFAULT_ALERTS_GEOJSON_URL,
    val useRemotePmTilesStream: Boolean = false,
    val darkMode: Boolean = true,
    val audioMode: AudioMode = AudioMode.VOICE_AND_BEEP,
    val overspeedToleranceKmh: Int = 3,
    val speechRate: Float = 1.05f,
    val selectedVoiceName: String? = null,
    val enableTurnVoice: Boolean = true,
    val enableCameraAlerts: Boolean = true,
    val enableTrafficSignalAlerts: Boolean = false,
    val enableTollAlerts: Boolean = true,
    val enableResidentialAlerts: Boolean = true,
    val overlayOpacity: Float = 0.94f,
    val hudMirrored: Boolean = false,
) {
    fun toAlertPreferences(): AlertPreferences = AlertPreferences(
        overspeedToleranceKmh = overspeedToleranceKmh,
        audioMode = audioMode,
        speechRate = speechRate,
        selectedVoiceName = selectedVoiceName,
        enableTurnVoice = enableTurnVoice,
        enableCameraAlerts = enableCameraAlerts,
        enableTrafficSignalAlerts = enableTrafficSignalAlerts,
        enableTollAlerts = enableTollAlerts,
        enableResidentialAlerts = enableResidentialAlerts,
    )
}

class SettingsRepository(private val context: Context) {
    private object Keys {
        val VEHICLE = stringPreferencesKey("vehicle_profile")
        val GEOAPIFY_KEY = stringPreferencesKey("geoapify_api_key")
        val PHOTON_URL = stringPreferencesKey("photon_base_url")
        val PMTILES_URL = stringPreferencesKey("pmtiles_release_url")
        val ALERTS_URL = stringPreferencesKey("alerts_geojson_url")
        val USE_REMOTE_PMTILES = booleanPreferencesKey("use_remote_pmtiles")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val AUDIO_MODE = stringPreferencesKey("audio_mode")
        val TOLERANCE = intPreferencesKey("overspeed_tolerance")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val VOICE_NAME = stringPreferencesKey("selected_voice_name")
        val TURN_VOICE = booleanPreferencesKey("enable_turn_voice")
        val CAM_ALERTS = booleanPreferencesKey("enable_cam_alerts")
        val SIGNAL_ALERTS = booleanPreferencesKey("enable_signal_alerts")
        val TOLL_ALERTS = booleanPreferencesKey("enable_toll_alerts")
        val RES_ALERTS = booleanPreferencesKey("enable_res_alerts")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val HUD_MIRRORED = booleanPreferencesKey("hud_mirrored")
    }

    val settings: Flow<AppSettings> = context.sovaDataStore.data.map { p ->
        val storedKey = p[Keys.GEOAPIFY_KEY].orEmpty()
        val storedPmTiles = p[Keys.PMTILES_URL].orEmpty()
        val storedAlertsUrl = p[Keys.ALERTS_URL].orEmpty()
        AppSettings(
            vehicleProfile = runCatching { VehicleProfile.valueOf(p[Keys.VEHICLE] ?: "") }
                .getOrDefault(VehicleProfile.CAR),
            geoapifyApiKey = storedKey.ifBlank { BuildConfig.DEFAULT_GEOAPIFY_API_KEY },
            photonBaseUrl = p[Keys.PHOTON_URL].orEmpty(),
            pmtilesReleaseUrl = storedPmTiles.ifBlank { BuildConfig.DEFAULT_PMTILES_RELEASE_URL },
            alertsGeoJsonUrl = storedAlertsUrl.ifBlank { BuildConfig.DEFAULT_ALERTS_GEOJSON_URL },
            useRemotePmTilesStream = p[Keys.USE_REMOTE_PMTILES] ?: false,
            darkMode = p[Keys.DARK_MODE] ?: true,
            audioMode = runCatching { AudioMode.valueOf(p[Keys.AUDIO_MODE] ?: "") }
                .getOrDefault(AudioMode.VOICE_AND_BEEP),
            overspeedToleranceKmh = (p[Keys.TOLERANCE] ?: 3).coerceIn(0, 10),
            speechRate = (p[Keys.SPEECH_RATE] ?: 1.05f).coerceIn(0.8f, 1.4f),
            selectedVoiceName = p[Keys.VOICE_NAME]?.takeIf { it.isNotBlank() },
            enableTurnVoice = p[Keys.TURN_VOICE] ?: true,
            enableCameraAlerts = p[Keys.CAM_ALERTS] ?: true,
            enableTrafficSignalAlerts = p[Keys.SIGNAL_ALERTS] ?: false,
            enableTollAlerts = p[Keys.TOLL_ALERTS] ?: true,
            enableResidentialAlerts = p[Keys.RES_ALERTS] ?: true,
            overlayOpacity = (p[Keys.OVERLAY_OPACITY] ?: 0.94f).coerceIn(0.45f, 1.0f),
            hudMirrored = p[Keys.HUD_MIRRORED] ?: false,
        )
    }

    suspend fun setVehicleProfile(profile: VehicleProfile) = edit { it[Keys.VEHICLE] = profile.name }
    suspend fun setGeoapifyApiKey(key: String) = edit { it[Keys.GEOAPIFY_KEY] = key.trim() }
    suspend fun setPhotonBaseUrl(url: String) = edit { it[Keys.PHOTON_URL] = url.trim() }
    suspend fun setPmTilesReleaseUrl(url: String) = edit { it[Keys.PMTILES_URL] = url.trim() }
    suspend fun setAlertsGeoJsonUrl(url: String) = edit { it[Keys.ALERTS_URL] = url.trim() }
    suspend fun setUseRemotePmTilesStream(enabled: Boolean) = edit { it[Keys.USE_REMOTE_PMTILES] = enabled }
    suspend fun setDarkMode(enabled: Boolean) = edit { it[Keys.DARK_MODE] = enabled }
    suspend fun setAudioMode(mode: AudioMode) = edit { it[Keys.AUDIO_MODE] = mode.name }
    suspend fun setTolerance(kmh: Int) = edit { it[Keys.TOLERANCE] = kmh.coerceIn(0, 10) }
    suspend fun setSpeechRate(rate: Float) = edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.8f, 1.4f) }
    suspend fun setSelectedVoiceName(name: String?) = edit { it[Keys.VOICE_NAME] = name.orEmpty() }
    suspend fun setTurnVoice(enabled: Boolean) = edit { it[Keys.TURN_VOICE] = enabled }
    suspend fun setCameraAlerts(enabled: Boolean) = edit { it[Keys.CAM_ALERTS] = enabled }
    suspend fun setTrafficSignalAlerts(enabled: Boolean) = edit { it[Keys.SIGNAL_ALERTS] = enabled }
    suspend fun setTollAlerts(enabled: Boolean) = edit { it[Keys.TOLL_ALERTS] = enabled }
    suspend fun setResidentialAlerts(enabled: Boolean) = edit { it[Keys.RES_ALERTS] = enabled }
    suspend fun setOverlayOpacity(opacity: Float) = edit { it[Keys.OVERLAY_OPACITY] = opacity.coerceIn(0.45f, 1.0f) }
    suspend fun setHudMirrored(mirrored: Boolean) = edit { it[Keys.HUD_MIRRORED] = mirrored }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.sovaDataStore.edit(block)
    }
}
