package com.gpscamera.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gpscamera.R
import com.gpscamera.core.common.PhotoQuality
import com.gpscamera.core.common.WatermarkFontFamily
import com.gpscamera.core.common.WatermarkPosition
import com.gpscamera.core.common.WatermarkStyle
import com.gpscamera.core.location.LocationData
import com.gpscamera.core.location.ResolvedAddress
import com.gpscamera.core.location.ValidatedLocationSnapshot
import com.gpscamera.core.watermark.WatermarkFormatter
import com.gpscamera.design.components.PrivacyNoticeBanner
import com.gpscamera.design.components.SettingsChoiceRow
import com.gpscamera.design.components.SettingsInfoRow
import com.gpscamera.design.components.SettingsSectionHeader
import com.gpscamera.design.components.SettingsSliderRow
import com.gpscamera.design.components.SettingsSwitchRow
import com.gpscamera.design.components.WatermarkPreviewOverlay
import com.gpscamera.design.theme.GpsCameraColors
import com.gpscamera.design.theme.GpsCameraDimens
import com.gpscamera.design.theme.GpsCameraTheme
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    transientMessage: String?,
    onConsumeTransientMessage: () -> Unit,
    onNavigateBack: () -> Unit,
    onSelectPhotoQuality: (PhotoQuality) -> Unit,
    onToggleSaveOriginal: (Boolean) -> Unit,
    onToggleWatermarkEnabled: (Boolean) -> Unit,
    onSelectWatermarkStyle: (WatermarkStyle) -> Unit,
    onSelectWatermarkFont: (WatermarkFontFamily) -> Unit,
    onChangeHeadingScale: (Float) -> Unit,
    onSelectWatermarkPosition: (WatermarkPosition) -> Unit,
    onChangeBackgroundOpacity: (Float) -> Unit,
    onToggleTextShadow: (Boolean) -> Unit,
    onToggleWatermarkLocation: (Boolean) -> Unit,
    onToggleWatermarkCoordinates: (Boolean) -> Unit,
    onToggleWatermarkDateTime: (Boolean) -> Unit,
    onToggleWatermarkAccuracy: (Boolean) -> Unit,
    onToggleWatermarkAltitude: (Boolean) -> Unit,
    onToggleWatermarkCompass: (Boolean) -> Unit,
    onToggleAllowCaptureWithoutGps: (Boolean) -> Unit,
    onToggleHighAccuracyGps: (Boolean) -> Unit,
    onToggleAddressLookup: (Boolean) -> Unit,
    onToggleEmbedGpsExif: (Boolean) -> Unit,
    onToggleStripMetadataOnShare: (Boolean) -> Unit,
    onClearTemporaryCache: () -> Unit,
    onResetSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)
    val snackbarHostState = remember { SnackbarHostState() }
    var showLicenseDialog by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }

    LaunchedEffect(transientMessage) {
        if (transientMessage != null) {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(transientMessage)
            onConsumeTransientMessage()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = GpsCameraColors.Background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "Back to camera"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = GpsCameraColors.Background,
                    titleContentColor = GpsCameraColors.TextPrimary,
                    navigationIconContentColor = GpsCameraColors.TextPrimary
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            item(key = "section_capture") {
                SettingsSectionHeader(title = "Capture & Storage")
                SettingsChoiceRow(
                    title = "Photo quality",
                    subtitle = uiState.photoQuality.summary,
                    options = PhotoQuality.entries,
                    selected = uiState.photoQuality,
                    optionLabel = { it.label },
                    onSelect = onSelectPhotoQuality
                )
                SettingsSwitchRow(
                    title = "Save original without watermark",
                    subtitle = "Keeps a clean unwatermarked copy in Pictures/GPS Camera alongside watermarked output",
                    checked = uiState.saveOriginalWithoutWatermark,
                    enabled = uiState.watermark.enabled,
                    onCheckedChange = onToggleSaveOriginal
                )
                SectionDivider()
            }

            item(key = "section_watermark") {
                SettingsSectionHeader(title = "Watermark")
                SettingsSwitchRow(
                    title = "Enable watermark",
                    subtitle = "Renders location and capture details onto saved photos (EXIF GPS remains independent)",
                    checked = uiState.watermark.enabled,
                    onCheckedChange = onToggleWatermarkEnabled
                )
                if (uiState.watermark.enabled) {
                    WatermarkStylePreviewCard(uiState = uiState)
                }
                SettingsChoiceRow(
                    title = "Watermark style",
                    subtitle = uiState.watermark.style.summary,
                    options = WatermarkStyle.entries,
                    selected = uiState.watermark.style,
                    optionLabel = { it.label },
                    enabled = uiState.watermark.enabled,
                    onSelect = onSelectWatermarkStyle
                )
                SettingsChoiceRow(
                    title = "Font family",
                    options = WatermarkFontFamily.entries,
                    selected = uiState.watermark.fontFamily,
                    optionLabel = { it.label },
                    enabled = uiState.watermark.enabled,
                    onSelect = onSelectWatermarkFont
                )
                SettingsSliderRow(
                    title = "Heading size",
                    value = uiState.watermark.headingScale,
                    valueRange = 0.85f..1.65f,
                    valueLabel = String.format(Locale.US, "%.2fx", uiState.watermark.headingScale),
                    enabled = uiState.watermark.enabled,
                    onValueChange = onChangeHeadingScale
                )
                SettingsChoiceRow(
                    title = "Corner position",
                    options = WatermarkPosition.entries,
                    selected = uiState.watermark.position,
                    optionLabel = { it.label },
                    enabled = uiState.watermark.enabled,
                    onSelect = onSelectWatermarkPosition
                )
                SettingsSliderRow(
                    title = "Background opacity",
                    value = uiState.watermark.backgroundOpacity,
                    valueRange = 0.0f..0.90f,
                    valueLabel = "${(uiState.watermark.backgroundOpacity * 100).roundToInt()}%",
                    enabled = uiState.watermark.enabled,
                    onValueChange = onChangeBackgroundOpacity
                )
                SettingsSwitchRow(
                    title = "Text shadow",
                    subtitle = "Improves readability on bright scenes and minimal overlays",
                    checked = uiState.watermark.textShadowEnabled,
                    enabled = uiState.watermark.enabled,
                    onCheckedChange = onToggleTextShadow
                )
                SettingsSwitchRow(
                    title = "Show location label",
                    checked = uiState.watermark.showLocationLabel,
                    enabled = uiState.watermark.enabled,
                    onCheckedChange = onToggleWatermarkLocation
                )
                SettingsSwitchRow(
                    title = "Show coordinates",
                    checked = uiState.watermark.showCoordinates,
                    enabled = uiState.watermark.enabled,
                    onCheckedChange = onToggleWatermarkCoordinates
                )
                SettingsSwitchRow(
                    title = "Show date and time",
                    checked = uiState.watermark.showDateTime,
                    enabled = uiState.watermark.enabled,
                    onCheckedChange = onToggleWatermarkDateTime
                )
                SettingsSwitchRow(
                    title = "Show accuracy",
                    checked = uiState.watermark.showAccuracy,
                    enabled = uiState.watermark.enabled,
                    onCheckedChange = onToggleWatermarkAccuracy
                )
                SettingsSwitchRow(
                    title = "Show altitude",
                    checked = uiState.watermark.showAltitude,
                    enabled = uiState.watermark.enabled,
                    onCheckedChange = onToggleWatermarkAltitude
                )
                SettingsSwitchRow(
                    title = "Show compass direction",
                    checked = uiState.watermark.showCompassDirection,
                    enabled = uiState.watermark.enabled,
                    onCheckedChange = onToggleWatermarkCompass
                )
                SectionDivider()
            }

            item(key = "section_location") {
                SettingsSectionHeader(title = "Location")
                SettingsSwitchRow(
                    title = "Prefer precise GPS",
                    subtitle = "Uses satellite GPS when available; works fully offline",
                    checked = uiState.preferHighAccuracyGps,
                    onCheckedChange = onToggleHighAccuracyGps
                )
                SettingsSwitchRow(
                    title = "Optional address lookup",
                    subtitle = "Uses Android Geocoder asynchronously when available; never blocks capture or requires internet",
                    checked = uiState.enableAddressLookup,
                    onCheckedChange = onToggleAddressLookup
                )
                SettingsSwitchRow(
                    title = "Allow capture without GPS",
                    subtitle = "Shows a clear warning instead of blocking the shutter when no fresh fix exists",
                    checked = uiState.allowCaptureWithoutGps,
                    onCheckedChange = onToggleAllowCaptureWithoutGps
                )
                SettingsInfoRow(
                    title = "Foreground-only location",
                    subtitle = "Location updates stop immediately when leaving the camera screen"
                )
                SectionDivider()
            }

            item(key = "section_privacy") {
                SettingsSectionHeader(title = "Privacy & Metadata")
                PrivacyNoticeBanner(
                    text = "Notice: Embedded EXIF GPS metadata (latitude, longitude, altitude, timestamp) is readable by recipients when you share a photograph."
                )
                SettingsSwitchRow(
                    title = "Embed GPS EXIF in saved photos",
                    subtitle = "Writes coordinates, altitude, and UTC GPS timestamp into JPEG headers independently of watermark",
                    checked = uiState.embedGpsExif,
                    onCheckedChange = onToggleEmbedGpsExif
                )
                SettingsSwitchRow(
                    title = "Remove GPS metadata before sharing",
                    subtitle = "Creates a temporary metadata-stripped copy when sharing via Android share sheet",
                    checked = uiState.stripGpsMetadataOnShare,
                    onCheckedChange = onToggleStripMetadataOnShare
                )
                SettingsInfoRow(
                    title = "Clear temporary cache",
                    subtitle = "Deletes temporary share copies and capture scratch files immediately",
                    onClick = onClearTemporaryCache
                )
                SettingsInfoRow(
                    title = "Reset settings to defaults",
                    subtitle = "Restores capture, watermark, location, and privacy preferences",
                    onClick = { showResetConfirmDialog = true }
                )
                SettingsInfoRow(
                    title = "Offline-first guarantee",
                    subtitle = "No INTERNET permission, no analytics, no cloud uploads, and no background services"
                )
                SectionDivider()
            }

            item(key = "section_about") {
                SettingsSectionHeader(title = "About")
                SettingsInfoRow(
                    title = "GPS Camera",
                    subtitle = "Version ${uiState.appVersion} · Free and open source"
                )
                SettingsInfoRow(
                    title = "Open-source license",
                    subtitle = "Apache License 2.0 (App) · SIL OFL 1.1 (Manrope, Inter, Plus Jakarta Sans)",
                    onClick = { showLicenseDialog = true }
                )
            }
        }
    }

    if (showLicenseDialog) {
        AlertDialog(
            onDismissRequest = { showLicenseDialog = false },
            containerColor = GpsCameraColors.SurfaceElevated,
            title = { Text(text = "Open-Source Licenses") },
            text = {
                Text(
                    text = "GPS Camera is licensed under the Apache License, Version 2.0.\n\n" +
                        "Bundled variable fonts (Manrope, Inter, Plus Jakarta Sans) are licensed under the SIL Open Font License 1.1. " +
                        "Roboto uses the Android system font.",
                    style = MaterialTheme.typography.bodySmall,
                    color = GpsCameraColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { showLicenseDialog = false }) {
                    Text(text = "Close")
                }
            }
        )
    }

    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            containerColor = GpsCameraColors.SurfaceElevated,
            title = { Text(text = "Reset Settings?") },
            text = {
                Text(
                    text = "All capture, watermark, location, and privacy preferences will be restored to their default values.",
                    style = MaterialTheme.typography.bodySmall,
                    color = GpsCameraColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirmDialog = false
                        onResetSettings()
                    }
                ) {
                    Text(text = "Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirmDialog = false }) {
                    Text(text = "Cancel")
                }
            }
        )
    }
}

@Composable
private fun WatermarkStylePreviewCard(uiState: SettingsUiState) {
    val sampleSnapshot = remember {
        ValidatedLocationSnapshot(
            location = LocationData(
                latitude = 20.0110,
                longitude = 73.7900,
                horizontalAccuracyMeters = 4.0f,
                altitudeMeters = 584.0,
                verticalAccuracyMeters = 5.0f,
                bearingDegrees = 45.0f,
                speedMetersPerSecond = null,
                timestampMillis = 1_796_021_340_000L,
                elapsedRealtimeNanos = 0L,
                provider = "gps"
            ),
            address = ResolvedAddress(
                city = "Nashik",
                region = "Maharashtra",
                country = "India",
                displayHeading = "Nashik, Maharashtra",
                travelTitle = "Nashik, India"
            ),
            captureTimeMillis = 1_796_021_340_000L
        )
    }
    val previewContent = remember(uiState.watermark) {
        WatermarkFormatter.buildContent(uiState.watermark, sampleSnapshot)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GpsCameraDimens.SpaceLg, vertical = 6.dp),
        shape = RoundedCornerShape(GpsCameraDimens.CornerCard),
        color = GpsCameraColors.Surface,
        border = BorderStroke(GpsCameraDimens.BorderHairline, GpsCameraColors.BorderSubtle)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 148.dp)
                .padding(12.dp)
        ) {
            val previewAlign = when (uiState.watermark.position) {
                WatermarkPosition.TopLeft -> Alignment.TopStart
                WatermarkPosition.TopRight -> Alignment.TopEnd
                WatermarkPosition.BottomLeft -> Alignment.BottomStart
                WatermarkPosition.BottomRight -> Alignment.BottomEnd
            }
            val labelAlign = if (uiState.watermark.position.isTop) Alignment.BottomStart else Alignment.TopStart
            Text(
                text = "Live style preview",
                style = MaterialTheme.typography.labelSmall,
                color = GpsCameraColors.TextMuted,
                modifier = Modifier.align(labelAlign)
            )
            WatermarkPreviewOverlay(
                config = uiState.watermark,
                content = previewContent,
                modifier = Modifier.align(previewAlign)
            )
        }
    }
}

@Composable
private fun SectionDivider() {
    Spacer(modifier = Modifier.height(6.dp))
    HorizontalDivider(color = GpsCameraColors.BorderSubtle, thickness = 1.dp)
}

@Preview(showBackground = true, backgroundColor = 0xFF090A0D, widthDp = 360, heightDp = 780)
@Composable
private fun SettingsScreenPreview() {
    GpsCameraTheme {
        SettingsScreen(
            uiState = SettingsUiState(),
            transientMessage = null,
            onConsumeTransientMessage = {},
            onNavigateBack = {},
            onSelectPhotoQuality = {},
            onToggleSaveOriginal = {},
            onToggleWatermarkEnabled = {},
            onSelectWatermarkStyle = {},
            onSelectWatermarkFont = {},
            onChangeHeadingScale = {},
            onSelectWatermarkPosition = {},
            onChangeBackgroundOpacity = {},
            onToggleTextShadow = {},
            onToggleWatermarkLocation = {},
            onToggleWatermarkCoordinates = {},
            onToggleWatermarkDateTime = {},
            onToggleWatermarkAccuracy = {},
            onToggleWatermarkAltitude = {},
            onToggleWatermarkCompass = {},
            onToggleAllowCaptureWithoutGps = {},
            onToggleHighAccuracyGps = {},
            onToggleAddressLookup = {},
            onToggleEmbedGpsExif = {},
            onToggleStripMetadataOnShare = {},
            onClearTemporaryCache = {},
            onResetSettings = {}
        )
    }
}
