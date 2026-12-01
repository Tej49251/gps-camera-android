package com.gpscamera.core.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.gpscamera.core.common.CameraLens
import com.gpscamera.core.common.FlashMode
import com.gpscamera.core.common.PhotoQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class CameraHardwareState(
    val isBound: Boolean = false,
    val activeLens: CameraLens = CameraLens.Rear,
    val hasFlashUnit: Boolean = true,
    val minZoomRatio: Float = 1.0f,
    val maxZoomRatio: Float = 1.0f,
    val currentZoomRatio: Float = 1.0f,
    val zoomPresets: List<Float> = listOf(1.0f),
    val errorMessage: String? = null
)

sealed interface CaptureOutcome {
    data class TempFileReady(val file: File, val thumbnail: ImageBitmap?) : CaptureOutcome
    data class Error(val message: String) : CaptureOutcome
}

class CameraEngine {
    private val _hardwareState = MutableStateFlow(CameraHardwareState())
    val hardwareState: StateFlow<CameraHardwareState> = _hardwareState.asStateFlow()

    private val captureExecutor = Dispatchers.IO.asExecutor()

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var observedZoomState: androidx.lifecycle.LiveData<androidx.camera.core.ZoomState>? = null
    private var zoomObserver: Observer<androidx.camera.core.ZoomState>? = null
    private var observedCameraState: androidx.lifecycle.LiveData<androidx.camera.core.CameraState>? = null
    private var cameraStateObserver: Observer<androidx.camera.core.CameraState>? = null

    suspend fun bind(
        context: Context,
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        requestedLens: CameraLens,
        photoQuality: PhotoQuality,
        flashMode: FlashMode
    ) {
        clearObservers()

        val provider = try {
            cameraProvider ?: awaitCameraProvider(context.applicationContext).also {
                cameraProvider = it
            }
        } catch (t: Throwable) {
            _hardwareState.update {
                it.copy(isBound = false, errorMessage = "Unable to initialize camera service.")
            }
            return
        }

        val resolvedLens = resolveAvailableLens(provider, requestedLens)
        if (resolvedLens == null) {
            provider.unbindAll()
            _hardwareState.update {
                it.copy(isBound = false, errorMessage = "No camera hardware available on this device.")
            }
            return
        }

        val selector = resolvedLens.toCameraSelector()
        val resolutionSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
            .build()

        val preview = Preview.Builder()
            .setResolutionSelector(resolutionSelector)
            .build()
            .apply {
                surfaceProvider = previewView.surfaceProvider
            }

        val qualitySpec = CameraMath.mapPhotoQuality(photoQuality)
        val captureUseCase = ImageCapture.Builder()
            .setCaptureMode(qualitySpec.captureMode)
            .setJpegQuality(qualitySpec.jpegQuality)
            .setFlashMode(CameraMath.mapFlashMode(flashMode))
            .setResolutionSelector(resolutionSelector)
            .apply {
                previewView.display?.rotation?.let { setTargetRotation(it) }
            }
            .build()

        try {
            provider.unbindAll()
            val boundCamera = provider.bindToLifecycle(
                lifecycleOwner,
                selector,
                preview,
                captureUseCase
            )
            camera = boundCamera
            imageCapture = captureUseCase

            val hasFlash = boundCamera.cameraInfo.hasFlashUnit()
            val initialZoom = boundCamera.cameraInfo.zoomState.value
            val minZoom = initialZoom?.minZoomRatio ?: 1.0f
            val maxZoom = initialZoom?.maxZoomRatio ?: 1.0f
            val zoomRatio = initialZoom?.zoomRatio ?: 1.0f

            _hardwareState.value = CameraHardwareState(
                isBound = true,
                activeLens = resolvedLens,
                hasFlashUnit = hasFlash,
                minZoomRatio = minZoom,
                maxZoomRatio = maxZoom,
                currentZoomRatio = zoomRatio,
                zoomPresets = CameraMath.buildZoomPresets(minZoom, maxZoom),
                errorMessage = null
            )

            attachObservers(lifecycleOwner, boundCamera)
        } catch (t: Throwable) {
            camera = null
            imageCapture = null
            _hardwareState.update {
                it.copy(isBound = false, errorMessage = "Camera preview could not be started.")
            }
        }
    }

    fun setFlashMode(flashMode: FlashMode) {
        imageCapture?.flashMode = CameraMath.mapFlashMode(flashMode)
    }

    fun setTargetRotation(rotation: Int) {
        imageCapture?.targetRotation = rotation
    }

    fun setZoomRatio(requestedZoom: Float) {
        val state = _hardwareState.value
        val clamped = CameraMath.clampZoom(requestedZoom, state.minZoomRatio, state.maxZoomRatio)
        camera?.cameraControl?.setZoomRatio(clamped)
    }

    fun focusAt(previewView: PreviewView, x: Float, y: Float) {
        val boundCamera = camera ?: return
        val factory = previewView.meteringPointFactory
        val point = factory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
        )
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        boundCamera.cameraControl.startFocusAndMetering(action)
    }

    suspend fun captureToTempFile(context: Context): CaptureOutcome {
        val captureUseCase = imageCapture
            ?: return CaptureOutcome.Error("Camera is not ready yet.")

        val tempFile = File.createTempFile("gpscam_cap_", ".jpg", context.cacheDir)
        return try {
            val saved = saveToFile(captureUseCase, tempFile)
            if (!saved) {
                runCatching { tempFile.delete() }
                CaptureOutcome.Error("Photo capture failed.")
            } else {
                val thumbnail = withContext(Dispatchers.IO) {
                    decodeSampledThumbnail(tempFile, targetPx = 128)
                }
                CaptureOutcome.TempFileReady(file = tempFile, thumbnail = thumbnail)
            }
        } catch (e: ImageCaptureException) {
            runCatching { tempFile.delete() }
            CaptureOutcome.Error("Capture error: ${e.message ?: "Unknown failure"}")
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            CaptureOutcome.Error("Capture failed unexpectedly.")
        }
    }

    fun unbind() {
        clearObservers()
        cameraProvider?.unbindAll()
        camera = null
        imageCapture = null
        _hardwareState.update { it.copy(isBound = false) }
    }

    fun release() {
        unbind()
    }

    private suspend fun awaitCameraProvider(context: Context): ProcessCameraProvider =
        suspendCancellableCoroutine { continuation ->
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener(
                {
                    try {
                        if (continuation.isActive) {
                            continuation.resume(future.get())
                        }
                    } catch (t: Throwable) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(t)
                        }
                    }
                },
                ContextCompat.getMainExecutor(context)
            )
        }

    private suspend fun saveToFile(captureUseCase: ImageCapture, file: File): Boolean =
        suspendCancellableCoroutine { continuation ->
            val outputOptions = ImageCapture.OutputFileOptions.Builder(file).build()
            captureUseCase.takePicture(
                outputOptions,
                captureExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        if (continuation.isActive) continuation.resume(true)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        if (continuation.isActive) {
                            continuation.resume(false)
                        }
                    }
                }
            )
        }

    private fun decodeSampledThumbnail(file: File, targetPx: Int): ImageBitmap? {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOptions)
        val sampleSize = CameraMath.calculateSampleSize(
            width = boundsOptions.outWidth,
            height = boundsOptions.outHeight,
            targetPx = targetPx
        )
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val sampled = BitmapFactory.decodeFile(file.absolutePath, decodeOptions) ?: return null
        val rotationDegrees = readExifRotationDegrees(file)
        if (rotationDegrees == 0) {
            return sampled.asImageBitmap()
        }
        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        val rotated = Bitmap.createBitmap(
            sampled,
            0,
            0,
            sampled.width,
            sampled.height,
            matrix,
            true
        )
        if (rotated !== sampled) {
            sampled.recycle()
        }
        return rotated.asImageBitmap()
    }

    private fun readExifRotationDegrees(file: File): Int {
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        return when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    }

    private fun resolveAvailableLens(
        provider: ProcessCameraProvider,
        requested: CameraLens
    ): CameraLens? {
        if (provider.hasCamera(requested.toCameraSelector())) return requested
        val fallback = requested.toggled()
        return if (provider.hasCamera(fallback.toCameraSelector())) fallback else null
    }

    private fun CameraLens.toCameraSelector(): CameraSelector = when (this) {
        CameraLens.Rear -> CameraSelector.DEFAULT_BACK_CAMERA
        CameraLens.Front -> CameraSelector.DEFAULT_FRONT_CAMERA
    }

    private fun attachObservers(lifecycleOwner: LifecycleOwner, boundCamera: Camera) {
        val zoomLiveData = boundCamera.cameraInfo.zoomState
        val zoomObs = Observer<androidx.camera.core.ZoomState> { zoomState ->
            _hardwareState.update { state ->
                state.copy(
                    minZoomRatio = zoomState.minZoomRatio,
                    maxZoomRatio = zoomState.maxZoomRatio,
                    currentZoomRatio = zoomState.zoomRatio,
                    zoomPresets = CameraMath.buildZoomPresets(
                        zoomState.minZoomRatio,
                        zoomState.maxZoomRatio
                    )
                )
            }
        }
        zoomLiveData.observe(lifecycleOwner, zoomObs)
        observedZoomState = zoomLiveData
        zoomObserver = zoomObs

        val camStateLiveData = boundCamera.cameraInfo.cameraState
        val camObs = Observer<androidx.camera.core.CameraState> { camState ->
            val err = camState.error
            if (err != null) {
                _hardwareState.update {
                    it.copy(errorMessage = "Camera error (code ${err.code}). Tap retry to rebind.")
                }
            }
        }
        camStateLiveData.observe(lifecycleOwner, camObs)
        observedCameraState = camStateLiveData
        cameraStateObserver = camObs
    }

    private fun clearObservers() {
        zoomObserver?.let { observer -> observedZoomState?.removeObserver(observer) }
        cameraStateObserver?.let { observer -> observedCameraState?.removeObserver(observer) }
        observedZoomState = null
        zoomObserver = null
        observedCameraState = null
        cameraStateObserver = null
    }
}
