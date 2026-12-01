package tn.securebox.core.alert

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tn.securebox.MainActivity
import tn.securebox.core.firebase.FirestoreRepository

class LocationTrackingService : Service() {

    companion object {
        const val CHANNEL_ID = "securebox_tracking"
        const val NOTIF_ID = 42
        const val DURATION_MS = 30 * 60_000L // 30 minutes
        const val ACTION_STOP = "tn.securebox.STOP_TRACKING"
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var fusedClient: com.google.android.gms.location.FusedLocationProviderClient
    private var callback: LocationCallback? = null
    private var stopJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTracking()
            return START_NOT_STICKY
        }

        // Android 14 (targetSdk 34) exige de déclarer le type du service de premier plan.
        try {
            val notif = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(NOTIF_ID, notif)
            }
        } catch (e: Exception) {
            Log.e("SecureBox", "startForeground failed", e)
            stopSelf()
            return START_NOT_STICKY
        }

        if (callback == null) startLocationUpdates()

        // Arrêt automatique après la durée définie (un seul minuteur)
        stopJob?.cancel()
        stopJob = scope.launch {
            delay(DURATION_MS)
            stopTracking()
        }

        return START_STICKY
    }

    @Suppress("MissingPermission")
    private fun startLocationUpdates() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: run {
            stopSelf()
            return
        }
        val repo = FirestoreRepository(uid)

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 15_000L)
            .setMinUpdateIntervalMillis(10_000L)
            .build()

        callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                scope.launch {
                    try {
                        repo.saveTrackingPoint(loc.latitude, loc.longitude)
                    } catch (_: Exception) {
                        // échec silencieux : réseau indisponible, on continue d'essayer
                    }
                }
            }
        }

        try {
            fusedClient.requestLocationUpdates(request, callback!!, Looper.getMainLooper())
        } catch (e: Exception) {
            Log.e("SecureBox", "requestLocationUpdates failed", e)
            stopSelf()
        }
    }

    private fun stopTracking() {
        callback?.let { fusedClient.removeLocationUpdates(it) }
        callback = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        callback?.let { fusedClient.removeLocationUpdates(it) }
        callback = null
        scope.cancel()
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Suivi de sécurité",
                NotificationManager.IMPORTANCE_MIN // le plus discret possible
            )
            val mgr = getSystemService(NotificationManager::class.java)
            mgr.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("SecureBox — Suivi de sécurité actif")
            .setContentText("Position partagée suite à plusieurs tentatives échouées.")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(openIntent)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .build()
    }
}