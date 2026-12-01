package com.gpscamera.core.watermark

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gpscamera.core.common.WatermarkConfig
import com.gpscamera.core.common.WatermarkPosition
import com.gpscamera.core.common.WatermarkTextSize
import com.gpscamera.core.location.LocationData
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
    fun renderToFileNormalizesRotatedImageAndPreservesGpsExif() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val rawFile = File.createTempFile("wm_src_", ".jpg", context.cacheDir)
        val destFile = File.createTempFile("wm_dst_", ".jpg", context.cacheDir)
        try {
            val bitmap = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.rgb(25, 35, 45))
            }
            FileOutputStream(rawFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            bitmap.recycle()

            ExifInterface(rawFile).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                saveAttributes()
            }

            val captureTimeMs = 1_796_021_340_000L
            val location = LocationData(
                latitude = 20.0110,
                longitude = 73.7900,
                horizontalAccuracyMeters = 5.0f,
                altitudeMeters = 580.0,
                verticalAccuracyMeters = null,
                bearingDegrees = null,
                speedMetersPerSecond = null,
                timestampMillis = captureTimeMs,
                elapsedRealtimeNanos = 10_000_000_000L,
                provider = "gps"
            )
            val lines = WatermarkFormatter.buildLines(
                config = WatermarkConfig(showAltitude = true),
                captureTimeMillis = captureTimeMs,
                location = location
            )

            val rendered = WatermarkRenderer.renderToFile(
                sourceJpegFile = rawFile,
                destJpegFile = destFile,
                lines = lines,
                position = WatermarkPosition.BottomLeft,
                textScale = WatermarkTextSize.Medium.scale,
                jpegQuality = 90
            )
            assertTrue(rendered)

            ExifMetadataManager.writeWatermarkedMetadata(
                sourceJpegFile = rawFile,
                destJpegFile = destFile,
                captureTimeMillis = captureTimeMs,
                location = location
            )

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(destFile.absolutePath, bounds)
            assertEquals(480, bounds.outWidth)
            assertEquals(640, bounds.outHeight)

            val summary = ExifMetadataManager.readSummary(destFile)
            assertEquals(ExifInterface.ORIENTATION_NORMAL, summary.orientation)
            assertNotNull(summary.latitude)
            assertEquals(20.0110, summary.latitude!!, 0.0005)
        } finally {
            rawFile.delete()
            destFile.delete()
        }
    }
}
