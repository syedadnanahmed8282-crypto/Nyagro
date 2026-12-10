package app.nyagro.crypto

import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Thin AES-256-GCM wrapper. A fresh Cipher is created per call. */
internal object AesGcm {
    const val KEY_LEN = 32
    const val NONCE_LEN = 12
    const val TAG_LEN = 16

    fun seal(key: ByteArray, nonce: ByteArray, aad: ByteArray, plain: ByteArray): ByteArray {
        require(key.size == KEY_LEN) { "key must be 32 bytes" }
        require(nonce.size == NONCE_LEN) { "nonce must be 12 bytes" }
        try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_LEN * 8, nonce))
            c.updateAAD(aad)
            return c.doFinal(plain)
        } catch (e: GeneralSecurityException) {
            throw CryptoException("encryption failed", e)
        }
    }

    fun open(key: ByteArray, nonce: ByteArray, aad: ByteArray, sealed: ByteArray): ByteArray {
        require(key.size == KEY_LEN) { "key must be 32 bytes" }
        require(nonce.size == NONCE_LEN) { "nonce must be 12 bytes" }
        if (sealed.size < TAG_LEN) throw CryptoException("ciphertext too short")
        try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_LEN * 8, nonce))
            c.updateAAD(aad)
            return c.doFinal(sealed)
        } catch (e: GeneralSecurityException) {
            throw CryptoException("authentication failed", e)
        }
    }
}
