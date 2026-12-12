package app.nyagro.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Keeps the 32-byte master key on this device, encrypted by a non-exportable AES key that lives
 * in the Android Keystore. The ciphertext sits in the app-private files dir (excluded from backups).
 */
class LocalKeyVault(context: Context) {
    private val dir: File = context.applicationContext.filesDir
    private val masterFile = File(dir, "master.key.enc")
    private val recoveryWrapFile = File(dir, "master.recovery.wrap")
    private val dbSeedFile = File(dir, "tdlib.seed.enc")

    fun hasMasterKey(): Boolean = masterFile.isFile

    fun store(masterKey: ByteArray) = seal(masterFile, masterKey)

    /** Returns null when nothing is stored. Throws if the Keystore key is gone or the file was altered. */
    fun load(): ByteArray? = unseal(masterFile)

    /**
     * The secret the local Telegram database key is derived from. Normally absent, and then the master key is used.
     * It is set when a recovery replaces the master key, so the already-encrypted Telegram database stays readable.
     */
    fun hasDbSeed(): Boolean = dbSeedFile.isFile

    fun storeDbSeed(seed: ByteArray) = seal(dbSeedFile, seed)

    fun loadDbSeed(): ByteArray? = unseal(dbSeedFile)

    private fun seal(target: File, secret: ByteArray) {
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.ENCRYPT_MODE, wrappingKey())
        c.updateAAD(AAD)
        val iv = c.iv
        val ct = c.doFinal(secret)
        writeAtomically(target, byteArrayOf(FORMAT, iv.size.toByte()) + iv + ct)
    }

    private fun unseal(source: File): ByteArray? {
        if (!source.isFile) return null
        val data = source.readBytes()
        require(data.size > 2 && data[0] == FORMAT) { "unknown vault format" }
        val ivLen = data[1].toInt() and 0xFF
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.DECRYPT_MODE, wrappingKey(), GCMParameterSpec(128, data.copyOfRange(2, 2 + ivLen)))
        c.updateAAD(AAD)
        return c.doFinal(data, 2 + ivLen, data.size - 2 - ivLen)
    }

    /** The master key wrapped by the recovery key. Already encrypted; kept so it can be uploaded later. */
    fun storeRecoveryWrap(blob: ByteArray) = writeAtomically(recoveryWrapFile, blob)

    fun loadRecoveryWrap(): ByteArray? = if (recoveryWrapFile.isFile) recoveryWrapFile.readBytes() else null

    fun clear() {
        masterFile.delete()
        recoveryWrapFile.delete()
        dbSeedFile.delete()
        val ks = KeyStore.getInstance(PROVIDER).apply { load(null) }
        if (ks.containsAlias(ALIAS)) ks.deleteEntry(ALIAS)
    }

    private fun wrappingKey(): SecretKey {
        val ks = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private fun writeAtomically(target: File, bytes: ByteArray) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.outputStream().use { out ->
            out.write(bytes)
            out.fd.sync()
        }
        if (!tmp.renameTo(target)) {
            tmp.delete()
            throw java.io.IOException("could not write ${target.name}")
        }
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "nyagro.local.wrap.v1"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val FORMAT: Byte = 1
        val AAD = "nyagro/v1/local-master".toByteArray()
    }
}
