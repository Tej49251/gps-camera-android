package com.gpscamera.design.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gpscamera.R
import com.gpscamera.core.common.GpsSignalQuality
import com.gpscamera.design.theme.GpsCameraColors
import com.gpscamera.design.theme.GpsCameraDimens
import com.gpscamera.design.theme.TabularTelemetryStyle
import kotlin.math.abs

@Composable
fun TranslucentIconButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = GpsCameraColors.TextPrimary
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(GpsCameraDimens.IconButtonSize),
        shape = CircleShape,
        color = GpsCameraColors.OverlayScrim,
        border = BorderStroke(GpsCameraDimens.BorderHairline, GpsCameraColors.BorderSubtle)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = if (enabled) tint else GpsCameraColors.TextMuted,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun GpsStatusPill(
    quality: GpsSignalQuality,
    accuracyMeters: Int?,
    modifier: Modifier = Modifier,
    isApproximateOnly: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val dotColor by animateColorAsState(
        targetValue = when (quality) {
            GpsSignalQuality.Excellent -> GpsCameraColors.GpsExcellent
            GpsSignalQuality.Good -> GpsCameraColors.GpsGood
            GpsSignalQuality.Fair,
            GpsSignalQuality.Stale,
            GpsSignalQuality.Timeout -> GpsCameraColors.GpsFair
            GpsSignalQuality.Weak -> GpsCameraColors.GpsWeak
            GpsSignalQuality.Acquiring,
            GpsSignalQuality.Disabled,
            GpsSignalQuality.NoPermission -> GpsCameraColors.GpsUnavailable
        },
        animationSpec = tween(durationMillis = 200),
        label = "gpsDotColor"
    )

    val isAvailable = quality != GpsSignalQuality.Disabled && quality != GpsSignalQuality.NoPermission
    val statusText = remember(quality, accuracyMeters, isApproximateOnly) {
        val prefix = if (isApproximateOnly) "Approx " else ""
        if (accuracyMeters != null && quality != GpsSignalQuality.Stale && quality != GpsSignalQuality.Timeout) {
            "${prefix}±${accuracyMeters} m • ${quality.label}"
        } else if (isApproximateOnly && quality == GpsSignalQuality.Acquiring) {
            "Approx • ${quality.label}"
        } else {
            quality.label
        }
    }

    val clickableModifier = if (onClick != null) {
        Modifier
            .clip(RoundedCornerShape(GpsCameraDimens.CornerPill))
            .clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 36.dp)
            .then(clickableModifier),
        shape = RoundedCornerShape(GpsCameraDimens.CornerPill),
        color = GpsCameraColors.OverlayScrim,
        border = BorderStroke(GpsCameraDimens.BorderHairline, GpsCameraColors.BorderSubtle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painter = painterResource(
                    if (isAvailable) R.drawable.ic_location_on else R.drawable.ic_location_off
                ),
                contentDescription = null,
                tint = dotColor,
                modifier = Modifier.size(16.dp)
            )
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(color = dotColor, shape = CircleShape)
            )
            Text(
                text = statusText,
                style = TabularTelemetryStyle,
                color = GpsCameraColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ZoomPresetPill(
    presets: List<Float>,
    selectedZoom: Float,
    onSelectZoom: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(GpsCameraDimens.CornerPill),
        color = GpsCameraColors.OverlayScrim,
        border = BorderStroke(GpsCameraDimens.BorderHairline, GpsCameraColors.BorderSubtle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            presets.forEach { preset ->
                val isSelected = abs(preset - selectedZoom) < 0.08f
                val bgColor = if (isSelected) {
                    GpsCameraColors.Primary.copy(alpha = 0.22f)
                } else {
                    Color.Transparent
                }
                val textColor = if (isSelected) {
                    GpsCameraColors.Primary
                } else {
                    GpsCameraColors.TextSecondary
                }
                val label = remember(preset) {
                    if (preset % 1f == 0f) "${preset.toInt()}x" else "${preset}x"
                }

                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 44.dp, minHeight = 36.dp)
                        .clip(RoundedCornerShape(GpsCameraDimens.CornerPill))
                        .background(bgColor)
                        .clickable(role = Role.Button) { onSelectZoom(preset) }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = TabularTelemetryStyle,
                        color = textColor
                    )
                }
            }
        }
    }
}

@Composable
fun ShutterButton(
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "shutterScale"
    )

    Box(
        modifier = modifier
            .size(GpsCameraDimens.ShutterOuterSize)
            .clip(CircleShape)
            .border(
                width = 3.dp,
                color = if (enabled) GpsCameraColors.TextPrimary else GpsCameraColors.TextMuted,
                shape = CircleShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = "Capture photograph" },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(GpsCameraDimens.ShutterInnerSize)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .background(
                    color = if (enabled) GpsCameraColors.TextPrimary else GpsCameraColors.TextMuted,
                    shape = CircleShape
                )
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LatestPhotoThumbnail(
    thumbnail: ImageBitmap?,
    hasPhotoUri: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasPhoto = thumbnail != null || hasPhotoUri
    val shape = RoundedCornerShape(GpsCameraDimens.CornerThumb)
    Surface(
        modifier = modifier
            .size(GpsCameraDimens.ThumbnailSize)
            .clip(shape)
            .combinedClickable(
                enabled = hasPhoto,
                onClickLabel = "Open latest photo in gallery",
                onLongClickLabel = "Share latest photo",
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = shape,
        color = GpsCameraColors.OverlayScrim,
        border = BorderStroke(
            width = GpsCameraDimens.BorderHairline,
            color = if (hasPhoto) GpsCameraColors.Primary.copy(alpha = 0.65f) else GpsCameraColors.BorderSubtle
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (thumbnail != null) {
                Image(
                    bitmap = thumbnail,
                    contentDescription = "Open latest photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_photo),
                    contentDescription = if (hasPhoto) "Open latest photo" else "No captured photo yet",
                    tint = if (hasPhoto) GpsCameraColors.TextPrimary else GpsCameraColors.TextMuted,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
