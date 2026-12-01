package tn.securebox.core.alert

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.delay

/**
 * Suivi de position en continu pendant une durée limitée.
 * Chaque point obtenu est transmis via onPoint(lat, lng).
 */
object LocationTracker {

    @SuppressLint("MissingPermission")
    suspend fun track(
        context: Context,
        durationMs: Long = 3 * 60_000L,   // 3 minutes par défaut
        intervalMs: Long = 10_000L,       // un point toutes les 10 secondes
        onPoint: suspend (Double, Double) -> Unit
    ) {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis(intervalMs)
            .build()

        var lastLat: Double? = null
        var lastLng: Double? = null

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                lastLat = loc.latitude
                lastLng = loc.longitude
            }
        }

        try {
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
            val endAt = System.currentTimeMillis() + durationMs
            while (System.currentTimeMillis() < endAt) {
                delay(intervalMs)
                val lat = lastLat
                val lng = lastLng
                if (lat != null && lng != null) {
                    onPoint(lat, lng)
                }
            }
        } finally {
            client.removeLocationUpdates(callback)
        }
    }
}