package tn.securebox.core.alert

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Récupère une position FRAÎCHE et la plus précise possible.
 *
 * Dépendances (build.gradle) :
 *   implementation("com.google.android.gms:play-services-location:21.3.0")
 *   implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")
 *
 * Permission requise : ACCESS_FINE_LOCATION (l'utilisateur doit choisir "Précise").
 */
object LocationHelper {

    /**
     * COMPATIBLE avec l'ancien code : renvoie Pair(lat, lng), donc
     * `.first` / `.second` continuent de compiler (SettingsViewModel, etc.).
     * La position est maintenant la meilleure lecture GPS, plus la dernière position connue.
     */
    suspend fun getLocation(context: Context): Pair<Double, Double>? =
        getLocationFull(context)?.let { it.latitude to it.longitude }

    /**
     * NOUVEAU : renvoie l'objet Location complet (lat, lng, accuracy...).
     * À utiliser quand tu veux envoyer la précision dans l'email.
     */
    suspend fun getLocationFull(context: Context): Location? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val gpsOn = try { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) } catch (e: Exception) { false }
        val networkOn = try { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) } catch (e: Exception) { false }
        if (!gpsOn && !networkOn) return null
        return getBestLocation(context)
    }

    /**
     * Écoute les mises à jour GPS jusqu'à [waitMs] ms et garde la lecture la plus précise.
     * S'arrête dès que la précision est <= [goodEnoughMeters].
     */
    @SuppressLint("MissingPermission")
    suspend fun getBestLocation(
        context: Context,
        waitMs: Long = 20_000L,
        goodEnoughMeters: Float = 25f
    ): Location? {
        val client = LocationServices.getFusedLocationProviderClient(context.applicationContext)
        var best: Location? = null

        try {
            withTimeoutOrNull(waitMs) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000L)
                        .setMinUpdateIntervalMillis(500L)
                        .setMinUpdateDistanceMeters(0f)
                        .setGranularity(Granularity.GRANULARITY_FINE)
                        .setWaitForAccurateLocation(true)
                        .setMaxUpdates(30)
                        .build()

                    val callback = object : LocationCallback() {
                        override fun onLocationResult(result: LocationResult) {
                            for (l in result.locations) {
                                val current = best
                                if (current == null || l.accuracy < current.accuracy) best = l
                            }
                            val b = best
                            if (b != null && b.accuracy <= goodEnoughMeters && cont.isActive) {
                                client.removeLocationUpdates(this)
                                cont.resume(b)
                            }
                        }
                    }

                    cont.invokeOnCancellation { client.removeLocationUpdates(callback) }
                    client.requestLocationUpdates(request, callback, Looper.getMainLooper())
                }
            }
        } catch (e: Exception) {
            // on retombe sur ce qu'on a (ou lastLocation)
        }

        // Délai dépassé : meilleure lecture obtenue, sinon dernière position connue
        return best ?: try {
            client.lastLocation.await()
        } catch (e: Exception) {
            null
        }
    }
}


