package com.movement.trajectory.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.movement.trajectory.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds

class LocationManagerHelper(private val context: Context) {

    private val fusedLocationClient by lazy {
        LocationServices.getFusedLocationProviderClient(context)
    }
    private val locationManager: LocationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    companion object {
        private const val TAG = "LocationManagerHelper"
        private const val GEOCODE_TIMEOUT_MS = 8_000L
        private const val GEOCODE_ATTEMPTS = 2
    }

    /** A recording owns this subscription until cancellation, including while the screen is off. */
    @SuppressLint("MissingPermission")
    fun locationUpdates(): kotlinx.coroutines.flow.Flow<Location> = kotlinx.coroutines.flow.callbackFlow {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            close(SecurityException("Precise location permission is required"))
            return@callbackFlow
        }
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (isUsableLocation(location)) trySend(Location(location))
            }
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }
        val callback = object : com.google.android.gms.location.LocationCallback() {
            override fun onLocationResult(result: com.google.android.gms.location.LocationResult) {
                result.locations.forEach { listener.onLocationChanged(it) }
            }
        }
        try {
            // Keep native providers active as a fallback on devices without working Play services.
            for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
                try {
                    locationManager.requestLocationUpdates(provider, 1_000L, 0f, listener, Looper.getMainLooper())
                } catch (e: IllegalArgumentException) {
                    Log.w(TAG, "Provider unavailable: $provider", e)
                }
            }
            try {
                val request = com.google.android.gms.location.LocationRequest.Builder(
                    Priority.PRIORITY_HIGH_ACCURACY, 1_000L
                ).setMinUpdateIntervalMillis(1_000L).setMaxUpdateDelayMillis(0L).build()
                fusedLocationClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
                    .addOnFailureListener { Log.w(TAG, "Fused subscription failed; native providers remain active", it) }
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Fused provider unavailable", e)
            }
            kotlinx.coroutines.awaitCancellation()
        } finally {
            try {
                locationManager.removeUpdates(listener)
            } catch (e: SecurityException) {
                Log.w(TAG, "Permission revoked during native subscription cleanup", e)
            }
            try {
                fusedLocationClient.removeLocationUpdates(callback)
            } catch (e: RuntimeException) {
                Log.w(TAG, "Fused provider unavailable during cleanup", e)
            }
        }
    }

    private fun isUsableLocation(location: Location): Boolean =
        location.latitude.isFinite() && location.latitude in -90.0..90.0 &&
                location.longitude.isFinite() && location.longitude in -180.0..180.0 &&
                isUsableLocationFix(
                    location.elapsedRealtimeNanos,
                    SystemClock.elapsedRealtimeNanos(),
                    location.accuracy.takeIf { location.hasAccuracy() }
                )

    suspend fun getAddress(latitude: Double, longitude: Double): String =
        withContext(Dispatchers.IO) {
            val fallbackAddress =
                context.getString(R.string.address_unavailable_format, latitude, longitude)
            if (!Geocoder.isPresent()) {
                Log.w(TAG, "No geocoder implementation available")
                return@withContext fallbackAddress
            }
            val geocoder = Geocoder(context, Locale.getDefault())
            repeat(GEOCODE_ATTEMPTS) { attempt ->
                ensureActive()
                try {
                    val addresses = withTimeoutOrNull(GEOCODE_TIMEOUT_MS.milliseconds) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            suspendCancellableCoroutine { continuation ->
                                geocoder.getFromLocation(
                                    latitude,
                                    longitude,
                                    1,
                                    object : Geocoder.GeocodeListener {
                                        override fun onGeocode(addresses: MutableList<Address>) {
                                            if (continuation.isActive) continuation.resume(addresses)
                                        }

                                        override fun onError(errorMessage: String?) {
                                            Log.w(TAG, "Reverse geocoding failed")
                                            if (continuation.isActive) continuation.resume(emptyList())
                                        }
                                    })
                            }
                        } else {
                            runInterruptible {
                                @Suppress("DEPRECATION")
                                geocoder.getFromLocation(latitude, longitude, 1).orEmpty()
                            }
                        }
                    }
                    addresses?.firstOrNull()?.let { address ->
                        buildAddressText(
                            (0..address.maxAddressLineIndex).map { address.getAddressLine(it) },
                            listOf(
                                address.adminArea, address.locality, address.subLocality,
                                address.thoroughfare, address.subThoroughfare, address.premises,
                                address.featureName
                            )
                        )?.let { return@withContext it }
                    }
                    Log.w(TAG, "Reverse geocoding returned no usable address (attempt ${attempt + 1})")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    Log.w(TAG, "Reverse geocoding service unavailable (attempt ${attempt + 1})", e)
                } catch (e: IllegalArgumentException) {
                    Log.w(TAG, "Invalid coordinates for reverse geocoding", e)
                    return@withContext fallbackAddress
                } catch (e: IllegalStateException) {
                    Log.w(TAG, "Reverse geocoding unavailable (attempt ${attempt + 1})", e)
                }
                if (attempt < GEOCODE_ATTEMPTS - 1) {
                    delay(1_000L.milliseconds)
                }
            }
            fallbackAddress
        }
}

internal fun isUsableLocationFix(
    elapsedRealtimeNanos: Long,
    nowNanos: Long,
    accuracyMeters: Float?
): Boolean {
    if (elapsedRealtimeNanos !in 1..nowNanos) return false
    val ageNanos = nowNanos - elapsedRealtimeNanos
    return ageNanos <= 30_000_000_000L &&
            accuracyMeters != null && accuracyMeters.isFinite() && accuracyMeters in 0f..100f
}

internal fun buildAddressText(lines: List<String?>, components: List<String?>): String? {
    val addressLines = lines.mapNotNull { it?.trim()?.takeIf(String::isNotBlank) }
        .distinct()
        .joinToString(" ")
    val structuredAddress = components.mapNotNull { it?.trim()?.takeIf(String::isNotBlank) }
        .fold("") { address, part ->
            when {
                address.contains(part) -> address
                part.contains(address) -> part
                else -> address + part
            }
        }
    return when {
        addressLines.isBlank() -> structuredAddress.ifBlank { null }
        structuredAddress.contains(addressLines) -> structuredAddress
        else -> addressLines
    }
}
