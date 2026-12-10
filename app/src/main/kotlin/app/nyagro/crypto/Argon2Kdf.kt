package app.nyagro.crypto

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters

/** Argon2id password KDF for the optional password layer. */
object Argon2Kdf {
    data class Params(val memoryKiB: Int, val iterations: Int, val parallelism: Int) {
        init {
            require(memoryKiB >= 8 * parallelism && iterations >= 1 && parallelism >= 1) { "bad Argon2 params" }
        }
    }

    /** Interactive defaults for phones: 64 MiB, 3 passes, 1 lane. */
    val DEFAULT = Params(memoryKiB = 64 * 1024, iterations = 3, parallelism = 1)

    fun derive(password: CharArray, salt: ByteArray, params: Params = DEFAULT, outLen: Int = 32): ByteArray {
        require(salt.size >= 16) { "salt must be at least 16 bytes" }
        val pw = String(password).toByteArray(Charsets.UTF_8)
        try {
            val p = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withSalt(salt)
                .withIterations(params.iterations)
                .withMemoryAsKB(params.memoryKiB)
                .withParallelism(params.parallelism)
                .build()
            val gen = Argon2BytesGenerator()
            gen.init(p)
            val out = ByteArray(outLen)
            gen.generateBytes(pw, out)
            return out
        } finally {
            pw.fill(0)
        }
    }
}
