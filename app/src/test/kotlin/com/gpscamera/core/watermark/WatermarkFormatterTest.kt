package com.gpscamera.core.watermark

import com.gpscamera.core.common.WatermarkConfig
import com.gpscamera.core.common.WatermarkStyle
import com.gpscamera.core.location.LocationData
import com.gpscamera.core.location.ResolvedAddress
import com.gpscamera.core.location.ValidatedLocationSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class WatermarkFormatterTest {
    private val sampleTimeMs = 1_796_021_340_000L // 30 NOV 2026 | 12:19 PM IST
    private val ist = TimeZone.getTimeZone("Asia/Kolkata")

    @Test
    fun buildContentReturnsEmptyWhenDisabled() {
        val config = WatermarkConfig(enabled = false)
        val content = WatermarkFormatter.buildContent(config, fullSnapshot(), ist)
        assertTrue(content.isEmpty)
    }

    @Test
    fun allFourStylesFormatExpectedContentAndOmitMissingFields() {
        val baseConfig = WatermarkConfig(
            enabled = true,
            showLocationLabel = true,
            showCoordinates = true,
            showDateTime = true,
            showAccuracy = true,
            showAltitude = true,
            showCompassDirection = true
        )

        val card = WatermarkFormatter.buildContent(
            baseConfig.copy(style = WatermarkStyle.PremiumCard),
            fullSnapshot(),
            ist
        )
        assertEquals("Nashik, Maharashtra", card.heading)
        assertEquals("20.0110° N, 73.7900° E", card.subheading)
        assertEquals(
            listOf("30 NOV 2026 | 12:19 PM", "Accuracy ±4 m • Alt 584 m • NE 45°"),
            card.detailLines
        )

        val minimal = WatermarkFormatter.buildContent(
            baseConfig.copy(style = WatermarkStyle.MinimalPhotographer),
            fullSnapshot(),
            ist
        )
        assertEquals("Nashik, Maharashtra", minimal.heading)
        assertEquals(
            listOf("20.0110° N, 73.7900° E • 30 NOV 2026 | 12:19 PM", "Accuracy ±4 m • Alt 584 m • NE 45°"),
            minimal.detailLines
        )

        val cameraInfo = WatermarkFormatter.buildContent(
            baseConfig.copy(style = WatermarkStyle.CameraInfo),
            fullSnapshot(),
            ist
        )
        assertEquals("Nashik, Maharashtra", cameraInfo.heading)
        assertEquals(
            listOf(
                "GPS  20.0110° N, 73.7900° E",
                "TIME 30 NOV 2026 | 12:19 PM",
                "ACC ±4 m  |  ALT 584 m  |  HDG NE 45°"
            ),
            cameraInfo.detailLines
        )

        val travel = WatermarkFormatter.buildContent(
            baseConfig.copy(style = WatermarkStyle.TravelStamp),
            fullSnapshot(),
            ist
        )
        assertEquals("Nashik, India", travel.heading)
        assertEquals("30 NOV 2026", travel.subheading)
        assertTrue(travel.detailLines.any { it.contains("20.0110° N, 73.7900° E") })

        val noGpsSnapshot = ValidatedLocationSnapshot(
            location = null,
            address = null,
            captureTimeMillis = sampleTimeMs
        )
        val noGpsContent = WatermarkFormatter.buildContent(
            baseConfig.copy(style = WatermarkStyle.PremiumCard),
            noGpsSnapshot,
            ist
        )
        assertNull(noGpsContent.heading)
        assertNull(noGpsContent.subheading)
        assertEquals(listOf("30 NOV 2026 | 12:19 PM"), noGpsContent.detailLines)
    }

    @Test
    fun computeMetricsScalesAcrossOrientationAndHeadingSize() {
        val smallPortrait = WatermarkFormatter.computeMetrics(1080, 1920, headingScale = 0.85f)
        val largePortrait = WatermarkFormatter.computeMetrics(1080, 1920, headingScale = 1.65f)
        val landscape4k = WatermarkFormatter.computeMetrics(4000, 3000, headingScale = 1.25f)

        assertTrue(largePortrait.headingSizePx > largePortrait.bodySizePx)
        assertTrue(largePortrait.headingSizePx > smallPortrait.headingSizePx)
        assertTrue(landscape4k.headingSizePx > largePortrait.headingSizePx)
        assertTrue(landscape4k.maxBoxWidthPx <= 4000f * 0.60f)
    }

    private fun fullSnapshot(): ValidatedLocationSnapshot = ValidatedLocationSnapshot(
        location = LocationData(
            latitude = 20.0110,
            longitude = 73.7900,
            horizontalAccuracyMeters = 4.2f,
            altitudeMeters = 584.0,
            verticalAccuracyMeters = 5.0f,
            bearingDegrees = 45.0f,
            speedMetersPerSecond = null,
            timestampMillis = sampleTimeMs,
            elapsedRealtimeNanos = 10_000_000_000L,
            provider = "gps"
        ),
        address = ResolvedAddress(
            city = "Nashik",
            region = "Maharashtra",
            country = "India",
            displayHeading = "Nashik, Maharashtra",
            travelTitle = "Nashik, India"
        ),
        captureTimeMillis = sampleTimeMs
    )
}
