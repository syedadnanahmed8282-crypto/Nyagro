package app.nyagro.crypto

import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream

/** Streams one chunk at a time; memory use is bounded by one frame. */
class ChunkCodec(private val cipher: FrameCipher, private val layout: FrameLayout) {

    /** Reads exactly the plaintext of [chunk] from [input] (positioned at the chunk start) and writes ciphertext. */
    fun encryptChunk(chunk: Int, input: InputStream, output: OutputStream) {
        for (frame in layout.chunkFrames(chunk)) {
            val plain = readExactly(input, layout.framePlainLength(frame))
            output.write(cipher.encryptFrame(frame, plain, layout.isFinalFrame(frame)))
        }
    }

    /** Reads the ciphertext of [chunk] from [input] and writes plaintext. Throws [CryptoException] on any tampering. */
    fun decryptChunk(chunk: Int, input: InputStream, output: OutputStream) {
        for (frame in layout.chunkFrames(chunk)) {
            val sealed = try {
                readExactly(input, layout.frameCipherLength(frame))
            } catch (e: EOFException) {
                throw CryptoException("chunk truncated", e)
            }
            output.write(cipher.decryptFrame(frame, sealed, layout.isFinalFrame(frame)))
        }
    }

    private fun readExactly(input: InputStream, n: Int): ByteArray {
        val buf = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = input.read(buf, off, n - off)
            if (r < 0) throw EOFException("unexpected end of stream")
            off += r
        }
        return buf
    }
}
