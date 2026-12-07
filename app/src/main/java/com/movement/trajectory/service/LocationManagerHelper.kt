package com.movement.trajectory.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.annotation.RequiresPermission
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
            // Step 1: Try fast lastLocation first for instant response if fresh (< 45 seconds)
            fusedLocationClient.lastLocation.addOnSuccessListener { lastLoc ->
                if (lastLoc != null && isRecentLocation(lastLoc, 45_000L)) {
                    if (continuation.isActive) {
                        continuation.resume(lastLoc)
                        return@addOnSuccessListener
                    }
                }

                // Step 2: Request fresh high-accuracy location
                val cancellationTokenSource = CancellationTokenSource()
                fusedLocationClient.getCurrentLocation(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    cancellationTokenSource.token
                ).addOnSuccessListener { freshLoc ->
                    if (freshLoc != null) {
                        if (continuation.isActive) continuation.resume(freshLoc)
                    } else {
                        val systemLoc = getBestFreshSystemLocation()
                        if (continuation.isActive) continuation.resume(systemLoc ?: lastLoc)
                    }
                }.addOnFailureListener {
                    val systemLoc = getBestFreshSystemLocation()
                    if (continuation.isActive) continuation.resume(systemLoc ?: lastLoc)
                }
            }.addOnFailureListener {
                val cancellationTokenSource = CancellationTokenSource()
                fusedLocationClient.getCurrentLocation(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    cancellationTokenSource.token
                ).addOnSuccessListener { freshLoc ->
                    if (continuation.isActive) continuation.resume(freshLoc)
                }.addOnFailureListener {
                    val systemLoc = getBestFreshSystemLocation()
                    if (continuation.isActive) continuation.resume(systemLoc)
                }
            }
        }
    }

    private fun isRecentLocation(location: Location, maxAgeMs: Long): Boolean {
        val age = System.currentTimeMillis() - location.time
        return age < maxAgeMs && (location.hasAccuracy().not() || location.accuracy < 300f)
    }

    @RequiresPermission(allOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
    private fun getBestFreshSystemLocation(): Location? {
        try {
            val gpsLoc = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            val netLoc = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            val currentTime = System.currentTimeMillis()

            val validGps = gpsLoc != null && (currentTime - gpsLoc.time < 90_000L)
            val validNet = netLoc != null && (currentTime - netLoc.time < 90_000L)

            return when {
                validGps && validNet -> if (gpsLoc.time > netLoc.time) gpsLoc else netLoc
                validGps -> gpsLoc
                validNet -> netLoc
                else -> gpsLoc ?: netLoc
            }
        } catch (e: Exception) {
            return null
        }
    }

    suspend fun getAddress(latitude: Double, longitude: Double): String = withContext(Dispatchers.IO) {
        val fallbackAddress = "定位点 (%.5f, %.5f)".format(Locale.getDefault(), latitude, longitude)
        try {
            val geocoder = Geocoder(context, Locale.CHINA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { continuation ->
                    geocoder.getFromLocation(latitude, longitude, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<android.location.Address>) {
                            if (addresses.isNotEmpty()) {
                                val addr = addresses[0]
                                val fullAddress = addr.getAddressLine(0) ?: formatAddressString(addr)
                                continuation.resume(fullAddress.ifBlank { fallbackAddress })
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
                    fullAddress.ifBlank { fallbackAddress }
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
