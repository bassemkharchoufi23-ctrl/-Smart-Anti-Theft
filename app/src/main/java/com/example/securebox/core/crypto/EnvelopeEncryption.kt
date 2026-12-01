package tn.securebox.core.crypto

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import tn.securebox.data.model.Enrollment
import javax.crypto.spec.SecretKeySpec

/**
 * Envelope encryption :
 *
 *   Secret (PIN / schéma / mot de passe) ──PBKDF2──► KEY ──AES-GCM──► [Wrapped DataKey] → Firestore
 *                                                                          │
 *                                                                          ▼
 *                                                           DataKey (RAM) ──AES-GCM──► settings
 */
class EnvelopeEncryption(context: Context) {

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context,
        "securebox_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    /** Enrôlement : crée sel + DataKey + hash. `method` = PIN | PATTERN | PASSWORD. */
    fun enroll(secret: String, method: String): Pair<Enrollment, ByteArray> {
        val salt = CryptoManager.newSalt()
        val secretKey = CryptoManager.deriveKey(secret, salt)
        val dataKey = CryptoManager.newDataKey()
        val wrapped = CryptoManager.encrypt(dataKey, secretKey)
        val enrollment = Enrollment(
            method = method,
            salt = CryptoManager.encodeSalt(salt),
            wrappedDataKey = wrapped,
            pinHash = CryptoManager.hashPin(secret, salt)
        )
        return enrollment to dataKey
    }

    /** Retourne la DataKey si le secret est correct, sinon null. */
    fun unlock(secret: String, enrollment: Enrollment): ByteArray? {
        val salt = CryptoManager.decodeSalt(enrollment.salt)
        if (!CryptoManager.constantTimeEquals(
                CryptoManager.hashPin(secret, salt), enrollment.pinHash
            )
        ) return null
        return try {
            val secretKey = CryptoManager.deriveKey(secret, salt)
            CryptoManager.decrypt(enrollment.wrappedDataKey, secretKey)
        } catch (_: Exception) {
            null
        }
    }

    fun encryptWithDataKey(plain: String, dataKey: ByteArray): String {
        val key = SecretKeySpec(dataKey, "AES")
        return CryptoManager.encrypt(plain.toByteArray(Charsets.UTF_8), key)
    }

    fun decryptWithDataKey(cipher: String, dataKey: ByteArray): String {
        val key = SecretKeySpec(dataKey, "AES")
        return String(CryptoManager.decrypt(cipher, key), Charsets.UTF_8)
    }
}