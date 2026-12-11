package app.nyagro.crypto

import java.util.Base64

/**
 * Text of the pinned header message in the storage channel.
 * It carries only the master key wrapped by the recovery key, so a new phone that knows the
 * recovery key can unlock everything. Without the recovery key it is opaque random data.
 */
object ChannelHeader {
    private const val PREFIX = "NYAGRO1:"

    fun encode(wrappedMaster: ByteArray): String =
        PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(wrappedMaster)

    /** Returns null when [text] is not a Nyagro header. */
    fun decode(text: String): ByteArray? {
        val t = text.trim()
        if (!t.startsWith(PREFIX)) return null
        return try {
            Base64.getUrlDecoder().decode(t.removePrefix(PREFIX))
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}
