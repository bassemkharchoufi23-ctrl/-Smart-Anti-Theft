package test.securebox.core.crypto

import tn.securebox.core.crypto.CryptoManager
import javax.crypto.spec.SecretKeySpec

class CryptoManagerTest {

    @Test
    fun `test encrypt and decrypt`() {
        val keyBytes = ByteArray(32) { it.toByte() }
        val key = SecretKeySpec(keyBytes, "AES")

        val original = "Bonjour SecureBox".toByteArray(Charsets.UTF_8)
        val cipher = CryptoManager.encrypt(original, key)
        val decrypted = CryptoManager.decrypt(cipher, key)

        assertArrayEquals(original, decrypted)
    }

    @Test
    fun `test different ciphertexts`() {
        val key = SecretKeySpec(ByteArray(32) { 1 }, "AES")
        val plain = "same message".toByteArray(Charsets.UTF_8)

        val c1 = CryptoManager.encrypt(plain, key)
        val c2 = CryptoManager.encrypt(plain, key)

        assertNotEquals(c1, c2)
    }

    @Test
    fun `test wrong key fails`() {
        val k1 = SecretKeySpec(ByteArray(32) { 1 }, "AES")
        val k2 = SecretKeySpec(ByteArray(32) { 2 }, "AES")

        val cipher = CryptoManager.encrypt("secret".toByteArray(Charsets.UTF_8), k1)

        assertThrows(Exception::class.java) {
            CryptoManager.decrypt(cipher, k2)
        }
    }

    @Test
    fun `test pbkdf2 same salt`() {
        val salt = ByteArray(16) { 42 }
        val k1 = CryptoManager.deriveKey("1234", salt)
        val k2 = CryptoManager.deriveKey("1234", salt)

        assertArrayEquals(k1.encoded, k2.encoded)
    }

    @Test
    fun `test pbkdf2 different salt`() {
        val k1 = CryptoManager.deriveKey("1234", ByteArray(16) { 1 })
        val k2 = CryptoManager.deriveKey("1234", ByteArray(16) { 2 })

        assertFalse(k1.encoded.contentEquals(k2.encoded))
    }

    @Test
    fun `test hashPin`() {
        val salt = CryptoManager.newSalt()
        val h = CryptoManager.hashPin("1234", salt)

        assertEquals(h, CryptoManager.hashPin("1234", salt))
        assertNotEquals(h, CryptoManager.hashPin("4321", salt))
    }
}