package com.gpscamera.design.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gpscamera.core.common.WatermarkConfig
import com.gpscamera.core.common.WatermarkStyle
import com.gpscamera.core.watermark.WatermarkContent
import com.gpscamera.core.watermark.WatermarkFontProvider
import com.gpscamera.design.theme.GpsCameraColors

@Composable
fun WatermarkPreviewOverlay(
    config: WatermarkConfig,
    content: WatermarkContent,
    modifier: Modifier = Modifier
) {
    if (!config.enabled || content.isEmpty) return

    val isRight = config.position.isRight
    val horizontalAlignment = if (isRight) Alignment.End else Alignment.Start
    val textAlign = if (isRight) TextAlign.End else TextAlign.Start

    val headingFont = WatermarkFontProvider.headingComposeFont(config.fontFamily)
    val bodyFont = if (content.style == WatermarkStyle.CameraInfo) {
        FontFamily.Monospace
    } else {
        WatermarkFontProvider.bodyComposeFont(config.fontFamily)
    }

    val shadow = if (config.textShadowEnabled) {
        Shadow(
            color = Color.Black.copy(alpha = 0.72f),
            offset = Offset(0f, 1.5f),
            blurRadius = 3.5f
        )
    } else {
        null
    }

    val headingScale = config.headingScale.coerceIn(0.85f, 1.65f)
    val headingSizeSp = (13.0f * headingScale).sp
    val bodySizeSp = (9.6f * (0.94f + (headingScale - 1.0f) * 0.22f)).sp
    val subheadingSizeSp = (10.2f * (0.94f + (headingScale - 1.0f) * 0.22f)).sp

    val containerAlpha = when (content.style) {
        WatermarkStyle.MinimalPhotographer -> (config.backgroundOpacity * 0.25f).coerceIn(0f, 0.30f)
        WatermarkStyle.TravelStamp -> (config.backgroundOpacity * 0.88f).coerceIn(0f, 0.90f)
        WatermarkStyle.PremiumCard,
        WatermarkStyle.CameraInfo -> config.backgroundOpacity.coerceIn(0f, 0.90f)
    }

    val border = if (content.style == WatermarkStyle.CameraInfo) {
        BorderStroke(0.75.dp, Color.White.copy(alpha = 0.28f))
    } else {
        null
    }

    Surface(
        modifier = modifier.widthIn(max = 276.dp),
        shape = RoundedCornerShape(10.dp),
        color = GpsCameraColors.Background.copy(alpha = containerAlpha),
        border = border
    ) {
        Row(
            modifier = Modifier
                .height(IntrinsicSize.Min)
                .padding(
                    horizontal = if (content.style == WatermarkStyle.MinimalPhotographer) 8.dp else 11.dp,
                    vertical = if (content.style == WatermarkStyle.MinimalPhotographer) 5.dp else 8.dp
                ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (content.style == WatermarkStyle.MinimalPhotographer && !isRight) {
                AccentBar()
            }

            Column(
                modifier = Modifier.weight(1f, fill = false),
                horizontalAlignment = horizontalAlignment,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                content.heading?.let { heading ->
                    Text(
                        text = heading,
                        style = TextStyle(
                            fontFamily = headingFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = headingSizeSp,
                            lineHeight = (headingSizeSp.value * 1.18f).sp,
                            letterSpacing = if (content.style == WatermarkStyle.TravelStamp) 0.4.sp else 0.sp,
                            color = GpsCameraColors.TextPrimary,
                            shadow = shadow
                        ),
                        textAlign = textAlign,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (content.style == WatermarkStyle.CameraInfo &&
                    content.heading != null &&
                    content.detailLines.isNotEmpty()
                ) {
                    HorizontalDivider(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        thickness = 0.75.dp,
                        color = Color.White.copy(alpha = 0.24f)
                    )
                }

                content.subheading?.let { sub ->
                    Text(
                        text = sub,
                        style = TextStyle(
                            fontFamily = bodyFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = subheadingSizeSp,
                            lineHeight = (subheadingSizeSp.value * 1.2f).sp,
                            letterSpacing = if (content.style == WatermarkStyle.TravelStamp) 1.0.sp else 0.sp,
                            color = if (content.style == WatermarkStyle.TravelStamp) {
                                GpsCameraColors.Primary
                            } else {
                                GpsCameraColors.TextPrimary
                            },
                            shadow = shadow
                        ),
                        textAlign = textAlign,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                content.detailLines.forEach { line ->
                    Text(
                        text = line,
                        style = TextStyle(
                            fontFamily = bodyFont,
                            fontWeight = FontWeight.Medium,
                            fontSize = bodySizeSp,
                            lineHeight = (bodySizeSp.value * 1.24f).sp,
                            color = GpsCameraColors.TextSecondary,
                            shadow = shadow
                        ),
                        textAlign = textAlign,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (content.style == WatermarkStyle.MinimalPhotographer && isRight) {
                AccentBar()
            }
        }
    }
}

@Composable
private fun AccentBar() {
    Box(
        modifier = Modifier
            .width(2.5.dp)
            .fillMaxHeight()
            .background(
                color = GpsCameraColors.Primary,
                shape = RoundedCornerShape(2.dp)
            )
    )
}
