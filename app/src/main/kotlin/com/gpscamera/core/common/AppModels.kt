package com.gpscamera.core.common

import androidx.compose.runtime.Immutable

enum class AppDestination {
    Camera,
    Settings
}

enum class FlashMode(val label: String) {
    Auto("Auto"),
    On("On"),
    Off("Off");

    fun next(): FlashMode = when (this) {
        Auto -> On
        On -> Off
        Off -> Auto
    }
}

enum class CameraLens(val label: String) {
    Rear("Rear"),
    Front("Front");

    fun toggled(): CameraLens = if (this == Rear) Front else Rear
}

enum class PhotoQuality(val label: String, val summary: String) {
    High("High", "Maximum detail & quality"),
    Balanced("Balanced", "Fast capture & moderate size"),
    StorageSaver("Storage Saver", "Compact JPEG footprint")
}

enum class WatermarkPosition(val label: String) {
    BottomLeft("Bottom Left"),
    BottomRight("Bottom Right")
}

enum class WatermarkTextSize(val label: String, val scale: Float) {
    Small("Small", 0.9f),
    Medium("Medium", 1.0f),
    Large("Large", 1.15f)
}

enum class GpsSignalQuality(val label: String) {
    Excellent("Excellent"),
    Good("Good"),
    Fair("Fair"),
    Weak("Weak"),
    Acquiring("Searching"),
    Stale("Stale"),
    Disabled("GPS Off"),
    NoPermission("No Permission")
}

@Immutable
data class WatermarkConfig(
    val enabled: Boolean = true,
    val showLocationLabel: Boolean = true,
    val showCoordinates: Boolean = true,
    val showDateTime: Boolean = true,
    val showAccuracy: Boolean = true,
    val showAltitude: Boolean = false,
    val position: WatermarkPosition = WatermarkPosition.BottomLeft,
    val textSize: WatermarkTextSize = WatermarkTextSize.Medium
)
