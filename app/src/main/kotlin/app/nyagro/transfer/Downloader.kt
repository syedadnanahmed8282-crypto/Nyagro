package app.nyagro.transfer

import app.nyagro.crypto.ChunkCodec
import app.nyagro.crypto.CryptoException
import app.nyagro.crypto.FrameCipher
import app.nyagro.crypto.KeyHierarchy
import app.nyagro.storage.FileManifest
import app.nyagro.telegram.TdClient
import app.nyagro.telegram.TdException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.security.DigestOutputStream
import java.security.MessageDigest

/**
 * Fetches the encrypted chunks of one file from the storage channel one at a time, decrypts each on the phone,
 * writes the plaintext straight to [out] and finally checks the whole-file SHA-256 from the manifest.
 * Nothing decrypted is kept in a cache file.
 */
class Downloader(
    private val td: TdClient,
    private val keys: KeyHierarchy,
    private val chatId: Long,
) {

    suspend fun download(
        manifest: FileManifest,
        out: OutputStream,
        onProgress: (doneBytes: Long) -> Unit,
    ) = withContext(Dispatchers.IO) {
        if (!manifest.isComplete()) throw CryptoException("manifest is missing chunks")
        val layout = manifest.layout()
        val dek = keys.unwrapFileKey(manifest.fileId, manifest.keyVersion, manifest.wrappedKey)
        try {
            val codec = ChunkCodec(FrameCipher(dek, manifest.fileId, manifest.noncePrefix, manifest.keyVersion), layout)
            val digest = MessageDigest.getInstance("SHA-256")
            val sink = DigestOutputStream(out, digest)
            var done = 0L
            for (ref in manifest.chunks.sortedBy { it.index }) {
                val file = locate(ref.messageId)
                val local = fetch(file)
                try {
                    val path = local.local.path
                    val f = File(path)
                    if (f.length() != layout.chunkCipherLength(ref.index)) {
                        throw CryptoException("chunk ${ref.index} has the wrong size")
                    }
                    BufferedInputStream(FileInputStream(f), 1 shl 16).use { input ->
                        codec.decryptChunk(ref.index, input, sink)
                    }
                } finally {
                    forget(local.id)
                }
                done += layout.chunkPlainLength(ref.index)
                onProgress(done)
            }
            sink.flush()
            if (!MessageDigest.isEqual(digest.digest(), manifest.sha256)) {
                throw CryptoException("file checksum does not match")
            }
        } finally {
            dek.fill(0)
        }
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
        req.priority = 16
        req.offset = 0
        req.limit = 0
        req.synchronous = true
        val got = withTdRetry { td.call(req) }
        if (!got.local.isDownloadingCompleted) throw TdException(500, "Download did not finish.")
        return got
    }

    /** Removes TDLib's cached copy of an encrypted chunk. Best effort. */
    private suspend fun forget(fileId: Int) = withContext(NonCancellable) {
        try {
            val req = TdApi.DeleteFile()
            req.fileId = fileId
            td.call(req)
        } catch (_: Exception) {
        }
    }
}
