package app.nyagro.crypto

import java.security.SecureRandom

/** Wraps a key with AES-256-GCM. Blob = version(1) | nonce(12) | ciphertext | tag(16). */
object KeyWrap {
    private const val VERSION: Byte = 1

    fun wrap(kek: ByteArray, key: ByteArray, aad: ByteArray, random: SecureRandom = SecureRandom()): ByteArray {
        val nonce = ByteArray(AesGcm.NONCE_LEN).also { random.nextBytes(it) }
        val sealed = AesGcm.seal(kek, nonce, byteArrayOf(VERSION) + aad, key)
        return byteArrayOf(VERSION) + nonce + sealed
    }

    fun unwrap(kek: ByteArray, blob: ByteArray, aad: ByteArray): ByteArray {
        if (blob.size < 1 + AesGcm.NONCE_LEN + AesGcm.TAG_LEN) throw CryptoException("wrapped key too short")
        if (blob[0] != VERSION) throw CryptoException("unsupported wrap version")
        val nonce = blob.copyOfRange(1, 1 + AesGcm.NONCE_LEN)
        val sealed = blob.copyOfRange(1 + AesGcm.NONCE_LEN, blob.size)
        return AesGcm.open(kek, nonce, byteArrayOf(VERSION) + aad, sealed)
    }
}
