package app.nyagro.transfer

import app.nyagro.crypto.ChunkCodec
import app.nyagro.crypto.CryptoException
import app.nyagro.crypto.FrameCipher
import app.nyagro.crypto.KeyHierarchy
import app.nyagro.storage.FileManifest
import app.nyagro.telegram.TdClient
import app.nyagro.telegram.TdException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap

/**
 * Lets the player read any byte range of a stored file without downloading all of it.
 *
 * The file is stored as 16 MB encrypted chunks. When the player asks for a byte, the chunk that holds it is
 * fetched from the channel, decrypted on this phone (every 1 MiB frame is checked by its own AES-GCM tag) and kept
 * in a private temporary folder. The next chunk is fetched ahead of time. Seeking to any point fetches only the
 * chunk that is needed. Old chunks are removed when the folder grows past [limitBytes], and everything is removed
 * when playback closes.
 *
 * Because the file is not read from start to end, the whole-file checksum of a normal download is not checked here.
 * Every frame is still authenticated, so changed or reordered data is rejected.
 */
class StreamSource private constructor(
    private val td: TdClient,
    private val chatId: Long,
    private val manifest: FileManifest,
    private val dek: ByteArray,
    private val dir: File,
    private val limitBytes: Long,
) {
    val size: Long = manifest.plainSize
    private val layout = manifest.layout()
    private val codec = ChunkCodec(FrameCipher(dek, manifest.fileId, manifest.noncePrefix, manifest.keyVersion), layout)
    private val refs = manifest.chunks.associateBy { it.index }
    private val locks = ConcurrentHashMap<Int, Mutex>()
    private val ahead = ConcurrentHashMap.newKeySet<Int>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val chunkPlain = layout.framesPerChunk.toLong() * layout.frameSize

    @Volatile
    private var closed = false
    private var openIndex = -1
    private var openFile: RandomAccessFile? = null

    private fun chunkFile(i: Int) = File(dir, "c$i.bin")

    /** Makes sure chunk [i] is decrypted on this phone and returns its temporary file. */
    suspend fun ensureChunk(i: Int): File {
        val file = chunkFile(i)
        val expected = layout.chunkPlainLength(i)
        val lock = locks.getOrPut(i) { Mutex() }
        return lock.withLock {
            if (file.isFile && file.length() == expected) return@withLock file
            if (closed) throw IOException("Playback was closed.")
            trim(i)
            dir.mkdirs()
            val ref = refs[i] ?: throw CryptoException("chunk $i is missing from the file record")
            val part = File(dir, "c$i.part")
            val remote = fetch(locate(ref.messageId))
            try {
                val cipherFile = File(remote.local.path)
                if (cipherFile.length() != layout.chunkCipherLength(i)) throw CryptoException("chunk $i has the wrong size")
                withContext(Dispatchers.IO) {
                    BufferedInputStream(FileInputStream(cipherFile), 1 shl 16).use { input ->
                        BufferedOutputStream(FileOutputStream(part), 1 shl 16).use { out -> codec.decryptChunk(i, input, out) }
                    }
                }
                if (!part.renameTo(file)) throw IOException("Could not store the decrypted piece.")
            } catch (e: Exception) {
                part.delete()
                throw e
            } finally {
                forget(remote.id)
            }
            file
        }
    }

    /** Reads up to [len] bytes at [position]. Returns -1 at the end of the file. Called by the player's loading thread. */
    @Synchronized
    fun read(position: Long, buf: ByteArray, off: Int, len: Int): Int {
        if (closed) throw IOException("Playback was closed.")
        if (position >= size) return -1
        val i = (position / chunkPlain).toInt()
        val chunkLen = layout.chunkPlainLength(i)
        val inChunk = position - i * chunkPlain
        if (openIndex != i || openFile == null) {
            openFile?.close()
            openFile = null
            val f = try {
                runBlocking { ensureChunk(i) }
            } catch (e: IOException) {
                throw e
            } catch (e: Exception) {
                throw IOException(e.message ?: "Could not fetch this part of the file.", e)
            }
            openFile = RandomAccessFile(f, "r")
            openIndex = i
        }
        val raf = openFile ?: return -1
        raf.seek(inChunk)
        val n = minOf(len.toLong(), chunkLen - inChunk).toInt()
        val r = raf.read(buf, off, n)
        if (inChunk > chunkLen / 2 && i + 1 < layout.chunkCount && ahead.add(i + 1)) {
            scope.launch {
                try {
                    ensureChunk(i + 1)
                } catch (_: Exception) {
                    ahead.remove(i + 1)
                }
            }
        }
        return r
    }

    /** Keeps the temporary folder under the limit by removing the oldest pieces, never the ones in use. */
    private fun trim(keep: Int) {
        val files = dir.listFiles()?.filter { it.name.endsWith(".bin") } ?: return
        var total = files.sumOf { it.length() }
        if (total <= limitBytes) return
        for (f in files.sortedBy { it.lastModified() }) {
            val idx = f.name.removePrefix("c").removeSuffix(".bin").toIntOrNull() ?: continue
            if (idx == keep || idx == keep + 1 || idx == openIndex) continue
            total -= f.length()
            f.delete()
            ahead.remove(idx)
            if (total <= limitBytes) break
        }
    }

    @Synchronized
    fun close() {
        if (closed) return
        closed = true
        scope.cancel()
        try {
            openFile?.close()
        } catch (_: Exception) {
        }
        openFile = null
        dek.fill(0)
        dir.deleteRecursively()
    }

    private suspend fun locate(messageId: Long): TdApi.File {
        val req = TdApi.GetMessage()
        req.chatId = chatId
        req.messageId = messageId
        val msg = withTdRetry { td.call(req) }
        val content = msg.content
        if (content !is TdApi.MessageDocument) throw TdException(404, "A stored part is missing in the channel.")
        return content.document.document
    }

    private suspend fun fetch(file: TdApi.File): TdApi.File {
        val req = TdApi.DownloadFile()
        req.fileId = file.id
        req.priority = 24
        req.offset = 0
        req.limit = 0
        req.synchronous = true
        val got = withTdRetry { td.call(req) }
        if (!got.local.isDownloadingCompleted) throw TdException(500, "Download did not finish.")
        return got
    }

    private suspend fun forget(fileId: Int) = withContext(NonCancellable) {
        try {
            val req = TdApi.DeleteFile()
            req.fileId = fileId
            td.call(req)
        } catch (_: Exception) {
        }
    }

    companion object {
        const val DEFAULT_LIMIT = 2L * 1024 * 1024 * 1024

        fun open(td: TdClient, keys: KeyHierarchy, chatId: Long, manifest: FileManifest, dir: File, limitBytes: Long = DEFAULT_LIMIT): StreamSource {
            if (!manifest.isComplete()) throw CryptoException("manifest is missing chunks")
            if (manifest.plainSize <= 0) throw IOException("This file is empty.")
            val dek = keys.unwrapFileKey(manifest.fileId, manifest.keyVersion, manifest.wrappedKey)
            dir.mkdirs()
            return StreamSource(td, chatId, manifest, dek, dir, limitBytes)
        }
    }
}
