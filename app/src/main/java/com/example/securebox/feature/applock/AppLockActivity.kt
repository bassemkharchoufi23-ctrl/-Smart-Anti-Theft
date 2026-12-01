package tn.securebox.feature.applock

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import androidx.fragment.app.FragmentActivity
import tn.securebox.feature.settings.AppLockGate
import tn.securebox.feature.settings.SettingsViewModel

/**
 * Écran affiché par-dessus une application protégée.
 * Réutilise SettingsViewModel : mêmes méthodes de verrou, mêmes 3 essais, même alerte email.
 */
class AppLockActivity : FragmentActivity() {

    private val vm: SettingsViewModel by viewModels()

    private var granted = false
    private var targetPkg: String? = null
    private val label = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Pas de capture d'écran / aperçu récents du code saisi
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        readTarget(intent)

        setContent {
            BackHandler { goHome() }
            AppLockGate(vm = vm, activity = this, appLabel = label.value) { grant() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        granted = false
        readTarget(intent)
    }

    private fun readTarget(i: Intent) {
        targetPkg = i.getStringExtra(EXTRA_PKG)
        label.value = targetPkg?.let { p ->
            runCatching {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(p, 0)).toString()
            }.getOrNull()
        }
    }

    private fun grant() {
        if (granted) return
        granted = true
        targetPkg?.let { AppLockState.grant(it) }
        finish()   // l'application protégée réapparaît dessous
    }

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finishAndRemoveTask()
    }

    override fun onStop() {
        super.onStop()
        // L'utilisateur est parti sans se déverrouiller : on ferme l'écran de verrou
        if (!granted && !isChangingConfigurations) finishAndRemoveTask()
    }

    companion object {
        const val EXTRA_PKG = "target_package"
    }
}