package com.gpscamera.feature.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.OrientationEventListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gpscamera.R
import com.gpscamera.core.camera.CameraEngine
import com.gpscamera.core.camera.CameraHardwareState
import com.gpscamera.core.camera.CameraMath
import com.gpscamera.core.common.CameraLens
import com.gpscamera.core.common.FlashMode
import com.gpscamera.core.common.GpsSignalQuality
import com.gpscamera.core.common.PhotoQuality
import com.gpscamera.core.common.WatermarkConfig
import com.gpscamera.core.common.WatermarkPosition
import com.gpscamera.core.location.LocationData
import com.gpscamera.core.location.LocationEngine
import com.gpscamera.core.location.LocationEngineState
import com.gpscamera.core.location.LocationPermissionLevel
import com.gpscamera.core.location.ResolvedAddress
import com.gpscamera.core.location.ValidatedLocationSnapshot
import com.gpscamera.core.storage.PhotoStorage
import com.gpscamera.core.watermark.WatermarkFormatter
import com.gpscamera.design.components.GpsStatusPill
import com.gpscamera.design.components.LatestPhotoThumbnail
import com.gpscamera.design.components.ShutterButton
import com.gpscamera.design.components.TranslucentIconButton
import com.gpscamera.design.components.WatermarkPreviewOverlay
import com.gpscamera.design.components.ZoomPresetPill
import com.gpscamera.design.theme.GpsCameraColors
import com.gpscamera.design.theme.GpsCameraDimens
import com.gpscamera.design.theme.GpsCameraTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

@Composable
fun CameraScreen(
    uiState: CameraUiState,
    photoQuality: PhotoQuality,
    watermarkConfig: WatermarkConfig,
    preferHighAccuracyGps: Boolean,
    enableAddressLookup: Boolean,
    allowCaptureWithoutGps: Boolean,
    cameraEngine: CameraEngine,
    locationEngine: LocationEngine,
    showShareExifWarning: Boolean,
    transientMessage: String?,
    onConsumeTransientMessage: () -> Unit,
    onShowMessage: (String) -> Unit,
    onCycleFlash: () -> Unit,
    onSwitchLens: () -> Unit,
    onSelectZoom: (Float) -> Unit,
    onShutterClick: () -> Unit,
    onThumbnailClick: () -> Unit,
    onShareLatestPhoto: () -> Unit,
    onShareConfirmedStripGps: () -> Unit,
    onShareConfirmedIncludeExif: () -> Unit,
    onDismissShareWarning: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    var hasCameraPermission by remember { mutableStateOf(hasCameraPermission(context)) }
    var hasRequestedCamera by remember { mutableStateOf(false) }
    var hasRequestedLocation by remember { mutableStateOf(false) }
    var retryNonce by remember { mutableIntStateOf(0) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var showShutterFlash by remember { mutableStateOf(false) }

    val startupPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasRequestedCamera = true
        hasRequestedLocation = true
        hasCameraPermission = results[Manifest.permission.CAMERA] ?: hasCameraPermission(context)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            locationEngine.start(context, preferHighAccuracyGps, enableAddressLookup)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasRequestedLocation = true
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            locationEngine.start(context, preferHighAccuracyGps, enableAddressLookup)
        }
    }

    // Lifecycle-aware permission check and foreground-only LocationEngine management.
    DisposableEffect(lifecycleOwner, preferHighAccuracyGps, enableAddressLookup) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    hasCameraPermission = hasCameraPermission(context)
                    locationEngine.start(context, preferHighAccuracyGps, enableAddressLookup)
                }
                Lifecycle.Event.ON_RESUME -> {
                    hasCameraPermission = hasCameraPermission(context)
                }
                Lifecycle.Event.ON_STOP -> {
                    locationEngine.stop()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            locationEngine.start(context, preferHighAccuracyGps, enableAddressLookup)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            locationEngine.stop()
        }
    }

    LaunchedEffect(Unit) {
        val missing = buildList {
            if (!hasCameraPermission(context)) add(Manifest.permission.CAMERA)
            if (LocationEngine.checkPermissionLevel(context) == LocationPermissionLevel.None) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                PhotoStorage.needsLegacyWritePermission(context)
            ) {
                add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
        if (missing.isNotEmpty()) {
            startupPermissionsLauncher.launch(missing.toTypedArray())
        }
    }

    LaunchedEffect(transientMessage) {
        if (transientMessage != null) {
            snackbarHostState.currentSnackbarData?.dismiss()
            val offerShare = uiState.latestPhotoUri != null && transientMessage.startsWith("Saved")
            val result = snackbarHostState.showSnackbar(
                message = transientMessage,
                actionLabel = if (offerShare) "Share" else null,
                duration = SnackbarDuration.Short
            )
            onConsumeTransientMessage()
            if (result == SnackbarResult.ActionPerformed && offerShare) {
                onShareLatestPhoto()
            }
        }
    }

    LaunchedEffect(focusTapOffset) {
        if (focusTapOffset != null) {
            delay(900)
            focusTapOffset = null
        }
    }

    LaunchedEffect(uiState.isCapturing) {
        if (uiState.isCapturing) {
            showShutterFlash = true
            delay(90)
            showShutterFlash = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(GpsCameraColors.Background)
    ) {
        if (hasCameraPermission) {
            CameraPreviewSurface(
                cameraEngine = cameraEngine,
                cameraLens = uiState.cameraLens,
                photoQuality = photoQuality,
                flashMode = uiState.flashMode,
                retryNonce = retryNonce,
                onZoomChanged = onSelectZoom,
                onFocusTapped = { offset -> focusTapOffset = offset },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val permanentlyDenied = hasRequestedCamera &&
                !shouldShowRationale(context, Manifest.permission.CAMERA)
            CameraPermissionPrompt(
                permanentlyDenied = permanentlyDenied,
                onRequestPermission = {
                    startupPermissionsLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                },
                onOpenAppSettings = { openAppSettings(context) },
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(GpsCameraDimens.SpaceXl)
            )
        }

        focusTapOffset?.let { offset ->
            FocusReticle(offset = offset)
        }

        if (showShutterFlash) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.22f))
            )
        }

        if (hasCameraPermission) {
            CameraHardwareErrorLayer(
                hardwareStateFlow = cameraEngine.hardwareState,
                onRetry = { retryNonce++ },
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = GpsCameraDimens.SpaceXl)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = GpsCameraDimens.SpaceLg, vertical = GpsCameraDimens.SpaceMd),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            CameraTopOverlay(
                locationStateFlow = locationEngine.state,
                hardwareStateFlow = cameraEngine.hardwareState,
                flashMode = uiState.flashMode,
                hasCameraPermission = hasCameraPermission,
                hasRequestedLocation = hasRequestedLocation,
                allowCaptureWithoutGps = allowCaptureWithoutGps,
                onRequestLocationPermission = {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                },
                onShowMessage = onShowMessage,
                onCycleFlash = onCycleFlash,
                onOpenSettings = onOpenSettings
            )

            // Safe middle viewport container for all 4 watermark corner positions.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = GpsCameraDimens.SpaceSm)
            ) {
                CameraWatermarkSection(
                    locationStateFlow = locationEngine.state,
                    watermarkConfig = watermarkConfig,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(GpsCameraDimens.SpaceMd)
            ) {
                CameraBottomDock(
                    hardwareStateFlow = cameraEngine.hardwareState,
                    uiState = uiState,
                    hasCameraPermission = hasCameraPermission,
                    onSelectZoom = onSelectZoom,
                    onThumbnailClick = onThumbnailClick,
                    onShareLatestPhoto = onShareLatestPhoto,
                    onShutterClick = onShutterClick,
                    onSwitchLens = onSwitchLens
                )

                Spacer(modifier = Modifier.height(4.dp))
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(top = 96.dp, start = 20.dp, end = 20.dp)
        )
    }

    if (showShareExifWarning) {
        AlertDialog(
            onDismissRequest = onDismissShareWarning,
            containerColor = GpsCameraColors.SurfaceElevated,
            title = { Text(text = "EXIF GPS Metadata Notice") },
            text = {
                Text(
                    text = "Recipients can read embedded GPS coordinates and altitude from shared photographs. Would you like to strip GPS metadata before sharing?",
                    style = MaterialTheme.typography.bodySmall,
                    color = GpsCameraColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = onShareConfirmedStripGps) {
                    Text(text = "Strip GPS")
                }
            },
            dismissButton = {
                TextButton(onClick = onShareConfirmedIncludeExif) {
                    Text(text = "Share with EXIF")
                }
            }
        )
    }
}

@Composable
private fun CameraTopOverlay(
    locationStateFlow: StateFlow<LocationEngineState>,
    hardwareStateFlow: StateFlow<CameraHardwareState>,
    flashMode: FlashMode,
    hasCameraPermission: Boolean,
    hasRequestedLocation: Boolean,
    allowCaptureWithoutGps: Boolean,
    onRequestLocationPermission: () -> Unit,
    onShowMessage: (String) -> Unit,
    onCycleFlash: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val locationState by locationStateFlow.collectAsStateWithLifecycle()
    val hardwareState by hardwareStateFlow.collectAsStateWithLifecycle()
    val freshFix = locationState.freshFix
    val isApproximateOnly = freshFix?.isApproximateOnly
        ?: (locationState.permissionLevel == LocationPermissionLevel.CoarseOnly)

    val flashIcon = when (flashMode) {
        FlashMode.Auto -> R.drawable.ic_flash_auto
        FlashMode.On -> R.drawable.ic_flash_on
        FlashMode.Off -> R.drawable.ic_flash_off
    }

    Column(verticalArrangement = Arrangement.spacedBy(GpsCameraDimens.SpaceSm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GpsStatusPill(
                quality = locationState.signalQuality,
                accuracyMeters = freshFix?.horizontalAccuracyMeters?.roundToInt(),
                isApproximateOnly = isApproximateOnly,
                onClick = {
                    when {
                        locationState.permissionLevel == LocationPermissionLevel.None -> {
                            val canAsk = !hasRequestedLocation ||
                                shouldShowRationale(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
                                shouldShowRationale(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                            if (canAsk) onRequestLocationPermission() else openAppSettings(context)
                        }
                        locationState.signalQuality == GpsSignalQuality.Disabled -> {
                            openLocationSettings(context)
                        }
                        locationState.permissionLevel == LocationPermissionLevel.CoarseOnly -> {
                            onRequestLocationPermission()
                        }
                        freshFix != null -> {
                            val providerName = freshFix.provider ?: "gps"
                            val accText = freshFix.horizontalAccuracyMeters?.let {
                                "±${it.roundToInt()} m"
                            } ?: "accuracy unavailable"
                            onShowMessage("Location lock ($providerName, $accText)")
                        }
                        else -> onShowMessage("Acquiring fresh satellite fix...")
                    }
                }
            )

            Row(horizontalArrangement = Arrangement.spacedBy(GpsCameraDimens.SpaceSm)) {
                TranslucentIconButton(
                    iconRes = flashIcon,
                    contentDescription = "Flash: ${flashMode.label}",
                    enabled = hardwareState.hasFlashUnit,
                    onClick = onCycleFlash
                )
                TranslucentIconButton(
                    iconRes = R.drawable.ic_settings,
                    contentDescription = "Open settings",
                    onClick = onOpenSettings
                )
            }
        }

        if (hasCameraPermission && freshFix == null) {
            GpsWarningBadge(
                quality = locationState.signalQuality,
                allowCaptureWithoutGps = allowCaptureWithoutGps
            )
        }
    }
}

@Composable
private fun CameraWatermarkSection(
    locationStateFlow: StateFlow<LocationEngineState>,
    watermarkConfig: WatermarkConfig,
    modifier: Modifier = Modifier
) {
    if (!watermarkConfig.enabled) return
    val locationState by locationStateFlow.collectAsStateWithLifecycle()
    val freshFix = locationState.freshFix
    val previewEpochMs = remember { System.currentTimeMillis() }
    val snapshot = remember(freshFix, locationState.currentAddress, previewEpochMs) {
        ValidatedLocationSnapshot(
            location = freshFix,
            address = if (freshFix != null) locationState.currentAddress else null,
            captureTimeMillis = freshFix?.timestampMillis ?: previewEpochMs
        )
    }
    val content = remember(watermarkConfig, snapshot) {
        WatermarkFormatter.buildContent(watermarkConfig, snapshot)
    }

    Box(modifier = modifier) {
        val alignment = when (watermarkConfig.position) {
            WatermarkPosition.TopLeft -> Alignment.TopStart
            WatermarkPosition.TopRight -> Alignment.TopEnd
            WatermarkPosition.BottomLeft -> Alignment.BottomStart
            WatermarkPosition.BottomRight -> Alignment.BottomEnd
        }
        WatermarkPreviewOverlay(
            config = watermarkConfig,
            content = content,
            modifier = Modifier.align(alignment)
        )
    }
}

@Composable
private fun CameraBottomDock(
    hardwareStateFlow: StateFlow<CameraHardwareState>,
    uiState: CameraUiState,
    hasCameraPermission: Boolean,
    onSelectZoom: (Float) -> Unit,
    onThumbnailClick: () -> Unit,
    onShareLatestPhoto: () -> Unit,
    onShutterClick: () -> Unit,
    onSwitchLens: () -> Unit
) {
    val hardwareState by hardwareStateFlow.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(GpsCameraDimens.SpaceLg)
    ) {
        if (hasCameraPermission && hardwareState.isBound) {
            ZoomPresetPill(
                presets = hardwareState.zoomPresets,
                selectedZoom = hardwareState.currentZoomRatio,
                onSelectZoom = onSelectZoom
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = GpsCameraDimens.SpaceSm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LatestPhotoThumbnail(
                thumbnail = uiState.latestThumbnail,
                hasPhotoUri = uiState.latestPhotoUri != null,
                onClick = onThumbnailClick,
                onLongClick = onShareLatestPhoto
            )

            ShutterButton(
                onClick = onShutterClick,
                enabled = hasCameraPermission && hardwareState.isBound && !uiState.isCapturing
            )

            TranslucentIconButton(
                iconRes = R.drawable.ic_cameraswitch,
                contentDescription = "Switch to ${uiState.cameraLens.toggled().label} camera",
                enabled = hasCameraPermission,
                onClick = onSwitchLens
            )
        }
    }
}

@Composable
private fun CameraHardwareErrorLayer(
    hardwareStateFlow: StateFlow<CameraHardwareState>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hardwareState by hardwareStateFlow.collectAsStateWithLifecycle()
    val error = hardwareState.errorMessage ?: return
    CameraErrorCard(
        message = error,
        onRetry = onRetry,
        modifier = modifier
    )
}

@Composable
private fun GpsWarningBadge(
    quality: GpsSignalQuality,
    allowCaptureWithoutGps: Boolean,
    modifier: Modifier = Modifier
) {
    val message = when (quality) {
        GpsSignalQuality.Disabled ->
            if (allowCaptureWithoutGps) "GPS off — photos save without coordinates"
            else "GPS off — enable GPS to capture"
        GpsSignalQuality.NoPermission ->
            if (allowCaptureWithoutGps) "Location denied — photos save without coordinates"
            else "Location denied — grant permission to capture"
        GpsSignalQuality.Stale ->
            if (allowCaptureWithoutGps) "Stale GPS discarded — waiting for fresh fix"
            else "Stale GPS — waiting for fresh fix before capture"
        GpsSignalQuality.Timeout ->
            if (allowCaptureWithoutGps) "GPS timed out — retrying in foreground"
            else "GPS timed out — waiting for fresh fix"
        else ->
            if (allowCaptureWithoutGps) "Searching GPS — photos save without coordinates until locked"
            else "Searching GPS — shutter waits for fresh fix"
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(GpsCameraDimens.CornerPill),
        color = GpsCameraColors.OverlayScrim,
        border = BorderStroke(
            GpsCameraDimens.BorderHairline,
            GpsCameraColors.GpsFair.copy(alpha = 0.55f)
        )
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.labelSmall,
            color = GpsCameraColors.GpsFair,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun CameraPreviewSurface(
    cameraEngine: CameraEngine,
    cameraLens: CameraLens,
    photoQuality: PhotoQuality,
    flashMode: FlashMode,
    retryNonce: Int,
    onZoomChanged: (Float) -> Unit,
    onFocusTapped: (Offset) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hardwareState by cameraEngine.hardwareState.collectAsStateWithLifecycle()
    val latestIsBound by rememberUpdatedState(hardwareState.isBound)
    val latestZoom by rememberUpdatedState(hardwareState.currentZoomRatio)
    val latestMinZoom by rememberUpdatedState(hardwareState.minZoomRatio)
    val latestMaxZoom by rememberUpdatedState(hardwareState.maxZoomRatio)

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    LaunchedEffect(previewView, lifecycleOwner, cameraLens, photoQuality, retryNonce) {
        cameraEngine.bind(
            context = context,
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            requestedLens = cameraLens,
            photoQuality = photoQuality,
            flashMode = flashMode
        )
    }

    DisposableEffect(lifecycleOwner, cameraEngine) {
        val orientationListener = object : OrientationEventListener(context.applicationContext) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation != ORIENTATION_UNKNOWN) {
                    cameraEngine.setTargetRotation(
                        CameraMath.orientationDegreesToSurfaceRotation(orientation)
                    )
                }
            }
        }
        if (orientationListener.canDetectOrientation()) {
            orientationListener.enable()
        }
        onDispose {
            orientationListener.disable()
            cameraEngine.unbind()
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(previewView) {
                    detectTapGestures { offset ->
                        if (latestIsBound) {
                            cameraEngine.focusAt(previewView, offset.x, offset.y)
                            onFocusTapped(offset)
                        }
                    }
                }
                .pointerInput(previewView) {
                    detectTransformGestures { _, _, zoomChange, _ ->
                        if (latestIsBound && zoomChange != 1f) {
                            val nextZoom = CameraMath.clampZoom(
                                requested = latestZoom * zoomChange,
                                minZoom = latestMinZoom,
                                maxZoom = latestMaxZoom
                            )
                            onZoomChanged(nextZoom)
                        }
                    }
                }
        )
    }
}

@Composable
private fun FocusReticle(offset: Offset) {
    val sizePx = with(LocalDensity.current) { 56.dp.toPx() }
    val half = (sizePx / 2f).roundToInt()
    Box(
        modifier = Modifier
            .offset { IntOffset(offset.x.roundToInt() - half, offset.y.roundToInt() - half) }
            .size(56.dp)
            .border(width = 1.5.dp, color = GpsCameraColors.Primary, shape = CircleShape)
    )
}

@Composable
private fun CameraPermissionPrompt(
    permanentlyDenied: Boolean,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(GpsCameraDimens.CornerCard),
            color = GpsCameraColors.Surface,
            border = BorderStroke(GpsCameraDimens.BorderHairline, GpsCameraColors.BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(GpsCameraDimens.SpaceXl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(GpsCameraDimens.SpaceMd)
            ) {
                Text(
                    text = "Camera Permission Needed",
                    style = MaterialTheme.typography.titleMedium,
                    color = GpsCameraColors.TextPrimary
                )
                Text(
                    text = "GPS Camera uses your device camera only while the viewfinder is active. No photos or data leave your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = GpsCameraColors.TextSecondary
                )
                if (permanentlyDenied) {
                    OutlinedButton(onClick = onOpenAppSettings) {
                        Text("Open App Settings")
                    }
                } else {
                    Button(onClick = onRequestPermission) {
                        Text("Allow Camera")
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraErrorCard(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(GpsCameraDimens.CornerCard),
        color = GpsCameraColors.SurfaceElevated,
        border = BorderStroke(GpsCameraDimens.BorderHairline, GpsCameraColors.Error.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(GpsCameraDimens.SpaceLg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(GpsCameraDimens.SpaceSm)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = GpsCameraColors.TextPrimary
            )
            OutlinedButton(onClick = onRetry) {
                Text("Retry Camera")
            }
        }
    }
}

private fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

private fun shouldShowRationale(context: Context, permission: String): Boolean {
    val activity = context as? Activity ?: return true
    return ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
}

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}

private fun openLocationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}

@Preview(showBackground = true, backgroundColor = 0xFF090A0D, widthDp = 360, heightDp = 780)
@Composable
private fun CameraScreenPreview() {
    val previewConfig = WatermarkConfig(showAltitude = true)
    val previewSnapshot = ValidatedLocationSnapshot(
        location = LocationData(
            latitude = 20.0110,
            longitude = 73.7900,
            horizontalAccuracyMeters = 4.0f,
            altitudeMeters = 584.0,
            verticalAccuracyMeters = null,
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
    val previewContent = WatermarkFormatter.buildContent(previewConfig, previewSnapshot)

    GpsCameraTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(GpsCameraColors.Background)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(GpsCameraColors.Surface)
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = GpsCameraDimens.SpaceLg, vertical = GpsCameraDimens.SpaceLg),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GpsStatusPill(
                        quality = GpsSignalQuality.Excellent,
                        accuracyMeters = 4
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(GpsCameraDimens.SpaceSm)) {
                        TranslucentIconButton(
                            iconRes = R.drawable.ic_flash_auto,
                            contentDescription = "Flash: Auto",
                            onClick = {}
                        )
                        TranslucentIconButton(
                            iconRes = R.drawable.ic_settings,
                            contentDescription = "Open settings",
                            onClick = {}
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(GpsCameraDimens.SpaceMd)
                ) {
                    WatermarkPreviewOverlay(
                        config = previewConfig,
                        content = previewContent
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(GpsCameraDimens.SpaceLg)
                    ) {
                        ZoomPresetPill(
                            presets = listOf(0.6f, 1.0f, 2.0f),
                            selectedZoom = 1.0f,
                            onSelectZoom = {}
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = GpsCameraDimens.SpaceSm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LatestPhotoThumbnail(
                                thumbnail = null,
                                hasPhotoUri = false,
                                onClick = {},
                                onLongClick = {}
                            )
                            ShutterButton(onClick = {}, enabled = true)
                            TranslucentIconButton(
                                iconRes = R.drawable.ic_cameraswitch,
                                contentDescription = "Switch camera",
                                onClick = {}
                            )
                        }
                    }
                }
            }
        }
    }
}
