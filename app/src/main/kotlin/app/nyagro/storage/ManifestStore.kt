package app.nyagro.storage

import app.nyagro.crypto.CryptoException
import app.nyagro.crypto.KeyHierarchy
import java.io.File
import java.io.IOException

/** Local copy of every file's sealed manifest. The folder holds nothing readable without the master key. */
class ManifestStore(private val dir: File) {

    init {
        dir.mkdirs()
    }

    fun save(manifest: FileManifest, keys: KeyHierarchy): ByteArray {
        val sealed = keys.sealMetadata(context(manifest.fileIdHex), manifest.encode())
        write(File(dir, manifest.fileIdHex + EXT), sealed)
        return sealed
    }

    /**
     * Stores a sealed manifest that was downloaded from the channel. It is opened with [keys] first, so a blob
     * that is damaged, foreign or sealed with another key is rejected and nothing is written.
     */
    fun importSealed(hex: String, sealed: ByteArray, keys: KeyHierarchy): FileManifest {
        val m = FileManifest.decode(keys.openMetadata(context(hex), sealed))
        if (m.fileIdHex != hex) throw CryptoException("manifest belongs to another file")
        write(File(dir, hex + EXT), sealed)
        return m
    }

    fun readSealed(hex: String): ByteArray = File(dir, hex + EXT).readBytes()

    fun load(hex: String, keys: KeyHierarchy): FileManifest {
        val m = FileManifest.decode(keys.openMetadata(context(hex), readSealed(hex)))
        if (m.fileIdHex != hex) throw CryptoException("manifest belongs to another file")
        return m
    }

    /** Skips damaged or foreign files instead of failing the whole list. */
    fun list(keys: KeyHierarchy): List<FileManifest> =
        (dir.listFiles { f -> f.name.endsWith(EXT) } ?: emptyArray()).mapNotNull { f ->
            try {
                load(f.name.removeSuffix(EXT), keys)
            } catch (e: CryptoException) {
                null
            } catch (e: IOException) {
                null
            }
        }

    fun saveManifestMessageId(hex: String, messageId: Long) =
        write(File(dir, hex + MSG_EXT), messageId.toString().toByteArray())

    fun manifestMessageId(hex: String): Long? =
        File(dir, hex + MSG_EXT).takeIf { it.isFile }?.readText()?.trim()?.toLongOrNull()

    fun delete(hex: String) {
        File(dir, hex + EXT).delete()
        File(dir, hex + MSG_EXT).delete()
    }

    private fun write(target: File, bytes: ByteArray) {
        val tmp = File(dir, target.name + ".tmp")
        tmp.outputStream().use { it.write(bytes); it.fd.sync() }
        if (!tmp.renameTo(target)) {
            tmp.delete()
            throw IOException("could not write ${target.name}")
        }
    }

    private companion object {
        const val EXT = ".mf"
        const val MSG_EXT = ".msg"
        fun context(hex: String) = "manifest:$hex".toByteArray()
    }
}
