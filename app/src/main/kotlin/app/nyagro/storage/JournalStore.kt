package app.nyagro.storage

import app.nyagro.crypto.KeyHierarchy
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/**
 * What is needed to continue an upload after the app was closed by the system: the pieces already sent,
 * the sealed file key, and where the file came from. Everything is sealed with the metadata key before it
 * is written, so the folder holds nothing readable without the master key.
 */
class JournalEntry(
    val fileId: ByteArray,
    val noncePrefix: ByteArray,
    val wrappedKey: ByteArray,
    val refs: List<ChunkRef>,
    /** SHA-256 of the plain bytes already sent. A changed source file is caught by comparing it. */
    val prefixHash: ByteArray,
    val name: String,
    val mime: String,
    val size: Long,
    val folder: String,
    val uri: String,
    /** The piece in flight when this was written, -1 for none, [UNKNOWN_PENDING] for a journal of an older version. */
    val pendingIndex: Int = -1,
    val pendingHash: ByteArray = ByteArray(0),
) {
    val hex: String get() = FileManifest.hex(fileId)
}

/** Marks a journal written before pieces in flight were recorded. It is not continued. */
const val UNKNOWN_PENDING = -2

class JournalStore(private val dir: File) {

    init {
        dir.mkdirs()
    }

    fun save(entry: JournalEntry, keys: KeyHierarchy) {
        val sealed = keys.sealMetadata(context(entry.hex), encode(entry))
        val target = File(dir, entry.hex + EXT)
        val tmp = File(dir, entry.hex + EXT + ".tmp")
        tmp.outputStream().use { it.write(sealed); it.fd.sync() }
        if (!tmp.renameTo(target)) {
            tmp.delete()
            throw IOException("could not write the upload journal")
        }
    }

    /** Entries that cannot be opened (damaged or from another key) are removed. */
    fun list(keys: KeyHierarchy): List<JournalEntry> =
        (dir.listFiles { f -> f.name.endsWith(EXT) } ?: emptyArray()).mapNotNull { f ->
            val hex = f.name.removeSuffix(EXT)
            try {
                val e = decode(keys.openMetadata(context(hex), f.readBytes()))
                if (e.hex == hex) e else { f.delete(); null }
            } catch (e: Exception) {
                f.delete()
                null
            }
        }

    fun delete(hex: String) {
        File(dir, hex + EXT).delete()
        File(dir, hex + EXT + ".tmp").delete()
    }

    private fun encode(e: JournalEntry): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { o ->
            o.writeByte(VERSION)
            writeBytes(o, e.fileId)
            writeBytes(o, e.noncePrefix)
            writeBytes(o, e.wrappedKey)
            writeBytes(o, e.prefixHash)
            o.writeInt(e.refs.size)
            e.refs.forEach { o.writeInt(it.index); o.writeLong(it.messageId); o.writeLong(it.cipherSize) }
            o.writeUTF(e.name)
            o.writeUTF(e.mime)
            o.writeLong(e.size)
            o.writeUTF(e.folder)
            writeBytes(o, e.uri.toByteArray(Charsets.UTF_8))
            o.writeInt(e.pendingIndex)
            writeBytes(o, e.pendingHash)
        }
        return bytes.toByteArray()
    }

    private fun decode(data: ByteArray): JournalEntry {
        DataInputStream(ByteArrayInputStream(data)).use { i ->
            val version = i.readUnsignedByte()
            if (version != VERSION && version != 1) throw IOException("unknown journal version")
            val fileId = readBytes(i)
            val prefix = readBytes(i)
            val wrapped = readBytes(i)
            val hash = readBytes(i)
            val n = i.readInt()
            if (n < 0 || n > 100_000) throw IOException("bad journal")
            val refs = ArrayList<ChunkRef>(n)
            repeat(n) { refs += ChunkRef(i.readInt(), i.readLong(), i.readLong()) }
            val name = i.readUTF()
            val mime = i.readUTF()
            val size = i.readLong()
            val folder = i.readUTF()
            val uri = String(readBytes(i), Charsets.UTF_8)
            if (version == 1) return JournalEntry(fileId, prefix, wrapped, refs, hash, name, mime, size, folder, uri, UNKNOWN_PENDING)
            val pendingIndex = i.readInt()
            val pendingHash = readBytes(i)
            return JournalEntry(fileId, prefix, wrapped, refs, hash, name, mime, size, folder, uri, pendingIndex, pendingHash)
        }
    }

    private fun writeBytes(o: DataOutputStream, b: ByteArray) {
        o.writeInt(b.size)
        o.write(b)
    }

    private fun readBytes(i: DataInputStream): ByteArray {
        val n = i.readInt()
        if (n < 0 || n > 1_000_000) throw IOException("bad journal")
        return ByteArray(n).also { i.readFully(it) }
    }

    private companion object {
        const val EXT = ".jr"
        const val VERSION = 2
        fun context(hex: String) = "journal:$hex".toByteArray()
    }
}
