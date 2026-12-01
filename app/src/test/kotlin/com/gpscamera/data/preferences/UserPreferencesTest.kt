package com.gpscamera.data.preferences

import com.gpscamera.core.common.FlashMode
import com.gpscamera.core.common.PhotoQuality
import com.gpscamera.core.common.WatermarkPosition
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
    }

    @Test
    fun inMemoryPreferencesStoreUpdatesAndResets() = runBlocking {
        val store = InMemoryPreferencesStore()

        store.updateSettings {
            it.copy(
                photoQuality = PhotoQuality.StorageSaver,
                embedGpsExif = false,
                stripGpsMetadataOnShare = false
            )
        }
        store.setFlashMode(FlashMode.On)

        val updated = store.preferences.first()
        assertEquals(PhotoQuality.StorageSaver, updated.settings.photoQuality)
        assertFalse(updated.settings.embedGpsExif)
        assertFalse(updated.settings.stripGpsMetadataOnShare)
        assertEquals(FlashMode.On, updated.flashMode)

        store.resetToDefaults()
        val reset = store.preferences.first()
        assertEquals(PhotoQuality.High, reset.settings.photoQuality)
        assertTrue(reset.settings.embedGpsExif)
        assertTrue(reset.settings.stripGpsMetadataOnShare)
        assertEquals(FlashMode.Auto, reset.flashMode)
    }
}
