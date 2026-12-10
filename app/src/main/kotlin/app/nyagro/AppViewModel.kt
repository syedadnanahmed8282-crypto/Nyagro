package app.nyagro

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.nyagro.crypto.Hkdf
import app.nyagro.crypto.KeyHierarchy
import app.nyagro.crypto.RecoveryKey
import app.nyagro.security.LocalKeyVault
import app.nyagro.telegram.AuthState
import app.nyagro.telegram.TdClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

enum class Stage { Splash, Setup, Login, Connected }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val vault = LocalKeyVault(app)

    var stage by mutableStateOf(Stage.Splash)
        private set

    /** Shown once during setup, held in memory only. */
    var recoveryText by mutableStateOf<String?>(null)
        private set

    private val _auth = MutableStateFlow<AuthState>(AuthState.Starting)
    val authState: StateFlow<AuthState> = _auth.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _accountName = MutableStateFlow<String?>(null)
    val accountName: StateFlow<String?> = _accountName.asStateFlow()

    private var td: TdClient? = null
    private var pendingKeys: KeyHierarchy? = null
    private var pendingWrap: ByteArray? = null

    fun onSplashFinished() {
        if (vault.hasMasterKey()) {
            stage = Stage.Login
            startTelegram()
        } else {
            prepareSetup()
            stage = Stage.Setup
        }
    }

    private fun prepareSetup() {
        if (pendingKeys != null) return
        val keys = KeyHierarchy.generate()
        val recovery = RecoveryKey.generate()
        val text = recovery.format()
        val wrap = keys.wrapMasterWithRecovery(recovery)
        // Prove the displayed key really restores the master key before the user is asked to save it.
        val check = KeyHierarchy.recoverFromWrapped(RecoveryKey.parse(text), wrap)
        check.wipe()
        recovery.wipe()
        pendingKeys = keys
        pendingWrap = wrap
        recoveryText = text
    }

    fun confirmRecoverySaved() {
        val keys = pendingKeys ?: return
        val wrap = pendingWrap ?: return
        vault.store(keys.masterKeyBytes())
        vault.storeRecoveryWrap(wrap)
        keys.wipe()
        pendingKeys = null
        pendingWrap = null
        recoveryText = null
        stage = Stage.Login
        startTelegram()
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
        val me: TdApi.User = client.call(TdApi.GetMe())
        _accountName.value = listOf(me.firstName, me.lastName).filter { it.isNotBlank() }.joinToString(" ")
        stage = Stage.Connected
    }

    fun submitPhone(phone: String) = td?.submitPhone(phone)
    fun submitCode(code: String) = td?.submitCode(code)
    fun submitPassword(password: String) = td?.submitPassword(password)
    fun clearError() = td?.clearError()

    override fun onCleared() {
        td?.close()
    }
}
