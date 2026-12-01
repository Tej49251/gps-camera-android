package com.gpscamera.core.storage

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gpscamera.core.location.LocationData
import com.gpscamera.core.metadata.ExifMetadataManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class PhotoStorageInstrumentedTest {

    @Test
    fun saveToMediaStoreAndShareWithStrippedMetadata() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val rawFile = File.createTempFile("store_test_", ".jpg", context.cacheDir)
        var savedUri: Uri? = null
        try {
            val bitmap = Bitmap.createBitmap(160, 120, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.DKGRAY)
            }
            FileOutputStream(rawFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            bitmap.recycle()

            val captureTimeMs = 1_796_021_340_000L
            val location = LocationData(
                latitude = 20.0110,
                longitude = 73.7900,
                horizontalAccuracyMeters = 6.0f,
                altitudeMeters = 580.0,
                verticalAccuracyMeters = null,
                bearingDegrees = null,
                speedMetersPerSecond = null,
                timestampMillis = captureTimeMs,
                elapsedRealtimeNanos = 10_000_000_000L,
                provider = "gps"
            )
            ExifMetadataManager.writeCaptureMetadata(rawFile, captureTimeMs, location)

            val result = PhotoStorage.saveJpegToMediaStore(context, rawFile, captureTimeMs)
            assertTrue(result is StorageSaveResult.Success)
            savedUri = (result as StorageSaveResult.Success).uri

            val savedSummary = context.contentResolver.openInputStream(savedUri)?.use { stream ->
                ExifMetadataManager.readSummary(stream)
            }
            assertNotNull(savedSummary)
            assertEquals(20.0110, savedSummary!!.latitude!!, 0.0005)
            assertEquals(73.7900, savedSummary.longitude!!, 0.0005)

            val shareIntent = PhotoStorage.prepareShareIntent(
                context = context,
                photoUri = savedUri,
                stripGpsMetadata = true
            )
            assertNotNull(shareIntent)
            @Suppress("DEPRECATION")
            val shareUri = shareIntent!!.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            assertNotNull(shareUri)

            val sharedSummary = context.contentResolver.openInputStream(shareUri!!)?.use { stream ->
                ExifMetadataManager.readSummary(stream)
            }
            assertNotNull(sharedSummary)
            assertNull(sharedSummary!!.latitude)
            assertNull(sharedSummary.longitude)
            assertNull(sharedSummary.altitudeMeters)
        } finally {
            rawFile.delete()
            savedUri?.let { uri -> runCatching { context.contentResolver.delete(uri, null, null) } }
            PhotoStorage.clearShareCache(context)
        }
    }
}
