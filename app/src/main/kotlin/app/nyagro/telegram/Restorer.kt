package app.nyagro.telegram

import app.nyagro.crypto.ChannelHeader
import app.nyagro.crypto.CryptoException
import app.nyagro.crypto.KeyHierarchy
import app.nyagro.storage.ManifestStore
import app.nyagro.transfer.withTdRetry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import java.io.File

/** Finds an existing Nyagro storage channel in this Telegram account and reads its file list back. */
class Restorer(private val td: TdClient) {

    /** A channel whose pinned header is a Nyagro header. [wrappedMaster] is useless without the recovery key. */
    class Candidate(val chatId: Long, val headerMessageId: Long, val wrappedMaster: ByteArray)

    /** Looks through the main and archived chats. Returns the newest matching channel, or null. */
    suspend fun findHeader(): Candidate? {
        var best: Candidate? = null
        var bestDate = 0
        for (list in listOf<() -> TdApi.ChatList>({ TdApi.ChatListMain() }, { TdApi.ChatListArchive() })) {
            loadAll(list)
            val chats = try {
                val req = TdApi.GetChats()
                req.chatList = list()
                req.limit = MAX_CHATS
                withTdRetry { td.call(req) }
            } catch (e: TdException) {
                continue
            }
            for (id in chats.chatIds) {
                try {
                    val chat = td.call(TdApi.GetChat(id))
                    if (chat.title != CHANNEL_TITLE) continue
                    val pin = TdApi.GetChatPinnedMessage()
                    pin.chatId = id
                    val msg = td.call(pin)
                    val content = msg.content as? TdApi.MessageText ?: continue
                    val wrapped = ChannelHeader.decode(content.text.text) ?: continue
                    if (best == null || msg.date > bestDate) {
                        best = Candidate(id, msg.id, wrapped)
                        bestDate = msg.date
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Not our channel, or it cannot be read: keep looking.
                }
            }
        }
        return best
    }

    /**
     * Reads every sealed manifest document in the channel and stores the ones that open with [keys].
     * Returns how many files were restored. Safe to run again: it only rewrites the same local files.
     */
    suspend fun importManifests(
        chatId: Long,
        keys: KeyHierarchy,
        store: ManifestStore,
        onFound: (Int) -> Unit,
    ): Int {
        var found = 0
        var from = 0L
        var emptyRetries = 0
        val seen = HashSet<String>()
        while (true) {
            val req = TdApi.GetChatHistory()
            req.chatId = chatId
            req.fromMessageId = from
            req.offset = 0
            req.limit = PAGE
            req.onlyLocal = false
            val page = withTdRetry { td.call(req) }
            if (page.messages.isEmpty()) {
                // The first answer can be empty while Telegram is still loading the history.
                if (from == 0L && emptyRetries < 2) {
                    emptyRetries++
                    delay(1000)
                    continue
                }
                break
            }
            for (msg in page.messages) {
                val doc = (msg.content as? TdApi.MessageDocument)?.document ?: continue
                val name = doc.fileName
                if (!name.endsWith(MANIFEST_SUFFIX)) continue
                val hex = name.removeSuffix(MANIFEST_SUFFIX)
                if (hex.length != 32 || !hex.all { it in '0'..'9' || it in 'a'..'f' }) continue
                // History is newest first. A moved or renamed file has several manifests; only the newest counts.
                if (hex in seen) continue
                if (importOne(msg.id, doc.document, hex, keys, store)) {
                    seen += hex
                    found++
                    onFound(found)
                }
            }
            from = page.messages.last().id
        }
        return found
    }

    private suspend fun importOne(messageId: Long, file: TdApi.File, hex: String, keys: KeyHierarchy, store: ManifestStore): Boolean {
        val dl = TdApi.DownloadFile()
        dl.fileId = file.id
        dl.priority = 16
        dl.offset = 0
        dl.limit = 0
        dl.synchronous = true
        val got = withTdRetry { td.call(dl) }
        try {
            if (!got.local.isDownloadingCompleted) return false
            val sealed = File(got.local.path).readBytes()
            try {
                store.importSealed(hex, sealed, keys)
            } catch (e: CryptoException) {
                return false // Not sealed with this key: not ours.
            }
            store.saveManifestMessageId(hex, messageId)
            return true
        } finally {
            withContext(NonCancellable) {
                try {
                    val del = TdApi.DeleteFile()
                    del.fileId = got.id
                    td.call(del)
                } catch (_: Exception) {
                }
            }
        }
    }

    /** TDLib answers 404 once everything is loaded. */
    private suspend fun loadAll(list: () -> TdApi.ChatList) {
        repeat(MAX_LOADS) {
            try {
                val load = TdApi.LoadChats()
                load.chatList = list()
                load.limit = 100
                td.call(load)
            } catch (e: TdException) {
                return
            }
        }
    }

    private companion object {
        const val CHANNEL_TITLE = "Nyagro"
        const val MANIFEST_SUFFIX = ".manifest.bin"
        const val MAX_CHATS = 1000
        const val MAX_LOADS = 20
        const val PAGE = 100
    }
}
