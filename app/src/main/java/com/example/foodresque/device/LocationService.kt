package com.example.foodresque.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/** A drop-off point for donated food. Coordinates work offline; address is optional. */
data class DropOffLocation(
    val latitude: Double,
    val longitude: Double,
    val address: String? = null
) {
    fun coordinatesText(): String =
        String.format(Locale.US, "%.5f, %.5f", latitude, longitude)

    fun toDisplayString(): String = address ?: coordinatesText()
}

/**
 * LocationService (Substantive class - Device and Network Integrator)
 *
 * Uses FusedLocationProviderClient to get the device's real-time GPS
 * coordinates, with explicit runtime permission checks for
 * ACCESS_FINE_LOCATION / ACCESS_COARSE_LOCATION.
 *
 * GPS works without internet, so coordinates can always be captured
 * (important for users with poor connectivity). Converting coordinates to a
 * street address needs internet, so that step is optional and fails safely.
 */
class LocationService(private val context: Context) {

    private val fusedClient = LocationServices.getFusedLocationProviderClient(context)

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    /** True if GPS or network location is switched on in the phone settings. */
    fun isLocationEnabled(): Boolean {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    /**
     * Gets the current location. Tries a fresh GPS fix first, then falls back
     * to the last known location. Returns null if no location is available.
     * Throws SecurityException if permission has not been granted.
     */
    suspend fun getCurrentLocation(): DropOffLocation? {
        if (!hasLocationPermission()) {
            throw SecurityException("Location permission not granted")
        }
        val location = withTimeoutOrNull(FRESH_LOCATION_TIMEOUT_MS) { getFreshLocation() }
            ?: getLastKnownLocation()
            ?: return null
        return DropOffLocation(location.latitude, location.longitude)
    }

    /**
     * Converts coordinates into a readable address. Needs internet;
     * returns null when offline or when no address is found.
     */
    suspend fun getAddress(latitude: Double, longitude: Double): String? {
        if (!Geocoder.isPresent()) return null
        // Run the lookup separately so a slow/hanging Geocoder can be abandoned
        val lookup = CoroutineScope(Dispatchers.IO).async {
            try {
                @Suppress("DEPRECATION")
                Geocoder(context, Locale.getDefault())
                    .getFromLocation(latitude, longitude, 1)
                    ?.firstOrNull()
                    ?.getAddressLine(0)
            } catch (e: Exception) {
                null
            }
        }
        return withTimeoutOrNull(ADDRESS_TIMEOUT_MS) { lookup.await() }
    }

    /**
     * Opens the drop-off point in a map app (e.g. Google Maps).
     * Falls back to the browser if no map app is installed.
     * Returns false if nothing could open it.
     */
    fun openInMaps(location: DropOffLocation, label: String = "Drop-off Point"): Boolean {
        val lat = location.latitude
        val lng = location.longitude
        val geoUri = Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(label)})")
        val webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=$lat,$lng")

        for (uri in listOf(geoUri, webUri)) {
            try {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                return true
            } catch (e: ActivityNotFoundException) {
                // Try the next option
            }
        }
        return false
    }

    @SuppressLint("MissingPermission") // Checked in getCurrentLocation()
    private suspend fun getFreshLocation(): Location? = suspendCancellableCoroutine { cont ->
        val cancellationSource = CancellationTokenSource()
        fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cancellationSource.token)
            .addOnSuccessListener { location -> if (cont.isActive) cont.resume(location) }
            .addOnFailureListener { if (cont.isActive) cont.resume(null) }
        cont.invokeOnCancellation { cancellationSource.cancel() }
    }

    @SuppressLint("MissingPermission") // Checked in getCurrentLocation()
    private suspend fun getLastKnownLocation(): Location? = suspendCancellableCoroutine { cont ->
        fusedClient.lastLocation
            .addOnSuccessListener { location -> if (cont.isActive) cont.resume(location) }
            .addOnFailureListener { if (cont.isActive) cont.resume(null) }
    }

    companion object {
        private const val FRESH_LOCATION_TIMEOUT_MS = 15_000L
        private const val ADDRESS_TIMEOUT_MS = 8_000L

        val LOCATION_PERMISSIONS = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }
}