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

enum class WatermarkStyle(val label: String, val summary: String) {
    PremiumCard("Premium GPS Card", "Translucent card with bold location heading"),
    MinimalPhotographer("Minimal Photographer", "Clean typography with thin accent line"),
    CameraInfo("Camera Information", "Structured technical GPS telemetry layout"),
    TravelStamp("Travel Stamp", "Large city & country editorial stamp")
}

enum class WatermarkFontFamily(val label: String) {
    DefaultEditorial("Manrope + Inter"),
    Manrope("Manrope"),
    Inter("Inter"),
    Roboto("Roboto (System)"),
    PlusJakartaSans("Plus Jakarta Sans")
}

enum class WatermarkPosition(val label: String) {
    TopLeft("Top Left"),
    TopRight("Top Right"),
    BottomLeft("Bottom Left"),
    BottomRight("Bottom Right");

    val isTop: Boolean get() = this == TopLeft || this == TopRight
    val isRight: Boolean get() = this == TopRight || this == BottomRight
}

enum class GpsSignalQuality(val label: String) {
    Excellent("Excellent"),
    Good("Good"),
    Fair("Fair"),
    Weak("Weak"),
    Acquiring("Searching"),
    Stale("Stale"),
    Timeout("GPS Timeout"),
    Disabled("GPS Off"),
    NoPermission("No Permission")
}

@Immutable
data class WatermarkConfig(
    val enabled: Boolean = true,
    val style: WatermarkStyle = WatermarkStyle.PremiumCard,
    val fontFamily: WatermarkFontFamily = WatermarkFontFamily.DefaultEditorial,
    val headingScale: Float = 1.25f,
    val position: WatermarkPosition = WatermarkPosition.BottomLeft,
    val backgroundOpacity: Float = 0.58f,
    val textShadowEnabled: Boolean = true,
    val showLocationLabel: Boolean = true,
    val showCoordinates: Boolean = true,
    val showDateTime: Boolean = true,
    val showAccuracy: Boolean = true,
    val showAltitude: Boolean = false,
    val showCompassDirection: Boolean = false
)
