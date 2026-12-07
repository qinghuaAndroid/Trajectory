package com.movement.trajectory.service

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

class LocationManagerHelper(private val context: Context) {

    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)
    private val locationManager: LocationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(): Location? = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            val cancellationTokenSource = CancellationTokenSource()

            fusedLocationClient.getCurrentLocation(
                Priority.PRIORITY_HIGH_ACCURACY,
                cancellationTokenSource.token
            ).addOnSuccessListener { location ->
                if (location != null) {
                    if (continuation.isActive) continuation.resume(location)
                } else {
                    // Try last location or system LocationManager fallback
                    fusedLocationClient.lastLocation.addOnSuccessListener { lastLoc ->
                        if (lastLoc != null) {
                            if (continuation.isActive) continuation.resume(lastLoc)
                        } else {
                            val systemLoc = getSystemLocationFallback()
                            if (continuation.isActive) continuation.resume(systemLoc)
                        }
                    }.addOnFailureListener {
                        val systemLoc = getSystemLocationFallback()
                        if (continuation.isActive) continuation.resume(systemLoc)
                    }
                }
            }.addOnFailureListener {
                val systemLoc = getSystemLocationFallback()
                if (continuation.isActive) continuation.resume(systemLoc)
            }

            continuation.invokeOnCancellation {
                cancellationTokenSource.cancel()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun getSystemLocationFallback(): Location? {
        try {
            val gpsLoc = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            val netLoc = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            return when {
                gpsLoc != null && netLoc != null -> if (gpsLoc.time > netLoc.time) gpsLoc else netLoc
                gpsLoc != null -> gpsLoc
                netLoc != null -> netLoc
                else -> null
            }
        } catch (e: Exception) {
            return null
        }
    }

    suspend fun getAddress(latitude: Double, longitude: Double): String = withContext(Dispatchers.IO) {
        val fallbackAddress = "未知地址 (%.5f, %.5f)".format(Locale.getDefault(), latitude, longitude)
        try {
            val geocoder = Geocoder(context, Locale.CHINA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { continuation ->
                    geocoder.getFromLocation(latitude, longitude, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<android.location.Address>) {
                            if (addresses.isNotEmpty()) {
                                val addr = addresses[0]
                                val fullAddress = addr.getAddressLine(0) ?: formatAddressString(addr)
                                continuation.resume(if (fullAddress.isNotBlank()) fullAddress else fallbackAddress)
                            } else {
                                continuation.resume(fallbackAddress)
                            }
                        }

                        override fun onError(errorMessage: String?) {
                            continuation.resume(fallbackAddress)
                        }
                    })
                }
            } else {
                @Suppress("DEPRECATION")
                val addresses = geocoder.getFromLocation(latitude, longitude, 1)
                if (!addresses.isNullOrEmpty()) {
                    val addr = addresses[0]
                    val fullAddress = addr.getAddressLine(0) ?: formatAddressString(addr)
                    if (fullAddress.isNotBlank()) fullAddress else fallbackAddress
                } else {
                    fallbackAddress
                }
            }
        } catch (e: Exception) {
            fallbackAddress
        }
    }

    private fun formatAddressString(addr: android.location.Address): String {
        val sb = StringBuilder()
        addr.adminArea?.let { sb.append(it) }
        addr.locality?.let { sb.append(it) }
        addr.subLocality?.let { sb.append(it) }
        addr.thoroughfare?.let { sb.append(it) }
        addr.subThoroughfare?.let { sb.append(it) }
        return sb.toString()
    }
}
