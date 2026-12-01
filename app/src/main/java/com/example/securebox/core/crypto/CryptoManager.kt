package tn.securebox.core.crypto

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Primitives cryptographiques :
 *  - PBKDF2 (PIN -> clé AES-256)
 *  - AES-256-GCM (chiffrement authentifié)
 *  - Format du chiffré : Base64( IV(12 octets) || ciphertext+tag )
 */
object CryptoManager {

    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 210_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private val random = SecureRandom()

    // ---------- Sel ----------

    fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also { random.nextBytes(it) }

    fun encodeSalt(salt: ByteArray): String =
        Base64.encodeToString(salt, Base64.NO_WRAP)

    fun decodeSalt(encoded: String): ByteArray =
        Base64.decode(encoded, Base64.NO_WRAP)

    // ---------- Clés ----------

    /** Dérive une clé AES-256 à partir du PIN et du sel. */
    fun deriveKey(pin: String, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
        try {
            val bytes = SecretKeyFactory.getInstance(PBKDF2_ALGO).generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    /** Génère une DataKey aléatoire de 32 octets. */
    fun newDataKey(): ByteArray = ByteArray(KEY_BITS / 8).also { random.nextBytes(it) }

    // ---------- Hash du PIN ----------

    /**
     * Hash de vérification du PIN. On utilise une dérivation distincte
     * de celle de la clé (sel suffixé) pour que le hash stocké ne
     * permette pas de retrouver la clé de chiffrement.
     */
    fun hashPin(pin: String, salt: ByteArray): String {
        val verifSalt = salt + "verify".toByteArray(Charsets.UTF_8)
        val spec = PBEKeySpec(pin.toCharArray(), verifSalt, PBKDF2_ITERATIONS, KEY_BITS)
        try {
            val bytes = SecretKeyFactory.getInstance(PBKDF2_ALGO).generateSecret(spec).encoded
            return Base64.encodeToString(bytes, Base64.NO_WRAP)
        } finally {
            spec.clearPassword()
        }
    }

    /** Comparaison en temps constant. */
    fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

    // ---------- AES-GCM ----------

    /** Chiffre `plain` avec `key`. Retourne Base64(IV || ciphertext). */
    fun encrypt(plain: ByteArray, key: SecretKey): String {
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ct = cipher.doFinal(plain)
        return Base64.encodeToString(iv + ct, Base64.NO_WRAP)
    }

    /** Déchiffre un Base64(IV || ciphertext). Lève une exception si la clé est mauvaise. */
    fun decrypt(encoded: String, key: SecretKey): ByteArray {
        val all = Base64.decode(encoded, Base64.NO_WRAP)
        require(all.size > IV_BYTES) { "Données chiffrées invalides" }
        val iv = all.copyOfRange(0, IV_BYTES)
        val ct = all.copyOfRange(IV_BYTES, all.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ct)
    }
}