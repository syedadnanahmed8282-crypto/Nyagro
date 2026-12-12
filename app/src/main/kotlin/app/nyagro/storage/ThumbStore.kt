package app.nyagro.storage

import java.io.File
import java.io.IOException

/** Local copies of sealed thumbnails (already encrypted, so the folder holds nothing readable without the key). */
class ThumbStore(private val dir: File) {
    init {
        dir.mkdirs()
    }

    fun put(hex: String, sealed: ByteArray) {
        val tmp = File(dir, "$hex.t.tmp")
        tmp.writeBytes(sealed)
        if (!tmp.renameTo(File(dir, "$hex.t"))) {
            tmp.delete()
            throw IOException("could not write thumbnail")
        }
    }

    fun get(hex: String): ByteArray? = File(dir, "$hex.t").takeIf { it.isFile }?.readBytes()

    fun delete(hex: String) {
        File(dir, "$hex.t").delete()
    }

    companion object {
        fun context(hex: String) = "thumb:$hex".toByteArray()
    }
}
