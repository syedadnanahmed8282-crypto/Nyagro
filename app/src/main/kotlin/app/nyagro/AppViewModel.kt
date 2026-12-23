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
import app.nyagro.security.AppLock
import app.nyagro.security.PinFlow
import app.nyagro.security.PinResult
import app.nyagro.security.VaultLock
import app.nyagro.security.VaultPrompt
import app.nyagro.storage.JournalEntry
import app.nyagro.storage.JournalStore
import app.nyagro.transfer.FileItem
import app.nyagro.transfer.TRASH_DAYS
import app.nyagro.transfer.TRASH_FOLDER
import app.nyagro.transfer.TrashInfo
import app.nyagro.transfer.inTrash
import app.nyagro.transfer.inVault
import app.nyagro.crypto.InvalidRecoveryKeyException
import app.nyagro.telegram.ChannelMissingException
import app.nyagro.ui.home.ViewerState
import app.nyagro.ui.home.DevMedia
import app.nyagro.ui.home.DeviceThumbs
import app.nyagro.ui.home.decodeDeviceImage
import app.nyagro.ui.home.isDevId
import app.nyagro.media.Thumbnails
import app.nyagro.storage.ThumbStore
import app.nyagro.transfer.fetchDocument
import app.nyagro.transfer.NOTE_MIME
import app.nyagro.ui.home.PlayState
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.ByteArrayInputStream
import java.io.FileOutputStream
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import app.nyagro.telegram.Restorer
import app.nyagro.storage.ByteFormat
import app.nyagro.device.PhoneAccess
import app.nyagro.ui.components.Lang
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
import kotlinx.coroutines.delay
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

    private val _avatar = MutableStateFlow<android.graphics.Bitmap?>(null)
    /** The person's own Telegram profile picture, kept in memory only. */
    val avatar: StateFlow<android.graphics.Bitmap?> = _avatar.asStateFlow()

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
        // The background job may have started Telegram already, with no screen. Pick up where it is.
        val running = td
        if (running != null && _auth.value is AuthState.Ready) {
            viewModelScope.launch { onTelegramReady(running) }
        }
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

    private fun loadAvatar(client: TdClient, me: TdApi.User) {
        val file = me.profilePhoto?.small ?: return
        viewModelScope.launch {
            try {
                val dl = TdApi.DownloadFile()
                dl.fileId = file.id
                dl.priority = 4
                dl.offset = 0
                dl.limit = 0
                dl.synchronous = true
                val got: TdApi.File = client.call(dl)
                if (got.local.isDownloadingCompleted) {
                    _avatar.value = withContext(Dispatchers.IO) { android.graphics.BitmapFactory.decodeFile(got.local.path) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // No picture is fine: the initials show instead.
            }
        }
    }

    private suspend fun onTelegramReady(client: TdClient) {
        if (stage != Stage.Login) return
        if (_accountName.value == null) {
            _accountName.value = try {
                val me: TdApi.User = client.call(TdApi.GetMe())
                loadAvatar(client, me)
                listOf(me.firstName, me.lastName).filter { it.isNotBlank() }.joinToString(" ")
            } catch (e: TdException) {
                ""
            }
        }
        refreshFiles()
        if (prefs.recoveryConfirmed) {
            proceedAfterRecovery()
        } else {
            checkExistingStorage(client)
        }
    }

    /**
     * A new phone: look for storage this Telegram account already has before making a new one.
     * The look is tried a few times, because right after the app starts Telegram may not have loaded the chat list yet.
     * A failed look must never fall through to a new recovery key: that would leave the old storage locked for good.
     */
    private suspend fun checkExistingStorage(client: TdClient) {
        var existing: Restorer.Candidate? = null
        var looked = false
        for (attempt in 0 until 3) {
            try {
                existing = Restorer(client).findHeader()
                looked = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // try again below
            }
            if (existing != null) break
            if (attempt < 2) delay(2000)
        }
        if (existing != null) {
            pendingRestore = existing
            _restore.value = RestoreState.AskKey()
            stage = Stage.Restore
            return
        }
        if (!looked) {
            pendingRestore = null
            _restore.value = RestoreState.Failed("Could not check your Telegram account for existing storage. Check the internet and try again.")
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
        if (isDevId(hex)) { openDeviceImage(hex); return }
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
                _viewer.value = ViewerState.Ready(item.name, bitmap, hex, item.size)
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

    // ---- files on this phone, shown in the same viewer and player ----

    private val devItems = java.util.concurrent.ConcurrentHashMap<String, DevMedia>()

    /** Remembers the phone files of the list the person opened, so next and previous can reach them. */
    fun registerDevice(items: List<DevMedia>) {
        if (devItems.size > 20000) devItems.clear()
        items.forEach { devItems[it.id] = it }
    }

    private fun openDeviceImage(id: String) {
        val item = devItems[id] ?: return
        viewerJob?.cancel()
        _viewer.value = ViewerState.Loading(item.name)
        viewerJob = viewModelScope.launch {
            val bmp = decodeDeviceImage(app(), item)
            _viewer.value = if (bmp != null) ViewerState.Ready(item.name, bmp, id, item.size)
            else ViewerState.Error(item.name, "This file could not be shown as a picture.")
        }
    }

    private fun playDevice(id: String) {
        val item = devItems[id] ?: return
        playJob?.cancel()
        stopStream()
        clearPlayDir()
        _player.value = PlayState.Ready(item.name, item.source, item.kind == app.nyagro.device.PhoneKind.Videos, id, item.size)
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
        if (_restore.value is RestoreState.Reading) return
        if (pendingRestore == null) {
            // The earlier look for existing storage failed: look again.
            val client = td ?: return
            _restore.value = RestoreState.Reading(0)
            viewModelScope.launch { checkExistingStorage(client) }
            return
        }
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
            _notice.value = "Your files are back on this phone. Starred files, the vault PIN and your settings are not copied between phones: set the vault PIN again when you open the vault."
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

    private val sources = HashMap<String, Pair<Uri, String>>()
    private val uploadJobs = java.util.concurrent.ConcurrentHashMap<String, Job>()
    private val pausedIds = MutableStateFlow<Set<String>>(emptySet())
    private val cancelledIds: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet<String>())

    private val bootMs = System.currentTimeMillis()
    private var syncEngine: app.nyagro.sync.SyncEngine? = null
    private var syncAutoDone = false
    private var screenAttached = false

    init {
        // Once the cloud is ready, folders that are set up for backup are checked for new files.
        viewModelScope.launch {
            _channel.collect { st ->
                if (st == ChannelState.Ready && !syncAutoDone) {
                    syncAutoDone = true
                    withContext(Dispatchers.IO) {
                        try {
                            sync().load()
                            if (sync().hasEnabledFolders()) sync().syncNow(false)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
        // While the app is open, Folder sync also checks the folders every 10 minutes.
        viewModelScope.launch {
            while (true) {
                delay(10 * 60_000L)
                if (screenAttached && syncAutoDone) syncNow(false)
            }
        }
        clearPlayDir()
        // A new process has no transfer running, so anything left in the upload work folder from before this start came
        // from a stopped one. Files made after this moment (a transfer started right away) are left alone.
        viewModelScope.launch(Dispatchers.IO) {
            try {
                File(app().cacheDir, "upload").listFiles()?.forEach { f -> if (f.lastModified() < bootMs) f.deleteRecursively() }
            } catch (_: Exception) {
            }
        }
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
                if (state == null) {
                    TransferService.stop(app())
                    if (screenIsGone && syncEngine?.state?.value?.running != true) releaseSelf()
                } else {
                    TransferService.show(app(), state.first, state.second)
                }
            }
        }
    }

    private var screenIsGone = false

    fun screenBack() {
        screenIsGone = false
        screenAttached = true
    }

    /** The screen was closed. Keep going only while a transfer still runs; release everything otherwise. */
    fun screenGone() {
        screenIsGone = true
        screenAttached = false
        val busy = _uploads.value.any {
            it.status == UploadStatus.Queued || it.status == UploadStatus.Encrypting || it.status == UploadStatus.Uploading
        }
        if (!busy) releaseSelf()
    }

    private fun releaseSelf() {
        (getApplication<Application>() as? app.nyagro.NyagroApp)?.releaseViewModels()
    }

    fun retryUpload(id: String) {
        if (interrupted.containsKey(id)) {
            resumeInterrupted(id)
            return
        }
        val (uri, folder) = sources[id] ?: return
        _uploads.update { list -> list.filterNot { it.id == id } }
        sources.remove(id)
        cancelledIds.remove(id)
        enqueueUpload(uri, folder, syncHooks.remove(id))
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

    private fun refreshFilesNow() {
        _files.value = manifestStore().list(sessionKeys())
            .sortedByDescending { it.createdAtMillis }
            .map { FileItem(it.fileIdHex, it.name, it.mime, it.plainSize, it.createdAtMillis, it.chunks.size, it.folder, it.thumbMessageId != 0L) }
        syncTrash(_files.value)
        loadInterrupted()
    }

    fun refreshFiles() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                refreshFilesNow()
            } catch (e: Exception) {
                // The list stays as it was; uploads and status cards report real problems.
            }
        }
    }

    private class Meta(val name: String, val mime: String, val size: Long)

    private fun readMeta(uri: Uri): Meta {
        if (uri.scheme == "file") {
            // A file picked from the phone's own file browser: no content provider, so read it directly.
            val f = File(uri.path ?: "")
            val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "application/octet-stream"
            return Meta(f.name.ifEmpty { "file" }, mime, f.length())
        }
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

    /**
     * Stops a waiting or running upload and removes it from the list. Cancelling the coroutine runs the uploader's
     * own cleanup, which deletes any pieces already sent to the channel. Downloads are not touched.
     */
    fun cancelUpload(id: String) {
        val item = _uploads.value.firstOrNull { it.id == id } ?: return
        if (item.download) return
        if (item.status != UploadStatus.Queued && item.status != UploadStatus.Encrypting && item.status != UploadStatus.Uploading) return
        cancelledIds.add(id)
        pausedIds.update { it - id }
        uploadJobs.remove(id)?.cancel()
        // The row stays as "Cancelled" so the person can Retry it or dismiss it. The file is not forgotten.
        update(id) { it.copy(status = UploadStatus.Failed, note = "Cancelled", paused = false) }
    }

    /**
     * Pause holds the upload before its next 16 MB piece, so the piece that is already travelling finishes first.
     * It works only while the app is running. A paused upload keeps the transfer queue, so other transfers wait.
     */
    fun togglePause(id: String) {
        val item = _uploads.value.firstOrNull { it.id == id } ?: return
        if (item.download) return
        if (item.status != UploadStatus.Encrypting && item.status != UploadStatus.Uploading) return
        val now = id !in pausedIds.value
        pausedIds.update { if (now) it + id else it - id }
        update(id) { it.copy(paused = now) }
    }

    fun dismissUpload(id: String) {
        if (interrupted.containsKey(id)) discardInterrupted(id)
        _uploads.update { list -> list.filterNot { it.id == id && (it.status == UploadStatus.Done || it.status == UploadStatus.Failed) } }
    }

    fun upload(uri: Uri, folder: String = "") = enqueueUpload(uri, folder, null)

    private val syncHooks = java.util.concurrent.ConcurrentHashMap<String, app.nyagro.sync.SyncHook>()

    private fun enqueueUpload(uri: Uri, folder: String, hook: app.nyagro.sync.SyncHook?) {
        val id = UUID.randomUUID().toString()
        sources[id] = uri to folder
        if (hook != null) syncHooks[id] = hook
        val meta = try {
            readMeta(uri)
        } catch (e: Exception) {
            _uploads.update { it + UploadItem(id, "file", 0, 0, UploadStatus.Failed, "Could not read this file.") }
            syncHooks[id]?.failed?.invoke()
            return
        }
        try {
            app().contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
            // Not every provider allows it; the current grant is enough while the app is open.
        }
        _uploads.update { it + UploadItem(id, meta.name, meta.size.coerceAtLeast(0), 0, UploadStatus.Queued) }
        launchUpload(id, uri, meta, folder, null)
    }

    private fun launchUpload(id: String, uri: Uri, meta: Meta, folder: String, resume: JournalEntry?) {
        val job = viewModelScope.launch {
            uploadMutex.withLock {
                var copy: File? = null
                try {
                    transferBlocked()?.let { throw IOException(it) }
                    val client = requireReady()
                    val cr = app().contentResolver
                    val thumb = withContext(Dispatchers.IO) { Thumbnails.make(app(), uri, meta.mime) }
                    val source: SourceFile
                    if (meta.size > 0) {
                        source = SourceFile(meta.name, meta.mime, meta.size, thumb, folder) {
                            cr.openInputStream(uri) ?: throw IOException("Cannot open the file.")
                        }
                    } else {
                        // Size unknown (or empty): copy to a private temp file once so the exact size is known.
                        val tmp = File(app().cacheDir, "upload/src-$id").also { it.parentFile?.mkdirs() }
                        copy = tmp
                        cr.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                            ?: throw IOException("Cannot open the file.")
                        source = SourceFile(meta.name, meta.mime, tmp.length(), thumb, folder) { tmp.inputStream() }
                        update(id) { it.copy(totalBytes = tmp.length()) }
                    }
                    val done = runUpload(id, client, source, thumb, journalUri = uri.toString(), resume = resume)
                    syncHooks.remove(id)?.done?.invoke(done.fileIdHex)
                } catch (e: CancellationException) {
                    syncHooks[id]?.failed?.invoke()
                    throw e
                } catch (e: Exception) {
                    failItem(id, e)
                    syncHooks[id]?.failed?.invoke()
                } finally {
                    copy?.delete()
                }
            }
        }
        uploadJobs[id] = job
        job.invokeOnCompletion { uploadJobs.remove(id) }
    }

    private fun requireReady(): TdClient {
        val client = td ?: throw IllegalStateException("Not connected to Telegram.")
        if (_channel.value != ChannelState.Ready) throw IllegalStateException("The storage channel is not ready yet.")
        return client
    }

    private fun failItem(id: String, e: Exception) {
        if (id in cancelledIds) return
        val note = when (e) {
            is TdException -> ErrorText.friendly(e.code, e.message ?: "")
            else -> e.message ?: "Upload failed."
        }
        update(id) { it.copy(status = UploadStatus.Failed, note = note) }
    }

    private fun uploader(client: TdClient, gate: suspend () -> Unit = {}) = Uploader(
        td = client,
        keys = sessionKeys(),
        store = manifestStore(),
        workDir = File(app().cacheDir, "upload"),
        chatId = prefs.storageChatId,
        beforeChunk = gate,
    )

    private fun journalStore() = JournalStore(File(app().noBackupFilesDir, "journal"))

    private val interrupted = java.util.concurrent.ConcurrentHashMap<String, JournalEntry>()
    private var journalLoaded = false

    /**
     * Uploads the system stopped (the app was closed while they ran) come back as rows the person can continue.
     * Nothing starts by itself.
     */
    private fun loadInterrupted() {
        if (journalLoaded) return
        journalLoaded = true
        val entries = try {
            journalStore().list(sessionKeys())
        } catch (_: Exception) {
            return
        }
        val rows = entries.map { e ->
            val id = UUID.randomUUID().toString()
            interrupted[id] = e
            id to e
        }
        if (rows.isEmpty()) return
        _uploads.update { list ->
            list + rows.map { (id, e) ->
                val layout = app.nyagro.crypto.FrameLayout(e.size)
                val done = try { (0 until e.refs.size).sumOf { layout.chunkPlainLength(it) } } catch (_: Exception) { 0L }
                UploadItem(id, e.name, e.size, done, UploadStatus.Failed, "Stopped when the app was closed. Tap Retry to continue.")
            }
        }
    }

    /** Continues an interrupted upload from the first piece that was not sent. */
    private fun resumeInterrupted(id: String) {
        val entry = interrupted.remove(id) ?: return
        _uploads.update { list -> list.filterNot { it.id == id } }
        val uri = Uri.parse(entry.uri)
        val meta = Meta(entry.name, entry.mime, entry.size)
        val newId = UUID.randomUUID().toString()
        sources[newId] = uri to entry.folder
        // If it fails before sending anything (for example Wi-Fi only), Retry still continues from the same place.
        interrupted[newId] = entry
        val layout = app.nyagro.crypto.FrameLayout(entry.size)
        val done = try { (0 until entry.refs.size).sumOf { layout.chunkPlainLength(it) } } catch (_: Exception) { 0L }
        _uploads.update { it + UploadItem(newId, entry.name, entry.size, done, UploadStatus.Queued) }
        launchUpload(newId, uri, meta, entry.folder, entry)
    }

    /** Gives up an interrupted upload: removes the pieces already in the channel and the journal. */
    private fun discardInterrupted(id: String) {
        val entry = interrupted.remove(id) ?: return
        journalStore().delete(entry.hex)
        val ids = entry.refs.map { it.messageId }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            uploadMutex.withLock {
                try {
                    val client = td ?: return@withLock
                    val req = TdApi.DeleteMessages()
                    req.chatId = prefs.storageChatId
                    req.messageIds = ids.toLongArray()
                    req.revoke = true
                    client.call(req)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Best effort. The pieces are unreadable without the key anyway.
                }
            }
        }
    }

    private fun thumbStore() = ThumbStore(File(app().noBackupFilesDir, "thumbs"))

    /** Runs one upload and keeps the preview locally. The caller holds the transfer lock. */
    private suspend fun runUpload(
        id: String,
        client: TdClient,
        source: SourceFile,
        thumb: ByteArray?,
        journalUri: String? = null,
        resume: JournalEntry? = null,
    ): app.nyagro.storage.FileManifest {
        val gate: suspend () -> Unit = { if (id in pausedIds.value) pausedIds.first { id !in it } }
        var journalHex: String? = resume?.hex
        val manifest = try {
            uploader(client, gate).upload(
                source,
                resume = resume,
                onCheckpoint = { cp ->
                    // After each finished piece, so the system closing the app does not lose the work done so far.
                    if (journalUri != null) {
                        try {
                            val entry = JournalEntry(
                                cp.fileId, cp.noncePrefix, cp.wrappedKey, cp.refs, cp.prefixHash,
                                source.name, source.mime, source.size, source.folder, journalUri,
                                cp.pendingIndex, cp.pendingHash,
                            )
                            journalStore().save(entry, sessionKeys())
                            journalHex = entry.hex
                        } catch (_: Exception) {
                            // Without a journal the upload still works; it just cannot be continued after a system stop.
                            // An old journal must not stay either, because it would not know about the piece in flight.
                            val hexNow = cp.fileId.joinToString("") { b -> "%02x".format(b) }
                            try { journalStore().delete(hexNow) } catch (_: Exception) { }
                        }
                    }
                },
            ) { done, phase, _, _ ->
                if (id in cancelledIds) return@upload
                update(id) {
                    it.copy(doneBytes = done, status = if (phase == Phase.Uploading) UploadStatus.Uploading else UploadStatus.Encrypting)
                }
            }
        } catch (e: Throwable) {
            // The uploader has already deleted the pieces it sent, so the journal would point at nothing.
            journalHex?.let { journalStore().delete(it) }
            interrupted.remove(id)
            throw e
        }
        journalStore().delete(manifest.fileIdHex)
        interrupted.remove(id)
        if (thumb != null) {
            try {
                val hex = manifest.fileIdHex
                thumbStore().put(hex, sessionKeys().sealMetadata(ThumbStore.context(hex), thumb))
            } catch (_: Exception) {
            }
        }
        update(id) { it.copy(doneBytes = it.totalBytes, status = UploadStatus.Done) }
        refreshFiles()
        return manifest
    }

    // ---- folders, rename, move ----

    private val _folders = MutableStateFlow(prefs.emptyFolders)
    /** Folders made on this phone that hold no file yet. */
    val emptyFolders: StateFlow<Set<String>> = _folders.asStateFlow()

    fun cleanFolder(raw: String): String =
        raw.split('/').map { part -> part.filter { !it.isISOControl() }.trim() }.filter { it.isNotEmpty() }.take(6).joinToString("/").take(120)

    fun createFolder(raw: String) {
        val path = cleanFolder(raw)
        if (path.isEmpty()) return
        _folders.value = _folders.value + path
        prefs.emptyFolders = _folders.value
    }

    fun forgetEmptyFolder(path: String) {
        _folders.value = _folders.value - path
        prefs.emptyFolders = _folders.value
    }

    fun moveFile(hex: String, folderRaw: String) = changeManifest(hex, folder = cleanFolder(folderRaw))

    fun renameFile(hex: String, newName: String) {
        val name = newName.filter { !it.isISOControl() }.trim().take(200)
        if (name.isNotEmpty()) changeManifest(hex, name = name)
    }

    private fun changeManifest(hex: String, name: String? = null, folder: String? = null) {
        viewModelScope.launch {
            uploadMutex.withLock {
                try {
                    val client = requireReady()
                    val k = sessionKeys()
                    val m = withContext(Dispatchers.IO) { manifestStore().load(hex, k) }
                    uploader(client).replaceManifest(m.with(name = name ?: m.name, folder = folder ?: m.folder))
                    refreshFiles()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: TdException) {
                    _notice.value = "Could not update the file: " + ErrorText.friendly(e.code, e.message ?: "")
                } catch (e: Exception) {
                    _notice.value = "Could not update the file: " + (e.message ?: "unknown error")
                }
            }
        }
    }

    // ---- previews ----

    private val thumbCache = android.util.LruCache<String, android.graphics.Bitmap>(120)
    private val thumbSlots = Semaphore(3)

    /** The preview of a file as a bitmap, from memory, this phone, or Telegram. Null when there is none. */
    suspend fun loadThumb(hex: String): android.graphics.Bitmap? {
        if (isDevId(hex)) {
            val d = devItems[hex] ?: return null
            return DeviceThumbs.load(app(), d.path, 160, d.uri)
        }
        thumbCache.get(hex)?.let { return it }
        return try {
            thumbSlots.withPermit {
                withContext(Dispatchers.IO) {
                    val k = sessionKeys()
                    var sealed = thumbStore().get(hex)
                    if (sealed == null) {
                        val m = manifestStore().load(hex, k)
                        val client = td
                        if (m.thumbMessageId == 0L || client == null) return@withContext null
                        sealed = client.fetchDocument(prefs.storageChatId, m.thumbMessageId)
                        thumbStore().put(hex, sealed)
                    }
                    val plain = k.openMetadata(ThumbStore.context(hex), sealed)
                    Thumbnails.decodeBytes(plain)?.also { thumbCache.put(hex, it) }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    // ---- notes ----

    suspend fun readNote(hex: String): String? {
        val client = td ?: return null
        return try {
            val k = sessionKeys()
            val m = withContext(Dispatchers.IO) { manifestStore().load(hex, k) }
            if (m.plainSize > MAX_NOTE_BYTES) return null
            val sink = ByteArrayOutputStream(m.plainSize.toInt().coerceAtLeast(16))
            Downloader(client, k, prefs.storageChatId).download(m, sink) { }
            String(sink.toByteArray(), Charsets.UTF_8)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Saves a note as a new encrypted file, then removes the previous version. Nothing is lost if it fails. */
    fun saveNote(oldHex: String?, title: String, body: String) {
        val name = title.filter { !it.isISOControl() }.trim().ifEmpty { "Untitled" }.take(120)
        val bytes = body.toByteArray(Charsets.UTF_8)
        val id = UUID.randomUUID().toString()
        _uploads.update { it + UploadItem(id, name, bytes.size.toLong(), 0, UploadStatus.Queued) }
        viewModelScope.launch {
            uploadMutex.withLock {
                try {
                    val client = requireReady()
                    runUpload(id, client, SourceFile(name, NOTE_MIME, bytes.size.toLong()) { ByteArrayInputStream(bytes) }, null)
                    if (oldHex != null) deleteInternal(client, oldHex)
                    _uploads.update { list -> list.filterNot { it.id == id } }
                    refreshFiles()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failItem(id, e)
                }
            }
        }
    }

    // ---- compress ----

    /** Re-encodes pictures as smaller JPEGs and uploads them into the "Compressed" folder. */
    fun compressImages(uris: List<Uri>, maxSide: Int, quality: Int) {
        viewModelScope.launch {
            for (uri in uris) {
                val id = UUID.randomUUID().toString()
                val meta = try { readMeta(uri) } catch (e: Exception) { null }
                val base = (meta?.name ?: "image").substringBeforeLast('.')
                _uploads.update { it + UploadItem(id, "$base.jpg", 0, 0, UploadStatus.Queued) }
                uploadMutex.withLock {
                    try {
                        val client = requireReady()
                        val bytes = withContext(Dispatchers.IO) { Thumbnails.compress(app(), uri, maxSide, quality) }
                            ?: throw IOException("This file is not a picture that can be compressed.")
                        val thumb = withContext(Dispatchers.IO) { Thumbnails.decodeBytes(bytes)?.let { b ->
                            val s = 360f / maxOf(b.width, b.height)
                            val small = if (s < 1f) android.graphics.Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true) else b
                            ByteArrayOutputStream().also { small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
                        } }
                        update(id) { it.copy(totalBytes = bytes.size.toLong()) }
                        runUpload(id, client, SourceFile("$base.jpg", "image/jpeg", bytes.size.toLong(), thumb, "Compressed") { ByteArrayInputStream(bytes) }, thumb)
                        val before = meta?.size ?: 0L
                        if (before > 0) update(id) { it.copy(note = "was ${app.nyagro.storage.ByteFormat.size(before)}") }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failItem(id, e)
                    }
                }
            }
        }
    }

    // ---- video and audio ----

    private val _player = MutableStateFlow<PlayState?>(null)
    val player: StateFlow<PlayState?> = _player.asStateFlow()
    private var playJob: Job? = null

    private fun playDir() = File(app().noBackupFilesDir, "play")
    private fun streamDir() = File(app().noBackupFilesDir, "stream")

    private var streamSource: app.nyagro.transfer.StreamSource? = null

    private fun stopStream() {
        app.nyagro.transfer.StreamBridge.release()
        streamSource?.close()
        streamSource = null
    }

    private fun clearPlayDir() {
        try {
            playDir().listFiles()?.forEach { it.delete() }
            if (streamSource == null) streamDir().deleteRecursively()
        } catch (_: Exception) {
        }
    }

    /**
     * Starts playing a stored video or song right away. Only the 16 MB piece being played (and the next one) is fetched
     * and decrypted, so playback starts quickly and any point can be reached by seeking. The temporary pieces are
     * removed when playback closes.
     */
    fun play(hex: String) {
        if (isDevId(hex)) { playDevice(hex); return }
        val item = _files.value.firstOrNull { it.id == hex } ?: return
        val video = item.mime.startsWith("video/")
        if (!video && !item.mime.startsWith("audio/")) return
        playJob?.cancel()
        stopStream()
        clearPlayDir()
        _player.value = PlayState.Loading(item.name, 0)
        playJob = viewModelScope.launch {
            try {
                val client = td ?: throw IllegalStateException("Not connected to Telegram.")
                val k = sessionKeys()
                val manifest = withContext(Dispatchers.IO) { manifestStore().load(hex, k) }
                val src = app.nyagro.transfer.StreamSource.open(client, k, prefs.storageChatId, manifest, streamDir())
                streamSource = src
                app.nyagro.transfer.StreamBridge.attach(hex, src)
                src.ensureChunk(0)
                _player.value = PlayState.Ready(item.name, app.nyagro.transfer.StreamBridge.pathFor(hex, item.name), video, hex, item.size)
            } catch (e: CancellationException) {
                stopStream()
                throw e
            } catch (e: Exception) {
                stopStream()
                val msg = when (e) {
                    is TdException -> ErrorText.friendly(e.code, e.message ?: "")
                    is app.nyagro.crypto.CryptoException -> "The file could not be verified, so it is not played."
                    else -> e.message ?: "Could not play this file."
                }
                _player.value = PlayState.Error(item.name, msg)
            }
        }
    }

    fun stopPlayback() {
        playJob?.cancel()
        _player.value = null
        stopStream()
        clearPlayDir()
    }

    // ---- Settings: clear cache and rebuild the file list ----

    private fun uploadsBusy() = _uploads.value.any {
        it.status == UploadStatus.Queued || it.status == UploadStatus.Encrypting || it.status == UploadStatus.Uploading
    }

    /** Folders that hold only temporary data. A folder in use right now is left out. */
    private fun clearableDirs(): List<File> = buildList {
        if (_player.value == null && streamSource == null) {
            add(playDir())
            add(streamDir())
        }
        if (!uploadsBusy()) add(File(app().cacheDir, "upload"))
        add(File(app().noBackupFilesDir, "thumbs")) // saved previews: fetched again from Telegram when needed
    }

    private fun dirSize(f: File): Long =
        if (f.isFile) f.length() else (f.listFiles()?.sumOf { dirSize(it) } ?: 0L)

    /** Bytes that "Clear cache" would free right now. */
    suspend fun cacheSize(): Long = withContext(Dispatchers.IO) {
        try {
            clearableDirs().sumOf { dirSize(it) }
        } catch (_: Exception) {
            0L
        }
    }

    /** Removes temporary copies and saved previews. Your files, the file list, keys, vault and People data are not touched. */
    fun clearCache() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val dirs = clearableDirs()
                val before = dirs.sumOf { dirSize(it) }
                dirs.forEach { d -> d.listFiles()?.forEach { it.deleteRecursively() } }
                thumbCache.evictAll()
                _notice.value = if (before <= 0L) "Nothing to clear." else "Cleared ${ByteFormat.size(before)} of temporary data."
            } catch (_: Exception) {
                _notice.value = "Could not clear everything. Try again."
            }
        }
    }

    private var rebuildJob: Job? = null

    /** Reads the private channel again and adds back any file that is missing from this phone's list. Nothing is deleted. */
    fun rebuildIndex() {
        if (rebuildJob?.isActive == true) return
        val client = td
        if (client == null || _channel.value != ChannelState.Ready) {
            _notice.value = "Wait until your private channel is ready, then try again."
            return
        }
        if (uploadsBusy()) {
            _notice.value = "Finish or stop your uploads first, then rebuild the list."
            return
        }
        _notice.value = "Reading your private channel…"
        rebuildJob = viewModelScope.launch {
            try {
                val keys = sessionKeys()
                val n = withContext(Dispatchers.IO) {
                    Restorer(client).importManifests(prefs.storageChatId, keys, manifestStore()) { }
                }
                refreshFiles()
                _notice.value = "Your file list is rebuilt. $n items found in your channel; anything missing here was added back."
            } catch (e: CancellationException) {
                throw e
            } catch (e: TdException) {
                _notice.value = ErrorText.friendly(e.code, e.message ?: "")
            } catch (e: Exception) {
                _notice.value = e.message ?: "Could not read your channel."
            }
        }
    }

    // ---- Folder sync: phone folders backed up to the cloud ----

    fun sync(): app.nyagro.sync.SyncEngine = syncEngine ?: app.nyagro.sync.SyncEngine(
        app(), File(app().noBackupFilesDir, "sync"), viewModelScope, { sessionKeys() },
        app.nyagro.sync.SyncHost(
            ready = { td != null && _channel.value == ChannelState.Ready },
            blocked = { transferBlocked() },
            refresh = { refreshFilesNow() },
            upload = { f, folder, hook -> enqueueUpload(Uri.fromFile(f), folder, hook) },
            findCloud = { name, size, folder ->
                _files.value.firstOrNull { !it.inTrash() && !it.inVault() && it.name == name && it.size == size && it.folder == folder }?.id
            },
            replaceOld = { hex -> deleteFile(hex) },
            isInterrupted = { uri -> interrupted.values.any { it.uri == uri } },
            cloudFiles = {
                _files.value.filter { !it.inTrash() && !it.inVault() && it.mime != NOTE_MIME }
                    .map { app.nyagro.sync.CloudFile(it.id, it.name, it.size, it.folder, it.createdAtMillis) }
            },
            download = { hex, dest, hook -> syncDownload(hex, dest, hook) },
            cloudStatus = { hex ->
                val list = _files.value
                val item = list.firstOrNull { it.id == hex }
                when {
                    list.isEmpty() -> 3
                    item == null -> 2
                    item.inTrash() -> 1
                    else -> 0
                }
            },
            binLocal = { f ->
                val ok = app.nyagro.device.RecycleBin.trash(app(), f.path)
                if (ok) {
                    try { android.media.MediaScannerConnection.scanFile(app(), arrayOf(f.path), null, null) } catch (_: Exception) { }
                }
                ok
            },
        ),
    ).also { syncEngine = it; watchSync(it) }

    /** Keeps the background schedule in step with whether any folder is set up. Only while the app is on screen. */
    private fun watchSync(e: app.nyagro.sync.SyncEngine) {
        viewModelScope.launch {
            e.state.map { st -> if (!st.loaded) -1 else if (st.folders.any { it.enabled }) 1 else 0 }
                .distinctUntilChanged()
                .collect { if (it >= 0 && screenAttached) rescheduleSync(false) }
        }
    }

    private fun rescheduleSync(replace: Boolean) {
        try {
            val st = sync().state.value
            if (!st.loaded) return
            app.nyagro.sync.SyncScheduler.update(app(), syncBackground && st.folders.any { it.enabled }, wifiOnly, chargingOnly, replace)
        } catch (_: Exception) {
        }
    }

    var syncBackground by mutableStateOf(prefs.syncBackground)
        private set

    fun changeSyncBackground(on: Boolean) {
        prefs.syncBackground = on
        syncBackground = on
        rescheduleSync(true)
    }

    /** The app came back to the screen: check the synced folders now. */
    fun onAppForeground() {
        if (syncAutoDone) syncNow(false)
    }

    /**
     * Used by the background job, with no screen: brings Telegram and the storage channel up, then lets Folder sync run.
     * Gives up quietly when the app is not set up or Telegram is signed out; opening the app fixes that.
     */
    suspend fun backgroundSync(maxMs: Long) {
        if (!screenAttached) screenIsGone = true
        if (!prefs.onboardingDone || !prefs.recoveryConfirmed || prefs.storageChatId == 0L) return
        val engine = sync()
        engine.load()
        if (!engine.hasEnabledFolders() || !syncBackground) return
        withTimeoutOrNull(maxMs) {
            if (td == null) startTelegram()
            val auth = _auth.first {
                it is AuthState.Ready || it is AuthState.PhoneNeeded || it is AuthState.CodeNeeded || it is AuthState.PasswordNeeded ||
                    it is AuthState.MissingApiKeys || it is AuthState.Unsupported || it is AuthState.Closed
            }
            if (auth !is AuthState.Ready) return@withTimeoutOrNull
            withContext(Dispatchers.IO) {
                try { refreshFilesNow() } catch (_: Exception) { }
            }
            if (_channel.value != ChannelState.Ready) {
                setupChannel()
                val ch = _channel.first { it == ChannelState.Ready || it is ChannelState.Failed }
                if (ch != ChannelState.Ready) return@withTimeoutOrNull
            }
            engine.syncNow(false)
            engine.state.first { !it.running }
        }
    }

    /** The background job ended. Release keys and Telegram once nothing is running, unless the app came on screen meanwhile. */
    fun backgroundDone() {
        viewModelScope.launch {
            val engine = sync()
            engine.state.first { !it.running }
            delay(2_000)
            while (_uploads.value.any { it.status == UploadStatus.Queued || it.status == UploadStatus.Encrypting || it.status == UploadStatus.Uploading }) {
                delay(2_000)
            }
            if (!screenAttached) releaseSelf()
        }
    }

    /**
     * Saves one cloud file into a phone folder for Folder sync. It is written to a hidden temporary file next to the
     * target and renamed only after the whole-file check passes, so a stopped or failed copy never looks like a real file.
     */
    private fun syncDownload(hex: String, dest: File, hook: app.nyagro.sync.SyncHook) {
        val item = _files.value.firstOrNull { it.id == hex }
        if (item == null) {
            hook.failed()
            return
        }
        val id = UUID.randomUUID().toString()
        _uploads.update { it + UploadItem(id, item.name, item.size, 0, UploadStatus.Queued, download = true) }
        val job = viewModelScope.launch {
            uploadMutex.withLock {
                val tmp = File(dest.parentFile, ".${dest.name}.nyagro-part")
                try {
                    transferBlocked()?.let { throw IOException(it) }
                    val client = td ?: throw IllegalStateException("Not connected to Telegram.")
                    val k = sessionKeys()
                    val manifest = withContext(Dispatchers.IO) { manifestStore().load(hex, k) }
                    update(id) { it.copy(totalBytes = manifest.plainSize, status = UploadStatus.Uploading) }
                    withContext(Dispatchers.IO) {
                        dest.parentFile?.mkdirs()
                        tmp.delete()
                        tmp.outputStream().buffered(1 shl 16).use { sink ->
                            Downloader(client, k, prefs.storageChatId).download(manifest, sink) { done ->
                                update(id) { it.copy(doneBytes = done) }
                            }
                        }
                        if (dest.exists() || !tmp.renameTo(dest)) throw IOException("Could not save the file in that folder.")
                    }
                    try {
                        android.media.MediaScannerConnection.scanFile(app(), arrayOf(dest.path), null, null)
                    } catch (_: Exception) {
                    }
                    update(id) { it.copy(doneBytes = it.totalBytes, status = UploadStatus.Done) }
                    hook.done(hex)
                } catch (e: CancellationException) {
                    tmp.delete()
                    hook.failed()
                    throw e
                } catch (e: Exception) {
                    tmp.delete()
                    val note = when (e) {
                        is TdException -> ErrorText.friendly(e.code, e.message ?: "")
                        is app.nyagro.crypto.CryptoException -> "The file could not be verified, so it was not saved."
                        else -> e.message ?: "Save failed."
                    }
                    update(id) { it.copy(status = UploadStatus.Failed, note = note) }
                    hook.failed()
                }
            }
        }
        uploadJobs[id] = job
        job.invokeOnCompletion { uploadJobs.remove(id) }
    }

    fun syncNow(manual: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                sync().syncNow(manual)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    fun stopSync() = sync().stop()

    // ---- People: faces in the photos on this phone ----

    private var peopleEngine: app.nyagro.people.PeopleEngine? = null
    private var peopleJob: Job? = null

    fun people(): app.nyagro.people.PeopleEngine =
        peopleEngine ?: app.nyagro.people.PeopleEngine(app()) { sessionKeys() }.also { peopleEngine = it }

    fun startPeopleScan(photos: List<app.nyagro.device.PhoneFile>) {
        if (peopleJob?.isActive == true) return
        val engine = people()
        peopleJob = viewModelScope.launch(Dispatchers.Default) {
            engine.load()
            engine.scan(photos)
        }
    }

    fun stopPeopleScan() {
        peopleJob?.cancel()
    }

    // ---- app lock ----

    var lockEnabled by mutableStateOf(prefs.lockEnabled)
        private set

    var hasAppPin by mutableStateOf(prefs.appPinHash.isNotEmpty())
        private set
    var autoLockMs by mutableStateOf(prefs.autoLockMs)
        private set
    var biometricOn by mutableStateOf(prefs.biometricUnlock)
        private set
    var pinFlow by mutableStateOf(PinFlow.None)
        private set

    /** Turning the lock on asks for a new app PIN first. Turning it off forgets the PIN. */
    fun changeLock(on: Boolean) {
        if (on) {
            if (hasAppPin) {
                prefs.lockEnabled = true
                lockEnabled = true
            } else {
                pinFlow = PinFlow.Create
            }
            return
        }
        prefs.lockEnabled = false
        lockEnabled = false
        prefs.appPinHash = ""
        prefs.appPinSalt = ""
        prefs.appPinFails = 0
        prefs.appPinLockUntil = 0L
        prefs.biometricUnlock = false
        hasAppPin = false
        biometricOn = false
    }

    fun startPinFlow(flow: PinFlow) {
        pinFlow = flow
    }

    fun endPinFlow() {
        pinFlow = PinFlow.None
    }

    fun changeAutoLock(ms: Long) {
        prefs.autoLockMs = ms
        autoLockMs = ms
    }

    fun changeBiometric(on: Boolean) {
        prefs.biometricUnlock = on
        biometricOn = on
    }

    /** Saves a new app PIN and turns the lock on. Returns a message when the PIN is not acceptable. */
    suspend fun saveAppPin(pin: String): String? {
        VaultLock.check(VaultLock.PIN, pin)?.let { return it }
        val salt = VaultLock.newSalt()
        val hash = withContext(Dispatchers.Default) { VaultLock.hash(pin, salt) }
        val b64 = { b: ByteArray -> android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP) }
        prefs.appPinSalt = b64(salt)
        prefs.appPinHash = b64(hash)
        prefs.appPinFails = 0
        prefs.appPinLockUntil = 0L
        prefs.lockEnabled = true
        lockEnabled = true
        hasAppPin = true
        return null
    }

    /** Seconds still to wait before another try, or 0. */
    fun appPinWaitLeft(): Long {
        val left = prefs.appPinLockUntil - System.currentTimeMillis()
        return if (left > 0) (left + 999) / 1000 else 0L
    }

    suspend fun appPinUnlock(pin: String): PinResult {
        val wait = appPinWaitLeft()
        if (wait > 0) return PinResult.Wait(wait)
        val ok = try {
            val dec = { s: String -> android.util.Base64.decode(s, android.util.Base64.NO_WRAP) }
            withContext(Dispatchers.Default) { VaultLock.matches(pin, dec(prefs.appPinSalt), dec(prefs.appPinHash)) }
        } catch (_: Exception) {
            false
        }
        if (ok) {
            prefs.appPinFails = 0
            prefs.appPinLockUntil = 0L
            return PinResult.Ok
        }
        val fails = prefs.appPinFails + 1
        prefs.appPinFails = fails
        val secs = VaultLock.waitSeconds(fails)
        if (secs > 0) {
            prefs.appPinLockUntil = System.currentTimeMillis() + secs * 1000
            return PinResult.Wait(secs)
        }
        return PinResult.Wrong((AppLock.FREE_TRIES - fails).coerceAtLeast(0))
    }

    // ---- privacy and transfer switches ----

    var blockScreenshots by mutableStateOf(prefs.blockScreenshots)
        private set

    fun changeBlockScreenshots(on: Boolean) {
        prefs.blockScreenshots = on
        blockScreenshots = on
    }

    var wifiOnly by mutableStateOf(prefs.wifiOnly)
        private set

    fun changeWifiOnly(on: Boolean) {
        prefs.wifiOnly = on
        wifiOnly = on
        rescheduleSync(true)
    }

    var chargingOnly by mutableStateOf(prefs.chargingOnly)
        private set

    fun changeChargingOnly(on: Boolean) {
        prefs.chargingOnly = on
        chargingOnly = on
        rescheduleSync(true)
    }

    /** Why a transfer must wait right now, or null when it may go ahead. */
    private fun transferBlocked(): String? {
        if (wifiOnly) {
            val cm = app().getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            if (cm.isActiveNetworkMetered) return "Wi-Fi only is on. Connect to Wi-Fi, then tap Retry."
        }
        if (chargingOnly) {
            val battery = app().registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val plugged = battery?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) ?: 0
            if (plugged == 0) return "Only while charging is on. Plug in your phone, then tap Retry."
        }
        return null
    }

    // ---- private vault ----

    /** True while the vault is unlocked. It locks again when the app goes to the background. */
    var starred by mutableStateOf(prefs.starred)
        private set

    fun toggleStar(hex: String) {
        if (isDevId(hex)) return
        val now = if (hex in starred) starred - hex else starred + hex
        prefs.starred = now
        starred = now
    }

    // ---- language ----

    var language by mutableStateOf(prefs.language.also { Lang.bengali = it == "bn" })
        private set

    fun changeLanguage(code: String) {
        prefs.language = code
        language = code
        Lang.bengali = code == "bn"
    }

    // ---- hide: keep a file or a person out of the lists ----

    var hiddenFiles by mutableStateOf(prefs.hiddenFiles)
        private set
    var hiddenPeople by mutableStateOf(prefs.hiddenPeople.mapNotNull { it.toIntOrNull() }.toSet())
        private set

    fun hideFile(hex: String) {
        val now = hiddenFiles + hex
        prefs.hiddenFiles = now
        hiddenFiles = now
    }

    fun showFile(hex: String) {
        val now = hiddenFiles - hex
        prefs.hiddenFiles = now
        hiddenFiles = now
    }

    fun hidePerson(id: Int) {
        val now = hiddenPeople + id
        prefs.hiddenPeople = now.map { it.toString() }.toSet()
        hiddenPeople = now
    }

    fun showAllPeople() {
        prefs.hiddenPeople = emptySet()
        hiddenPeople = emptySet()
    }

    // ---- fingerprint for the private vault ----

    var vaultBiometric by mutableStateOf(prefs.vaultBiometric)
        private set

    fun changeVaultBiometric(on: Boolean) {
        prefs.vaultBiometric = on
        vaultBiometric = on
    }

    /** The fingerprint check already passed in the UI: open the vault the same way a right PIN does. */
    fun unlockVaultWithFingerprint() {
        if (!vaultBiometric || prefs.vaultType.isEmpty()) return
        prefs.vaultFails = 0
        prefs.vaultLockUntil = 0L
        vaultPrompt = VaultPrompt.None
        changeVault(true)
    }

    var vaultOpen by mutableStateOf(false)
        private set

    fun changeVault(open: Boolean) {
        vaultOpen = open
    }

    fun moveToVault(hexes: List<String>) {
        if (prefs.vaultType.isEmpty()) {
            // The vault needs its own PIN or password first. The files move as soon as it is set.
            pendingVaultMove = hexes
            vaultPrompt = VaultPrompt.Setup()
            return
        }
        hexes.forEach { moveFile(it, app.nyagro.transfer.VAULT_FOLDER) }
    }

    // ---- vault lock: the vault's own PIN or password ----

    var vaultConfigured by mutableStateOf(prefs.vaultType.isNotEmpty())
        private set
    var vaultType by mutableStateOf(prefs.vaultType)
        private set
    var vaultPrompt by mutableStateOf<VaultPrompt>(VaultPrompt.None)
        private set
    private var pendingVaultMove: List<String>? = null

    /** Opens the vault, or locks it again when it is open. */
    fun requestVault() {
        if (vaultOpen) {
            changeVault(false)
            return
        }
        vaultPrompt = if (prefs.vaultType.isEmpty()) VaultPrompt.Setup() else VaultPrompt.Unlock
    }

    /** Settings: choose a new PIN or password. Only while the vault is open. */
    fun requestVaultLockChange() {
        if (vaultOpen) vaultPrompt = VaultPrompt.Setup(change = true)
    }

    fun dismissVaultPrompt() {
        vaultPrompt = VaultPrompt.None
        pendingVaultMove = null
    }

    fun vaultForgot() {
        vaultPrompt = VaultPrompt.Forgot
    }

    /** Returns a message to show, or null when it worked. */
    suspend fun saveVaultLock(type: String, secret: String, again: String): String? {
        VaultLock.check(type, secret)?.let { return it }
        if (secret != again) return if (type == VaultLock.PIN) "The two PINs are not the same." else "The two passwords are not the same."
        val salt = VaultLock.newSalt()
        val hash = withContext(Dispatchers.Default) { VaultLock.hash(secret, salt) }
        val b64 = { b: ByteArray -> android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP) }
        prefs.vaultType = type
        prefs.vaultSalt = b64(salt)
        prefs.vaultHash = b64(hash)
        prefs.vaultFails = 0
        prefs.vaultLockUntil = 0L
        vaultType = type
        vaultConfigured = true
        vaultPrompt = VaultPrompt.None
        changeVault(true)
        pendingVaultMove?.let { list -> list.forEach { moveFile(it, app.nyagro.transfer.VAULT_FOLDER) } }
        pendingVaultMove = null
        return null
    }

    suspend fun unlockVault(secret: String): String? {
        val now = System.currentTimeMillis()
        if (prefs.vaultLockUntil > now) return "Too many tries. Wait ${(prefs.vaultLockUntil - now + 999) / 1000} seconds."
        val ok = try {
            val dec = { s: String -> android.util.Base64.decode(s, android.util.Base64.NO_WRAP) }
            withContext(Dispatchers.Default) { VaultLock.matches(secret, dec(prefs.vaultSalt), dec(prefs.vaultHash)) }
        } catch (_: Exception) {
            false
        }
        if (ok) {
            prefs.vaultFails = 0
            prefs.vaultLockUntil = 0L
            vaultPrompt = VaultPrompt.None
            changeVault(true)
            return null
        }
        val fails = prefs.vaultFails + 1
        prefs.vaultFails = fails
        val wait = VaultLock.waitSeconds(fails)
        if (wait > 0) {
            prefs.vaultLockUntil = System.currentTimeMillis() + wait * 1000
            return "Wrong ${if (prefs.vaultType == VaultLock.PIN) "PIN" else "password"}. Wait $wait seconds before the next try."
        }
        return "Wrong ${if (prefs.vaultType == VaultLock.PIN) "PIN" else "password"}."
    }

    /** Checks a typed recovery key against this phone's stored data. Returns null when it is the right key. Nothing is changed. */
    suspend fun checkRecoveryKey(text: String): String? {
        val wrap = vault.loadRecoveryWrap() ?: return "This phone has no recovery data. Open Settings > Recovery key."
        return withContext(Dispatchers.Default) {
            try {
                val rk = RecoveryKey.parse(text)
                try {
                    KeyHierarchy.recoverFromWrapped(rk, wrap).wipe()
                } finally {
                    rk.wipe()
                }
                null
            } catch (e: InvalidRecoveryKeyException) {
                "That recovery key is not valid. Please check it for typing mistakes."
            } catch (e: app.nyagro.crypto.CryptoException) {
                "This recovery key does not match your storage."
            }
        }
    }

    /** Forgot the PIN or password: the recovery key proves it is the owner, then a new one can be chosen. */
    suspend fun resetVaultLockWithKey(text: String): String? {
        checkRecoveryKey(text)?.let { return it }
        prefs.vaultFails = 0
        prefs.vaultLockUntil = 0L
        vaultPrompt = VaultPrompt.Setup(reset = true)
        return null
    }

    /** Saves several files into a folder the person picked. */
    fun saveFilesToFolder(hexes: List<String>, tree: Uri) {
        val cr = app().contentResolver
        val parent = try {
            DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        } catch (_: Exception) {
            return
        }
        hexes.forEach { hex ->
            val item = _files.value.firstOrNull { it.id == hex } ?: return@forEach
            val doc = try {
                DocumentsContract.createDocument(cr, parent, item.mime.ifBlank { "application/octet-stream" }, item.name)
            } catch (_: Exception) {
                null
            }
            if (doc != null) saveFile(hex, doc)
        }
    }

    fun saveFile(hex: String, dest: Uri) {
        val cr = app().contentResolver
        runSave(
            hex,
            open = { cr.openOutputStream(dest, "w") },
            undo = { try { DocumentsContract.deleteDocument(cr, dest) } catch (_: Exception) {} },
        )
    }

    /**
     * One save, whatever the target is. [open] gives the stream to write into, [undo] removes a half-written file.
     * [onFail] runs with the error before the failure is shown, and may return true to say it took care of the message.
     */
    private fun runSave(
        hex: String,
        open: () -> java.io.OutputStream?,
        undo: () -> Unit,
        onFail: (Exception) -> Boolean = { false },
        onSaved: () -> Unit = {},
    ) {
        val id = UUID.randomUUID().toString()
        val item = _files.value.firstOrNull { it.id == hex }
        _uploads.update { it + UploadItem(id, item?.name ?: "file", item?.size ?: 0, 0, UploadStatus.Queued, download = true) }
        viewModelScope.launch {
            uploadMutex.withLock {
                try {
                    transferBlocked()?.let { throw IOException(it) }
                    val client = td ?: throw IllegalStateException("Not connected to Telegram.")
                    val k = sessionKeys()
                    val manifest = withContext(Dispatchers.IO) { manifestStore().load(hex, k) }
                    update(id) { it.copy(totalBytes = manifest.plainSize, status = UploadStatus.Uploading) }
                    val out = open() ?: throw IOException("Cannot write to that location.")
                    out.buffered(1 shl 16).use { sink ->
                        Downloader(client, k, prefs.storageChatId).download(manifest, sink) { done ->
                            update(id) { it.copy(doneBytes = done) }
                        }
                    }
                    update(id) { it.copy(doneBytes = it.totalBytes, status = UploadStatus.Done) }
                    onSaved()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Never leave a half-written or unverified file behind.
                    undo()
                    val handled = onFail(e)
                    val note = when (e) {
                        is TdException -> ErrorText.friendly(e.code, e.message ?: "")
                        is app.nyagro.crypto.CryptoException -> "The file could not be verified, so it was not saved."
                        else -> e.message ?: "Save failed."
                    }
                    if (handled) {
                        _uploads.update { list -> list.filterNot { it.id == id } }
                    } else {
                        update(id) { it.copy(status = UploadStatus.Failed, note = note) }
                    }
                }
            }
        }
    }

    // ---- save downloads to: internal storage or SD card ----

    /** "internal" or "sd". */
    var saveTarget by mutableStateOf(prefs.saveTarget)
        private set

    fun changeSaveTarget(target: String) {
        prefs.saveTarget = target
        saveTarget = target
    }

    /** A message about a save that could not go where the person chose, with a way out. */
    data class SaveProblem(val hexes: List<String>, val title: String, val message: String, val canUseInternal: Boolean)

    var saveProblem by mutableStateOf<SaveProblem?>(null)
        private set

    fun dismissSaveProblem() {
        saveProblem = null
    }

    fun saveProblemUseInternal() {
        val p = saveProblem ?: return
        saveProblem = null
        saveDirect(p.hexes, forceInternal = true)
    }

    private fun downloadsDir(sd: Boolean): File? {
        val base = if (sd) PhoneAccess.removableRoots(app()).firstOrNull()?.let { File(it, "Download") }
        else android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
        return base?.let { File(it, "Nyagro") }
    }

    private fun uniqueFile(dir: File, name: String): File {
        val clean = name.replace('/', '_').replace('\\', '_').ifBlank { "file" }
        var f = File(dir, clean)
        if (!f.exists()) return f
        val dot = clean.lastIndexOf('.')
        val stem = if (dot > 0) clean.substring(0, dot) else clean
        val ext = if (dot > 0) clean.substring(dot) else ""
        var n = 1
        while (f.exists() && n < 1000) {
            f = File(dir, "$stem ($n)$ext")
            n++
        }
        return f
    }

    /**
     * Saves straight into the Nyagro folder of Downloads, on the phone or on the SD card, with no picker.
     * Returns false when that is not possible here (Android 10, or no storage permission yet), and the caller
     * then uses the system picker as before.
     */
    fun saveDirect(hexes: List<String>, forceInternal: Boolean = false): Boolean {
        if (android.os.Build.VERSION.SDK_INT == 29 || !PhoneAccess.granted(app())) return false
        val wantSd = saveTarget == "sd" && !forceInternal
        val items = hexes.mapNotNull { h -> _files.value.firstOrNull { it.id == h } }
        if (items.isEmpty()) return true
        val dir = downloadsDir(wantSd)
        if (wantSd && dir == null) {
            saveProblem = SaveProblem(hexes, "Could not save to SD card", "No SD card was found. You can save this file to internal storage instead.", true)
            return true
        }
        if (dir == null) return false
        val need = items.sumOf { it.size }
        val free = try {
            (if (dir.exists()) dir else dir.parentFile ?: dir).let { var d: File? = it; while (d != null && !d.exists()) d = d.parentFile; d?.usableSpace ?: 0L }
        } catch (_: Exception) {
            Long.MAX_VALUE
        }
        if (free < need) {
            saveProblem = SaveProblem(
                hexes,
                if (wantSd) "Not enough space on SD card" else "Not enough space on this phone",
                "This file needs ${ByteFormat.size(need)} and there is ${ByteFormat.size(free)} free. Choose another place or free up space.",
                wantSd,
            )
            return true
        }
        val made = try { dir.isDirectory || dir.mkdirs() } catch (_: Exception) { false }
        if (!made || !dir.canWrite()) {
            if (wantSd) {
                saveProblem = SaveProblem(hexes, "Could not save to SD card", "Android 9 and below can block writing to an SD card. You can save this file to internal storage instead.", true)
                return true
            }
            return false
        }
        items.forEach { item ->
            val target = uniqueFile(dir, item.name)
            runSave(
                item.id,
                open = { java.io.FileOutputStream(target) },
                undo = { try { target.delete() } catch (_: Exception) {} },
                onFail = { e ->
                    if (wantSd && e is IOException && transferBlocked() == null) {
                        saveProblem = SaveProblem(listOf(item.id), "Could not save to SD card", "Android 9 and below can block writing to an SD card. You can save this file to internal storage instead.", true)
                        true
                    } else {
                        false
                    }
                },
                onSaved = {
                    try {
                        android.media.MediaScannerConnection.scanFile(app(), arrayOf(target.path), null, null)
                    } catch (_: Exception) {}
                },
            )
        }
        return true
    }

    // ---- cloud trash ----

    private fun readTrash(): Map<String, TrashInfo> = prefs.trashMeta.mapNotNull { line ->
        val p = line.split('\t')
        if (p.size == 3) p[2].toLongOrNull()?.let { p[0] to TrashInfo(p[1], it) } else null
    }.toMap()

    /** Deleted files and where they came from. */
    var trashInfo by mutableStateOf(readTrash())
        private set

    private fun saveTrash(map: Map<String, TrashInfo>) {
        prefs.trashMeta = map.map { "${it.key}\t${it.value.originalFolder}\t${it.value.deletedAt}" }.toSet()
        trashInfo = map
    }

    private val purging: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet<String>())

    /** Stamps files that reached the trash from another phone, and removes files older than 30 days for good. */
    private fun syncTrash(list: List<FileItem>) {
        val trashed = list.filter { it.inTrash() }
        if (trashed.isEmpty()) return
        val now = System.currentTimeMillis()
        var map = trashInfo
        trashed.forEach { if (it.id !in map) map = map + (it.id to TrashInfo("", now)) }
        if (map != trashInfo) saveTrash(map)
        val limit = now - TRASH_DAYS * 24L * 60 * 60 * 1000
        trashed.filter { (map[it.id]?.deletedAt ?: now) < limit && purging.add(it.id) }
            .forEach { removeForever(it.id, silent = true) }
    }

    /** "Delete" everywhere in the app: the file goes to the trash and can be restored for 30 days. */
    fun deleteFile(hex: String) {
        val item = _files.value.firstOrNull { it.id == hex } ?: return
        if (item.inTrash()) return
        saveTrash(trashInfo + (hex to TrashInfo(item.folder, System.currentTimeMillis())))
        changeManifest(hex, folder = TRASH_FOLDER)
    }

    fun restoreFile(hex: String) {
        val back = trashInfo[hex]?.originalFolder ?: ""
        saveTrash(trashInfo - hex)
        changeManifest(hex, folder = back)
    }

    fun deleteForever(hex: String) = removeForever(hex, silent = false)

    fun emptyTrash() {
        _files.value.filter { it.inTrash() }.forEach { removeForever(it.id, silent = false) }
    }

    private fun removeForever(hex: String, silent: Boolean) {
        val id = UUID.randomUUID().toString()
        viewModelScope.launch {
            uploadMutex.withLock {
                try {
                    val client = td ?: throw IllegalStateException("Not connected to Telegram.")
                    deleteInternal(client, hex)
                    saveTrash(trashInfo - hex)
                    refreshFiles()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (!silent) {
                        val note = if (e is TdException) ErrorText.friendly(e.code, e.message ?: "") else e.message ?: "Delete failed."
                        _uploads.update { it + UploadItem(id, "Delete failed", 0, 0, UploadStatus.Failed, note) }
                    }
                }
            }
            purging.remove(hex)
        }
    }

    private suspend fun deleteInternal(client: TdClient, hex: String) {
        val store = manifestStore()
        val manifest = withContext(Dispatchers.IO) { store.load(hex, sessionKeys()) }
        val ids = manifest.chunks.map { it.messageId } +
            listOfNotNull(store.manifestMessageId(hex), manifest.thumbMessageId.takeIf { it != 0L })
        val req = TdApi.DeleteMessages()
        req.chatId = prefs.storageChatId
        req.messageIds = ids.toLongArray()
        req.revoke = true
        client.call(req)
        store.delete(hex)
        thumbStore().delete(hex)
        thumbCache.remove(hex)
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
        const val MAX_NOTE_BYTES = 1L * 1024 * 1024
        const val MAX_PLAY_BYTES = 800L * 1024 * 1024
    }
}
