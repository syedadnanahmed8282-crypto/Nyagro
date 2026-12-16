package app.nyagro.people

import app.nyagro.crypto.KeyHierarchy
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/** One face found in one photo on this phone. [box] is left, top, right, bottom as fractions of the photo. */
class FaceRec(
    val path: String,
    val uri: String?,
    val size: Long,
    val modified: Long,
    val box: FloatArray,
    val vec: FloatArray,
    var person: Int,
) {
    val photoKey: String get() = photoKey(path, uri, modified)
    val area: Float get() = (box[2] - box[0]) * (box[3] - box[1])
}

fun photoKey(path: String, uri: String?, modified: Long): String = (uri ?: path) + "|" + modified

/** Everything People knows: the faces, the names the person gave, and which photos were already looked at. */
class PeopleData {
    val faces = ArrayList<FaceRec>()
    val names = HashMap<Int, String>()
    val done = HashSet<String>()
    var nextId = 1
}

/**
 * Stores People on this phone only, sealed with the same key as the file list, in the app's private folder
 * that is left out of backups. The face numbers are personal data, so they never go anywhere else.
 */
class PeopleStore(private val dir: File) {
    private val file get() = File(dir, "people.bin")

    fun load(keys: KeyHierarchy): PeopleData {
        val data = PeopleData()
        if (!file.isFile) return data
        try {
            val plain = keys.openMetadata(CONTEXT, file.readBytes())
            DataInputStream(ByteArrayInputStream(plain)).use { i ->
                if (i.readUnsignedByte() != VERSION) throw IOException("unknown people version")
                data.nextId = i.readInt()
                repeat(i.readInt()) { data.names[i.readInt()] = i.readUTF() }
                repeat(i.readInt()) { data.done += i.readUTF() }
                val n = i.readInt()
                if (n < 0 || n > 2_000_000) throw IOException("bad people data")
                repeat(n) {
                    val path = i.readUTF()
                    val uri = if (i.readBoolean()) i.readUTF() else null
                    val size = i.readLong()
                    val modified = i.readLong()
                    val box = FloatArray(4) { i.readFloat() }
                    val vec = FloatArray(FaceEmbedder.DIM) { i.readFloat() }
                    data.faces += FaceRec(path, uri, size, modified, box, vec, i.readInt())
                }
            }
        } catch (e: Exception) {
            // A damaged or foreign file is ignored: People simply starts again.
            return PeopleData()
        }
        return data
    }

    fun save(data: PeopleData, keys: KeyHierarchy) {
        dir.mkdirs()
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { o ->
            o.writeByte(VERSION)
            o.writeInt(data.nextId)
            o.writeInt(data.names.size)
            data.names.forEach { (id, name) -> o.writeInt(id); o.writeUTF(name) }
            o.writeInt(data.done.size)
            data.done.forEach { o.writeUTF(it) }
            o.writeInt(data.faces.size)
            for (f in data.faces) {
                o.writeUTF(f.path)
                o.writeBoolean(f.uri != null)
                f.uri?.let { o.writeUTF(it) }
                o.writeLong(f.size)
                o.writeLong(f.modified)
                f.box.forEach { o.writeFloat(it) }
                f.vec.forEach { o.writeFloat(it) }
                o.writeInt(f.person)
            }
        }
        val sealed = keys.sealMetadata(CONTEXT, bytes.toByteArray())
        val tmp = File(dir, "people.bin.tmp")
        tmp.outputStream().use { it.write(sealed); it.fd.sync() }
        if (!tmp.renameTo(file)) {
            tmp.delete()
            throw IOException("could not save People")
        }
    }

    fun delete() {
        file.delete()
        File(dir, "people.bin.tmp").delete()
    }

    private companion object {
        const val VERSION = 1
        val CONTEXT = "people:v1".toByteArray()
    }
}
