package app.nyagro

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import app.nyagro.crypto.KeyHierarchy
import app.nyagro.crypto.RecoveryKey
import app.nyagro.security.LocalKeyVault

enum class Stage { Splash, Setup, Ready }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val vault = LocalKeyVault(app)

    var stage by mutableStateOf(Stage.Splash)
        private set

    /** Shown once during setup, held in memory only. */
    var recoveryText by mutableStateOf<String?>(null)
        private set

    private var pendingKeys: KeyHierarchy? = null
    private var pendingWrap: ByteArray? = null

    fun onSplashFinished() {
        if (vault.hasMasterKey()) {
            stage = Stage.Ready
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
        stage = Stage.Ready
    }
}
