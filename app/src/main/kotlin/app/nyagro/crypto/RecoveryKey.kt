package app.nyagro.crypto

import java.security.MessageDigest
import java.security.SecureRandom

class InvalidRecoveryKeyException(message: String) : Exception(message)

/**
 * 128-bit random recovery secret plus a 16-bit checksum so typing mistakes are caught.
 * Text form: Crockford Base32, 29 characters, shown in groups of 5.
 * The checksum only detects typos; it adds no security.
 */
class RecoveryKey private constructor(private val secret: ByteArray) {

    fun secretBytes(): ByteArray = secret.copyOf()

    fun format(): String =
        Base32.encode(secret + checksum(secret)).chunked(GROUP).joinToString("-")

    fun wipe() = secret.fill(0)

    companion object {
        const val SECRET_LEN = 16
        private const val CHECK_LEN = 2
        private const val GROUP = 5
        private const val TEXT_LEN = 29

        fun generate(random: SecureRandom = SecureRandom()): RecoveryKey {
            val s = ByteArray(SECRET_LEN)
            random.nextBytes(s)
            return RecoveryKey(s)
        }

        fun parse(text: String): RecoveryKey {
            val compact = text.filter { it != ' ' && it != '-' && it != '\n' && it != '\t' }
            if (compact.length != TEXT_LEN) throw InvalidRecoveryKeyException("wrong length")
            val raw = try {
                Base32.decode(compact)
            } catch (e: IllegalArgumentException) {
                throw InvalidRecoveryKeyException("invalid character")
            }
            if (raw.size != SECRET_LEN + CHECK_LEN) throw InvalidRecoveryKeyException("wrong length")
            val s = raw.copyOfRange(0, SECRET_LEN)
            val given = raw.copyOfRange(SECRET_LEN, SECRET_LEN + CHECK_LEN)
            if (!MessageDigest.isEqual(given, checksum(s))) throw InvalidRecoveryKeyException("checksum mismatch")
            return RecoveryKey(s)
        }

        /** Normalises one typed group for comparison: upper case, no separators, I/L as 1 and O as 0. */
        fun normalizeGroup(text: String): String =
            text.uppercase().filter { it != ' ' && it != '-' && it != '\n' && it != '\t' }.map {
                when (it) {
                    'I', 'L' -> '1'
                    'O' -> '0'
                    else -> it
                }
            }.joinToString("")

        private fun checksum(s: ByteArray): ByteArray =
            MessageDigest.getInstance("SHA-256").digest(s).copyOf(CHECK_LEN)
    }
}
