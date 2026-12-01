package tn.securebox

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import tn.securebox.core.crypto.EnvelopeEncryption

class SecureBoxApp : Application() {

    lateinit var envelope: EnvelopeEncryption
        private set

    override fun onCreate() {
        super.onCreate()


        if (FirebaseApp.getApps(this).isEmpty()) {
            val options = FirebaseOptions.Builder()
                .setApplicationId("1:120030488812:android:2119bb003176df7e82ddc9")
                .setApiKey("AIzaSyCgLsGrAKz6ttO8jh64E9ckxzNaIrUPRGE")
                .setProjectId("healthy-booth-511615-r0")
                .setStorageBucket("healthy-booth-511615-r0.firebasestorage.app")
                .build()
            FirebaseApp.initializeApp(this, options)
        }

        envelope = EnvelopeEncryption(this)
    }
}