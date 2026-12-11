package app.nyagro.telegram

import android.content.Context
import android.os.Build
import app.nyagro.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Thin wrapper over TDLib. Owns the login state machine; the rest of the app only sees [AuthState].
 * The TDLib database is encrypted with [dbKey], which is derived from the master key.
 */
class TdClient(context: Context, private val dbKey: ByteArray) {
    private val appContext = context.applicationContext
    private val _auth = MutableStateFlow<AuthState>(AuthState.Starting)
    val auth: StateFlow<AuthState> = _auth.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var client: Client? = null
    private val sendWaiters = ConcurrentHashMap<String, CompletableDeferred<TdApi.Message>>()

    fun start() {
        if (client != null) return
        Client.execute(TdApi.SetLogVerbosityLevel(1))
        client = Client.create(Client.ResultHandler { onUpdate(it) }, null, null)
    }

    fun clearError() {
        _error.value = null
    }

    fun submitPhone(phone: String) = fire(TdApi.SetAuthenticationPhoneNumber(phone.trim(), null))

    fun submitCode(code: String) = fire(TdApi.CheckAuthenticationCode(code.trim()))

    fun submitPassword(password: String) = fire(TdApi.CheckAuthenticationPassword(password))

    fun close() {
        client?.send(TdApi.Close(), null)
    }

    suspend fun <T : TdApi.Object> call(function: TdApi.Function<T>): T {
        val c = client ?: throw IllegalStateException("TDLib not started")
        return suspendCancellableCoroutine { cont ->
            c.send(
                function,
                Client.ResultHandler { r ->
                    if (r is TdApi.Error) {
                        cont.resumeWithException(TdException(r.code, r.message))
                    } else {
                        @Suppress("UNCHECKED_CAST")
                        cont.resume(r as T)
                    }
                },
                Client.ExceptionHandler { e -> cont.resumeWithException(e) },
            )
        }
    }

    /** Sends a text message and waits until Telegram has really accepted it. Returns the final message. */
    suspend fun sendTextAndAwait(chatId: Long, text: String): TdApi.Message {
        val content = TdApi.InputMessageText()
        content.text = TdApi.FormattedText(text, arrayOf<TdApi.TextEntity>())
        return sendAndAwait(chatId, content, TEXT_TIMEOUT_MS)
    }

    /** Sends any message and waits until Telegram has really accepted it. Throws [TdException] on failure or timeout. */
    suspend fun sendAndAwait(chatId: Long, content: TdApi.InputMessageContent, timeoutMs: Long): TdApi.Message {
        val request = TdApi.SendMessage()
        request.chatId = chatId
        request.inputMessageContent = content
        val pending = call(request)
        val key = "$chatId:${pending.id}"
        try {
            return withTimeoutOrNull(timeoutMs) { waiter(chatId, pending.id).await() }
                ?: throw TdException(408, "Timed out waiting for Telegram")
        } finally {
            sendWaiters.remove(key)
        }
    }

    private fun waiter(chatId: Long, oldMessageId: Long): CompletableDeferred<TdApi.Message> =
        sendWaiters.computeIfAbsent("$chatId:$oldMessageId") { CompletableDeferred() }

    private fun fire(function: TdApi.Function<*>) {
        _error.value = null
        client?.send(
            function,
            Client.ResultHandler { r ->
                if (r is TdApi.Error) _error.value = ErrorText.friendly(r.code, r.message)
            },
        )
    }

    private fun onUpdate(obj: TdApi.Object) {
        when (obj) {
            is TdApi.UpdateAuthorizationState -> onAuthState(obj.authorizationState)
            is TdApi.UpdateMessageSendSucceeded ->
                waiter(obj.message.chatId, obj.oldMessageId).complete(obj.message)
            is TdApi.UpdateMessageSendFailed ->
                waiter(obj.message.chatId, obj.oldMessageId)
                    .completeExceptionally(TdException(obj.error.code, obj.error.message))
            else -> Unit
        }
    }

    private fun onAuthState(state: TdApi.AuthorizationState) {
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> sendParameters()
            is TdApi.AuthorizationStateWaitPhoneNumber -> _auth.value = AuthState.PhoneNeeded
            is TdApi.AuthorizationStateWaitCode -> _auth.value = AuthState.CodeNeeded(state.codeInfo.phoneNumber)
            is TdApi.AuthorizationStateWaitPassword -> _auth.value = AuthState.PasswordNeeded(state.passwordHint ?: "")
            is TdApi.AuthorizationStateReady -> _auth.value = AuthState.Ready
            is TdApi.AuthorizationStateLoggingOut,
            is TdApi.AuthorizationStateClosing,
            is TdApi.AuthorizationStateClosed -> _auth.value = AuthState.Closed
            else -> _auth.value = AuthState.Unsupported(state.javaClass.simpleName)
        }
    }

    private fun sendParameters() {
        val base = appContext.noBackupFilesDir
        val p = TdApi.SetTdlibParameters()
        p.useTestDc = false
        p.databaseDirectory = File(base, "td-db").absolutePath
        p.filesDirectory = File(base, "td-files").absolutePath
        p.databaseEncryptionKey = dbKey
        p.useFileDatabase = false
        p.useChatInfoDatabase = true
        p.useMessageDatabase = false
        p.useSecretChats = false
        p.apiId = BuildConfig.TG_API_ID
        p.apiHash = BuildConfig.TG_API_HASH
        p.systemLanguageCode = Locale.getDefault().language.ifEmpty { "en" }
        p.deviceModel = Build.MODEL
        p.systemVersion = Build.VERSION.RELEASE
        p.applicationVersion = BuildConfig.VERSION_NAME
        client?.send(p, Client.ResultHandler { r ->
            if (r is TdApi.Error) _error.value = ErrorText.friendly(r.code, r.message)
        })
    }

    private companion object {
        const val TEXT_TIMEOUT_MS = 60_000L
    }
}
