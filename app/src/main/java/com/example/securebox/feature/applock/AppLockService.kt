package tn.securebox.feature.applock

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import tn.securebox.MainActivity
import tn.securebox.core.local.LocalStore

/**
 * État en mémoire : quelles applications protégées ont été déverrouillées.
 * Une app reste déverrouillée tant qu'elle est au premier plan, puis pendant
 * RETURN_GRACE_MS après l'avoir quittée (pour pouvoir revenir sans re-saisir le code).
 */
object AppLockState {
    const val RETURN_GRACE_MS = 15_000L

    // package -> instant où l'app a quitté le premier plan (0 = encore au premier plan)
    private val unlocked = HashMap<String, Long>()

    @Synchronized
    fun grant(pkg: String) {
        unlocked[pkg] = 0L
    }

    /** Appelé à chaque changement d'app au premier plan. Retourne true si l'accès est autorisé. */
    @Synchronized
    fun onForeground(pkg: String, isProtected: Boolean): Boolean {
        val now = System.currentTimeMillis()
        for (p in unlocked.keys.toList()) {
            if (p != pkg && unlocked[p] == 0L) unlocked[p] = now
        }
        unlocked.entries.removeAll { it.value != 0L && now - it.value > RETURN_GRACE_MS }
        if (!isProtected) return true
        return if (unlocked.containsKey(pkg)) {
            unlocked[pkg] = 0L
            true
        } else false
    }

    @Synchronized
    fun clear() = unlocked.clear()
}

/**
 * Service d'accessibilité : détecte l'app au premier plan (aucune lecture du contenu de l'écran)
 * et ouvre AppLockActivity quand une application du coffre est lancée.
 *
 * Il ramène aussi SecureBox au premier plan quand le téléphone est verrouillé avec le bouton
 * d'alimentation (écran éteint) puis déverrouillé : on retrouve donc SecureBox au début.
 */
class AppLockService : AccessibilityService() {

    private lateinit var store: LocalStore

    private var protectedPkgs: Set<String> = emptySet()
    private var protectedLoadedAt = 0L

    private var imePkgs: Set<String> = emptySet()
    private var imeLoadedAt = 0L

    private var lastLaunch = 0L
    private var protectedActive = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                // Bouton d'alimentation : on oublie les déverrouillages et on place SecureBox
                // au premier plan, pour qu'il soit la première chose visible au réveil.
                Intent.ACTION_SCREEN_OFF -> {
                    AppLockState.clear()
                    protectedActive = false
                    openSecureBox()
                }
                // Téléphone déverrouillé : filet de sécurité si le lancement précédent a échoué.
                Intent.ACTION_USER_PRESENT -> openSecureBox()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        store = LocalStore(applicationContext)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            this, screenReceiver, filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        // On ignore SecureBox elle-même, la barre système et le clavier
        if (pkg == packageName || pkg == "com.android.systemui" || pkg in imePackages()) return

        val prot = pkg in protectedPackages()
        protectedActive = prot
        val allowed = AppLockState.onForeground(pkg, prot)
        if (prot && !allowed) showLock(pkg)
    }

    private fun protectedPackages(): Set<String> {
        val now = SystemClock.elapsedRealtime()
        if (now - protectedLoadedAt > 3_000) {
            protectedPkgs = runCatching {
                store.getCustomApps().mapNotNull { it.packageName }.toSet()
            }.getOrDefault(protectedPkgs)
            protectedLoadedAt = now
        }
        return protectedPkgs
    }

    private fun imePackages(): Set<String> {
        val now = SystemClock.elapsedRealtime()
        if (now - imeLoadedAt > 30_000) {
            imePkgs = runCatching {
                getSystemService(InputMethodManager::class.java)
                    .enabledInputMethodList.map { it.packageName }.toSet()
            }.getOrDefault(imePkgs)
            imeLoadedAt = now
        }
        return imePkgs
    }

    private fun showLock(pkg: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastLaunch < 1_200) return   // anti-doublon
        lastLaunch = now
        startActivity(
            Intent(this, AppLockActivity::class.java)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
                .putExtra(AppLockActivity.EXTRA_PKG, pkg)
        )
    }

    /** Ramène SecureBox (MainActivity) au premier plan. En cas d'échec, retour à l'accueil. */
    private fun openSecureBox() {
        val ok = runCatching {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                Intent.FLAG_ACTIVITY_NO_ANIMATION
                    )
            )
        }.isSuccess
        if (!ok) performGlobalAction(GLOBAL_ACTION_HOME)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenReceiver) }
        super.onDestroy()
    }

    companion object {
        /** Le service est-il activé dans Paramètres > Accessibilité ? */
        fun isEnabled(ctx: Context): Boolean {
            val am = ctx.getSystemService(AccessibilityManager::class.java) ?: return false
            return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any {
                    it.resolveInfo.serviceInfo.packageName == ctx.packageName &&
                            it.resolveInfo.serviceInfo.name == AppLockService::class.java.name
                }
        }
    }
}