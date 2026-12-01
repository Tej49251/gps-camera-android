package com.gpscamera.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.gpscamera.core.common.WatermarkPosition
import com.gpscamera.core.common.WatermarkTextSize
import com.gpscamera.design.components.PrivacyNoticeBanner
import com.gpscamera.design.components.SettingsChoiceRow
import com.gpscamera.design.components.SettingsInfoRow
import com.gpscamera.design.components.SettingsSectionHeader
import com.gpscamera.design.components.SettingsSwitchRow
import com.gpscamera.design.components.WatermarkPreviewOverlay
import com.gpscamera.design.theme.GpsCameraColors
import com.gpscamera.design.theme.GpsCameraDimens
import com.gpscamera.design.theme.GpsCameraTheme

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
    onToggleWatermarkLocation: (Boolean) -> Unit,
    onToggleWatermarkCoordinates: (Boolean) -> Unit,
    onToggleWatermarkDateTime: (Boolean) -> Unit,
    onToggleWatermarkAccuracy: (Boolean) -> Unit,
    onToggleWatermarkAltitude: (Boolean) -> Unit,
    onSelectWatermarkPosition: (WatermarkPosition) -> Unit,
    onSelectWatermarkTextSize: (WatermarkTextSize) -> Unit,
    onToggleAllowCaptureWithoutGps: (Boolean) -> Unit,
    onToggleHighAccuracyGps: (Boolean) -> Unit,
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
                    title = "Enable minimal watermark",
                    subtitle = "Renders compact GPS and timestamp details on captured photos",
                    checked = uiState.watermark.enabled,
                    onCheckedChange = onToggleWatermarkEnabled
                )
                if (uiState.watermark.enabled) {
                    WatermarkStylePreviewCard(uiState = uiState)
                }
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
                SettingsChoiceRow(
                    title = "Watermark position",
                    options = WatermarkPosition.entries,
                    selected = uiState.watermark.position,
                    optionLabel = { it.label },
                    enabled = uiState.watermark.enabled,
                    onSelect = onSelectWatermarkPosition
                )
                SettingsChoiceRow(
                    title = "Text size",
                    options = WatermarkTextSize.entries,
                    selected = uiState.watermark.textSize,
                    optionLabel = { it.label },
                    enabled = uiState.watermark.enabled,
                    onSelect = onSelectWatermarkTextSize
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
                    subtitle = "Writes coordinates, altitude, and UTC GPS timestamp into JPEG headers",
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
                    subtitle = "Apache License 2.0 · Tap to view terms",
                    onClick = { showLicenseDialog = true }
                )
            }
        }
    }

    if (showLicenseDialog) {
        AlertDialog(
            onDismissRequest = { showLicenseDialog = false },
            containerColor = GpsCameraColors.SurfaceElevated,
            title = { Text(text = "Apache License 2.0") },
            text = {
                Text(
                    text = "GPS Camera is licensed under the Apache License, Version 2.0. " +
                        "You may use, modify, and distribute this software in compliance with the License.\n\n" +
                        "Distributed on an \"AS IS\" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND.",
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
                .height(120.dp)
                .padding(12.dp)
        ) {
            Text(
                text = "Watermark layout preview",
                style = MaterialTheme.typography.labelSmall,
                color = GpsCameraColors.TextMuted,
                modifier = Modifier.align(Alignment.TopStart)
            )
            val align = if (uiState.watermark.position == WatermarkPosition.BottomRight) {
                Alignment.BottomEnd
            } else {
                Alignment.BottomStart
            }
            WatermarkPreviewOverlay(
                config = uiState.watermark,
                locationLabel = "Sample City, Region",
                coordinatesText = "20.0110° N, 73.7900° E",
                dateTimeText = "30 NOV 2026 | 12:19 PM",
                accuracyText = "Accuracy ±4 m",
                altitudeText = "Alt 584 m",
                modifier = Modifier.align(align)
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
            onToggleWatermarkLocation = {},
            onToggleWatermarkCoordinates = {},
            onToggleWatermarkDateTime = {},
            onToggleWatermarkAccuracy = {},
            onToggleWatermarkAltitude = {},
            onSelectWatermarkPosition = {},
            onSelectWatermarkTextSize = {},
            onToggleAllowCaptureWithoutGps = {},
            onToggleHighAccuracyGps = {},
            onToggleEmbedGpsExif = {},
            onToggleStripMetadataOnShare = {},
            onClearTemporaryCache = {},
            onResetSettings = {}
        )
    }
}
