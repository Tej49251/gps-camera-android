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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LocationEngine {
    private val _state = MutableStateFlow(LocationEngineState())
    val state: StateFlow<LocationEngineState> = _state.asStateFlow()

    private var engineScope: CoroutineScope? = null
    private var expiryJob: Job? = null

    private var appContext: Context? = null
    private var locationManager: LocationManager? = null
    private var gpsListener: LocationListener? = null
    private var fallbackListener: LocationListener? = null
    private var providerReceiver: BroadcastReceiver? = null
    private var isStarted: Boolean = false
    private var lastPreferHighAccuracy: Boolean = true

    fun start(context: Context, preferHighAccuracy: Boolean) {
        val ctx = context.applicationContext
        appContext = ctx
        lastPreferHighAccuracy = preferHighAccuracy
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
                isStale = false
            )
            return
        }

        isStarted = true
        registerProviderReceiver(ctx)

        val locationEnabled = LocationManagerCompat.isLocationEnabled(manager)
        val gpsEnabled = runCatching {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }.getOrDefault(false)

        if (!locationEnabled) {
            _state.value = LocationEngineState(
                permissionLevel = permissionLevel,
                isLocationEnabled = false,
                isGpsProviderEnabled = false,
                signalQuality = GpsSignalQuality.Disabled,
                currentFix = null,
                isStale = false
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
                isStale = false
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
            // Coarse-only permission or GPS provider disabled while network location is on.
            val coarseMode = permissionLevel == LocationPermissionLevel.CoarseOnly
            attachFallbackProvider(manager, isApproximateOnly = coarseMode)
            if (!gpsEnabled && permissionLevel == LocationPermissionLevel.Fine) {
                // Keep state clear when GPS hardware is off but location mode may only have network.
                val hasFallback = fallbackListener != null
                if (!hasFallback) {
                    _state.update {
                        it.copy(
                            signalQuality = GpsSignalQuality.Disabled,
                            currentFix = null,
                            isStale = false
                        )
                    }
                }
            }
        }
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
                    start(ctx, lastPreferHighAccuracy)
                }
            }

            override fun onProviderDisabled(provider: String) {
                val ctx = appContext
                if (isStarted && ctx != null) {
                    start(ctx, lastPreferHighAccuracy)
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

        // Stop fallback network listener once a high-accuracy GPS fix is active.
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
                signalQuality = quality
            )
        }
        scheduleStalenessExpiry(candidate.elapsedRealtimeNanos, nowNs)
    }

    private fun scheduleStalenessExpiry(fixElapsedNanos: Long, nowElapsedNanos: Long) {
        expiryJob?.cancel()
        val scope = engineScope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also {
            engineScope = it
        }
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

    private fun stopUpdatesOnly() {
        expiryJob?.cancel()
        expiryJob = null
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
                    start(activeCtx, lastPreferHighAccuracy)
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
