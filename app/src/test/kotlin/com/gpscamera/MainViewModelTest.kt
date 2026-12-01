package com.gpscamera

import com.gpscamera.core.common.AppDestination
import com.gpscamera.core.common.CameraLens
import com.gpscamera.core.common.FlashMode
import com.gpscamera.core.common.PhotoQuality
import com.gpscamera.core.common.WatermarkFontFamily
import com.gpscamera.core.common.WatermarkPosition
import com.gpscamera.core.common.WatermarkStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainViewModelTest {
    @Test
    fun navigationSwitchesBetweenCameraAndSettings() {
        val viewModel = MainViewModel()
        assertEquals(AppDestination.Camera, viewModel.uiState.value.destination)

        viewModel.openSettings()
        assertEquals(AppDestination.Settings, viewModel.uiState.value.destination)

        viewModel.navigateToCamera()
        assertEquals(AppDestination.Camera, viewModel.uiState.value.destination)
    }

    @Test
    fun cameraControlsCycleAndUpdateState() {
        val viewModel = MainViewModel()
        assertEquals(FlashMode.Auto, viewModel.uiState.value.camera.flashMode)

        viewModel.cycleFlashMode()
        assertEquals(FlashMode.On, viewModel.uiState.value.camera.flashMode)
        viewModel.cycleFlashMode()
        assertEquals(FlashMode.Off, viewModel.uiState.value.camera.flashMode)
        viewModel.cycleFlashMode()
        assertEquals(FlashMode.Auto, viewModel.uiState.value.camera.flashMode)

        assertEquals(CameraLens.Rear, viewModel.uiState.value.camera.cameraLens)
        viewModel.switchCameraLens()
        assertEquals(CameraLens.Front, viewModel.uiState.value.camera.cameraLens)

        viewModel.selectZoom(2.0f)
        assertEquals(2.0f, viewModel.uiState.value.camera.selectedZoom)
    }

    @Test
    fun settingsUpdatesReflectInState() {
        val viewModel = MainViewModel()

        viewModel.selectPhotoQuality(PhotoQuality.Balanced)
        assertEquals(PhotoQuality.Balanced, viewModel.uiState.value.settings.photoQuality)

        viewModel.setWatermarkEnabled(false)
        assertFalse(viewModel.uiState.value.settings.watermark.enabled)

        viewModel.selectWatermarkStyle(WatermarkStyle.TravelStamp)
        assertEquals(WatermarkStyle.TravelStamp, viewModel.uiState.value.settings.watermark.style)

        viewModel.selectWatermarkFont(WatermarkFontFamily.PlusJakartaSans)
        assertEquals(
            WatermarkFontFamily.PlusJakartaSans,
            viewModel.uiState.value.settings.watermark.fontFamily
        )

        viewModel.selectWatermarkPosition(WatermarkPosition.TopLeft)
        assertEquals(WatermarkPosition.TopLeft, viewModel.uiState.value.settings.watermark.position)

        viewModel.setWatermarkHeadingScale(1.60f)
        assertEquals(1.60f, viewModel.uiState.value.settings.watermark.headingScale, 0.001f)

        viewModel.setWatermarkBackgroundOpacity(0.30f)
        assertEquals(0.30f, viewModel.uiState.value.settings.watermark.backgroundOpacity, 0.001f)

        viewModel.setWatermarkTextShadowEnabled(false)
        assertFalse(viewModel.uiState.value.settings.watermark.textShadowEnabled)

        viewModel.setWatermarkAltitudeVisible(true)
        assertTrue(viewModel.uiState.value.settings.watermark.showAltitude)

        viewModel.setWatermarkCompassVisible(true)
        assertTrue(viewModel.uiState.value.settings.watermark.showCompassDirection)

        viewModel.setEnableAddressLookup(false)
        assertFalse(viewModel.uiState.value.settings.enableAddressLookup)

        viewModel.setEmbedGpsExif(false)
        assertFalse(viewModel.uiState.value.settings.embedGpsExif)

        viewModel.setStripGpsMetadataOnShare(false)
        assertFalse(viewModel.uiState.value.settings.stripGpsMetadataOnShare)

        viewModel.resetSettingsToDefaults()
        assertEquals(PhotoQuality.High, viewModel.uiState.value.settings.photoQuality)
        assertEquals(WatermarkStyle.PremiumCard, viewModel.uiState.value.settings.watermark.style)
        assertEquals(
            WatermarkFontFamily.DefaultEditorial,
            viewModel.uiState.value.settings.watermark.fontFamily
        )
        assertTrue(viewModel.uiState.value.settings.enableAddressLookup)
        assertTrue(viewModel.uiState.value.settings.embedGpsExif)
        assertTrue(viewModel.uiState.value.settings.stripGpsMetadataOnShare)
    }
}
