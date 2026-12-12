package app.nyagro.storage

import app.nyagro.crypto.CryptoException
import app.nyagro.crypto.KeyHierarchy
import app.nyagro.telegram.ErrorText
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.SecureRandom

class StorageTest {
    private val rnd = SecureRandom()
    private fun bytes(n: Int) = ByteArray(n).also { rnd.nextBytes(it) }
    private fun tmp(): File = Files.createTempDirectory("nyagro-test").toFile()

    private fun sample(keys: KeyHierarchy, chunks: Int = 3, name: String = "Holiday photo ✓.jpg"): FileManifest {
        val id = bytes(16)
        val size = 40L * 1024 * 1024 + 5 // 3 chunks with default layout
        return FileManifest(
            fileId = id, name = name, mime = "image/jpeg", plainSize = size, createdAtMillis = 1_700_000_000_000,
            keyVersion = 1, noncePrefix = bytes(4), frameSize = 1 shl 20, framesPerChunk = 16,
            wrappedKey = keys.wrapFileKey(id, 1, KeyHierarchy.newFileKey()), sha256 = bytes(32),
            chunks = (0 until chunks).map { ChunkRef(it, 1000L + it, 16L * 1024 * 1024 + 256) },
        )
    }

    private fun rejected(block: () -> Unit) {
        try {
            block(); fail("expected CryptoException")
        } catch (_: CryptoException) {
        }
    }

    @Test fun manifestRoundtrip() {
        val m = sample(KeyHierarchy.generate())
        val back = FileManifest.decode(m.encode())
        assertEquals(m.name, back.name)
        assertEquals(m.mime, back.mime)
        assertEquals(m.plainSize, back.plainSize)
        assertArrayEquals(m.fileId, back.fileId)
        assertArrayEquals(m.wrappedKey, back.wrappedKey)
        assertArrayEquals(m.sha256, back.sha256)
        assertEquals(m.chunks, back.chunks)
        assertTrue(back.isComplete())
        assertEquals(3, back.layout().chunkCount)
    }

    @Test fun incompleteManifestIsDetected() {
        assertFalse(sample(KeyHierarchy.generate(), chunks = 2).isComplete())
    }

    @Test fun manifestDecodeRejectsGarbage() {
        rejected { FileManifest.decode(ByteArray(10)) }
        val good = sample(KeyHierarchy.generate()).encode()
        rejected { FileManifest.decode(good.copyOf(good.size - 3)) }
        rejected { FileManifest.decode(good + byteArrayOf(1)) }
    }

    @Test fun storeSealsAndReloads() {
        val keys = KeyHierarchy.generate()
        val store = ManifestStore(tmp())
        val m = sample(keys)
        val sealed = store.save(m, keys)
        assertFalse(String(sealed, Charsets.ISO_8859_1).contains("Holiday"))
        val back = store.load(m.fileIdHex, keys)
        assertEquals(m.name, back.name)
        assertEquals(1, store.list(keys).size)
    }

    @Test fun storeRejectsWrongKeyAndTampering() {
        val keys = KeyHierarchy.generate()
        val dir = tmp()
        val store = ManifestStore(dir)
        val m = sample(keys)
        store.save(m, keys)
        rejected { store.load(m.fileIdHex, KeyHierarchy.generate()) }
        assertEquals(0, store.list(KeyHierarchy.generate()).size)
        val f = File(dir, m.fileIdHex + ".mf")
        val b = f.readBytes(); b[b.size / 2] = (b[b.size / 2].toInt() xor 1).toByte(); f.writeBytes(b)
        rejected { store.load(m.fileIdHex, keys) }
        assertEquals(0, store.list(keys).size)
    }

    @Test fun storeRejectsManifestMovedToAnotherName() {
        val keys = KeyHierarchy.generate()
        val dir = tmp()
        val store = ManifestStore(dir)
        val a = sample(keys); val b = sample(keys)
        store.save(a, keys)
        File(dir, a.fileIdHex + ".mf").copyTo(File(dir, b.fileIdHex + ".mf"))
        rejected { store.load(b.fileIdHex, keys) }
    }

    @Test fun messageIdAndDelete() {
        val keys = KeyHierarchy.generate()
        val store = ManifestStore(tmp())
        val m = sample(keys)
        store.save(m, keys)
        assertNull(store.manifestMessageId(m.fileIdHex))
        store.saveManifestMessageId(m.fileIdHex, 987654321L)
        assertEquals(987654321L, store.manifestMessageId(m.fileIdHex))
        store.delete(m.fileIdHex)
        assertEquals(0, store.list(keys).size)
        assertNull(store.manifestMessageId(m.fileIdHex))
    }

    @Test fun byteFormat() {
        assertEquals("512 B", ByteFormat.size(512))
        assertEquals("1.0 KB", ByteFormat.size(1024))
        assertEquals("2.4 MB", ByteFormat.size((2.4 * 1024 * 1024).toLong()))
        assertEquals("48.0 MB", ByteFormat.size(48L * 1024 * 1024))
        assertEquals("1.5 GB", ByteFormat.size(1536L * 1024 * 1024))
    }

    @Test fun retryAfterParsing() {
        assertEquals(38, ErrorText.retryAfterSeconds("Too Many Requests: retry after 38"))
        assertEquals(300, ErrorText.retryAfterSeconds("FLOOD_WAIT_300"))
        assertNull(ErrorText.retryAfterSeconds("PHONE_NUMBER_INVALID"))
    }

    @Test fun importSealedRestoresOnAFreshStore() {
        val keys = KeyHierarchy.generate()
        val m = sample(keys)
        val a = ManifestStore(tmp())
        val sealed = a.save(m, keys)
        val b = ManifestStore(tmp())
        val got = b.importSealed(m.fileIdHex, sealed, keys)
        assertEquals(m.name, got.name)
        assertEquals(1, b.list(keys).size)
        assertEquals(m.plainSize, b.load(m.fileIdHex, keys).plainSize)
    }

    @Test fun importSealedRejectsWrongKeyWrongNameAndDamage() {
        val keys = KeyHierarchy.generate()
        val m = sample(keys)
        val sealed = ManifestStore(tmp()).save(m, keys)
        val b = ManifestStore(tmp())
        rejected { b.importSealed(m.fileIdHex, sealed, KeyHierarchy.generate()) }
        rejected { b.importSealed("00".repeat(16), sealed, keys) }
        val damaged = sealed.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        rejected { b.importSealed(m.fileIdHex, damaged, keys) }
        assertEquals(0, b.list(keys).size)
    }

    @Test fun version2KeepsFolderAndThumbnail() {
        val m = sample(KeyHierarchy.generate()).with(name = "b.jpg", folder = "Trips/2024 ✓", thumbMessageId = 77)
        val back = FileManifest.decode(m.encode())
        assertEquals("Trips/2024 ✓", back.folder)
        assertEquals(77L, back.thumbMessageId)
        assertEquals("b.jpg", back.name)
        assertEquals(m.chunks, back.chunks)
        assertArrayEquals(m.wrappedKey, back.wrappedKey)
        assertArrayEquals(m.sha256, back.sha256)
    }

    @Test fun version1ManifestsStillOpen() {
        val m = sample(KeyHierarchy.generate())
        val v2 = m.encode()
        // Version 1 is version 2 without the folder block (4 bytes, empty) and the thumbnail id (8 bytes).
        val v1 = v2.copyOf(v2.size - 12)
        v1[4] = 1
        val back = FileManifest.decode(v1)
        assertEquals("", back.folder)
        assertEquals(0L, back.thumbMessageId)
        assertEquals(m.name, back.name)
        assertEquals(m.chunks, back.chunks)
        assertTrue(back.isComplete())
    }

    @Test fun renameKeepsEverythingElse() {
        val m = sample(KeyHierarchy.generate())
        val r = m.with(name = "new name.txt")
        assertEquals("new name.txt", r.name)
        assertEquals(m.fileIdHex, r.fileIdHex)
        assertEquals(m.plainSize, r.plainSize)
    }

    @Test fun thumbStoreRoundtrip() {
        val t = ThumbStore(tmp())
        assertNull(t.get("abc"))
        t.put("abc", byteArrayOf(1, 2, 3))
        assertArrayEquals(byteArrayOf(1, 2, 3), t.get("abc"))
        t.delete("abc")
        assertNull(t.get("abc"))
    }
}
