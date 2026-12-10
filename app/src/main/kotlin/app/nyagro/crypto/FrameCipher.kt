package app.nyagro.crypto

import java.nio.ByteBuffer

/**
 * Seals and opens single frames of one file.
 *
 * Nonce (12 bytes) = noncePrefix(4, random per file) | frameIndex(8, big endian).
 * AAD = fileId(16) | keyVersion(4) | frameIndex(8) | isFinal(1) | schema(1).
 * Binding index and the final flag stops reordering, swapping between files and truncation.
 */
class FrameCipher(
    private val fileKey: ByteArray,
    private val fileId: ByteArray,
    private val noncePrefix: ByteArray,
    private val keyVersion: Int = 1,
) {
    init {
        require(fileKey.size == AesGcm.KEY_LEN) { "file key must be 32 bytes" }
        require(fileId.size == FILE_ID_LEN) { "fileId must be 16 bytes" }
        require(noncePrefix.size == PREFIX_LEN) { "nonce prefix must be 4 bytes" }
    }

    fun encryptFrame(index: Long, plaintext: ByteArray, isFinal: Boolean): ByteArray =
        AesGcm.seal(fileKey, nonce(index), aad(index, isFinal), plaintext)

    fun decryptFrame(index: Long, ciphertext: ByteArray, isFinal: Boolean): ByteArray =
        AesGcm.open(fileKey, nonce(index), aad(index, isFinal), ciphertext)

    private fun nonce(index: Long): ByteArray {
        require(index >= 0) { "negative frame index" }
        return ByteBuffer.allocate(AesGcm.NONCE_LEN).put(noncePrefix).putLong(index).array()
    }

    private fun aad(index: Long, isFinal: Boolean): ByteArray =
        ByteBuffer.allocate(FILE_ID_LEN + 4 + 8 + 1 + 1)
            .put(fileId).putInt(keyVersion).putLong(index)
            .put(if (isFinal) 1 else 0).put(SCHEMA)
            .array()

    companion object {
        const val FILE_ID_LEN = 16
        const val PREFIX_LEN = 4
        private const val SCHEMA: Byte = 1
    }
}
