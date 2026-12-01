package com.gpscamera.core.location

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.gpscamera.core.common.GpsSignalQuality
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class LocationEngine {
    private val _state = MutableStateFlow(LocationEngineState())
    val state: StateFlow<LocationEngineState> = _state.asStateFlow()

    private var engineScope: CoroutineScope? = null
    private var expiryJob: Job? = null
    private var addressJob: Job? = null

    private var appContext: Context? = null
    private var locationManager: LocationManager? = null
    private var gpsListener: LocationListener? = null
    private var fallbackListener: LocationListener? = null
    private var providerReceiver: BroadcastReceiver? = null
    private var isStarted: Boolean = false
    private var lastPreferHighAccuracy: Boolean = true
    private var lastEnableAddressLookup: Boolean = true

    fun start(
        context: Context,
        preferHighAccuracy: Boolean,
        enableAddressLookup: Boolean = lastEnableAddressLookup
    ) {
        val ctx = context.applicationContext
        appContext = ctx
        lastPreferHighAccuracy = preferHighAccuracy
        lastEnableAddressLookup = enableAddressLookup
        val manager = locationManager ?: (ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager)?.also {
            locationManager = it
        }

        stopUpdatesOnly()

        val permissionLevel = checkPermissionLevel(ctx)
        if (manager == null || permissionLevel == LocationPermissionLevel.None) {
            _state.value = LocationEngineState(
                permissionLevel = permissionLevel,
                isLocationEnabled = false,
                isGpsProviderEnabled = false,
                signalQuality = GpsSignalQuality.NoPermission,
                currentFix = null,
                currentAddress = null,
                isStale = false,
                timedOut = false
            )
            return
        }

        isStarted = true
        registerProviderReceiver(ctx)

        val locationEnabled = LocationManagerCompat.isLocationEnabled(manager)
        val gpsEnabled = isProviderEnabledSafe(manager, LocationManager.GPS_PROVIDER)

        if (!locationEnabled) {
            _state.value = LocationEngineState(
                permissionLevel = permissionLevel,
                isLocationEnabled = false,
                isGpsProviderEnabled = false,
                signalQuality = GpsSignalQuality.Disabled,
                currentFix = null,
                currentAddress = null,
                isStale = false,
                timedOut = false
            )
            return
        }

        _state.update { current ->
            val keepFresh = current.freshFix
            current.copy(
                permissionLevel = permissionLevel,
                isLocationEnabled = true,
                isGpsProviderEnabled = gpsEnabled,
                signalQuality = if (keepFresh != null) {
                    LocationEvaluator.classifyAccuracy(keepFresh.horizontalAccuracyMeters)
                } else {
                    GpsSignalQuality.Acquiring
                },
                currentFix = keepFresh,
                currentAddress = if (enableAddressLookup && keepFresh != null) current.currentAddress else null,
                isStale = false,
                timedOut = false
            )
        }

        if (permissionLevel == LocationPermissionLevel.Fine && gpsEnabled) {
            val listener = createListener(isApproximateOnly = false)
            gpsListener = listener
            requestProviderUpdates(
                manager = manager,
                provider = LocationManager.GPS_PROVIDER,
                minTimeMs = 2_000L,
                minDistanceM = 1f,
                listener = listener
            )
            tryAcceptLastKnown(manager, LocationManager.GPS_PROVIDER, isApproximateOnly = false)

            if (!preferHighAccuracy || _state.value.freshFix == null) {
                attachFallbackProvider(manager, isApproximateOnly = false)
            }
        } else {
            val coarseMode = permissionLevel == LocationPermissionLevel.CoarseOnly
            attachFallbackProvider(manager, isApproximateOnly = coarseMode)
            if (!gpsEnabled && permissionLevel == LocationPermissionLevel.Fine && fallbackListener == null) {
                _state.update {
                    it.copy(
                        signalQuality = GpsSignalQuality.Disabled,
                        currentFix = null,
                        currentAddress = null,
                        isStale = false,
                        timedOut = false
                    )
                }
            }
        }
    }

    /**
     * Returns a single validated [ValidatedLocationSnapshot] for photo capture.
     * Uses an existing fresh & accurate fix immediately, or waits briefly (up to [timeoutMs])
     * for a current fix without blocking camera preview or inventing missing data.
     */
    suspend fun captureValidatedSnapshot(
        context: Context,
        captureTimeMillis: Long,
        enableAddressLookup: Boolean,
        timeoutMs: Long = 1_500L
    ): ValidatedLocationSnapshot {
        val ctx = context.applicationContext
        val nowNs = SystemClock.elapsedRealtimeNanos()
        val currentState = _state.value
        val existingFresh = currentState.freshFix?.takeIf {
            LocationEvaluator.isFreshFix(it.elapsedRealtimeNanos, nowNs) &&
                LocationEvaluator.isAccurateEnoughForCapture(it)
        }

        if (existingFresh != null) {
            val address = resolveAddressIfEnabled(ctx, existingFresh, currentState.currentAddress, enableAddressLookup)
            return ValidatedLocationSnapshot(
                location = existingFresh,
                address = address,
                captureTimeMillis = captureTimeMillis,
                timedOut = false
            )
        }

        val permissionLevel = checkPermissionLevel(ctx)
        val manager = locationManager ?: (ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager)?.also {
            locationManager = it
        }
        if (manager == null ||
            permissionLevel == LocationPermissionLevel.None ||
            !LocationManagerCompat.isLocationEnabled(manager)
        ) {
            return ValidatedLocationSnapshot(
                location = null,
                address = null,
                captureTimeMillis = captureTimeMillis,
                timedOut = false
            )
        }

        val provider = selectCaptureProvider(manager, permissionLevel)
            ?: return ValidatedLocationSnapshot(
                location = null,
                address = null,
                captureTimeMillis = captureTimeMillis,
                timedOut = false
            )

        val acquiredFix = withTimeoutOrNull(timeoutMs) {
            requestSingleCurrentLocation(ctx, manager, provider, permissionLevel == LocationPermissionLevel.CoarseOnly)
                ?: _state.first { state ->
                    val fix = state.freshFix
                    fix != null && LocationEvaluator.isAccurateEnoughForCapture(fix)
                }.freshFix
        }

        if (acquiredFix != null && LocationEvaluator.isAccurateEnoughForCapture(acquiredFix)) {
            val address = resolveAddressIfEnabled(ctx, acquiredFix, _state.value.currentAddress, enableAddressLookup)
            return ValidatedLocationSnapshot(
                location = acquiredFix,
                address = address,
                captureTimeMillis = captureTimeMillis,
                timedOut = false
            )
        }

        _state.update { state ->
            state.copy(
                timedOut = true,
                signalQuality = if (state.isStale) GpsSignalQuality.Stale else GpsSignalQuality.Timeout
            )
        }
        return ValidatedLocationSnapshot(
            location = null,
            address = null,
            captureTimeMillis = captureTimeMillis,
            timedOut = true
        )
    }

    fun stop() {
        isStarted = false
        stopUpdatesOnly()
        unregisterProviderReceiver()
    }

    fun release() {
        stop()
        engineScope?.cancel()
        engineScope = null
        appContext = null
        locationManager = null
    }

    private suspend fun resolveAddressIfEnabled(
        context: Context,
        location: LocationData,
        existingAddress: ResolvedAddress?,
        enableAddressLookup: Boolean
    ): ResolvedAddress? {
        if (!enableAddressLookup) return null
        if (existingAddress != null) return existingAddress
        return AddressResolver.resolveNonBlocking(
            context = context,
            latitude = location.latitude,
            longitude = location.longitude,
            timeoutMs = 500L
        )
    }

    private suspend fun requestSingleCurrentLocation(
        context: Context,
        manager: LocationManager,
        provider: String,
        isApproximateOnly: Boolean
    ): LocationData? = suspendCancellableCoroutine { continuation ->
        val cancellationSignal = CancellationSignal()
        continuation.invokeOnCancellation { cancellationSignal.cancel() }
        try {
            LocationManagerCompat.getCurrentLocation(
                manager,
                provider,
                cancellationSignal,
                ContextCompat.getMainExecutor(context)
            ) { location ->
                if (location != null) {
                    handleIncomingLocation(location, isApproximateOnly)
                    val fresh = _state.value.freshFix
                    if (continuation.isActive) continuation.resume(fresh)
                } else {
                    if (continuation.isActive) continuation.resume(null)
                }
            }
        } catch (_: SecurityException) {
            if (continuation.isActive) continuation.resume(null)
        } catch (_: IllegalArgumentException) {
            if (continuation.isActive) continuation.resume(null)
        }
    }

    private fun selectCaptureProvider(
        manager: LocationManager,
        permissionLevel: LocationPermissionLevel
    ): String? {
        if (permissionLevel == LocationPermissionLevel.Fine &&
            isProviderEnabledSafe(manager, LocationManager.GPS_PROVIDER)
        ) {
            return LocationManager.GPS_PROVIDER
        }
        if (isProviderEnabledSafe(manager, LocationManager.NETWORK_PROVIDER)) {
            return LocationManager.NETWORK_PROVIDER
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            isProviderEnabledSafe(manager, LocationManager.FUSED_PROVIDER)
        ) {
            return LocationManager.FUSED_PROVIDER
        }
        return null
    }

    private fun attachFallbackProvider(manager: LocationManager, isApproximateOnly: Boolean) {
        val candidateProviders = buildList {
            if (isProviderEnabledSafe(manager, LocationManager.NETWORK_PROVIDER)) {
                add(LocationManager.NETWORK_PROVIDER)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                isProviderEnabledSafe(manager, LocationManager.FUSED_PROVIDER)
            ) {
                add(LocationManager.FUSED_PROVIDER)
            }
        }
        val provider = candidateProviders.firstOrNull() ?: return
        val listener = createListener(isApproximateOnly = isApproximateOnly)
        if (requestProviderUpdates(manager, provider, 5_000L, 5f, listener)) {
            fallbackListener = listener
            tryAcceptLastKnown(manager, provider, isApproximateOnly = isApproximateOnly)
        }
    }

    private fun tryAcceptLastKnown(
        manager: LocationManager,
        provider: String,
        isApproximateOnly: Boolean
    ) {
        val last = try {
            manager.getLastKnownLocation(provider)
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } ?: return

        handleIncomingLocation(last, isApproximateOnly)
    }

    private fun requestProviderUpdates(
        manager: LocationManager,
        provider: String,
        minTimeMs: Long,
        minDistanceM: Float,
        listener: LocationListener
    ): Boolean {
        return try {
            manager.requestLocationUpdates(
                provider,
                minTimeMs,
                minDistanceM,
                listener,
                Looper.getMainLooper()
            )
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun createListener(isApproximateOnly: Boolean): LocationListener =
        object : LocationListener {
            override fun onLocationChanged(location: Location) {
                handleIncomingLocation(location, isApproximateOnly)
            }

            @Deprecated("Deprecated in Android Q")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
                // Handled via provider enabled/disabled callbacks and freshness timer.
            }

            override fun onProviderEnabled(provider: String) {
                val ctx = appContext
                if (isStarted && ctx != null) {
                    start(ctx, lastPreferHighAccuracy, lastEnableAddressLookup)
                }
            }

            override fun onProviderDisabled(provider: String) {
                val ctx = appContext
                if (isStarted && ctx != null) {
                    start(ctx, lastPreferHighAccuracy, lastEnableAddressLookup)
                }
            }
        }

    private fun handleIncomingLocation(location: Location, isApproximateOnly: Boolean) {
        val nowNs = SystemClock.elapsedRealtimeNanos()
        val candidate = location.toLocationData(isApproximateOnly)
        val current = _state.value.freshFix

        if (!LocationEvaluator.isBetterLocation(candidate, current, nowNs)) {
            return
        }

        if (candidate.provider == LocationManager.GPS_PROVIDER &&
            (candidate.horizontalAccuracyMeters ?: Float.MAX_VALUE) <= 25f
        ) {
            fallbackListener?.let { listener ->
                runCatching { locationManager?.removeUpdates(listener) }
                fallbackListener = null
            }
        }

        val quality = LocationEvaluator.classifyAccuracy(candidate.horizontalAccuracyMeters)
        _state.update {
            it.copy(
                currentFix = candidate,
                isStale = false,
                timedOut = false,
                signalQuality = quality
            )
        }
        scheduleStalenessExpiry(candidate.elapsedRealtimeNanos, nowNs)
        scheduleAddressLookup(candidate)
    }

    private fun scheduleAddressLookup(location: LocationData) {
        if (!lastEnableAddressLookup) {
            if (_state.value.currentAddress != null) {
                _state.update { it.copy(currentAddress = null) }
            }
            return
        }
        val ctx = appContext ?: return
        val scope = ensureEngineScope()
        addressJob?.cancel()
        addressJob = scope.launch {
            val resolved = AddressResolver.resolveNonBlocking(
                context = ctx,
                latitude = location.latitude,
                longitude = location.longitude
            )
            _state.update { state ->
                if (state.freshFix?.elapsedRealtimeNanos == location.elapsedRealtimeNanos) {
                    state.copy(currentAddress = resolved)
                } else {
                    state
                }
            }
        }
    }

    private fun scheduleStalenessExpiry(fixElapsedNanos: Long, nowElapsedNanos: Long) {
        expiryJob?.cancel()
        val scope = ensureEngineScope()
        val remainingMs = LocationEvaluator.remainingFreshMillis(fixElapsedNanos, nowElapsedNanos)
        expiryJob = scope.launch {
            delay(remainingMs)
            _state.update { state ->
                if (state.currentFix?.elapsedRealtimeNanos == fixElapsedNanos) {
                    state.copy(
                        isStale = true,
                        signalQuality = GpsSignalQuality.Stale
                    )
                } else {
                    state
                }
            }
        }
    }

    private fun ensureEngineScope(): CoroutineScope =
        engineScope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also {
            engineScope = it
        }

    private fun stopUpdatesOnly() {
        expiryJob?.cancel()
        expiryJob = null
        addressJob?.cancel()
        addressJob = null
        val manager = locationManager ?: return
        gpsListener?.let { listener -> runCatching { manager.removeUpdates(listener) } }
        fallbackListener?.let { listener -> runCatching { manager.removeUpdates(listener) } }
        gpsListener = null
        fallbackListener = null
    }

    private fun registerProviderReceiver(context: Context) {
        if (providerReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val activeCtx = appContext
                if (isStarted && activeCtx != null) {
                    start(activeCtx, lastPreferHighAccuracy, lastEnableAddressLookup)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(LocationManager.MODE_CHANGED_ACTION)
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        providerReceiver = receiver
    }

    private fun unregisterProviderReceiver() {
        val ctx = appContext ?: return
        providerReceiver?.let { receiver ->
            runCatching { ctx.unregisterReceiver(receiver) }
        }
        providerReceiver = null
    }

    private fun isProviderEnabledSafe(manager: LocationManager, provider: String): Boolean =
        runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)

    companion object {
        fun checkPermissionLevel(context: Context): LocationPermissionLevel {
            val fineGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (fineGranted) return LocationPermissionLevel.Fine

            val coarseGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            return if (coarseGranted) {
                LocationPermissionLevel.CoarseOnly
            } else {
                LocationPermissionLevel.None
            }
        }
    }
}

private fun Location.toLocationData(isApproximateOnly: Boolean): LocationData {
    val mock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        isMock
    } else {
        @Suppress("DEPRECATION")
        isFromMockProvider
    }
    return LocationData(
        latitude = latitude,
        longitude = longitude,
        horizontalAccuracyMeters = if (hasAccuracy()) accuracy else null,
        altitudeMeters = if (hasAltitude()) altitude else null,
        verticalAccuracyMeters = if (hasVerticalAccuracy()) verticalAccuracyMeters else null,
        bearingDegrees = if (hasBearing()) bearing else null,
        speedMetersPerSecond = if (hasSpeed()) speed else null,
        timestampMillis = time,
        elapsedRealtimeNanos = elapsedRealtimeNanos,
        provider = provider,
        isApproximateOnly = isApproximateOnly,
        isMock = mock
    )
}
