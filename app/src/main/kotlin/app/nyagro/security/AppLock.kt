package app.nyagro.security

/** Which app PIN screen the person is in, outside the lock screen. */
enum class PinFlow { None, Create, ResetWithKey }

/** What happened when the person typed an app PIN. */
sealed interface PinResult {
    data object Ok : PinResult
    data class Wrong(val left: Int) : PinResult
    data class Wait(val seconds: Long) : PinResult
}

/**
 * The app's own lock: a PIN of 4 to 8 digits, kept only as a salted slow hash on this phone (the same hashing the
 * vault lock uses). It is a lock on the screen. It is not an encryption key. If the PIN is forgotten, the
 * recovery key proves ownership and a new PIN can be chosen.
 */
object AppLock {
    const val FREE_TRIES = 5
    const val MIN = 4
    const val MAX = 8

    val choices: List<Pair<Long, String>> = listOf(
        0L to "Immediately",
        60_000L to "After 1 minute",
        300_000L to "After 5 minutes",
        900_000L to "After 15 minutes",
    )

    fun autoLabel(ms: Long): String = choices.firstOrNull { it.first == ms }?.second ?: "After 1 minute"
}

/** Everything Settings needs to show and change the app lock, in one piece. */
data class AppLockSettings(
    val hasPin: Boolean = false,
    val autoLockMs: Long = 60_000L,
    val biometricOn: Boolean = false,
    val biometricAvailable: Boolean = false,
    val onAutoLock: (Long) -> Unit = {},
    val onBiometric: (Boolean) -> Unit = {},
    val onPinFlow: (PinFlow) -> Unit = {},
)
