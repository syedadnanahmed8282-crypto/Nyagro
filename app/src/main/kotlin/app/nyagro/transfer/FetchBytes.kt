package app.nyagro.transfer

import app.nyagro.telegram.TdClient
import app.nyagro.telegram.TdException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import java.io.File

/** Downloads one small document from the channel into memory (a sealed thumbnail, say) and drops TDLib's copy. */
suspend fun TdClient.fetchDocument(chatId: Long, messageId: Long): ByteArray {
    val get = TdApi.GetMessage()
    get.chatId = chatId
    get.messageId = messageId
    val msg = withTdRetry { call(get) }
    val content = msg.content as? TdApi.MessageDocument ?: throw TdException(404, "A stored part is missing in the channel.")
    val dl = TdApi.DownloadFile()
    dl.fileId = content.document.document.id
    dl.priority = 8
    dl.offset = 0
    dl.limit = 0
    dl.synchronous = true
    val got = withTdRetry { call(dl) }
    try {
        if (!got.local.isDownloadingCompleted) throw TdException(500, "Download did not finish.")
        return withContext(Dispatchers.IO) { File(got.local.path).readBytes() }
    } finally {
        withContext(NonCancellable) {
            try {
                val del = TdApi.DeleteFile()
                del.fileId = got.id
                call(del)
            } catch (_: Exception) {
            }
        }
    }
}
