package com.example.util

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
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.data.OfficeLocationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class DeviceLocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val isMock: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class GeofenceCheckResult(
    val isInside: Boolean,
    val distanceMeters: Double,
    val radiusMeters: Double,
    val message: String
)

private const val EARTH_RADIUS_METERS = 6_371_000.0
private const val MAX_CACHE_AGE_MS = 120_000L

/**
 * Pure-Kotlin Haversine distance in meters so geofence logic is directly unit-testable on JVM.
 */
fun calculateDistanceMeters(
    lat1: Double,
    lon1: Double,
    lat2: Double,
    lon2: Double
): Double {
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val rLat1 = Math.toRadians(lat1)
    val rLat2 = Math.toRadians(lat2)
    val a = sin(dLat / 2).pow(2) + cos(rLat1) * cos(rLat2) * sin(dLon / 2).pow(2)
    val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    return EARTH_RADIUS_METERS * c
}

fun formatDistance(meters: Double): String {
    val safe = meters.coerceAtLeast(0.0)
    return if (safe < 1000.0) {
        "${safe.roundToInt()} m"
    } else {
        String.format(Locale.US, "%.2f km", safe / 1000.0)
    }
}

fun evaluateGeofence(
    userLat: Double,
    userLng: Double,
    config: OfficeLocationConfig
): GeofenceCheckResult {
    val distance = calculateDistanceMeters(userLat, userLng, config.latitude, config.longitude)
    val radius = config.radiusMeters.coerceIn(25.0, 5000.0)
    val inside = distance <= radius
    val msg = if (inside) {
        "Within ${config.officeName} (${formatDistance(distance)} / ${radius.roundToInt()} m)"
    } else {
        "Outside office circle: you are ${formatDistance(distance)} away (allowed: ${radius.roundToInt()} m)."
    }
    return GeofenceCheckResult(
        isInside = inside,
        distanceMeters = (distance * 10.0).roundToInt() / 10.0,
        radiusMeters = radius,
        message = msg
    )
}

/**
 * Parses direct "lat, lng" text or Google Maps URLs containing @lat,lng or q=lat,lng.
 */
fun parseCoordinatesInput(raw: String): Pair<Double, Double>? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null

    val patterns = listOf(
        Regex("@(-?\\d{1,3}\\.\\d+),\\s*(-?\\d{1,3}\\.\\d+)"),
        Regex("[?&](?:q|ll|center)=(-?\\d{1,3}\\.\\d+),\\s*(-?\\d{1,3}\\.\\d+)"),
        Regex("(-?\\d{1,3}(?:\\.\\d+)?)\\s*,\\s*(-?\\d{1,3}(?:\\.\\d+)?)")
    )
    for (regex in patterns) {
        val match = regex.find(trimmed) ?: continue
        val lat = match.groupValues[1].toDoubleOrNull() ?: continue
        val lng = match.groupValues[2].toDoubleOrNull() ?: continue
        if (lat in -90.0..90.0 && lng in -180.0..180.0 && !(lat == 0.0 && lng == 0.0)) {
            return lat to lng
        }
    }
    return null
}

fun hasPreciseLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED

fun hasForegroundLocationPermission(context: Context): Boolean =
    hasPreciseLocationPermission(context) ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

fun isLocationServicesEnabled(context: Context): Boolean {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        lm.isLocationEnabled
    } else {
        try {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        } catch (_: Exception) {
            false
        }
    }
}

private fun isMockLocation(location: Location): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        location.isMock
    } else {
        @Suppress("DEPRECATION")
        location.isFromMockProvider
    }
}

private fun Location.toDeviceFix(): DeviceLocationFix = DeviceLocationFix(
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = accuracy,
    isMock = isMockLocation(this),
    timestampMs = time.takeIf { it > 0L } ?: System.currentTimeMillis()
)

@SuppressLint("MissingPermission")
suspend fun fetchCurrentDeviceLocation(
    context: Context,
    timeoutMs: Long = 10_000L
): Result<DeviceLocationFix> {
    if (!hasForegroundLocationPermission(context)) {
        return Result.failure(
            SecurityException("Location permission is required to verify you are within the office circle.")
        )
    }
    if (!hasPreciseLocationPermission(context)) {
        return Result.failure(
            SecurityException("Please allow Precise Location so the app can verify the 200 m office circle.")
        )
    }
    if (!isLocationServicesEnabled(context)) {
        return Result.failure(
            IllegalStateException("Turn on device GPS / Location services and try again.")
        )
    }

    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ?: return Result.failure(IllegalStateException("Location service is unavailable on this device."))

    val providers = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER
    ).filter {
        try {
            lm.isProviderEnabled(it)
        } catch (_: Exception) {
            false
        }
    }
    if (providers.isEmpty()) {
        return Result.failure(IllegalStateException("Turn on GPS / Location services and try again."))
    }

    // Try fresh fix first (GPS preferred, then network fallback)
    for (provider in providers) {
        val fix = withTimeoutOrNull(if (provider == LocationManager.GPS_PROVIDER) timeoutMs else 5_000L) {
            requestSingleLocationFix(context, lm, provider)
        }
        if (fix != null) {
            return if (fix.isMock) {
                Result.failure(
                    IllegalStateException("Mock / spoofed GPS detected. Disable mock location apps to mark attendance.")
                )
            } else {
                Result.success(fix)
            }
        }
    }

    // Fallback to a very recent last-known fix (max 2 minutes old)
    val nowMs = System.currentTimeMillis()
    val bestRecent = providers.mapNotNull { provider ->
        try {
            lm.getLastKnownLocation(provider)
        } catch (_: Exception) {
            null
        }
    }
        .filter { (nowMs - it.time) <= MAX_CACHE_AGE_MS }
        .minByOrNull { it.accuracy }

    if (bestRecent != null) {
        val fix = bestRecent.toDeviceFix()
        return if (fix.isMock) {
            Result.failure(
                IllegalStateException("Mock / spoofed GPS detected. Disable mock location apps to mark attendance.")
            )
        } else {
            Result.success(fix)
        }
    }

    return Result.failure(
        IllegalStateException("Could not get a GPS fix. Move near an open window or outdoors and try again.")
    )
}

@SuppressLint("MissingPermission")
private suspend fun requestSingleLocationFix(
    context: Context,
    lm: LocationManager,
    provider: String
): DeviceLocationFix? = suspendCancellableCoroutine { cont ->
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val signal = CancellationSignal()
        cont.invokeOnCancellation { signal.cancel() }
        try {
            lm.getCurrentLocation(
                provider,
                signal,
                ContextCompat.getMainExecutor(context)
            ) { location ->
                if (cont.isActive) {
                    cont.resume(location?.toDeviceFix())
                }
            }
        } catch (_: Exception) {
            if (cont.isActive) cont.resume(null)
        }
    } else {
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                try {
                    lm.removeUpdates(this)
                } catch (_: Exception) {
                }
                if (cont.isActive) cont.resume(location.toDeviceFix())
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        cont.invokeOnCancellation {
            try {
                lm.removeUpdates(listener)
            } catch (_: Exception) {
            }
        }
        try {
            @Suppress("DEPRECATION")
            lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
        } catch (_: Exception) {
            if (cont.isActive) cont.resume(null)
        }
    }
}

suspend fun geocodeAddressToCoordinates(
    context: Context,
    addressQuery: String
): Result<Pair<Double, Double>> {
    val clean = addressQuery.trim()
    if (clean.isEmpty()) {
        return Result.failure(IllegalArgumentException("Enter the office address or paste coordinates."))
    }
    parseCoordinatesInput(clean)?.let { return Result.success(it) }

    if (!Geocoder.isPresent()) {
        return Result.failure(
            IllegalStateException("Address lookup isn't available on this device. Use GPS or paste latitude, longitude.")
        )
    }

    val geocoder = Geocoder(context, Locale.getDefault())
    val addresses: List<Address> = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(8_000L) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocationName(clean, 1) { list ->
                        if (cont.isActive) cont.resume(list)
                    }
                }
            }.orEmpty()
        } else {
            withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                geocoder.getFromLocationName(clean, 1).orEmpty()
            }
        }
    } catch (e: Exception) {
        return Result.failure(
            IllegalStateException("Could not look up that address. Check internet or paste latitude, longitude.")
        )
    }

    val first = addresses.firstOrNull()
        ?: return Result.failure(
            IllegalStateException("Address not found. Try a more specific landmark or paste coordinates from Google Maps.")
        )
    return Result.success(first.latitude to first.longitude)
}

suspend fun reverseGeocodeCoordinates(
    context: Context,
    latitude: Double,
    longitude: Double
): String? {
    if (!Geocoder.isPresent()) return null
    val geocoder = Geocoder(context, Locale.getDefault())
    return try {
        val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(6_000L) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(latitude, longitude, 1) { list ->
                        if (cont.isActive) cont.resume(list.firstOrNull())
                    }
                }
            }
        } else {
            withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
            }
        }
        address?.getAddressLine(0)?.take(300)
    } catch (_: Exception) {
        null
    }
}
