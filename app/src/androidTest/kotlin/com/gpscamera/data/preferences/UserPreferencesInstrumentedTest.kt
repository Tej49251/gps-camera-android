package com.gpscamera.data.preferences

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UserPreferencesInstrumentedTest {

    @Test
    fun dataStorePersistsAndResetsSettings() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repo = UserPreferencesRepository.getInstance(context)

        try {
            repo.updateSettings {
                it.copy(
                    photoQuality = PhotoQuality.Balanced,
                    enableAddressLookup = false,
                    embedGpsExif = false,
                    watermark = it.watermark.copy(
                        style = WatermarkStyle.CameraInfo,
                        fontFamily = WatermarkFontFamily.PlusJakartaSans,
                        headingScale = 1.45f,
                        position = WatermarkPosition.TopRight,
                        backgroundOpacity = 0.72f,
                        textShadowEnabled = false,
                        showCompassDirection = true
                    )
                )
            }
            repo.setFlashMode(FlashMode.On)

            val stored = repo.preferences.first()
            assertEquals(PhotoQuality.Balanced, stored.settings.photoQuality)
            assertFalse(stored.settings.enableAddressLookup)
            assertFalse(stored.settings.embedGpsExif)
            assertEquals(WatermarkStyle.CameraInfo, stored.settings.watermark.style)
            assertEquals(WatermarkFontFamily.PlusJakartaSans, stored.settings.watermark.fontFamily)
            assertEquals(1.45f, stored.settings.watermark.headingScale, 0.001f)
            assertEquals(WatermarkPosition.TopRight, stored.settings.watermark.position)
            assertEquals(0.72f, stored.settings.watermark.backgroundOpacity, 0.001f)
            assertFalse(stored.settings.watermark.textShadowEnabled)
            assertTrue(stored.settings.watermark.showCompassDirection)
            assertEquals(FlashMode.On, stored.flashMode)
        } finally {
            repo.resetToDefaults()
        }

        val reset = repo.preferences.first()
        assertEquals(PhotoQuality.High, reset.settings.photoQuality)
        assertEquals(WatermarkStyle.PremiumCard, reset.settings.watermark.style)
        assertEquals(WatermarkFontFamily.DefaultEditorial, reset.settings.watermark.fontFamily)
        assertEquals(WatermarkPosition.BottomLeft, reset.settings.watermark.position)
        assertTrue(reset.settings.enableAddressLookup)
        assertTrue(reset.settings.embedGpsExif)
        assertEquals(FlashMode.Auto, reset.flashMode)
    }
}
