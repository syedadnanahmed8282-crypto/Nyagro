package app.nyagro.crypto

import java.nio.ByteBuffer
import java.security.SecureRandom

/**
 * Master key and everything derived from it.
 * Master key: 32 random bytes, never leaves the device unwrapped.
 * Recovery KEK: HKDF of the recovery secret. Metadata key: HKDF of the master key.
 * File keys (DEK): random per file, wrapped by the master key with fileId and key version as AAD.
 */
class KeyHierarchy(masterKey: ByteArray) {
    private val master = masterKey.copyOf()

    init {
        require(master.size == AesGcm.KEY_LEN) { "master key must be 32 bytes" }
    }

    fun masterKeyBytes(): ByteArray = master.copyOf()

    fun wipe() = master.fill(0)

    fun metadataKey(): ByteArray = Hkdf.derive(master, null, INFO_META, AesGcm.KEY_LEN)

    fun wrapFileKey(fileId: ByteArray, keyVersion: Int, fileKey: ByteArray): ByteArray =
        KeyWrap.wrap(master, fileKey, fileAad(fileId, keyVersion))

    fun unwrapFileKey(fileId: ByteArray, keyVersion: Int, wrapped: ByteArray): ByteArray =
        KeyWrap.unwrap(master, wrapped, fileAad(fileId, keyVersion))

    /** Seals small metadata (names, folder tree). [context] ties the blob to its purpose and owner. */
    fun sealMetadata(context: ByteArray, plain: ByteArray, random: SecureRandom = SecureRandom()): ByteArray {
        val key = metadataKey()
        try {
            val nonce = ByteArray(AesGcm.NONCE_LEN).also { random.nextBytes(it) }
            return nonce + AesGcm.seal(key, nonce, context, plain)
        } finally {
            key.fill(0)
        }
    }

    fun openMetadata(context: ByteArray, blob: ByteArray): ByteArray {
        if (blob.size < AesGcm.NONCE_LEN + AesGcm.TAG_LEN) throw CryptoException("metadata too short")
        val key = metadataKey()
        try {
            return AesGcm.open(
                key,
                blob.copyOfRange(0, AesGcm.NONCE_LEN),
                context,
                blob.copyOfRange(AesGcm.NONCE_LEN, blob.size),
            )
        } finally {
            key.fill(0)
        }
    }

    /** Master key wrapped for storage on Telegram or in a backup file. */
    fun wrapMasterWithRecovery(recovery: RecoveryKey): ByteArray {
        val kek = recoveryKek(recovery.secretBytes())
        try {
            return KeyWrap.wrap(kek, master, AAD_MASTER)
        } finally {
            kek.fill(0)
        }
    }

    companion object {
        private val INFO_META = "nyagro/v1/metadata".toByteArray()
        private val INFO_RECOVERY = "nyagro/v1/recovery-kek".toByteArray()
        private val SALT_RECOVERY = "nyagro/v1/recovery-salt".toByteArray()
        private val AAD_MASTER = "nyagro/v1/master".toByteArray()

        fun generate(random: SecureRandom = SecureRandom()): KeyHierarchy =
            KeyHierarchy(ByteArray(AesGcm.KEY_LEN).also { random.nextBytes(it) })

        fun recoverFromWrapped(recovery: RecoveryKey, wrappedMaster: ByteArray): KeyHierarchy {
            val kek = recoveryKek(recovery.secretBytes())
            try {
                return KeyHierarchy(KeyWrap.unwrap(kek, wrappedMaster, AAD_MASTER))
            } finally {
                kek.fill(0)
            }
        }

        fun newFileKey(random: SecureRandom = SecureRandom()): ByteArray =
            ByteArray(AesGcm.KEY_LEN).also { random.nextBytes(it) }

        private fun recoveryKek(secret: ByteArray): ByteArray =
            try {
                Hkdf.derive(secret, SALT_RECOVERY, INFO_RECOVERY, AesGcm.KEY_LEN)
            } finally {
                secret.fill(0)
            }

        private fun fileAad(fileId: ByteArray, keyVersion: Int): ByteArray =
            ByteBuffer.allocate(fileId.size + 4).put(fileId).putInt(keyVersion).array()
    }
}
