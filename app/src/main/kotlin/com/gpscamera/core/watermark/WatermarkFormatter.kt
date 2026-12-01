package com.gpscamera.core.watermark

import com.gpscamera.core.common.WatermarkConfig
import com.gpscamera.core.common.WatermarkStyle
import com.gpscamera.core.location.LocationData
import com.gpscamera.core.location.LocationEvaluator
import com.gpscamera.core.location.ResolvedAddress
import com.gpscamera.core.location.ValidatedLocationSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

data class WatermarkContent(
    val style: WatermarkStyle,
    val heading: String?,
    val subheading: String?,
    val detailLines: List<String>
) {
    val isEmpty: Boolean
        get() = heading.isNullOrBlank() && subheading.isNullOrBlank() && detailLines.isEmpty()
}

data class WatermarkMetrics(
    val headingSizePx: Float,
    val subheadingSizePx: Float,
    val bodySizePx: Float,
    val padHPx: Float,
    val padVPx: Float,
    val marginPx: Float,
    val cornerRadiusPx: Float,
    val lineSpacingPx: Float,
    val separatorThicknessPx: Float,
    val maxBoxWidthPx: Float
)

object WatermarkFormatter {

    fun buildContent(
        config: WatermarkConfig,
        snapshot: ValidatedLocationSnapshot,
        timeZone: TimeZone = TimeZone.getDefault()
    ): WatermarkContent {
        if (!config.enabled) {
            return WatermarkContent(
                style = config.style,
                heading = null,
                subheading = null,
                detailLines = emptyList()
            )
        }

        val location = snapshot.location
        val address = snapshot.address
        val coordsText = if (config.showCoordinates && location != null) {
            LocationEvaluator.formatCoordinates(location.latitude, location.longitude)
        } else {
            null
        }
        val dateTimeText = if (config.showDateTime) {
            formatDisplayDateTime(snapshot.captureTimeMillis, timeZone)
        } else {
            null
        }
        val dateOnlyText = if (config.showDateTime) {
            formatEditorialDate(snapshot.captureTimeMillis, timeZone)
        } else {
            null
        }
        val timeOnlyText = if (config.showDateTime) {
            formatDisplayTime(snapshot.captureTimeMillis, timeZone)
        } else {
            null
        }

        return when (config.style) {
            WatermarkStyle.PremiumCard -> buildPremiumCard(
                config = config,
                location = location,
                address = address,
                coordsText = coordsText,
                dateTimeText = dateTimeText
            )

            WatermarkStyle.MinimalPhotographer -> buildMinimalPhotographer(
                config = config,
                location = location,
                address = address,
                coordsText = coordsText,
                dateTimeText = dateTimeText
            )

            WatermarkStyle.CameraInfo -> buildCameraInfo(
                config = config,
                location = location,
                address = address,
                coordsText = coordsText,
                dateTimeText = dateTimeText
            )

            WatermarkStyle.TravelStamp -> buildTravelStamp(
                config = config,
                location = location,
                address = address,
                coordsText = coordsText,
                dateOnlyText = dateOnlyText,
                timeOnlyText = timeOnlyText
            )
        }
    }

    private fun buildPremiumCard(
        config: WatermarkConfig,
        location: LocationData?,
        address: ResolvedAddress?,
        coordsText: String?,
        dateTimeText: String?
    ): WatermarkContent {
        val rawLocationHeading = if (config.showLocationLabel) address?.displayHeading else null
        val heading = rawLocationHeading ?: coordsText
        val subheading = if (rawLocationHeading != null) coordsText else null

        val details = buildList {
            dateTimeText?.let { add(it) }
            val telemetry = buildTelemetryChips(config, location)
            if (telemetry.isNotEmpty()) {
                add(telemetry.joinToString(" • "))
            }
        }
        return WatermarkContent(
            style = WatermarkStyle.PremiumCard,
            heading = heading,
            subheading = subheading,
            detailLines = details
        )
    }

    private fun buildMinimalPhotographer(
        config: WatermarkConfig,
        location: LocationData?,
        address: ResolvedAddress?,
        coordsText: String?,
        dateTimeText: String?
    ): WatermarkContent {
        val rawLocationHeading = if (config.showLocationLabel) address?.displayHeading else null
        val heading = rawLocationHeading ?: coordsText
        val remainingCoords = if (rawLocationHeading != null) coordsText else null

        val primaryMeta = listOfNotNull(remainingCoords, dateTimeText).joinToString(" • ")
        val telemetry = buildTelemetryChips(config, location).joinToString(" • ")
        val details = listOf(primaryMeta, telemetry).filter { it.isNotBlank() }

        return WatermarkContent(
            style = WatermarkStyle.MinimalPhotographer,
            heading = heading,
            subheading = null,
            detailLines = details
        )
    }

    private fun buildCameraInfo(
        config: WatermarkConfig,
        location: LocationData?,
        address: ResolvedAddress?,
        coordsText: String?,
        dateTimeText: String?
    ): WatermarkContent {
        val heading = if (config.showLocationLabel) address?.displayHeading else null
        val details = buildList {
            coordsText?.let { add("GPS  $it") }
            dateTimeText?.let { add("TIME $it") }
            val techParts = buildList {
                if (config.showAccuracy && location?.horizontalAccuracyMeters != null) {
                    add("ACC ±${location.horizontalAccuracyMeters.roundToInt()} m")
                }
                if (config.showAltitude && location?.altitudeMeters != null) {
                    add("ALT ${location.altitudeMeters.roundToInt()} m")
                }
                if (config.showCompassDirection && location?.bearingDegrees != null) {
                    add("HDG ${LocationEvaluator.formatCompassDirection(location.bearingDegrees)}")
                }
            }
            if (techParts.isNotEmpty()) {
                add(techParts.joinToString("  |  "))
            }
        }
        return WatermarkContent(
            style = WatermarkStyle.CameraInfo,
            heading = heading,
            subheading = null,
            detailLines = details
        )
    }

    private fun buildTravelStamp(
        config: WatermarkConfig,
        location: LocationData?,
        address: ResolvedAddress?,
        coordsText: String?,
        dateOnlyText: String?,
        timeOnlyText: String?
    ): WatermarkContent {
        val rawLocationHeading = if (config.showLocationLabel) address?.travelTitle else null
        val heading = rawLocationHeading ?: coordsText
        val remainingCoords = if (rawLocationHeading != null) coordsText else null

        val telemetry = buildTelemetryChips(config, location)
        val details = buildList {
            val line = listOfNotNull(remainingCoords, timeOnlyText).joinToString(" • ")
            if (line.isNotBlank()) add(line)
            if (telemetry.isNotEmpty()) add(telemetry.joinToString(" • "))
        }

        return WatermarkContent(
            style = WatermarkStyle.TravelStamp,
            heading = heading,
            subheading = dateOnlyText,
            detailLines = details
        )
    }

    private fun buildTelemetryChips(
        config: WatermarkConfig,
        location: LocationData?
    ): List<String> = buildList {
        if (config.showAccuracy && location?.horizontalAccuracyMeters != null) {
            add(LocationEvaluator.formatAccuracy(location.horizontalAccuracyMeters))
        }
        if (config.showAltitude && location?.altitudeMeters != null) {
            add(LocationEvaluator.formatAltitude(location.altitudeMeters))
        }
        if (config.showCompassDirection && location?.bearingDegrees != null) {
            add(LocationEvaluator.formatCompassDirection(location.bearingDegrees))
        }
    }

    fun formatDisplayDateTime(
        millis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val formatter = SimpleDateFormat("dd MMM yyyy | hh:mm a", Locale.US).apply {
            this.timeZone = timeZone
        }
        return formatter.format(Date(millis)).uppercase(Locale.US)
    }

    fun formatEditorialDate(
        millis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val formatter = SimpleDateFormat("dd MMM yyyy", Locale.US).apply {
            this.timeZone = timeZone
        }
        return formatter.format(Date(millis)).uppercase(Locale.US)
    }

    fun formatDisplayTime(
        millis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val formatter = SimpleDateFormat("hh:mm a", Locale.US).apply {
            this.timeZone = timeZone
        }
        return formatter.format(Date(millis)).uppercase(Locale.US)
    }

    fun computeMetrics(
        imageWidth: Int,
        imageHeight: Int,
        headingScale: Float
    ): WatermarkMetrics {
        val safeW = imageWidth.coerceAtLeast(320)
        val safeH = imageHeight.coerceAtLeast(320)
        val shortEdge = minOf(safeW, safeH).toFloat()
        val clampedScale = headingScale.coerceIn(0.85f, 1.65f)
        val bodyBase = (shortEdge * 0.021f).coerceIn(14f, 88f)
        val bodySize = bodyBase * (0.94f + (clampedScale - 1.0f) * 0.22f)
        val headingSize = bodyBase * clampedScale * 1.42f
        val subheadingSize = bodySize * 1.06f
        val isLandscape = safeW > safeH
        val maxBoxWidthPx = safeW * (if (isLandscape) 0.58f else 0.84f)

        return WatermarkMetrics(
            headingSizePx = headingSize,
            subheadingSizePx = subheadingSize,
            bodySizePx = bodySize,
            padHPx = bodyBase * 0.85f,
            padVPx = bodyBase * 0.65f,
            marginPx = shortEdge * 0.030f,
            cornerRadiusPx = bodyBase * 0.55f,
            lineSpacingPx = bodyBase * 0.32f,
            separatorThicknessPx = (shortEdge * 0.0022f).coerceAtLeast(2f),
            maxBoxWidthPx = maxBoxWidthPx
        )
    }
}
