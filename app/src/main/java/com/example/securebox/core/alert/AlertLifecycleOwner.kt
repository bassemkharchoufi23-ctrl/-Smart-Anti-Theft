package tn.securebox.core.alert

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry

/**
 * LifecycleOwner indépendant de l'Activity.
 * Utilisé pour CameraX pendant l'alerte : il reste RESUMED même si l'écran/l'Activity
 * est détruit(e) ou recréé(e) (rotation, écran verrouillé, retour à l'accueil...).
 */
class AlertLifecycleOwner : LifecycleOwner {
    private val registry = LifecycleRegistry.createUnsafe(this)

    override val lifecycle: Lifecycle get() = registry

    fun start() {
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
    }
}