package app.nyagro.telegram

import app.nyagro.AppPrefs
import org.drinkless.tdlib.TdApi

sealed interface ChannelState {
    data object Idle : ChannelState
    data object Working : ChannelState
    data object Ready : ChannelState
    data class Failed(val message: String) : ChannelState
}

/**
 * Creates (once) the private channel that holds every encrypted file, pins the header message
 * that lets a new phone find the wrapped master key, then mutes and archives the channel.
 * Every step saves its progress, so a retry never creates a second channel or a second header.
 */
class StorageChannel(private val td: TdClient, private val prefs: AppPrefs) {

    suspend fun ensure(headerText: String) {
        var chatId = prefs.storageChatId
        if (chatId == 0L) {
            chatId = create()
            prefs.storageChatId = chatId
        } else {
            verifyExists(chatId)
        }

        if (prefs.storageHeaderMessageId == 0L) {
            val sent = td.sendTextAndAwait(chatId, headerText)
            prefs.storageHeaderMessageId = sent.id
        }
        if (!prefs.storageHeaderPinned) {
            val pin = TdApi.PinChatMessage()
            pin.chatId = chatId
            pin.messageId = prefs.storageHeaderMessageId
            pin.disableNotification = true
            pin.onlyForSelf = false
            td.call(pin)
            prefs.storageHeaderPinned = true
        }
        if (!prefs.storageQuietDone) {
            quiet(chatId)
            prefs.storageQuietDone = true
        }
    }

    private suspend fun create(): Long {
        val req = TdApi.CreateNewSupergroupChat()
        req.title = CHANNEL_TITLE
        req.isForum = false
        req.isChannel = true
        req.description = CHANNEL_DESCRIPTION
        req.messageAutoDeleteTime = 0
        req.forImport = false
        return td.call(req).id
    }

    private suspend fun verifyExists(chatId: Long) {
        try {
            val load = TdApi.LoadChats()
            load.chatList = TdApi.ChatListMain()
            load.limit = 100
            td.call(load)
        } catch (_: TdException) {
            // 404 only means every chat is already loaded.
        }
        try {
            td.call(TdApi.GetChat(chatId))
        } catch (e: TdException) {
            if (e.code == 400 || e.code == 404) {
                throw TdException(e.code, "The storage channel was not found. It may have been deleted in Telegram.")
            }
            throw e
        }
    }

    /** Cosmetic only: a failure here must not block the app. */
    private suspend fun quiet(chatId: Long) {
        try {
            val settings = TdApi.ChatNotificationSettings()
            settings.useDefaultMuteFor = false
            settings.muteFor = MUTE_FOREVER_SECONDS
            val mute = TdApi.SetChatNotificationSettings()
            mute.chatId = chatId
            mute.notificationSettings = settings
            td.call(mute)
        } catch (_: TdException) {
        }
        try {
            val archive = TdApi.AddChatToList()
            archive.chatId = chatId
            archive.chatList = TdApi.ChatListArchive()
            td.call(archive)
        } catch (_: TdException) {
        }
    }

    private companion object {
        const val CHANNEL_TITLE = "Nyagro"
        const val CHANNEL_DESCRIPTION = "Encrypted storage for the Nyagro app. Please do not delete or edit this channel."
        const val MUTE_FOREVER_SECONDS = 2_000_000_000
    }
}
