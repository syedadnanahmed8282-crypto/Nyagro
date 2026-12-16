package app.nyagro.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** What the private vault is asking the person right now. */
sealed interface VaultPrompt {
    data object None : VaultPrompt
    data object Unlock : VaultPrompt
    data object Forgot : VaultPrompt

    /** Choose a PIN or password. [reset] after the recovery key, [change] when the vault is open. */
    data class Setup(val reset: Boolean = false, val change: Boolean = false) : VaultPrompt
}

/**
 * The vault's own PIN or password. Only a salted, slow hash is kept on this phone, never the secret itself.
 * This is a lock on the app's screen for the vault folder. The files themselves are encrypted in your private
 * channel whatever the lock says. Too many wrong tries make the person wait longer each time.
 */
object VaultLock {
    const val PIN = "pin"
    const val PASSWORD = "password"
    private const val ROUNDS = 150_000
    private const val FREE_TRIES = 5

    fun check(type: String, secret: String): String? = when (type) {
        PIN -> if (secret.length in 4..8 && secret.all { it in '0'..'9' }) null else "A PIN is 4 to 8 digits."
        else -> if (secret.length >= 6) null else "A password needs at least 6 characters."
    }

    fun newSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    fun hash(secret: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, ROUNDS, 256)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun matches(secret: String, salt: ByteArray, expected: ByteArray): Boolean =
        MessageDigest.isEqual(hash(secret, salt), expected)

    /** Seconds to wait after this many wrong tries in a row. */
    fun waitSeconds(fails: Int): Long =
        if (fails < FREE_TRIES) 0 else minOf(30L shl (fails - FREE_TRIES).coerceAtMost(5), 900L)
}
