package app.nyagro.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.security.SecureRandom

class KeysTest {
    private val rnd = SecureRandom()
    private fun bytes(n: Int) = ByteArray(n).also { rnd.nextBytes(it) }

    private inline fun <reified T : Exception> assertThrows(block: () -> Unit) {
        try {
            block()
            fail("expected ${T::class.java.simpleName}")
        } catch (e: Exception) {
            if (e !is T) throw e
        }
    }

    // --- HKDF: RFC 5869 test case 1 ---
    @Test fun hkdfRfc5869Case1() {
        val ikm = ByteArray(22) { 0x0b }
        val salt = ByteArray(13) { it.toByte() }
        val info = ByteArray(10) { (0xf0 + it).toByte() }
        val okm = Hkdf.derive(ikm, salt, info, 42)
        assertEquals(
            "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
            okm.joinToString("") { "%02x".format(it) },
        )
    }

    // --- Base32 / recovery key ---
    @Test fun base32Roundtrip() {
        for (n in 0..40) {
            val d = bytes(n)
            assertArrayEquals(d, Base32.decode(Base32.encode(d)))
        }
    }

    @Test fun base32KnownVector() {
        assertEquals("91JPRV3F", Base32.encode("Hello".toByteArray()))
    }

    @Test fun recoveryKeyFormatAndParse() {
        val k = RecoveryKey.generate()
        val text = k.format()
        assertEquals(29 + 5, text.length) // 29 chars + 5 dashes
        assertArrayEquals(k.secretBytes(), RecoveryKey.parse(text).secretBytes())
        assertArrayEquals(k.secretBytes(), RecoveryKey.parse(text.lowercase().replace("-", " ")).secretBytes())
    }

    @Test fun recoveryKeyChecksumFailure() {
        val text = RecoveryKey.generate().format().replace("-", "")
        // change one character in the middle to a different valid one
        val i = 10
        val other = if (text[i] == 'A') 'B' else 'A'
        val broken = text.substring(0, i) + other + text.substring(i + 1)
        assertThrows<InvalidRecoveryKeyException> { RecoveryKey.parse(broken) }
    }

    @Test fun recoveryKeyBadInput() {
        assertThrows<InvalidRecoveryKeyException> { RecoveryKey.parse("ABC") }
        assertThrows<InvalidRecoveryKeyException> { RecoveryKey.parse("U".repeat(29)) }
        assertThrows<InvalidRecoveryKeyException> { RecoveryKey.parse("") }
    }

    @Test fun recoveryKeysAreDistinct() {
        assertFalse(RecoveryKey.generate().format() == RecoveryKey.generate().format())
    }

    // --- key wrap ---
    @Test fun keyWrapRoundtrip() {
        val kek = bytes(32); val key = bytes(32)
        val blob = KeyWrap.wrap(kek, key, "a".toByteArray())
        assertArrayEquals(key, KeyWrap.unwrap(kek, blob, "a".toByteArray()))
    }

    @Test fun keyWrapWrongKekOrAadFails() {
        val kek = bytes(32)
        val blob = KeyWrap.wrap(kek, bytes(32), "a".toByteArray())
        assertThrows<CryptoException> { KeyWrap.unwrap(bytes(32), blob, "a".toByteArray()) }
        assertThrows<CryptoException> { KeyWrap.unwrap(kek, blob, "b".toByteArray()) }
        blob[20] = (blob[20].toInt() xor 1).toByte()
        assertThrows<CryptoException> { KeyWrap.unwrap(kek, blob, "a".toByteArray()) }
        assertThrows<CryptoException> { KeyWrap.unwrap(kek, ByteArray(3), "a".toByteArray()) }
    }

    // --- hierarchy ---
    @Test fun fileKeyWrapBoundToFileIdAndVersion() {
        val h = KeyHierarchy.generate()
        val id = bytes(16); val dek = KeyHierarchy.newFileKey()
        val w = h.wrapFileKey(id, 1, dek)
        assertArrayEquals(dek, h.unwrapFileKey(id, 1, w))
        assertThrows<CryptoException> { h.unwrapFileKey(bytes(16), 1, w) }
        assertThrows<CryptoException> { h.unwrapFileKey(id, 2, w) }
        assertThrows<CryptoException> { KeyHierarchy.generate().unwrapFileKey(id, 1, w) }
    }

    @Test fun metadataSealRoundtripAndContext() {
        val h = KeyHierarchy.generate()
        val ctx = "folder:1".toByteArray()
        val blob = h.sealMetadata(ctx, "holiday.jpg".toByteArray())
        assertArrayEquals("holiday.jpg".toByteArray(), h.openMetadata(ctx, blob))
        assertThrows<CryptoException> { h.openMetadata("folder:2".toByteArray(), blob) }
        assertFalse(String(blob, Charsets.ISO_8859_1).contains("holiday"))
    }

    @Test fun masterRecoveryRoundtrip() {
        val h = KeyHierarchy.generate()
        val rk = RecoveryKey.generate()
        val wrapped = h.wrapMasterWithRecovery(rk)
        val back = KeyHierarchy.recoverFromWrapped(RecoveryKey.parse(rk.format()), wrapped)
        assertArrayEquals(h.masterKeyBytes(), back.masterKeyBytes())
        assertArrayEquals(h.metadataKey(), back.metadataKey())
        assertThrows<CryptoException> { KeyHierarchy.recoverFromWrapped(RecoveryKey.generate(), wrapped) }
    }

    @Test fun endToEndFileThroughHierarchy() {
        val h = KeyHierarchy.generate()
        val id = bytes(16); val dek = KeyHierarchy.newFileKey(); val prefix = bytes(4)
        val wrapped = h.wrapFileKey(id, 1, dek)
        val plain = bytes(5000)
        val layout = FrameLayout(plain.size.toLong(), 1024, 2)
        val enc = java.io.ByteArrayOutputStream()
        val codec = ChunkCodec(FrameCipher(dek, id, prefix), layout)
        val input = java.io.ByteArrayInputStream(plain)
        for (c in 0 until layout.chunkCount) codec.encryptChunk(c, input, enc)
        val dek2 = h.unwrapFileKey(id, 1, wrapped)
        val dec = java.io.ByteArrayOutputStream()
        val codec2 = ChunkCodec(FrameCipher(dek2, id, prefix), layout)
        val encIn = java.io.ByteArrayInputStream(enc.toByteArray())
        for (c in 0 until layout.chunkCount) codec2.decryptChunk(c, encIn, dec)
        assertArrayEquals(plain, dec.toByteArray())
        assertTrue(enc.size().toLong() == layout.cipherSize)
    }

    // --- Argon2id (small params so the test is fast; RFC 9106 vectors are not used here) ---
    @Test fun argon2DeterministicAndSensitive() {
        val p = Argon2Kdf.Params(memoryKiB = 64, iterations = 2, parallelism = 1)
        val salt = ByteArray(16) { it.toByte() }
        val a = Argon2Kdf.derive("hunter2".toCharArray(), salt, p)
        assertArrayEquals(a, Argon2Kdf.derive("hunter2".toCharArray(), salt, p))
        assertFalse(a.contentEquals(Argon2Kdf.derive("hunter3".toCharArray(), salt, p)))
        assertFalse(a.contentEquals(Argon2Kdf.derive("hunter2".toCharArray(), ByteArray(16) { 9 }, p)))
        assertEquals(32, a.size)
    }
}
