package com.gpscamera.core.watermark

import com.gpscamera.core.common.WatermarkConfig
import com.gpscamera.core.location.LocationData
import com.gpscamera.core.location.LocationEvaluator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class WatermarkLine(
    val text: String,
    val isPrimary: Boolean = false,
    val isMonospace: Boolean = false
)

data class WatermarkMetrics(
    val textSizePx: Float,
    val padHPx: Float,
    val padVPx: Float,
    val marginPx: Float,
    val cornerRadiusPx: Float,
    val lineSpacingPx: Float
)

object WatermarkFormatter {

    fun buildLines(
        config: WatermarkConfig,
        captureTimeMillis: Long,
        location: LocationData?,
        locationLabel: String? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<WatermarkLine> {
        if (!config.enabled) return emptyList()

        return buildList {
            if (config.showLocationLabel && !locationLabel.isNullOrBlank()) {
                add(WatermarkLine(text = locationLabel.trim(), isPrimary = true))
            }
            if (config.showCoordinates && location != null) {
                add(
                    WatermarkLine(
                        text = LocationEvaluator.formatCoordinates(
                            location.latitude,
                            location.longitude
                        ),
                        isPrimary = true,
                        isMonospace = true
                    )
                )
            }
            if (config.showDateTime) {
                add(WatermarkLine(text = formatDisplayDateTime(captureTimeMillis, timeZone)))
            }
            if (config.showAccuracy && location?.horizontalAccuracyMeters != null) {
                add(
                    WatermarkLine(
                        text = LocationEvaluator.formatAccuracy(location.horizontalAccuracyMeters)
                    )
                )
            }
            if (config.showAltitude && location?.altitudeMeters != null) {
                add(
                    WatermarkLine(
                        text = LocationEvaluator.formatAltitude(location.altitudeMeters)
                    )
                )
            }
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

    fun computeMetrics(
        imageWidth: Int,
        imageHeight: Int,
        textScale: Float
    ): WatermarkMetrics {
        val shortEdge = minOf(imageWidth, imageHeight).coerceAtLeast(320).toFloat()
        val baseTextSize = (shortEdge * 0.022f).coerceIn(16f, 96f) * textScale
        return WatermarkMetrics(
            textSizePx = baseTextSize,
            padHPx = baseTextSize * 0.65f,
            padVPx = baseTextSize * 0.48f,
            marginPx = shortEdge * 0.028f,
            cornerRadiusPx = baseTextSize * 0.45f,
            lineSpacingPx = baseTextSize * 0.30f
        )
    }
}
