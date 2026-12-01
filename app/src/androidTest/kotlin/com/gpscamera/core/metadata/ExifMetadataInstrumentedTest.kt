package com.gpscamera.core.metadata

import android.graphics.Bitmap
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gpscamera.core.location.LocationData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.TimeZone

@RunWith(AndroidJUnit4::class)
class ExifMetadataInstrumentedTest {

    @Test
    fun writeReadAndStripGpsExifRoundTripOnDevice() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val jpegFile = File.createTempFile("exif_test_", ".jpg", context.cacheDir)
        try {
            val bitmap = Bitmap.createBitmap(160, 120, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.DKGRAY)
            }
            FileOutputStream(jpegFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            bitmap.recycle()

            val captureTimeMs = 1_796_021_340_000L // 2026-11-30T06:49:00Z
            val location = LocationData(
                latitude = 20.0110,
                longitude = 73.7900,
                horizontalAccuracyMeters = 4.5f,
                altitudeMeters = 584.2,
                verticalAccuracyMeters = 6.0f,
                bearingDegrees = 90.0f,
                speedMetersPerSecond = 1.5f,
                timestampMillis = captureTimeMs,
                elapsedRealtimeNanos = 10_000_000_000L,
                provider = "gps"
            )

            ExifMetadataManager.writeCaptureMetadata(
                jpegFile = jpegFile,
                captureTimeMillis = captureTimeMs,
                location = location,
                timeZone = TimeZone.getTimeZone("Asia/Kolkata")
            )

            val summary = ExifMetadataManager.readSummary(jpegFile)
            assertNotNull(summary.latitude)
            assertNotNull(summary.longitude)
            assertEquals(20.0110, summary.latitude!!, 0.0005)
            assertEquals(73.7900, summary.longitude!!, 0.0005)
            assertEquals(584.2, summary.altitudeMeters!!, 0.5)
            assertEquals(4.5, summary.horizontalAccuracyMeters!!, 0.05)
            assertEquals("GPS", summary.gpsProcessingMethod)
            assertEquals("2026:11:30", summary.gpsDateStamp)
            assertEquals("06:49:00", summary.gpsTimeStamp)
            assertEquals("2026:11:30 12:19:00", summary.dateTimeOriginal)

            ExifMetadataManager.stripGpsMetadata(jpegFile)
            val stripped = ExifMetadataManager.readSummary(jpegFile)
            assertNull(stripped.latitude)
            assertNull(stripped.longitude)
            assertNull(stripped.altitudeMeters)
            assertNull(stripped.horizontalAccuracyMeters)
            assertNull(stripped.gpsDateStamp)
            assertNull(stripped.gpsTimeStamp)
            assertNull(stripped.gpsProcessingMethod)
            assertEquals("2026:11:30 12:19:00", stripped.dateTimeOriginal)
        } finally {
            jpegFile.delete()
        }
    }
}
