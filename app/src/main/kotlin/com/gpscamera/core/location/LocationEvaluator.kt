package com.gpscamera.core.location

import com.gpscamera.core.common.GpsSignalQuality
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object LocationEvaluator {
    const val DEFAULT_MAX_FIX_AGE_MS: Long = 60_000L
    const val MAX_FINE_CAPTURE_ACCURACY_METERS: Float = 250f
    private const val SIGNIFICANT_TIME_DELTA_NS: Long = 20_000_000_000L // 20s

    private val compassPoints = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")

    fun classifyAccuracy(accuracyMeters: Float?): GpsSignalQuality {
        if (accuracyMeters == null || accuracyMeters < 0f) return GpsSignalQuality.Acquiring
        return when {
            accuracyMeters <= 10f -> GpsSignalQuality.Excellent
            accuracyMeters <= 25f -> GpsSignalQuality.Good
            accuracyMeters <= 50f -> GpsSignalQuality.Fair
            else -> GpsSignalQuality.Weak
        }
    }

    fun remainingFreshMillis(
        fixElapsedRealtimeNanos: Long,
        nowElapsedRealtimeNanos: Long,
        maxAgeMs: Long = DEFAULT_MAX_FIX_AGE_MS
    ): Long {
        val ageMs = (nowElapsedRealtimeNanos - fixElapsedRealtimeNanos) / 1_000_000L
        if (ageMs < 0L) return maxAgeMs
        return (maxAgeMs - ageMs).coerceAtLeast(0L)
    }

    fun isFreshFix(
        fixElapsedRealtimeNanos: Long,
        nowElapsedRealtimeNanos: Long,
        maxAgeMs: Long = DEFAULT_MAX_FIX_AGE_MS
    ): Boolean = remainingFreshMillis(fixElapsedRealtimeNanos, nowElapsedRealtimeNanos, maxAgeMs) > 0L

    fun isAccurateEnoughForCapture(location: LocationData): Boolean {
        if (location.isApproximateOnly) return true
        val acc = location.horizontalAccuracyMeters ?: return true
        return acc in 0f..MAX_FINE_CAPTURE_ACCURACY_METERS
    }

    /**
     * Chooses whether [candidate] should replace [current] based on freshness, accuracy,
     * and provider quality, while never letting a coarse fix override a fresh precise fix.
     */
    fun isBetterLocation(
        candidate: LocationData,
        current: LocationData?,
        nowElapsedRealtimeNanos: Long,
        maxAgeMs: Long = DEFAULT_MAX_FIX_AGE_MS
    ): Boolean {
        if (!isFreshFix(candidate.elapsedRealtimeNanos, nowElapsedRealtimeNanos, maxAgeMs)) {
            return false
        }
        if (current == null) return true
        if (!isFreshFix(current.elapsedRealtimeNanos, nowElapsedRealtimeNanos, maxAgeMs)) {
            return true
        }

        val timeDeltaNs = candidate.elapsedRealtimeNanos - current.elapsedRealtimeNanos
        val isSignificantlyNewer = timeDeltaNs > SIGNIFICANT_TIME_DELTA_NS
        val isSignificantlyOlder = timeDeltaNs < -SIGNIFICANT_TIME_DELTA_NS
        val isNewer = timeDeltaNs > 0L

        if (isSignificantlyNewer) return true
        if (isSignificantlyOlder) return false

        val candidateAcc = candidate.horizontalAccuracyMeters ?: Float.MAX_VALUE
        val currentAcc = current.horizontalAccuracyMeters ?: Float.MAX_VALUE
        val accuracyDelta = candidateAcc - currentAcc

        val isMoreAccurate = accuracyDelta < 0f
        val isSignificantlyLessAccurate = accuracyDelta > 25f
        val sameProvider = candidate.provider != null && candidate.provider == current.provider

        return when {
            isMoreAccurate -> true
            isNewer && accuracyDelta <= 0f -> true
            isNewer && !isSignificantlyLessAccurate && sameProvider -> true
            isNewer && candidate.provider == "gps" && current.provider != "gps" && accuracyDelta <= 15f -> true
            else -> false
        }
    }

    fun formatCoordinates(latitude: Double, longitude: Double): String {
        val latDir = if (latitude >= 0.0) "N" else "S"
        val lonDir = if (longitude >= 0.0) "E" else "W"
        return String.format(
            Locale.US,
            "%.4f° %s, %.4f° %s",
            abs(latitude),
            latDir,
            abs(longitude),
            lonDir
        )
    }

    fun formatAccuracy(accuracyMeters: Float): String =
        "Accuracy ±${accuracyMeters.roundToInt()} m"

    fun formatAltitude(altitudeMeters: Double): String =
        "Alt ${altitudeMeters.roundToInt()} m"

    fun formatCompassDirection(bearingDegrees: Float): String {
        val normalized = ((bearingDegrees % 360f) + 360f) % 360f
        val index = ((normalized + 22.5f) / 45f).toInt() % compassPoints.size
        return "${compassPoints[index]} ${normalized.roundToInt()}°"
    }
}
