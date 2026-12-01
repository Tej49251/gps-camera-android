package com.gpscamera.data.preferences

import com.gpscamera.core.common.FlashMode
import com.gpscamera.core.common.PhotoQuality
import com.gpscamera.core.common.WatermarkFontFamily
import com.gpscamera.core.common.WatermarkPosition
import com.gpscamera.core.common.WatermarkStyle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserPreferencesTest {
    @Test
    fun parseEnumOrDefaultFallsBackOnInvalidValues() {
        assertEquals(
            PhotoQuality.Balanced,
            UserPreferencesRepository.parseEnumOrDefault("Balanced", PhotoQuality.High)
        )
        assertEquals(
            PhotoQuality.High,
            UserPreferencesRepository.parseEnumOrDefault("CORRUPT_VALUE", PhotoQuality.High)
        )
        assertEquals(
            WatermarkPosition.BottomLeft,
            UserPreferencesRepository.parseEnumOrDefault(null, WatermarkPosition.BottomLeft)
        )
        assertEquals(
            WatermarkStyle.TravelStamp,
            UserPreferencesRepository.parseEnumOrDefault("TravelStamp", WatermarkStyle.PremiumCard)
        )
        assertEquals(
            WatermarkFontFamily.PlusJakartaSans,
            UserPreferencesRepository.parseEnumOrDefault("PlusJakartaSans", WatermarkFontFamily.DefaultEditorial)
        )
    }

    @Test
    fun inMemoryPreferencesStoreUpdatesAndResets() = runBlocking {
        val store = InMemoryPreferencesStore()

        store.updateSettings {
            it.copy(
                photoQuality = PhotoQuality.StorageSaver,
                enableAddressLookup = false,
                embedGpsExif = false,
                stripGpsMetadataOnShare = false,
                watermark = it.watermark.copy(
                    style = WatermarkStyle.MinimalPhotographer,
                    fontFamily = WatermarkFontFamily.Roboto,
                    position = WatermarkPosition.TopRight,
                    headingScale = 1.50f,
                    backgroundOpacity = 0.25f,
                    textShadowEnabled = false,
                    showCompassDirection = true
                )
            )
        }
        store.setFlashMode(FlashMode.On)

        val updated = store.preferences.first()
        assertEquals(PhotoQuality.StorageSaver, updated.settings.photoQuality)
        assertFalse(updated.settings.enableAddressLookup)
        assertFalse(updated.settings.embedGpsExif)
        assertFalse(updated.settings.stripGpsMetadataOnShare)
        assertEquals(WatermarkStyle.MinimalPhotographer, updated.settings.watermark.style)
        assertEquals(WatermarkFontFamily.Roboto, updated.settings.watermark.fontFamily)
        assertEquals(WatermarkPosition.TopRight, updated.settings.watermark.position)
        assertEquals(1.50f, updated.settings.watermark.headingScale, 0.001f)
        assertEquals(0.25f, updated.settings.watermark.backgroundOpacity, 0.001f)
        assertFalse(updated.settings.watermark.textShadowEnabled)
        assertTrue(updated.settings.watermark.showCompassDirection)
        assertEquals(FlashMode.On, updated.flashMode)

        store.resetToDefaults()
        val reset = store.preferences.first()
        assertEquals(PhotoQuality.High, reset.settings.photoQuality)
        assertEquals(WatermarkStyle.PremiumCard, reset.settings.watermark.style)
        assertEquals(WatermarkFontFamily.DefaultEditorial, reset.settings.watermark.fontFamily)
        assertEquals(WatermarkPosition.BottomLeft, reset.settings.watermark.position)
        assertTrue(reset.settings.enableAddressLookup)
        assertTrue(reset.settings.embedGpsExif)
        assertTrue(reset.settings.stripGpsMetadataOnShare)
        assertEquals(FlashMode.Auto, reset.flashMode)
    }
}
