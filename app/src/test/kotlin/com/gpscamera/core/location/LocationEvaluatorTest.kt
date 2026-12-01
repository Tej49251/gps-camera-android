package com.gpscamera.core.location

import com.gpscamera.core.common.GpsSignalQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationEvaluatorTest {
    private val nowNs = 1_000_000_000_000L

    @Test
    fun classifyAccuracyMatchesDefinedBands() {
        assertEquals(GpsSignalQuality.Acquiring, LocationEvaluator.classifyAccuracy(null))
        assertEquals(GpsSignalQuality.Acquiring, LocationEvaluator.classifyAccuracy(-1f))
        assertEquals(GpsSignalQuality.Excellent, LocationEvaluator.classifyAccuracy(4.5f))
        assertEquals(GpsSignalQuality.Excellent, LocationEvaluator.classifyAccuracy(10.0f))
        assertEquals(GpsSignalQuality.Good, LocationEvaluator.classifyAccuracy(15.0f))
        assertEquals(GpsSignalQuality.Good, LocationEvaluator.classifyAccuracy(25.0f))
        assertEquals(GpsSignalQuality.Fair, LocationEvaluator.classifyAccuracy(35.0f))
        assertEquals(GpsSignalQuality.Fair, LocationEvaluator.classifyAccuracy(50.0f))
        assertEquals(GpsSignalQuality.Weak, LocationEvaluator.classifyAccuracy(75.0f))
    }

    @Test
    fun freshnessDetectsStaleFixes() {
        val freshTimeNs = nowNs - 10_000_000_000L // 10s ago
        val staleTimeNs = nowNs - 65_000_000_000L // 65s ago

        assertTrue(LocationEvaluator.isFreshFix(freshTimeNs, nowNs))
        assertFalse(LocationEvaluator.isFreshFix(staleTimeNs, nowNs))
        assertEquals(50_000L, LocationEvaluator.remainingFreshMillis(freshTimeNs, nowNs))
        assertEquals(0L, LocationEvaluator.remainingFreshMillis(staleTimeNs, nowNs))
    }

    @Test
    fun engineStateNeverExposesStaleFix() {
        val fix = sampleFix(elapsedNs = nowNs, accuracy = 5f, provider = "gps")
        val freshState = LocationEngineState(currentFix = fix, isStale = false)
        val staleState = LocationEngineState(currentFix = fix, isStale = true)

        assertEquals(fix, freshState.freshFix)
        assertNull(staleState.freshFix)
    }

    @Test
    fun isBetterLocationPrefersFresherAndMoreAccurateFixes() {
        val staleCandidate = sampleFix(elapsedNs = nowNs - 90_000_000_000L, accuracy = 3f, provider = "gps")
        assertFalse(LocationEvaluator.isBetterLocation(staleCandidate, null, nowNs))

        val gpsAccurate = sampleFix(elapsedNs = nowNs - 5_000_000_000L, accuracy = 5f, provider = "gps")
        assertTrue(LocationEvaluator.isBetterLocation(gpsAccurate, null, nowNs))

        val coarseNetwork = sampleFix(elapsedNs = nowNs - 1_000_000_000L, accuracy = 45f, provider = "network")
        assertFalse(LocationEvaluator.isBetterLocation(coarseNetwork, gpsAccurate, nowNs))

        val muchNewerGps = sampleFix(elapsedNs = nowNs + 25_000_000_000L, accuracy = 12f, provider = "gps")
        assertTrue(LocationEvaluator.isBetterLocation(muchNewerGps, gpsAccurate, nowNs + 25_000_000_000L))
    }

    @Test
    fun formattingMatchesExpectedOutput() {
        assertEquals("20.0110° N, 73.7900° E", LocationEvaluator.formatCoordinates(20.0110, 73.7900))
        assertEquals("33.8688° S, 122.4194° W", LocationEvaluator.formatCoordinates(-33.8688, -122.4194))
        assertEquals("Accuracy ±4 m", LocationEvaluator.formatAccuracy(4.2f))
        assertEquals("Alt 584 m", LocationEvaluator.formatAltitude(584.4))
    }

    private fun sampleFix(elapsedNs: Long, accuracy: Float?, provider: String?): LocationData =
        LocationData(
            latitude = 20.0110,
            longitude = 73.7900,
            horizontalAccuracyMeters = accuracy,
            altitudeMeters = 584.0,
            verticalAccuracyMeters = 6.0f,
            bearingDegrees = null,
            speedMetersPerSecond = null,
            timestampMillis = 1_796_000_000_000L,
            elapsedRealtimeNanos = elapsedNs,
            provider = provider
        )
}
