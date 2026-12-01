package com.gpscamera.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gpscamera.core.common.FlashMode
import com.gpscamera.core.common.PhotoQuality
import com.gpscamera.core.common.WatermarkConfig
import com.gpscamera.core.common.WatermarkPosition
import com.gpscamera.core.common.WatermarkTextSize
import com.gpscamera.feature.settings.SettingsUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.gpsCameraDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "gps_camera_prefs"
)

class UserPreferencesRepository private constructor(
    private val dataStore: DataStore<Preferences>
) : PreferencesStore {

    private object Keys {
        val photoQuality = stringPreferencesKey("photo_quality")
        val saveOriginal = booleanPreferencesKey("save_original_without_watermark")
        val watermarkEnabled = booleanPreferencesKey("watermark_enabled")
        val watermarkLocation = booleanPreferencesKey("watermark_location")
        val watermarkCoordinates = booleanPreferencesKey("watermark_coordinates")
        val watermarkDateTime = booleanPreferencesKey("watermark_datetime")
        val watermarkAccuracy = booleanPreferencesKey("watermark_accuracy")
        val watermarkAltitude = booleanPreferencesKey("watermark_altitude")
        val watermarkPosition = stringPreferencesKey("watermark_position")
        val watermarkTextSize = stringPreferencesKey("watermark_text_size")
        val allowCaptureWithoutGps = booleanPreferencesKey("allow_capture_without_gps")
        val preferHighAccuracyGps = booleanPreferencesKey("prefer_high_accuracy_gps")
        val embedGpsExif = booleanPreferencesKey("embed_gps_exif")
        val stripGpsOnShare = booleanPreferencesKey("strip_gps_on_share")
        val flashMode = stringPreferencesKey("flash_mode")
    }

    override val preferences: Flow<StoredPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs.toStoredPreferences() }

    override suspend fun updateSettings(transform: (SettingsUiState) -> SettingsUiState) {
        dataStore.edit { prefs ->
            val current = prefs.toStoredPreferences().settings
            val updated = transform(current)
            prefs.writeSettings(updated)
        }
    }

    override suspend fun setFlashMode(flashMode: FlashMode) {
        dataStore.edit { prefs ->
            prefs[Keys.flashMode] = flashMode.name
        }
    }

    override suspend fun resetToDefaults() {
        dataStore.edit { prefs ->
            prefs.clear()
        }
    }

    private fun Preferences.toStoredPreferences(): StoredPreferences {
        val defaults = SettingsUiState()
        val wmDefaults = defaults.watermark
        val settings = SettingsUiState(
            photoQuality = parseEnumOrDefault(this[Keys.photoQuality], defaults.photoQuality),
            watermark = WatermarkConfig(
                enabled = this[Keys.watermarkEnabled] ?: wmDefaults.enabled,
                showLocationLabel = this[Keys.watermarkLocation] ?: wmDefaults.showLocationLabel,
                showCoordinates = this[Keys.watermarkCoordinates] ?: wmDefaults.showCoordinates,
                showDateTime = this[Keys.watermarkDateTime] ?: wmDefaults.showDateTime,
                showAccuracy = this[Keys.watermarkAccuracy] ?: wmDefaults.showAccuracy,
                showAltitude = this[Keys.watermarkAltitude] ?: wmDefaults.showAltitude,
                position = parseEnumOrDefault(this[Keys.watermarkPosition], wmDefaults.position),
                textSize = parseEnumOrDefault(this[Keys.watermarkTextSize], wmDefaults.textSize)
            ),
            saveOriginalWithoutWatermark = this[Keys.saveOriginal]
                ?: defaults.saveOriginalWithoutWatermark,
            allowCaptureWithoutGps = this[Keys.allowCaptureWithoutGps]
                ?: defaults.allowCaptureWithoutGps,
            preferHighAccuracyGps = this[Keys.preferHighAccuracyGps]
                ?: defaults.preferHighAccuracyGps,
            embedGpsExif = this[Keys.embedGpsExif] ?: defaults.embedGpsExif,
            stripGpsMetadataOnShare = this[Keys.stripGpsOnShare]
                ?: defaults.stripGpsMetadataOnShare
        )
        val flash = parseEnumOrDefault(this[Keys.flashMode], FlashMode.Auto)
        return StoredPreferences(settings = settings, flashMode = flash)
    }

    private fun MutablePreferences.writeSettings(settings: SettingsUiState) {
        this[Keys.photoQuality] = settings.photoQuality.name
        this[Keys.saveOriginal] = settings.saveOriginalWithoutWatermark
        this[Keys.watermarkEnabled] = settings.watermark.enabled
        this[Keys.watermarkLocation] = settings.watermark.showLocationLabel
        this[Keys.watermarkCoordinates] = settings.watermark.showCoordinates
        this[Keys.watermarkDateTime] = settings.watermark.showDateTime
        this[Keys.watermarkAccuracy] = settings.watermark.showAccuracy
        this[Keys.watermarkAltitude] = settings.watermark.showAltitude
        this[Keys.watermarkPosition] = settings.watermark.position.name
        this[Keys.watermarkTextSize] = settings.watermark.textSize.name
        this[Keys.allowCaptureWithoutGps] = settings.allowCaptureWithoutGps
        this[Keys.preferHighAccuracyGps] = settings.preferHighAccuracyGps
        this[Keys.embedGpsExif] = settings.embedGpsExif
        this[Keys.stripGpsOnShare] = settings.stripGpsMetadataOnShare
    }

    companion object {
        @Volatile
        private var instance: UserPreferencesRepository? = null

        fun getInstance(context: Context): UserPreferencesRepository =
            instance ?: synchronized(this) {
                instance ?: UserPreferencesRepository(context.applicationContext.gpsCameraDataStore).also {
                    instance = it
                }
            }

        internal inline fun <reified T : Enum<T>> parseEnumOrDefault(
            rawValue: String?,
            default: T
        ): T {
            if (rawValue.isNullOrBlank()) return default
            return enumValues<T>().firstOrNull { it.name == rawValue } ?: default
        }
    }
}
