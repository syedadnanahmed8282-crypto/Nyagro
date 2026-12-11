package app.nyagro.storage

import app.nyagro.crypto.CryptoException
import app.nyagro.crypto.FrameLayout
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/** One uploaded piece of a file: which Telegram message holds it. */
data class ChunkRef(val index: Int, val messageId: Long, val cipherSize: Long)

/**
 * Everything needed to find, unlock and rebuild one file. It is sealed with the metadata key before it is
 * stored anywhere, so Telegram only ever sees random bytes. Layout is a plain binary format, no JSON.
 */
class FileManifest(
    val fileId: ByteArray,
    val name: String,
    val mime: String,
    val plainSize: Long,
    val createdAtMillis: Long,
    val keyVersion: Int,
    val noncePrefix: ByteArray,
    val frameSize: Int,
    val framesPerChunk: Int,
    val wrappedKey: ByteArray,
    val sha256: ByteArray,
    val chunks: List<ChunkRef>,
) {
    init {
        require(fileId.size == 16 && noncePrefix.size == 4 && sha256.size == 32) { "bad manifest field sizes" }
    }

    val fileIdHex: String get() = hex(fileId)
    fun layout() = FrameLayout(plainSize, frameSize, framesPerChunk)
    fun isComplete(): Boolean = chunks.map { it.index }.toSet() == (0 until layout().chunkCount).toSet()

    fun encode(): ByteArray {
        val bos = ByteArrayOutputStream()
        DataOutputStream(bos).use { o ->
            o.writeInt(MAGIC)
            o.writeByte(VERSION)
            o.write(fileId)
            o.writeInt(keyVersion)
            o.write(noncePrefix)
            o.writeInt(frameSize)
            o.writeInt(framesPerChunk)
            o.writeLong(plainSize)
            o.writeLong(createdAtMillis)
            block(o, name.toByteArray(Charsets.UTF_8))
            block(o, mime.toByteArray(Charsets.UTF_8))
            block(o, wrappedKey)
            o.write(sha256)
            o.writeInt(chunks.size)
            for (c in chunks) {
                o.writeInt(c.index)
                o.writeLong(c.messageId)
                o.writeLong(c.cipherSize)
            }
        }
        return bos.toByteArray()
    }

    companion object {
        private const val MAGIC = 0x4E594D46 // "NYMF"
        private const val VERSION = 1
        private const val MAX_BLOCK = 64 * 1024
        private const val MAX_CHUNKS = 1_000_000

        fun decode(bytes: ByteArray): FileManifest {
            try {
                DataInputStream(ByteArrayInputStream(bytes)).use { i ->
                    if (i.readInt() != MAGIC) throw CryptoException("not a manifest")
                    if (i.readUnsignedByte() != VERSION) throw CryptoException("unsupported manifest version")
                    val fileId = ByteArray(16).also { i.readFully(it) }
                    val keyVersion = i.readInt()
                    val prefix = ByteArray(4).also { i.readFully(it) }
                    val frameSize = i.readInt()
                    val perChunk = i.readInt()
                    val plainSize = i.readLong()
                    val created = i.readLong()
                    val name = String(readBlock(i), Charsets.UTF_8)
                    val mime = String(readBlock(i), Charsets.UTF_8)
                    val wrapped = readBlock(i)
                    val sha = ByteArray(32).also { i.readFully(it) }
                    val n = i.readInt()
                    if (n < 0 || n > MAX_CHUNKS) throw CryptoException("bad chunk count")
                    val chunks = ArrayList<ChunkRef>(n)
                    repeat(n) { chunks += ChunkRef(i.readInt(), i.readLong(), i.readLong()) }
                    if (i.available() != 0) throw CryptoException("trailing bytes in manifest")
                    return FileManifest(fileId, name, mime, plainSize, created, keyVersion, prefix, frameSize, perChunk, wrapped, sha, chunks)
                }
            } catch (e: IOException) {
                throw CryptoException("manifest damaged", e)
            } catch (e: IllegalArgumentException) {
                throw CryptoException("manifest damaged", e)
            }
        }

        private fun block(o: DataOutputStream, data: ByteArray) {
            require(data.size <= MAX_BLOCK) { "block too large" }
            o.writeInt(data.size)
            o.write(data)
        }

        private fun readBlock(i: DataInputStream): ByteArray {
            val n = i.readInt()
            if (n < 0 || n > MAX_BLOCK) throw CryptoException("bad block size")
            return ByteArray(n).also { i.readFully(it) }
        }

        fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }
    }
}
