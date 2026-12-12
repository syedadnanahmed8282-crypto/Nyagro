package app.nyagro

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.nyagro.crypto.ChannelHeader
import app.nyagro.crypto.Hkdf
import app.nyagro.crypto.KeyHierarchy
import app.nyagro.crypto.RecoveryKey
import app.nyagro.security.LocalKeyVault
import app.nyagro.storage.ManifestStore
import app.nyagro.telegram.AuthState
import app.nyagro.telegram.ChannelState
import app.nyagro.telegram.ErrorText
import app.nyagro.telegram.StorageChannel
import app.nyagro.telegram.TdClient
import app.nyagro.telegram.TdException
import app.nyagro.transfer.FileItem
import app.nyagro.crypto.InvalidRecoveryKeyException
import app.nyagro.telegram.ChannelMissingException
import app.nyagro.ui.home.ViewerState
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import app.nyagro.telegram.Restorer
import app.nyagro.ui.restore.RestoreState
import app.nyagro.transfer.Downloader
import app.nyagro.transfer.Phase
import app.nyagro.transfer.SourceFile
import app.nyagro.transfer.TransferService
import app.nyagro.transfer.UploadItem
import app.nyagro.transfer.UploadStatus
import app.nyagro.transfer.Uploader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.util.UUID
import org.drinkless.tdlib.TdApi

enum class Stage { Splash, Onboarding, Login, Restore, Recovery, Permission, Home }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val vault = LocalKeyVault(app)
    private val prefs = AppPrefs(app)

    var stage by mutableStateOf(Stage.Splash)
        private set

    /** Shown during recovery setup, held in memory only. */
    var recoveryText by mutableStateOf<String?>(null)
        private set

    private val _auth = MutableStateFlow<AuthState>(AuthState.Starting)
    val authState: StateFlow<AuthState> = _auth.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _accountName = MutableStateFlow<String?>(null)
    val accountName: StateFlow<String?> = _accountName.asStateFlow()

    private val _channel = MutableStateFlow<ChannelState>(ChannelState.Idle)
    val channelState: StateFlow<ChannelState> = _channel.asStateFlow()

    private val _uploads = MutableStateFlow<List<UploadItem>>(emptyList())
    val uploads: StateFlow<List<UploadItem>> = _uploads.asStateFlow()

    private val _files = MutableStateFlow<List<FileItem>>(emptyList())
    val files: StateFlow<List<FileItem>> = _files.asStateFlow()

    private val _restore = MutableStateFlow<RestoreState>(RestoreState.AskKey())
    val restore: StateFlow<RestoreState> = _restore.asStateFlow()
    private var pendingRestore: Restorer.Candidate? = null

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()
    fun dismissNotice() { _notice.value = null }

    private val _viewer = MutableStateFlow<ViewerState?>(null)
    val viewer: StateFlow<ViewerState?> = _viewer.asStateFlow()
    private var viewerJob: Job? = null

    /** True while the person is making a new recovery key for an already-working storage. */
    var rotating by mutableStateOf(false)
        private set

    private var td: TdClient? = null
    private var authJob: Job? = null
    private var errorJob: Job? = null
    private var keys: KeyHierarchy? = null
    private val uploadMutex = Mutex()
    private var pendingWrap: ByteArray? = null

    // ---- first run flow: Splash, Onboarding, Login, Recovery, Permission, Home ----

    fun onSplashFinished() {
        if (!prefs.onboardingDone) stage = Stage.Onboarding else beginLogin()
    }

    fun onOnboardingFinished() {
        prefs.onboardingDone = true
        beginLogin()
    }

    private fun beginLogin() {
        stage = Stage.Login
        try {
            ensureMasterKey()
        } catch (e: Exception) {
            _auth.value = AuthState.Unsupported("secure storage: ${e.message}")
            return
        }
        startTelegram()
    }

    /** Back from the code or password step: close this Telegram session and start a fresh one at the phone step. */
    fun changeNumber() {
        val old = td ?: return
        td = null
        authJob?.cancel()
        errorJob?.cancel()
        _error.value = null
        _auth.value = AuthState.Starting
        viewModelScope.launch {
            old.close()
            // The new client must not open the database while the old one is still closing.
            withTimeoutOrNull(10_000) { old.auth.first { it is AuthState.Closed } }
            startTelegram()
        }
    }

    private fun ensureMasterKey() {
        if (vault.hasMasterKey()) return
        val keys = KeyHierarchy.generate()
        vault.store(keys.masterKeyBytes())
        keys.wipe()
    }

    private fun startTelegram() {
        if (td != null) return
        if (BuildConfig.TG_API_ID == 0 || BuildConfig.TG_API_HASH.isEmpty()) {
            _auth.value = AuthState.MissingApiKeys
            return
        }
        // After a recovery the database keeps the secret it was created with (see LocalKeyVault.hasDbSeed).
        val master = vault.loadDbSeed() ?: vault.load() ?: return
        val dbKey = try {
            Hkdf.derive(master, null, "nyagro/v1/tdlib-db".toByteArray(), 32)
        } finally {
            master.fill(0)
        }
        val client = TdClient(getApplication(), dbKey)
        td = client
        authJob = viewModelScope.launch {
            client.auth.collect { state ->
                _auth.value = state
                if (state is AuthState.Ready) onTelegramReady(client)
            }
        }
        errorJob = viewModelScope.launch { client.error.collect { _error.value = it } }
        client.start()
    }

    private suspend fun onTelegramReady(client: TdClient) {
        if (stage != Stage.Login) return
        if (_accountName.value == null) {
            _accountName.value = try {
                val me: TdApi.User = client.call(TdApi.GetMe())
                listOf(me.firstName, me.lastName).filter { it.isNotBlank() }.joinToString(" ")
            } catch (e: TdException) {
                ""
            }
        }
        refreshFiles()
        if (prefs.recoveryConfirmed) {
            proceedAfterRecovery()
        } else {
            // A new phone: look for storage this Telegram account already has before making a new one.
            val existing = try {
                Restorer(client).findHeader()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (existing != null) {
                pendingRestore = existing
                _restore.value = RestoreState.AskKey()
                stage = Stage.Restore
                return
            }
            try {
                prepareRecovery()
                stage = Stage.Recovery
            } catch (e: Exception) {
                _auth.value = AuthState.Unsupported("recovery key: ${e.message}")
            }
        }
    }

    // ---- new recovery key for working storage ----

    fun startNewRecoveryKey() {
        if (_channel.value != ChannelState.Ready) return
        try {
            prepareRecovery()
            rotating = true
            stage = Stage.Recovery
        } catch (e: Exception) {
            _notice.value = "Could not create a new recovery key: ${e.message}"
        }
    }

    fun cancelRotation() {
        if (!rotating) return
        rotating = false
        pendingWrap?.fill(0)
        pendingWrap = null
        recoveryText = null
        stage = Stage.Home
    }

    /**
     * Sends the new header and pins it before the old one is removed, so a valid header exists at every moment.
     * The saved wrap and header id change only after the new header is pinned.
     */
    private suspend fun replaceHeader(wrap: ByteArray) {
        val client = td
        if (client == null) {
            _notice.value = "Not connected to Telegram. Your old recovery key still works. Try again later."
            return
        }
        try {
            val chat = prefs.storageChatId
            val oldId = prefs.storageHeaderMessageId
            val sent = client.sendTextAndAwait(chat, ChannelHeader.encode(wrap))
            val pin = TdApi.PinChatMessage()
            pin.chatId = chat
            pin.messageId = sent.id
            pin.disableNotification = true
            pin.onlyForSelf = false
            client.call(pin)
            vault.storeRecoveryWrap(wrap)
            prefs.storageHeaderMessageId = sent.id
            prefs.storageHeaderPinned = true
            if (oldId != 0L) {
                try {
                    val del = TdApi.DeleteMessages()
                    del.chatId = chat
                    del.messageIds = longArrayOf(oldId)
                    del.revoke = true
                    client.call(del)
                } catch (_: Exception) {
                    // The new header is already pinned and in use; a leftover old message is harmless to the app.
                }
            }
            _notice.value = "Your new recovery key is active. The old one no longer unlocks your files on a new phone."
        } catch (e: CancellationException) {
            throw e
        } catch (e: TdException) {
            _notice.value = "Could not update the key in Telegram: ${ErrorText.friendly(e.code, e.message ?: "")} Your old recovery key still works."
        } catch (e: Exception) {
            _notice.value = "Could not update the key in Telegram: ${e.message}. Your old recovery key still works."
        }
    }

    // ---- image viewer ----

    fun openImage(hex: String) {
        val item = _files.value.firstOrNull { it.id == hex } ?: return
        viewerJob?.cancel()
        _viewer.value = ViewerState.Loading(item.name)
        viewerJob = viewModelScope.launch {
            try {
                if (item.size > MAX_PREVIEW_BYTES) {
                    throw IOException("This image is too large to preview here. Use Save instead.")
                }
                val client = td ?: throw IllegalStateException("Not connected to Telegram.")
                val k = sessionKeys()
                val manifest = withContext(Dispatchers.IO) { manifestStore().load(hex, k) }
                val sink = ByteArrayOutputStream(item.size.toInt().coerceAtLeast(16))
                Downloader(client, k, prefs.storageChatId).download(manifest, sink) { }
                val bytes = sink.toByteArray()
                val bitmap = withContext(Dispatchers.Default) { decodeScaled(bytes) }
                    ?: throw IOException("This file could not be shown as a picture. Use Save instead.")
                _viewer.value = ViewerState.Ready(item.name, bitmap)
            } catch (e: CancellationException) {
                throw e
            } catch (e: TdException) {
                _viewer.value = ViewerState.Error(item.name, ErrorText.friendly(e.code, e.message ?: ""))
            } catch (e: app.nyagro.crypto.CryptoException) {
                _viewer.value = ViewerState.Error(item.name, "The file could not be verified, so it is not shown.")
            } catch (e: Exception) {
                _viewer.value = ViewerState.Error(item.name, e.message ?: "Could not open this file.")
            }
        }
    }

    fun closeViewer() {
        viewerJob?.cancel()
        _viewer.value = null
    }

    private fun decodeScaled(bytes: ByteArray): android.graphics.Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_PREVIEW_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    // ---- restore on a new phone ----

    fun clearRestoreError() {
        if (_restore.value is RestoreState.AskKey) _restore.value = RestoreState.AskKey()
    }

    fun restoreWithKey(text: String) {
        val candidate = pendingRestore ?: return
        if (_restore.value is RestoreState.Reading) return
        viewModelScope.launch {
            val recovered = try {
                val rk = RecoveryKey.parse(text)
                try {
                    KeyHierarchy.recoverFromWrapped(rk, candidate.wrappedMaster)
                } finally {
                    rk.wipe()
                }
            } catch (e: InvalidRecoveryKeyException) {
                _restore.value = RestoreState.AskKey("That recovery key is not valid. Please check it for typing mistakes.")
                return@launch
            } catch (e: app.nyagro.crypto.CryptoException) {
                _restore.value = RestoreState.AskKey("This recovery key does not match the storage in your account.")
                return@launch
            }
            _restore.value = RestoreState.Reading(0)
            try {
                // The Telegram database was encrypted with a key made from the master key this phone had until now.
                // Keep that secret as the database seed before the master key is replaced.
                if (!vault.hasDbSeed()) {
                    vault.load()?.let { old ->
                        vault.storeDbSeed(old)
                        old.fill(0)
                    }
                }
                val master = recovered.masterKeyBytes()
                vault.store(master)
                master.fill(0)
                vault.storeRecoveryWrap(candidate.wrappedMaster)
                keys?.wipe()
                keys = null
                prefs.storageChatId = candidate.chatId
                prefs.storageHeaderMessageId = candidate.headerMessageId
                prefs.storageHeaderPinned = true
                prefs.storageQuietDone = false
            } catch (e: Exception) {
                _restore.value = RestoreState.Failed(e.message ?: "Could not store the key on this phone.")
                return@launch
            } finally {
                recovered.wipe()
            }
            importRestoredFiles()
        }
    }

    fun retryRestoreFiles() {
        if (pendingRestore == null || _restore.value is RestoreState.Reading) return
        _restore.value = RestoreState.Reading(0)
        viewModelScope.launch { importRestoredFiles() }
    }

    private suspend fun importRestoredFiles() {
        val client = td
        val candidate = pendingRestore
        if (client == null || candidate == null) return
        try {
            Restorer(client).importManifests(candidate.chatId, sessionKeys(), manifestStore()) { n ->
                _restore.value = RestoreState.Reading(n)
            }
            prefs.recoveryConfirmed = true
            pendingRestore = null
            refreshFiles()
            proceedAfterRecovery()
        } catch (e: CancellationException) {
            throw e
        } catch (e: TdException) {
            _restore.value = RestoreState.Failed(ErrorText.friendly(e.code, e.message ?: ""))
        } catch (e: Exception) {
            _restore.value = RestoreState.Failed(e.message ?: "Could not read your files.")
        }
    }

    /** No recovery key: leave the old channel locked and start with new, empty storage. */
    fun startFresh() {
        pendingRestore = null
        try {
            prepareRecovery()
            stage = Stage.Recovery
        } catch (e: Exception) {
            _auth.value = AuthState.Unsupported("recovery key: ${e.message}")
        }
    }

    // ---- recovery key ----

    /** Makes a fresh recovery key for the master key on this phone. Nothing is stored until the person confirms. */
    private fun prepareRecovery() {
        val master = vault.load() ?: throw IllegalStateException("master key missing")
        val keys = KeyHierarchy(master)
        master.fill(0)
        val recovery = RecoveryKey.generate()
        val text = recovery.format()
        val wrap = keys.wrapMasterWithRecovery(recovery)
        // Prove the displayed key really restores the master key before the person is asked to save it.
        KeyHierarchy.recoverFromWrapped(RecoveryKey.parse(text), wrap).wipe()
        keys.wipe()
        recovery.wipe()
        pendingWrap = wrap
        recoveryText = text
    }

    fun confirmRecoverySaved() {
        val wrap = pendingWrap ?: return
        if (rotating) {
            rotating = false
            pendingWrap = null
            recoveryText = null
            stage = Stage.Home
            viewModelScope.launch { replaceHeader(wrap) }
            return
        }
        vault.storeRecoveryWrap(wrap)
        prefs.recoveryConfirmed = true
        pendingWrap = null
        recoveryText = null
        proceedAfterRecovery()
    }

    private fun proceedAfterRecovery() {
        setupChannel()
        stage = if (prefs.permissionAsked) Stage.Home else Stage.Permission
    }

    fun onPermissionHandled() {
        prefs.permissionAsked = true
        stage = Stage.Home
    }

    // ---- storage channel ----

    fun setupChannel() {
        val client = td ?: return
        if (_channel.value is ChannelState.Working) return
        viewModelScope.launch {
            _channel.value = ChannelState.Working
            _channel.value = try {
                ensureChannel(client)
                ChannelState.Ready
            } catch (e: CancellationException) {
                throw e
            } catch (e: ChannelMissingException) {
                // Maybe the same storage exists under another chat id (same wrapped key in its pinned header).
                val moved = try { tryReattach(client) } catch (x: CancellationException) { throw x } catch (x: Exception) { false }
                if (moved) {
                    try {
                        ensureChannel(client)
                        refreshFiles()
                        ChannelState.Ready
                    } catch (x: CancellationException) {
                        throw x
                    } catch (x: Exception) {
                        ChannelState.Failed(x.message ?: "Unknown error")
                    }
                } else {
                    ChannelState.Failed(e.message ?: "The storage channel was not found.", missing = true)
                }
            } catch (e: TdException) {
                ChannelState.Failed(ErrorText.friendly(e.code, e.message ?: ""))
            } catch (e: Exception) {
                ChannelState.Failed(e.message ?: "Unknown error")
            }
        }
    }

    private suspend fun ensureChannel(client: TdClient) {
        val wrap = vault.loadRecoveryWrap() ?: throw IllegalStateException("recovery data missing")
        StorageChannel(client, prefs).ensure(ChannelHeader.encode(wrap))
    }

    private suspend fun tryReattach(client: TdClient): Boolean {
        val ours = vault.loadRecoveryWrap() ?: return false
        val found = Restorer(client).findHeader() ?: return false
        if (!found.wrappedMaster.contentEquals(ours)) return false
        prefs.storageChatId = found.chatId
        prefs.storageHeaderMessageId = found.headerMessageId
        prefs.storageHeaderPinned = true
        prefs.storageQuietDone = false
        return true
    }

    /**
     * Only after the person confirms, and only when the channel is really gone: forget the dead channel and its
     * file list (its parts no longer exist anywhere), then create fresh storage with the same keys.
     */
    fun createNewStorage() {
        if (_channel.value !is ChannelState.Failed || !(_channel.value as ChannelState.Failed).missing) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val store = manifestStore()
                try {
                    store.list(sessionKeys()).forEach { store.delete(it.fileIdHex) }
                } catch (_: Exception) {
                }
            }
            prefs.storageChatId = 0L
            prefs.storageHeaderMessageId = 0L
            prefs.storageHeaderPinned = false
            prefs.storageQuietDone = false
            _files.value = emptyList()
            _channel.value = ChannelState.Idle
            setupChannel()
        }
    }

    private val sources = HashMap<String, Uri>()

    init {
        // Keep the app process alive (with a notification) while a transfer runs, so leaving the app does not stop it.
        viewModelScope.launch {
            _uploads.map { list ->
                val active = list.filter {
                    it.status == UploadStatus.Queued || it.status == UploadStatus.Encrypting || it.status == UploadStatus.Uploading
                }
                if (active.isEmpty()) {
                    null
                } else {
                    val total = active.sumOf { it.totalBytes }
                    val done = active.sumOf { it.doneBytes }
                    val percent = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else -1
                    val text = if (active.size == 1) active[0].name else "${active.size} transfers"
                    text to percent
                }
            }.distinctUntilChanged().collect { state ->
                if (state == null) TransferService.stop(app()) else TransferService.show(app(), state.first, state.second)
            }
        }
    }

    fun retryUpload(id: String) {
        val uri = sources[id] ?: return
        _uploads.update { list -> list.filterNot { it.id == id } }
        sources.remove(id)
        upload(uri)
    }

    // ---- files: upload and list ----

    private fun app(): Application = getApplication()

    private fun manifestStore() = ManifestStore(File(app().noBackupFilesDir, "index"))

    private fun sessionKeys(): KeyHierarchy {
        keys?.let { return it }
        val master = vault.load() ?: throw IllegalStateException("master key missing")
        return KeyHierarchy(master).also {
            master.fill(0)
            keys = it
        }
    }

    fun refreshFiles() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _files.value = manifestStore().list(sessionKeys())
                    .sortedByDescending { it.createdAtMillis }
                    .map { FileItem(it.fileIdHex, it.name, it.mime, it.plainSize, it.createdAtMillis, it.chunks.size) }
            } catch (e: Exception) {
                // The list stays as it was; uploads and status cards report real problems.
            }
        }
    }

    private class Meta(val name: String, val mime: String, val size: Long)

    private fun readMeta(uri: Uri): Meta {
        val cr = app().contentResolver
        var name = uri.lastPathSegment ?: "file"
        var size = -1L
        cr.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (n >= 0) c.getString(n)?.let { name = it }
                val sz = c.getColumnIndex(OpenableColumns.SIZE)
                if (sz >= 0 && !c.isNull(sz)) size = c.getLong(sz)
            }
        }
        return Meta(name, cr.getType(uri) ?: "application/octet-stream", size)
    }

    private fun update(id: String, change: (UploadItem) -> UploadItem) {
        _uploads.update { list -> list.map { if (it.id == id) change(it) else it } }
    }

    fun dismissUpload(id: String) {
        _uploads.update { list -> list.filterNot { it.id == id && (it.status == UploadStatus.Done || it.status == UploadStatus.Failed) } }
    }

    fun upload(uri: Uri) {
        val id = UUID.randomUUID().toString()
        sources[id] = uri
        val meta = try {
            readMeta(uri)
        } catch (e: Exception) {
            _uploads.update { it + UploadItem(id, "file", 0, 0, UploadStatus.Failed, "Could not read this file.") }
            return
        }
        try {
            app().contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
            // Not every provider allows it; the current grant is enough while the app is open.
        }
        _uploads.update { it + UploadItem(id, meta.name, meta.size.coerceAtLeast(0), 0, UploadStatus.Queued) }
        viewModelScope.launch {
            uploadMutex.withLock {
                var copy: File? = null
                try {
                    val client = td ?: throw IllegalStateException("Not connected to Telegram.")
                    if (_channel.value != ChannelState.Ready) throw IllegalStateException("The storage channel is not ready yet.")
                    val cr = app().contentResolver
                    val source: SourceFile
                    if (meta.size > 0) {
                        source = SourceFile(meta.name, meta.mime, meta.size) {
                            cr.openInputStream(uri) ?: throw IOException("Cannot open the file.")
                        }
                    } else {
                        // Size unknown (or empty): copy to a private temp file once so the exact size is known.
                        val tmp = File(app().cacheDir, "upload/src-$id").also { it.parentFile?.mkdirs() }
                        copy = tmp
                        cr.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                            ?: throw IOException("Cannot open the file.")
                        source = SourceFile(meta.name, meta.mime, tmp.length()) { tmp.inputStream() }
                        update(id) { it.copy(totalBytes = tmp.length()) }
                    }
                    val uploader = Uploader(
                        td = client,
                        keys = sessionKeys(),
                        store = manifestStore(),
                        workDir = File(app().cacheDir, "upload"),
                        chatId = prefs.storageChatId,
                    )
                    uploader.upload(source) { done, phase, _, _ ->
                        update(id) {
                            it.copy(
                                doneBytes = done,
                                status = if (phase == Phase.Uploading) UploadStatus.Uploading else UploadStatus.Encrypting,
                            )
                        }
                    }
                    update(id) { it.copy(doneBytes = it.totalBytes, status = UploadStatus.Done) }
                    refreshFiles()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: TdException) {
                    update(id) { it.copy(status = UploadStatus.Failed, note = ErrorText.friendly(e.code, e.message ?: "")) }
                } catch (e: Exception) {
                    update(id) { it.copy(status = UploadStatus.Failed, note = e.message ?: "Upload failed.") }
                } finally {
                    copy?.delete()
                }
            }
        }
    }

    fun saveFile(hex: String, dest: Uri) {
        val id = UUID.randomUUID().toString()
        val item = _files.value.firstOrNull { it.id == hex }
        _uploads.update { it + UploadItem(id, item?.name ?: "file", item?.size ?: 0, 0, UploadStatus.Queued, download = true) }
        viewModelScope.launch {
            uploadMutex.withLock {
                val cr = app().contentResolver
                try {
                    val client = td ?: throw IllegalStateException("Not connected to Telegram.")
                    val k = sessionKeys()
                    val manifest = withContext(Dispatchers.IO) { manifestStore().load(hex, k) }
                    update(id) { it.copy(totalBytes = manifest.plainSize, status = UploadStatus.Uploading) }
                    val out = cr.openOutputStream(dest, "w") ?: throw IOException("Cannot write to that location.")
                    out.buffered(1 shl 16).use { sink ->
                        Downloader(client, k, prefs.storageChatId).download(manifest, sink) { done ->
                            update(id) { it.copy(doneBytes = done) }
                        }
                    }
                    update(id) { it.copy(doneBytes = it.totalBytes, status = UploadStatus.Done) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Never leave a half-written or unverified file behind.
                    try { DocumentsContract.deleteDocument(cr, dest) } catch (_: Exception) {}
                    val note = when (e) {
                        is TdException -> ErrorText.friendly(e.code, e.message ?: "")
                        is app.nyagro.crypto.CryptoException -> "The file could not be verified, so it was not saved."
                        else -> e.message ?: "Save failed."
                    }
                    update(id) { it.copy(status = UploadStatus.Failed, note = note) }
                }
            }
        }
    }

    fun deleteFile(hex: String) {
        val id = UUID.randomUUID().toString()
        viewModelScope.launch {
            uploadMutex.withLock {
                try {
                    val client = td ?: throw IllegalStateException("Not connected to Telegram.")
                    val store = manifestStore()
                    val manifest = withContext(Dispatchers.IO) { store.load(hex, sessionKeys()) }
                    val ids = manifest.chunks.map { it.messageId } + listOfNotNull(store.manifestMessageId(hex))
                    val req = TdApi.DeleteMessages()
                    req.chatId = prefs.storageChatId
                    req.messageIds = ids.toLongArray()
                    req.revoke = true
                    client.call(req)
                    store.delete(hex)
                    refreshFiles()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val note = if (e is TdException) ErrorText.friendly(e.code, e.message ?: "") else e.message ?: "Delete failed."
                    _uploads.update { it + UploadItem(id, "Delete failed", 0, 0, UploadStatus.Failed, note) }
                }
            }
        }
    }

    // ---- login input ----

    fun submitPhone(phone: String) = td?.submitPhone(phone)
    fun submitCode(code: String) = td?.submitCode(code)
    fun submitPassword(password: String) = td?.submitPassword(password)
    fun clearError() = td?.clearError()

    override fun onCleared() {
        keys?.wipe()
        td?.close()
    }

    private companion object {
        const val MAX_PREVIEW_BYTES = 30L * 1024 * 1024
        const val MAX_PREVIEW_SIDE = 2400
    }
}
