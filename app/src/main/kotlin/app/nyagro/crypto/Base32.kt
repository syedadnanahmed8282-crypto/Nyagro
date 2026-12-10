package app.nyagro.crypto

/** Crockford Base32 without padding. Decoding is case-insensitive and maps I/L to 1 and O to 0. */
object Base32 {
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    fun encode(data: ByteArray): String {
        val sb = StringBuilder((data.size * 8 + 4) / 5)
        var buffer = 0
        var bits = 0
        for (b in data) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                sb.append(ALPHABET[(buffer shr (bits - 5)) and 31])
                bits -= 5
            }
            buffer = buffer and ((1 shl bits) - 1)
        }
        if (bits > 0) sb.append(ALPHABET[(buffer shl (5 - bits)) and 31])
        return sb.toString()
    }

    /** Ignores spaces and dashes. Throws [IllegalArgumentException] on any other invalid character. */
    fun decode(text: String): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        var buffer = 0
        var bits = 0
        for (raw in text) {
            if (raw == ' ' || raw == '-' || raw == '\n' || raw == '\t') continue
            val c = when (val u = raw.uppercaseChar()) {
                'I', 'L' -> '1'
                'O' -> '0'
                else -> u
            }
            val v = ALPHABET.indexOf(c)
            require(v >= 0) { "invalid character" }
            buffer = (buffer shl 5) or v
            bits += 5
            if (bits >= 8) {
                out.write((buffer shr (bits - 8)) and 0xFF)
                bits -= 8
            }
            buffer = buffer and ((1 shl bits) - 1)
        }
        return out.toByteArray()
    }
}
