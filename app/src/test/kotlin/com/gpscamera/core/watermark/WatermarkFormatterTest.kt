package com.gpscamera.core.watermark

import com.gpscamera.core.common.WatermarkConfig
import com.gpscamera.core.common.WatermarkTextSize
import com.gpscamera.core.location.LocationData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class WatermarkFormatterTest {
    private val sampleTimeMs = 1_796_021_340_000L // 30 NOV 2026 | 12:19 PM IST

    @Test
    fun buildLinesReturnsEmptyWhenDisabled() {
        val config = WatermarkConfig(enabled = false)
        val lines = WatermarkFormatter.buildLines(
            config = config,
            captureTimeMillis = sampleTimeMs,
            location = sampleFix(),
            locationLabel = "Nashik, Maharashtra",
            timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        )
        assertTrue(lines.isEmpty())
    }

    @Test
    fun buildLinesRespectsVisibilityFlagsAndOmitsMissingData() {
        val config = WatermarkConfig(
            enabled = true,
            showLocationLabel = true,
            showCoordinates = true,
            showDateTime = true,
            showAccuracy = true,
            showAltitude = true
        )

        val fullLines = WatermarkFormatter.buildLines(
            config = config,
            captureTimeMillis = sampleTimeMs,
            location = sampleFix(),
            locationLabel = "Nashik, Maharashtra",
            timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        )
        assertEquals(
            listOf(
                "Nashik, Maharashtra",
                "20.0110° N, 73.7900° E",
                "30 NOV 2026 | 12:19 PM",
                "Accuracy ±4 m",
                "Alt 584 m"
            ),
            fullLines.map { it.text }
        )

        val noGpsLines = WatermarkFormatter.buildLines(
            config = config,
            captureTimeMillis = sampleTimeMs,
            location = null,
            locationLabel = null,
            timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        )
        assertEquals(listOf("30 NOV 2026 | 12:19 PM"), noGpsLines.map { it.text })
    }

    @Test
    fun computeMetricsScalesWithResolutionAndTextSize() {
        val small = WatermarkFormatter.computeMetrics(1080, 1920, WatermarkTextSize.Small.scale)
        val large = WatermarkFormatter.computeMetrics(1080, 1920, WatermarkTextSize.Large.scale)
        val highRes = WatermarkFormatter.computeMetrics(3000, 4000, WatermarkTextSize.Medium.scale)

        assertTrue(large.textSizePx > small.textSizePx)
        assertTrue(highRes.textSizePx > large.textSizePx)
        assertTrue(highRes.marginPx > small.marginPx)
    }

    private fun sampleFix(): LocationData = LocationData(
        latitude = 20.0110,
        longitude = 73.7900,
        horizontalAccuracyMeters = 4.2f,
        altitudeMeters = 584.0,
        verticalAccuracyMeters = 5.0f,
        bearingDegrees = null,
        speedMetersPerSecond = null,
        timestampMillis = sampleTimeMs,
        elapsedRealtimeNanos = 10_000_000_000L,
        provider = "gps"
    )
}
