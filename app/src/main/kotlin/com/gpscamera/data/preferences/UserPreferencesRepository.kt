package com.gpscamera.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gpscamera.core.common.FlashMode
import com.gpscamera.core.common.PhotoQuality
import com.gpscamera.core.common.WatermarkConfig
import com.gpscamera.core.common.WatermarkFontFamily
import com.gpscamera.core.common.WatermarkPosition
import com.gpscamera.core.common.WatermarkStyle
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
        val watermarkStyle = stringPreferencesKey("watermark_style")
        val watermarkFontFamily = stringPreferencesKey("watermark_font_family")
        val watermarkHeadingScale = floatPreferencesKey("watermark_heading_scale")
        val legacyWatermarkTextSize = stringPreferencesKey("watermark_text_size")
        val watermarkPosition = stringPreferencesKey("watermark_position")
        val watermarkBgOpacity = floatPreferencesKey("watermark_bg_opacity")
        val watermarkTextShadow = booleanPreferencesKey("watermark_text_shadow")
        val watermarkLocation = booleanPreferencesKey("watermark_location")
        val watermarkCoordinates = booleanPreferencesKey("watermark_coordinates")
        val watermarkDateTime = booleanPreferencesKey("watermark_datetime")
        val watermarkAccuracy = booleanPreferencesKey("watermark_accuracy")
        val watermarkAltitude = booleanPreferencesKey("watermark_altitude")
        val watermarkCompass = booleanPreferencesKey("watermark_compass")
        val allowCaptureWithoutGps = booleanPreferencesKey("allow_capture_without_gps")
        val preferHighAccuracyGps = booleanPreferencesKey("prefer_high_accuracy_gps")
        val enableAddressLookup = booleanPreferencesKey("enable_address_lookup")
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

        val migratedScale = this[Keys.watermarkHeadingScale] ?: when (this[Keys.legacyWatermarkTextSize]) {
            "Small" -> 0.95f
            "Large" -> 1.40f
            else -> wmDefaults.headingScale
        }

        val settings = SettingsUiState(
            photoQuality = parseEnumOrDefault(this[Keys.photoQuality], defaults.photoQuality),
            watermark = WatermarkConfig(
                enabled = this[Keys.watermarkEnabled] ?: wmDefaults.enabled,
                style = parseEnumOrDefault(this[Keys.watermarkStyle], wmDefaults.style),
                fontFamily = parseEnumOrDefault(this[Keys.watermarkFontFamily], wmDefaults.fontFamily),
                headingScale = migratedScale.coerceIn(0.85f, 1.65f),
                position = parseEnumOrDefault(this[Keys.watermarkPosition], wmDefaults.position),
                backgroundOpacity = (this[Keys.watermarkBgOpacity] ?: wmDefaults.backgroundOpacity)
                    .coerceIn(0f, 0.90f),
                textShadowEnabled = this[Keys.watermarkTextShadow] ?: wmDefaults.textShadowEnabled,
                showLocationLabel = this[Keys.watermarkLocation] ?: wmDefaults.showLocationLabel,
                showCoordinates = this[Keys.watermarkCoordinates] ?: wmDefaults.showCoordinates,
                showDateTime = this[Keys.watermarkDateTime] ?: wmDefaults.showDateTime,
                showAccuracy = this[Keys.watermarkAccuracy] ?: wmDefaults.showAccuracy,
                showAltitude = this[Keys.watermarkAltitude] ?: wmDefaults.showAltitude,
                showCompassDirection = this[Keys.watermarkCompass] ?: wmDefaults.showCompassDirection
            ),
            saveOriginalWithoutWatermark = this[Keys.saveOriginal]
                ?: defaults.saveOriginalWithoutWatermark,
            allowCaptureWithoutGps = this[Keys.allowCaptureWithoutGps]
                ?: defaults.allowCaptureWithoutGps,
            preferHighAccuracyGps = this[Keys.preferHighAccuracyGps]
                ?: defaults.preferHighAccuracyGps,
            enableAddressLookup = this[Keys.enableAddressLookup]
                ?: defaults.enableAddressLookup,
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
        this[Keys.watermarkStyle] = settings.watermark.style.name
        this[Keys.watermarkFontFamily] = settings.watermark.fontFamily.name
        this[Keys.watermarkHeadingScale] = settings.watermark.headingScale
        this[Keys.watermarkPosition] = settings.watermark.position.name
        this[Keys.watermarkBgOpacity] = settings.watermark.backgroundOpacity
        this[Keys.watermarkTextShadow] = settings.watermark.textShadowEnabled
        this[Keys.watermarkLocation] = settings.watermark.showLocationLabel
        this[Keys.watermarkCoordinates] = settings.watermark.showCoordinates
        this[Keys.watermarkDateTime] = settings.watermark.showDateTime
        this[Keys.watermarkAccuracy] = settings.watermark.showAccuracy
        this[Keys.watermarkAltitude] = settings.watermark.showAltitude
        this[Keys.watermarkCompass] = settings.watermark.showCompassDirection
        this[Keys.allowCaptureWithoutGps] = settings.allowCaptureWithoutGps
        this[Keys.preferHighAccuracyGps] = settings.preferHighAccuracyGps
        this[Keys.enableAddressLookup] = settings.enableAddressLookup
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
