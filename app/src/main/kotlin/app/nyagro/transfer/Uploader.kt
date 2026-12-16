package app.nyagro.transfer

import app.nyagro.crypto.ChunkCodec
import app.nyagro.crypto.FrameCipher
import app.nyagro.crypto.FrameLayout
import app.nyagro.crypto.KeyHierarchy
import app.nyagro.storage.ChunkRef
import app.nyagro.storage.FileManifest
import app.nyagro.storage.JournalEntry
import app.nyagro.storage.UNKNOWN_PENDING
import app.nyagro.storage.ManifestStore
import app.nyagro.storage.ThumbStore
import app.nyagro.telegram.ErrorText
import app.nyagro.telegram.TdClient
import app.nyagro.telegram.TdException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import org.drinkless.tdlib.TdApi
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.math.min

/** What to upload. [size] must be the exact number of bytes [open] will deliver. */
class SourceFile(
    val name: String,
    val mime: String,
    val size: Long,
    /** A small JPEG preview, or null. It is sealed before it is sent. */
    val thumbnail: ByteArray? = null,
    val folder: String = "",
    val open: () -> InputStream,
)

enum class Phase { Encrypting, Uploading, Finishing }

/** Where an upload stands after a finished piece, so it can be continued if the app is closed by the system. */
class Checkpoint(
    val fileId: ByteArray,
    val noncePrefix: ByteArray,
    val wrappedKey: ByteArray,
    val refs: List<ChunkRef>,
    val prefixHash: ByteArray,
    /** The piece that is about to be sent (or may have been sent already), or -1 when nothing is in flight. */
    val pendingIndex: Int = -1,
    /** SHA-256 of that piece's plain bytes. A resumed upload must produce exactly the same bytes for it. */
    val pendingHash: ByteArray = ByteArray(0),
)

/**
 * Encrypts a file chunk by chunk and stores each chunk as one opaque document in the storage channel.
 * Chunks go up one after another, never in parallel, and every Telegram rate-limit answer is obeyed.
 * If anything fails, the chunks already sent are deleted again so no orphans stay behind.
 */
class Uploader(
    private val td: TdClient,
    private val keys: KeyHierarchy,
    private val store: ManifestStore,
    private val workDir: File,
    private val chatId: Long,
    private val random: SecureRandom = SecureRandom(),
    /** Called before each chunk. It may suspend (Pause) and is cancelled with the upload. */
    private val beforeChunk: suspend () -> Unit = {},
) {

    suspend fun upload(
        source: SourceFile,
        resume: JournalEntry? = null,
        onCheckpoint: (Checkpoint) -> Unit = {},
        onProgress: (doneBytes: Long, phase: Phase, chunk: Int, chunks: Int) -> Unit,
    ): FileManifest = withContext(Dispatchers.IO) {
        workDir.mkdirs()
        val fileId = resume?.fileId ?: ByteArray(FrameCipher.FILE_ID_LEN).also { random.nextBytes(it) }
        val prefix = resume?.noncePrefix ?: ByteArray(FrameCipher.PREFIX_LEN).also { random.nextBytes(it) }
        val dek = if (resume != null) keys.unwrapFileKey(fileId, KEY_VERSION, resume.wrappedKey) else KeyHierarchy.newFileKey(random)
        val wrappedKey = resume?.wrappedKey ?: keys.wrapFileKey(fileId, KEY_VERSION, dek)
        val layout = FrameLayout(source.size)
        val codec = ChunkCodec(FrameCipher(dek, fileId, prefix), layout)
        val digest = MessageDigest.getInstance("SHA-256")
        val refs = ArrayList<ChunkRef>()
        val hex = FileManifest.hex(fileId)
        var done = 0L
        if (resume != null) {
            // Pieces are sent one after another, so the finished ones are always 0..k-1.
            refs.addAll(resume.refs)
            refs.forEachIndexed { i, r -> require(r.index == i) { "upload journal is out of order" } }
            require(refs.size <= layout.chunkCount) { "upload journal does not match the file" }
            done = (0 until refs.size).sumOf { layout.chunkPlainLength(it) }
        }
        var manifestSaved = false
        var thumbMessageId = 0L
        try {
            source.open().use { raw ->
                val input = DigestInputStream(BufferedInputStream(raw, 1 shl 16), digest)
                if (resume != null && done > 0) {
                    // Read the bytes that were already sent, only to rebuild the file hash and to prove the file is unchanged.
                    val sink = ByteArray(1 shl 16)
                    var left = done
                    while (left > 0) {
                        val r = input.read(sink, 0, min(sink.size.toLong(), left).toInt())
                        if (r < 0) throw java.io.IOException("The file is shorter than before. Upload it again.")
                        left -= r
                    }
                    val now = (digest.clone() as MessageDigest).digest()
                    if (!MessageDigest.isEqual(now, resume.prefixHash)) {
                        throw java.io.IOException("The file changed since the upload stopped. Upload it again.")
                    }
                }
                // A journal written by an older version cannot prove what was in flight, so it is not continued.
                if (resume != null && resume.pendingIndex == UNKNOWN_PENDING) {
                    throw java.io.IOException("This upload was saved by an older version and cannot be continued. Upload the file again.")
                }
                for (chunk in refs.size until layout.chunkCount) {
                    beforeChunk()
                    val tmp = File(workDir, "$hex-$chunk.bin")
                    try {
                        onProgress(done, Phase.Encrypting, chunk, layout.chunkCount)
                        val before = (digest.clone() as MessageDigest).digest()
                        val chunkDigest = MessageDigest.getInstance("SHA-256")
                        BufferedOutputStream(FileOutputStream(tmp), 1 shl 16).use { out ->
                            codec.encryptChunk(chunk, DigestInputStream(input, chunkDigest), out)
                        }
                        val chunkHash = chunkDigest.digest()
                        // Same key and same nonce must never seal two different texts. If this piece may already be in the
                        // channel from before the stop, the file must still give exactly the same bytes for it.
                        if (resume != null && resume.pendingIndex == chunk && !MessageDigest.isEqual(chunkHash, resume.pendingHash)) {
                            throw java.io.IOException("The file changed since the upload stopped. Upload it again.")
                        }
                        // Written to the journal before sending, so a stop in the middle of sending can be checked on resume.
                        if (refs.isNotEmpty()) {
                            onCheckpoint(Checkpoint(fileId, prefix, wrappedKey, refs.toList(), before, chunk, chunkHash))
                        }
                        onProgress(done, Phase.Uploading, chunk, layout.chunkCount)
                        val sent = withRetry { td.sendAndAwait(chatId, document(tmp), CHUNK_TIMEOUT_MS) }
                        refs += ChunkRef(chunk, sent.id, tmp.length())
                        done += layout.chunkPlainLength(chunk)
                        onCheckpoint(Checkpoint(fileId, prefix, wrappedKey, refs.toList(), (digest.clone() as MessageDigest).digest()))
                    } finally {
                        tmp.delete()
                    }
                }
            }
            onProgress(done, Phase.Finishing, layout.chunkCount, layout.chunkCount)
            source.thumbnail?.let { thumb ->
                val sealedThumb = keys.sealMetadata(ThumbStore.context(hex), thumb)
                val thumbFile = File(workDir, "$hex.thumb.bin")
                try {
                    thumbFile.writeBytes(sealedThumb)
                    thumbMessageId = withRetry { td.sendAndAwait(chatId, document(thumbFile), CHUNK_TIMEOUT_MS) }.id
                } finally {
                    thumbFile.delete()
                }
            }
            val manifest = FileManifest(
                fileId = fileId,
                name = source.name,
                mime = source.mime,
                plainSize = source.size,
                createdAtMillis = System.currentTimeMillis(),
                keyVersion = KEY_VERSION,
                noncePrefix = prefix,
                frameSize = layout.frameSize,
                framesPerChunk = layout.framesPerChunk,
                wrappedKey = wrappedKey,
                sha256 = digest.digest(),
                chunks = refs.toList(),
                folder = source.folder,
                thumbMessageId = thumbMessageId,
            )
            val sealed = store.save(manifest, keys)
            manifestSaved = true
            val manifestFile = File(workDir, "$hex.manifest.bin")
            try {
                manifestFile.writeBytes(sealed)
                val sent = withRetry { td.sendAndAwait(chatId, document(manifestFile), CHUNK_TIMEOUT_MS) }
                store.saveManifestMessageId(hex, sent.id)
            } finally {
                manifestFile.delete()
            }
            manifest
        } catch (e: Throwable) {
            withContext(NonCancellable) {
                if (manifestSaved) store.delete(hex)
                deleteMessages(refs.map { it.messageId } + listOfNotNull(thumbMessageId.takeIf { it != 0L }))
            }
            throw e
        } finally {
            dek.fill(0)
        }
    }

    /**
     * Stores a changed manifest (new name or folder): sends the new sealed copy first and only then removes the
     * old one, so a valid manifest is always in the channel. Returns the saved manifest.
     */
    suspend fun replaceManifest(updated: FileManifest): FileManifest = withContext(Dispatchers.IO) {
        workDir.mkdirs()
        val hex = updated.fileIdHex
        val oldMessage = store.manifestMessageId(hex)
        val sealed = keys.sealMetadata("manifest:$hex".toByteArray(), updated.encode())
        val file = File(workDir, "$hex.manifest.bin")
        val sentId = try {
            file.writeBytes(sealed)
            withRetry { td.sendAndAwait(chatId, document(file), CHUNK_TIMEOUT_MS) }.id
        } finally {
            file.delete()
        }
        store.save(updated, keys)
        store.saveManifestMessageId(hex, sentId)
        if (oldMessage != null && oldMessage != sentId) deleteMessages(listOf(oldMessage))
        updated
    }

    private fun document(file: File): TdApi.InputMessageDocument {
        // This TDLib version nests the file and the detection flag inside InputDocument.
        val doc = TdApi.InputDocument()
        doc.document = TdApi.InputFileLocal(file.absolutePath)
        doc.disableContentTypeDetection = true
        val d = TdApi.InputMessageDocument()
        d.document = doc
        return d
    }

    private suspend fun deleteMessages(ids: List<Long>) {
        if (ids.isEmpty()) return
        try {
            val req = TdApi.DeleteMessages()
            req.chatId = chatId
            req.messageIds = ids.toLongArray()
            req.revoke = true
            td.call(req)
        } catch (_: Exception) {
            // Best effort. Leftover chunks are unreadable without the key anyway.
        }
    }

    /** Obeys Telegram's "retry after N seconds" and retries brief network trouble with growing pauses. */
    private suspend fun <T> withRetry(block: suspend () -> T): T {
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (e: TdException) {
                attempt++
                val wait = ErrorText.retryAfterSeconds(e.message ?: "")
                if (wait != null && attempt <= MAX_RATE_RETRIES) {
                    delay((wait + 1) * 1000L)
                } else if (isTransient(e) && attempt <= MAX_NETWORK_RETRIES) {
                    delay(min(30_000L, 1000L shl attempt) + random.nextInt(500))
                } else {
                    throw e
                }
            }
        }
    }

    private fun isTransient(e: TdException): Boolean =
        e.code == 408 || e.code == 500 || e.code == 502 || e.code == 503 || e.code == 504

    private companion object {
        const val KEY_VERSION = 1
        const val CHUNK_TIMEOUT_MS = 15 * 60 * 1000L
        const val MAX_RATE_RETRIES = 8
        const val MAX_NETWORK_RETRIES = 5
    }
}
