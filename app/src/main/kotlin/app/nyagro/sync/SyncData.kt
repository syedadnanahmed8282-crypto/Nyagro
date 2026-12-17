package app.nyagro.sync

import app.nyagro.crypto.KeyHierarchy
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/** A phone folder that is backed up. [since] is 0 to include files that already exist, else only newer files count. */
class SyncFolder(val id: String, val path: String, val cloudFolder: String, val since: Long, var enabled: Boolean, var twoWay: Boolean = true, var syncDeletes: Boolean = false)

/**
 * What was done with one file. [hex] is the cloud file it became, or empty while it is still being sent.
 * [prev] is the older cloud version that moves to the trash once the new one arrives.
 */
class SyncEntry(val size: Long, val modified: Long, var hex: String, var prev: String)

class SyncData {
    val folders = ArrayList<SyncFolder>()
    val entries = HashMap<String, SyncEntry>()
}

/** Keeps the folder list and what was sent on this phone only, sealed with the same key as the file list. */
class SyncStore(private val dir: File) {
    private val file get() = File(dir, "sync.bin")

    fun load(keys: KeyHierarchy): SyncData {
        val data = SyncData()
        if (!file.isFile) return data
        try {
            val plain = keys.openMetadata(CONTEXT, file.readBytes())
            DataInputStream(ByteArrayInputStream(plain)).use { i ->
                val version = i.readUnsignedByte()
                if (version < 1 || version > VERSION) throw IOException("unknown sync version")
                val nf = i.readInt()
                if (nf < 0 || nf > 1000) throw IOException("bad sync data")
                repeat(nf) {
                    val id = i.readUTF()
                    val path = i.readUTF()
                    val cloud = i.readUTF()
                    val since = i.readLong()
                    val enabled = i.readBoolean()
                    val twoWay = if (version >= 2) i.readBoolean() else true
                    val deletes = if (version >= 3) i.readBoolean() else false
                    data.folders += SyncFolder(id, path, cloud, since, enabled, twoWay, deletes)
                }
                val ne = i.readInt()
                if (ne < 0 || ne > 5_000_000) throw IOException("bad sync data")
                repeat(ne) {
                    val path = i.readUTF()
                    data.entries[path] = SyncEntry(i.readLong(), i.readLong(), i.readUTF(), i.readUTF())
                }
            }
        } catch (e: Exception) {
            // A damaged or foreign file is ignored; files already in the cloud are recognised again by name and size.
            return SyncData()
        }
        return data
    }

    fun save(data: SyncData, keys: KeyHierarchy) {
        dir.mkdirs()
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { o ->
            o.writeByte(VERSION)
            o.writeInt(data.folders.size)
            for (f in data.folders) {
                o.writeUTF(f.id); o.writeUTF(f.path); o.writeUTF(f.cloudFolder); o.writeLong(f.since); o.writeBoolean(f.enabled); o.writeBoolean(f.twoWay); o.writeBoolean(f.syncDeletes)
            }
            o.writeInt(data.entries.size)
            for ((path, e) in data.entries) {
                o.writeUTF(path); o.writeLong(e.size); o.writeLong(e.modified); o.writeUTF(e.hex); o.writeUTF(e.prev)
            }
        }
        val sealed = keys.sealMetadata(CONTEXT, bytes.toByteArray())
        val tmp = File(dir, "sync.bin.tmp")
        tmp.outputStream().use { it.write(sealed); it.fd.sync() }
        if (!tmp.renameTo(file)) {
            tmp.delete()
            throw IOException("could not save sync")
        }
    }

    private companion object {
        const val VERSION = 3
        val CONTEXT = "sync:v1".toByteArray()
    }
}
