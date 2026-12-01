package com.gpscamera.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gpscamera.core.common.WatermarkConfig
import com.gpscamera.core.common.WatermarkPosition
import com.gpscamera.design.theme.GpsCameraColors

@Composable
fun WatermarkPreviewOverlay(
    config: WatermarkConfig,
    locationLabel: String?,
    coordinatesText: String?,
    dateTimeText: String?,
    accuracyText: String?,
    altitudeText: String?,
    modifier: Modifier = Modifier
) {
    if (!config.enabled) return

    val showLocation = config.showLocationLabel && !locationLabel.isNullOrBlank()
    val showCoords = config.showCoordinates && !coordinatesText.isNullOrBlank()
    val showDate = config.showDateTime && !dateTimeText.isNullOrBlank()
    val showAcc = config.showAccuracy && !accuracyText.isNullOrBlank()
    val showAlt = config.showAltitude && !altitudeText.isNullOrBlank()

    if (!showLocation && !showCoords && !showDate && !showAcc && !showAlt) return

    val scale = config.textSize.scale
    val horizontalAlignment = if (config.position == WatermarkPosition.BottomRight) {
        Alignment.End
    } else {
        Alignment.Start
    }

    Column(
        modifier = modifier
            .widthIn(max = 260.dp)
            .background(
                color = GpsCameraColors.OverlayScrim,
                shape = RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalAlignment = horizontalAlignment,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (showLocation) {
            Text(
                text = locationLabel,
                color = GpsCameraColors.TextPrimary,
                fontSize = (11.5f * scale).sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = (15f * scale).sp
            )
        }
        if (showCoords) {
            Text(
                text = coordinatesText,
                color = GpsCameraColors.TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = (10.5f * scale).sp,
                lineHeight = (14f * scale).sp
            )
        }
        if (showDate) {
            Text(
                text = dateTimeText,
                color = GpsCameraColors.TextSecondary,
                fontSize = (10f * scale).sp,
                lineHeight = (13.5f * scale).sp
            )
        }
        if (showAcc) {
            Text(
                text = accuracyText,
                color = GpsCameraColors.TextSecondary,
                fontSize = (10f * scale).sp,
                lineHeight = (13.5f * scale).sp
            )
        }
        if (showAlt) {
            Text(
                text = altitudeText,
                color = GpsCameraColors.TextSecondary,
                fontSize = (10f * scale).sp,
                lineHeight = (13.5f * scale).sp
            )
        }
    }
}
