package app.nyagro.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom

class FrameCipherTest {
    private val rnd = SecureRandom()
    private fun bytes(n: Int) = ByteArray(n).also { rnd.nextBytes(it) }

    private fun cipher(key: ByteArray = bytes(32), id: ByteArray = bytes(16), prefix: ByteArray = bytes(4)) =
        FrameCipher(key, id, prefix)

    private fun assertRejected(block: () -> Unit) {
        try {
            block()
            fail("expected CryptoException")
        } catch (_: CryptoException) {
        }
    }

    @Test fun frameRoundtrip() {
        val c = cipher()
        val p = bytes(1000)
        assertArrayEquals(p, c.decryptFrame(3, c.encryptFrame(3, p, false), false))
    }

    @Test fun emptyFrameRoundtrip() {
        val c = cipher()
        assertArrayEquals(ByteArray(0), c.decryptFrame(0, c.encryptFrame(0, ByteArray(0), true), true))
    }

    @Test fun wrongKeyRejected() {
        val key = bytes(32); val id = bytes(16); val pre = bytes(4)
        val ct = FrameCipher(key, id, pre).encryptFrame(0, bytes(64), true)
        assertRejected { FrameCipher(bytes(32), id, pre).decryptFrame(0, ct, true) }
    }

    @Test fun wrongNoncePrefixRejected() {
        val key = bytes(32); val id = bytes(16)
        val ct = FrameCipher(key, id, bytes(4)).encryptFrame(0, bytes(64), true)
        assertRejected { FrameCipher(key, id, bytes(4)).decryptFrame(0, ct, true) }
    }

    @Test fun wrongFileIdRejected() {
        val key = bytes(32); val pre = bytes(4)
        val ct = FrameCipher(key, bytes(16), pre).encryptFrame(0, bytes(64), true)
        assertRejected { FrameCipher(key, bytes(16), pre).decryptFrame(0, ct, true) }
    }

    @Test fun modifiedCiphertextRejected() {
        val c = cipher()
        val ct = c.encryptFrame(0, bytes(500), false)
        ct[10] = (ct[10].toInt() xor 1).toByte()
        assertRejected { c.decryptFrame(0, ct, false) }
    }

    @Test fun corruptedTagRejected() {
        val c = cipher()
        val ct = c.encryptFrame(0, bytes(500), false)
        ct[ct.size - 1] = (ct[ct.size - 1].toInt() xor 0x80).toByte()
        assertRejected { c.decryptFrame(0, ct, false) }
    }

    @Test fun reorderedFrameRejected() {
        val c = cipher()
        val ct = c.encryptFrame(1, bytes(100), false)
        assertRejected { c.decryptFrame(2, ct, false) }
    }

    @Test fun finalFlagIsBound() {
        val c = cipher()
        val ct = c.encryptFrame(4, bytes(100), false)
        assertRejected { c.decryptFrame(4, ct, true) }
    }

    @Test fun tooShortRejected() {
        assertRejected { cipher().decryptFrame(0, ByteArray(5), true) }
    }

    private fun encryptAll(layout: FrameLayout, c: FrameCipher, plain: ByteArray): List<ByteArray> =
        (0 until layout.chunkCount).map { ch ->
            val out = ByteArrayOutputStream()
            val skip = (0 until ch).sumOf { layout.chunkPlainLength(it) }.toInt()
            ChunkCodec(c, layout).encryptChunk(ch, ByteArrayInputStream(plain, skip, plain.size - skip), out)
            out.toByteArray()
        }

    private fun decryptAll(layout: FrameLayout, c: FrameCipher, chunks: List<ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        for (ch in chunks.indices) ChunkCodec(c, layout).decryptChunk(ch, ByteArrayInputStream(chunks[ch]), out)
        return out.toByteArray()
    }

    @Test fun chunkRoundtripVariousSizes() {
        for (size in listOf(0, 1, 63, 64, 65, 199, 200, 201, 1000, 4096)) {
            val layout = FrameLayout(size.toLong(), frameSize = 64, framesPerChunk = 3)
            val c = cipher()
            val plain = bytes(size)
            val chunks = encryptAll(layout, c, plain)
            assertEquals(layout.chunkCount, chunks.size)
            for (i in chunks.indices) assertEquals(layout.chunkCipherLength(i), chunks[i].size.toLong())
            assertEquals(layout.cipherSize, chunks.sumOf { it.size.toLong() })
            assertArrayEquals("size $size", plain, decryptAll(layout, c, chunks))
        }
    }

    @Test fun defaultLayoutSizes() {
        val l = FrameLayout(40L * 1024 * 1024 + 5)
        assertEquals(41L, l.frameCount)
        assertEquals(3, l.chunkCount)
        assertEquals(l.plainSize, (0 until l.chunkCount).sumOf { l.chunkPlainLength(it) })
        assertEquals(40L, l.frameForOffset(40L * 1024 * 1024))
    }

    @Test fun missingChunkDetected() {
        val layout = FrameLayout(1000, frameSize = 64, framesPerChunk = 3)
        val c = cipher()
        val chunks = encryptAll(layout, c, bytes(1000)).toMutableList()
        chunks.removeAt(1)
        assertRejected { decryptAll(layout, c, chunks) }
    }

    @Test fun truncatedFileDetected() {
        val layout = FrameLayout(1000, frameSize = 64, framesPerChunk = 3)
        val c = cipher()
        val chunks = encryptAll(layout, c, bytes(1000)).toMutableList()
        val last = chunks.last()
        chunks[chunks.size - 1] = last.copyOf(last.size - 20)
        assertRejected { decryptAll(layout, c, chunks) }
    }

    @Test fun framesDroppedAtEndDetectedByFinalFlag() {
        // Attacker keeps whole frames but claims a shorter file: final flag no longer matches.
        val full = FrameLayout(256, frameSize = 64, framesPerChunk = 8)
        val c = cipher()
        val chunk = encryptAll(full, c, bytes(256))[0]
        val shorter = FrameLayout(192, frameSize = 64, framesPerChunk = 8)
        val cut = chunk.copyOf((64 + 16) * 3)
        assertRejected { decryptAll(shorter, c, listOf(cut)) }
    }

    @Test fun swappedChunksDetected() {
        val layout = FrameLayout(1000, frameSize = 64, framesPerChunk = 3)
        val c = cipher()
        val chunks = encryptAll(layout, c, bytes(1000)).toMutableList()
        val a = chunks[0]; chunks[0] = chunks[1]; chunks[1] = a
        assertRejected { decryptAll(layout, c, chunks) }
    }

    @Test fun noncesAreUniquePerFrame() {
        val c = cipher()
        val p = ByteArray(32)
        val a = c.encryptFrame(0, p, false)
        val b = c.encryptFrame(1, p, false)
        assertTrue(!a.contentEquals(b))
    }
}
