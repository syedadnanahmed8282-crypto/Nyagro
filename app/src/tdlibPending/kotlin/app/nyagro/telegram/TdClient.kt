package app.nyagro.telegram

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Preview-only fallback used when native TDLib has not been built into `app/src/td/`.
 * Does not simulate login or mock data; reports [AuthState.TdlibNotBuilt] honestly.
 */
class TdClient(@Suppress("UNUSED_PARAMETER") context: Context, @Suppress("UNUSED_PARAMETER") dbKey: ByteArray) {
    private val _auth = MutableStateFlow<AuthState>(AuthState.TdlibNotBuilt)
    val auth: StateFlow<AuthState> = _auth.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun start() {
        _auth.value = AuthState.TdlibNotBuilt
    }

    fun clearError() {
        _error.value = null
    }

    fun submitPhone(@Suppress("UNUSED_PARAMETER") phone: String) = Unit

    fun submitCode(@Suppress("UNUSED_PARAMETER") code: String) = Unit

    fun submitPassword(@Suppress("UNUSED_PARAMETER") password: String) = Unit

    suspend fun fetchAccountName(): String = ""

    fun close() = Unit

    companion object {
        const val isAvailable: Boolean = false
    }
}
