package tn.securebox

import android.Manifest
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import tn.securebox.feature.settings.SettingsScreen
import tn.securebox.feature.settings.SettingsViewModel
import tn.securebox.ui.theme.SecureBoxTheme

class MainActivity : FragmentActivity() {

    private val viewModel: SettingsViewModel by viewModels()

    private val handler = Handler(Looper.getMainLooper())

    // Mémorisés dans onSaveInstanceState pour ne pas redemander les permissions
    // à chaque rotation de l'écran.
    private var askedForeground = false
    private var askedBackground = false

    // Étape 1 : permissions "premier plan" (localisation, caméra, micro).
    private val foregroundLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        requestBackgroundLocationIfNeeded()
    }

    // Étape 2 : localisation en arrière-plan (doit être demandée séparément).
    private val backgroundLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* rien à faire */ }

    // Réessaie d'activer le mode kiosque : juste après le déverrouillage du téléphone,
    // Android refuse parfois startLockTask() tant que l'écran n'est pas totalement prêt.
    private val lockRetry = Runnable {
        if (viewModel.state.value.locked) enterLockMode()
    }

    // Verrouille le coffre automatiquement quand l'écran s'éteint (bouton d'alimentation).
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                viewModel.relock()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        askedForeground = savedInstanceState?.getBoolean(KEY_ASKED_FG) ?: false
        askedBackground = savedInstanceState?.getBoolean(KEY_ASKED_BG) ?: false

        ContextCompat.registerReceiver(
            this, screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        setContent {
            SecureBoxTheme {
                val state by viewModel.state.collectAsState()

                LaunchedEffect(state.locked) {
                    if (state.locked) enterLockMode() else exitLockMode()
                }

                SettingsScreen(viewModel, this@MainActivity)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_ASKED_FG, askedForeground)
        outState.putBoolean(KEY_ASKED_BG, askedBackground)
    }

    override fun onStart() {
        super.onStart()
        requestPermissionsIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        scheduleLockMode()
    }

    override fun onPause() {
        handler.removeCallbacks(lockRetry)
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) scheduleLockMode()
    }

    override fun onDestroy() {
        handler.removeCallbacks(lockRetry)
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (e: IllegalArgumentException) {
            e.printStackTrace()
        }
        super.onDestroy()
    }

    // ---- Mode kiosque (Lock Task) : suit state.locked automatiquement ----

    /** Tente tout de suite, puis réessaie 0,3 s et 1,2 s plus tard si le coffre est verrouillé. */
    private fun scheduleLockMode() {
        handler.removeCallbacks(lockRetry)
        if (!viewModel.state.value.locked) return
        enterLockMode()
        handler.postDelayed(lockRetry, 300)
        handler.postDelayed(lockRetry, 1_200)
    }

    private fun enterLockMode() {
        // startLockTask() n'est accepté que si l'activité est au premier plan.
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        if (am.lockTaskModeState == ActivityManager.LOCK_TASK_MODE_NONE) {
            try {
                startLockTask()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun exitLockMode() {
        handler.removeCallbacks(lockRetry)
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        if (am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) {
            try {
                stopLockTask()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    // ---- Permissions ----

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun requestPermissionsIfNeeded() {
        val missing = FOREGROUND_PERMS.filterNot { isGranted(it) }
        if (missing.isNotEmpty()) {
            if (!askedForeground) {
                askedForeground = true
                foregroundLauncher.launch(missing.toTypedArray())
            }
            return
        }
        requestBackgroundLocationIfNeeded()
    }

    private fun requestBackgroundLocationIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return

        // La localisation en arrière-plan n'est acceptée que si la localisation
        // "premier plan" est déjà accordée.
        val hasForegroundLocation =
            isGranted(Manifest.permission.ACCESS_FINE_LOCATION) ||
                    isGranted(Manifest.permission.ACCESS_COARSE_LOCATION)

        if (hasForegroundLocation &&
            !isGranted(Manifest.permission.ACCESS_BACKGROUND_LOCATION) &&
            !askedBackground
        ) {
            askedBackground = true
            backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
    }

    private companion object {
        const val KEY_ASKED_FG = "asked_foreground"
        const val KEY_ASKED_BG = "asked_background"

        val FOREGROUND_PERMS = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO
        )
    }
}