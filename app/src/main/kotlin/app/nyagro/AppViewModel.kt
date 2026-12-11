package app.nyagro

import android.app.Application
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
import app.nyagro.telegram.AuthState
import app.nyagro.telegram.ChannelState
import app.nyagro.telegram.ErrorText
import app.nyagro.telegram.StorageChannel
import app.nyagro.telegram.TdClient
import app.nyagro.telegram.TdException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

enum class Stage { Splash, Onboarding, Login, Recovery, Permission, Home }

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

    private var td: TdClient? = null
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
        val master = vault.load() ?: return
        val dbKey = try {
            Hkdf.derive(master, null, "nyagro/v1/tdlib-db".toByteArray(), 32)
        } finally {
            master.fill(0)
        }
        val client = TdClient(getApplication(), dbKey)
        td = client
        viewModelScope.launch {
            client.auth.collect { state ->
                _auth.value = state
                if (state is AuthState.Ready) onTelegramReady(client)
            }
        }
        viewModelScope.launch { client.error.collect { _error.value = it } }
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
        if (prefs.recoveryConfirmed) {
            proceedAfterRecovery()
        } else {
            try {
                prepareRecovery()
                stage = Stage.Recovery
            } catch (e: Exception) {
                _auth.value = AuthState.Unsupported("recovery key: ${e.message}")
            }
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
                val wrap = vault.loadRecoveryWrap() ?: throw IllegalStateException("recovery data missing")
                StorageChannel(client, prefs).ensure(ChannelHeader.encode(wrap))
                ChannelState.Ready
            } catch (e: CancellationException) {
                throw e
            } catch (e: TdException) {
                ChannelState.Failed(ErrorText.friendly(e.code, e.message ?: ""))
            } catch (e: Exception) {
                ChannelState.Failed(e.message ?: "Unknown error")
            }
        }
    }

    // ---- login input ----

    fun submitPhone(phone: String) = td?.submitPhone(phone)
    fun submitCode(code: String) = td?.submitCode(code)
    fun submitPassword(password: String) = td?.submitPassword(password)
    fun clearError() = td?.clearError()

    override fun onCleared() {
        td?.close()
    }
}
