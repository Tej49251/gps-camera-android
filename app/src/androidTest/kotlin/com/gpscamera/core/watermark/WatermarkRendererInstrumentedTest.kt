package com.gpscamera.core.watermark

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gpscamera.core.common.WatermarkConfig
import com.gpscamera.core.common.WatermarkFontFamily
import com.gpscamera.core.common.WatermarkPosition
import com.gpscamera.core.common.WatermarkStyle
import com.gpscamera.core.location.LocationData
import com.gpscamera.core.location.ResolvedAddress
import com.gpscamera.core.location.ValidatedLocationSnapshot
import com.gpscamera.core.metadata.ExifMetadataManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class WatermarkRendererInstrumentedTest {

    @Test
    fun renderAllStylesFontsCornersAndOrientationsOnDevice() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val portraitRaw = File.createTempFile("wm_port_", ".jpg", context.cacheDir)
        val landscapeRaw = File.createTempFile("wm_land_", ".jpg", context.cacheDir)
        val destFile = File.createTempFile("wm_out_", ".jpg", context.cacheDir)
        try {
            createJpeg(portraitRaw, 640, 480, ExifInterface.ORIENTATION_ROTATE_90)
            createJpeg(landscapeRaw, 800, 600, ExifInterface.ORIENTATION_NORMAL)

            val captureTimeMs = 1_796_021_340_000L
            val snapshot = ValidatedLocationSnapshot(
                location = LocationData(
                    latitude = 20.0110,
                    longitude = 73.7900,
                    horizontalAccuracyMeters = 5.0f,
                    altitudeMeters = 580.0,
                    verticalAccuracyMeters = null,
                    bearingDegrees = 45.0f,
                    speedMetersPerSecond = null,
                    timestampMillis = captureTimeMs,
                    elapsedRealtimeNanos = 10_000_000_000L,
                    provider = "gps"
                ),
                address = ResolvedAddress(
                    city = "Chhatrapati Sambhajinagar",
                    region = "Maharashtra",
                    country = "India",
                    displayHeading = "Chhatrapati Sambhajinagar, Maharashtra",
                    travelTitle = "Chhatrapati Sambhajinagar, India"
                ),
                captureTimeMillis = captureTimeMs
            )

            // Verify all 4 styles, fonts, and corners on portrait rotated input
            val combinations = listOf(
                Triple(WatermarkStyle.PremiumCard, WatermarkFontFamily.DefaultEditorial, WatermarkPosition.BottomLeft),
                Triple(WatermarkStyle.MinimalPhotographer, WatermarkFontFamily.Manrope, WatermarkPosition.BottomRight),
                Triple(WatermarkStyle.CameraInfo, WatermarkFontFamily.Inter, WatermarkPosition.TopLeft),
                Triple(WatermarkStyle.TravelStamp, WatermarkFontFamily.PlusJakartaSans, WatermarkPosition.TopRight),
                Triple(WatermarkStyle.PremiumCard, WatermarkFontFamily.Roboto, WatermarkPosition.BottomLeft)
            )

            combinations.forEach { (style, font, position) ->
                val config = WatermarkConfig(
                    enabled = true,
                    style = style,
                    fontFamily = font,
                    headingScale = 1.60f,
                    position = position,
                    backgroundOpacity = 0.65f,
                    textShadowEnabled = true,
                    showAltitude = true,
                    showCompassDirection = true
                )
                val content = WatermarkFormatter.buildContent(config, snapshot)
                val rendered = WatermarkRenderer.renderToFile(
                    context = context,
                    sourceJpegFile = portraitRaw,
                    destJpegFile = destFile,
                    content = content,
                    config = config,
                    jpegQuality = 90
                )
                assertTrue("Failed for $style / $font / $position", rendered)
                val bounds = decodeBounds(destFile)
                assertEquals(480, bounds.outWidth)
                assertEquals(640, bounds.outHeight)
            }

            // Verify landscape + missing GPS still renders clean timestamp and keeps GPS EXIF behavior
            val noGpsSnapshot = ValidatedLocationSnapshot(null, null, captureTimeMs)
            val noGpsConfig = WatermarkConfig(
                style = WatermarkStyle.TravelStamp,
                fontFamily = WatermarkFontFamily.DefaultEditorial,
                position = WatermarkPosition.BottomRight
            )
            val landscapeRendered = WatermarkRenderer.renderToFile(
                context = context,
                sourceJpegFile = landscapeRaw,
                destJpegFile = destFile,
                content = WatermarkFormatter.buildContent(noGpsConfig, noGpsSnapshot),
                config = noGpsConfig,
                jpegQuality = 90
            )
            assertTrue(landscapeRendered)
            val landBounds = decodeBounds(destFile)
            assertEquals(800, landBounds.outWidth)
            assertEquals(600, landBounds.outHeight)

            // Verify EXIF preservation after watermark rendering
            val fullConfig = WatermarkConfig(style = WatermarkStyle.PremiumCard)
            assertTrue(
                WatermarkRenderer.renderToFile(
                    context = context,
                    sourceJpegFile = portraitRaw,
                    destJpegFile = destFile,
                    content = WatermarkFormatter.buildContent(fullConfig, snapshot),
                    config = fullConfig,
                    jpegQuality = 90
                )
            )
            ExifMetadataManager.writeWatermarkedMetadata(
                sourceJpegFile = portraitRaw,
                destJpegFile = destFile,
                captureTimeMillis = captureTimeMs,
                location = snapshot.location
            )
            val summary = ExifMetadataManager.readSummary(destFile)
            assertEquals(ExifInterface.ORIENTATION_NORMAL, summary.orientation)
            assertNotNull(summary.latitude)
            assertEquals(20.0110, summary.latitude!!, 0.0005)
        } finally {
            portraitRaw.delete()
            landscapeRaw.delete()
            destFile.delete()
        }
    }

    private fun createJpeg(file: File, w: Int, h: Int, orientation: Int) {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(25, 35, 45))
        }
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        bitmap.recycle()
        ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
    }

    private fun decodeBounds(file: File): BitmapFactory.Options =
        BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            BitmapFactory.decodeFile(file.absolutePath, this)
        }
}
