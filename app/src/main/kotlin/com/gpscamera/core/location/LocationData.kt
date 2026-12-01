package com.gpscamera.core.location

import androidx.compose.runtime.Immutable
import com.gpscamera.core.common.GpsSignalQuality

@Immutable
data class LocationData(
    val latitude: Double,
    val longitude: Double,
    val horizontalAccuracyMeters: Float?,
    val altitudeMeters: Double?,
    val verticalAccuracyMeters: Float?,
    val bearingDegrees: Float?,
    val speedMetersPerSecond: Float?,
    val timestampMillis: Long,
    val elapsedRealtimeNanos: Long,
    val provider: String?,
    val isApproximateOnly: Boolean = false,
    val isMock: Boolean = false
)

@Immutable
data class ResolvedAddress(
    val city: String?,
    val region: String?,
    val country: String?,
    val displayHeading: String,
    val travelTitle: String
)

@Immutable
data class ValidatedLocationSnapshot(
    val location: LocationData?,
    val address: ResolvedAddress?,
    val captureTimeMillis: Long,
    val timedOut: Boolean = false
)

enum class LocationPermissionLevel {
    None,
    CoarseOnly,
    Fine
}

@Immutable
data class LocationEngineState(
    val permissionLevel: LocationPermissionLevel = LocationPermissionLevel.None,
    val isLocationEnabled: Boolean = false,
    val isGpsProviderEnabled: Boolean = false,
    val signalQuality: GpsSignalQuality = GpsSignalQuality.NoPermission,
    val currentFix: LocationData? = null,
    val currentAddress: ResolvedAddress? = null,
    val isStale: Boolean = false,
    val timedOut: Boolean = false
) {
    /** Returns the active fix only when it is fresh and not stale; never leaks stale coordinates. */
    val freshFix: LocationData?
        get() = if (!isStale) currentFix else null
}
