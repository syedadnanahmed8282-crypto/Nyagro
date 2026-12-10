package app.nyagro.telegram

sealed interface AuthState {
    data object Starting : AuthState
    data object TdlibNotBuilt : AuthState
    data object MissingApiKeys : AuthState
    data object PhoneNeeded : AuthState
    data class CodeNeeded(val phone: String) : AuthState
    data class PasswordNeeded(val hint: String) : AuthState
    data object Ready : AuthState
    data class Unsupported(val what: String) : AuthState
    data object Closed : AuthState
}

class TdException(val code: Int, message: String) : Exception(message)
