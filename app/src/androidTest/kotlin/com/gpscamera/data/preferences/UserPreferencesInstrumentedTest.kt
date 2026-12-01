package com.gpscamera.data.preferences

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gpscamera.core.common.FlashMode
import com.gpscamera.core.common.PhotoQuality
import com.gpscamera.core.common.WatermarkPosition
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
                    embedGpsExif = false,
                    watermark = it.watermark.copy(position = WatermarkPosition.BottomRight)
                )
            }
            repo.setFlashMode(FlashMode.On)

            val stored = repo.preferences.first()
            assertEquals(PhotoQuality.Balanced, stored.settings.photoQuality)
            assertFalse(stored.settings.embedGpsExif)
            assertEquals(WatermarkPosition.BottomRight, stored.settings.watermark.position)
            assertEquals(FlashMode.On, stored.flashMode)
        } finally {
            repo.resetToDefaults()
        }

        val reset = repo.preferences.first()
        assertEquals(PhotoQuality.High, reset.settings.photoQuality)
        assertTrue(reset.settings.embedGpsExif)
        assertEquals(FlashMode.Auto, reset.flashMode)
    }
}
