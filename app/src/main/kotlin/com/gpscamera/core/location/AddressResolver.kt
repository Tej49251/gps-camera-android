package com.gpscamera.core.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * Optional, non-blocking wrapper around Android's native [Geocoder].
 * Returns null gracefully when offline, unavailable, or exceeding [timeoutMs],
 * and caches the latest quantized ~220 m cell to avoid repeated lookups.
 */
object AddressResolver {
    private const val GRID_SCALE = 500.0 // 1 / 500 deg ≈ 220m

    @Volatile
    private var cachedGridKey: Long? = null

    @Volatile
    private var cachedAddress: ResolvedAddress? = null

    fun clearCache() {
        cachedGridKey = null
        cachedAddress = null
    }

    suspend fun resolveNonBlocking(
        context: Context,
        latitude: Double,
        longitude: Double,
        timeoutMs: Long = 800L
    ): ResolvedAddress? {
        val gridKey = gridKeyFor(latitude, longitude)
        if (cachedGridKey == gridKey && cachedAddress != null) {
            return cachedAddress
        }
        if (!Geocoder.isPresent()) return null

        val result = withTimeoutOrNull(timeoutMs) {
            withContext(Dispatchers.IO) {
                fetchAddress(context.applicationContext, latitude, longitude)
            }
        }
        if (result != null) {
            cachedGridKey = gridKey
            cachedAddress = result
        }
        return result
    }

    private suspend fun fetchAddress(
        context: Context,
        latitude: Double,
        longitude: Double
    ): ResolvedAddress? {
        val geocoder = Geocoder(context, Locale.getDefault())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return suspendCancellableCoroutine { continuation ->
                try {
                    geocoder.getFromLocation(
                        latitude,
                        longitude,
                        1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (continuation.isActive) {
                                    continuation.resume(addresses.firstOrNull()?.toResolvedAddress())
                                }
                            }

                            override fun onError(errorMessage: String?) {
                                if (continuation.isActive) {
                                    continuation.resume(null)
                                }
                            }
                        }
                    )
                } catch (_: Throwable) {
                    if (continuation.isActive) continuation.resume(null)
                }
            }
        }

        @Suppress("DEPRECATION")
        return runCatching {
            geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()?.toResolvedAddress()
        }.getOrNull()
    }

    internal fun buildResolvedAddress(
        locality: String?,
        subAdminArea: String?,
        adminArea: String?,
        countryName: String?,
        featureName: String? = null
    ): ResolvedAddress? {
        val city = listOf(locality, subAdminArea, featureName)
            .firstOrNull { !it.isNullOrBlank() }
            ?.trim()
        val region = adminArea?.trim()?.takeIf { it.isNotEmpty() && !it.equals(city, ignoreCase = true) }
        val country = countryName?.trim()?.takeIf { it.isNotEmpty() }

        val headingParts = listOfNotNull(city, region ?: country).distinct()
        val travelParts = listOfNotNull(city ?: region, country).distinct()
        val displayHeading = headingParts.joinToString(", ")
        val travelTitle = travelParts.joinToString(", ")

        if (displayHeading.isEmpty() && travelTitle.isEmpty()) return null
        return ResolvedAddress(
            city = city,
            region = region,
            country = country,
            displayHeading = displayHeading.ifEmpty { travelTitle },
            travelTitle = travelTitle.ifEmpty { displayHeading }
        )
    }

    internal fun gridKeyFor(latitude: Double, longitude: Double): Long {
        val latBucket = (latitude * GRID_SCALE).roundToInt().toLong()
        val lonBucket = (longitude * GRID_SCALE).roundToInt().toLong()
        return (latBucket shl 32) xor (lonBucket and 0xFFFFFFFFL)
    }

    private fun Address.toResolvedAddress(): ResolvedAddress? =
        buildResolvedAddress(
            locality = locality,
            subAdminArea = subAdminArea,
            adminArea = adminArea,
            countryName = countryName,
            featureName = featureName
        )
}
