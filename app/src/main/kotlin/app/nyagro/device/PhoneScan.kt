package app.nyagro.device

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Name of the recycle bin folder inside the phone's shared storage. Never scanned. */
const val BIN_DIR = ".NyagroBin"

enum class PhoneKind { Images, Videos, Audio, Docs, Apps, Archives, Other }

data class PhoneFile(
    val path: String,
    val size: Long,
    val modified: Long,
    val kind: PhoneKind,
    val isDir: Boolean = false,
) {
    val name: String get() = path.substringAfterLast('/')
    val parent: String get() = path.substringBeforeLast('/', "")
}

data class ScanResult(val files: List<PhoneFile>, val hidden: List<PhoneFile>) {
    fun without(paths: Set<String>): ScanResult =
        ScanResult(files.filter { it.path !in paths }, hidden.filter { it.path !in paths })
}

/**
 * What the phone tools need to read and move files in shared storage.
 * Android 9 and older: the ordinary storage permission. Android 11 and newer: "All files access".
 * Android 10 allows neither for an app built like this one, so the tools are not offered there.
 */
object PhoneAccess {
    val root: File get() = Environment.getExternalStorageDirectory()
    fun supported(): Boolean = Build.VERSION.SDK_INT <= 28 || Build.VERSION.SDK_INT >= 30

    /**
     * Roots of removable storage that is mounted now (an SD card, or a USB drive), apart from the phone's own storage.
     * Each app-specific folder on such a volume sits under the volume's root, so the root is what comes before "/Android/data".
     */
    fun removableRoots(context: Context): List<File> {
        val internal = root.path
        return context.getExternalFilesDirs(null).orEmpty().filterNotNull().mapNotNull { d ->
            val i = d.path.indexOf("/Android/data")
            if (i <= 0) null else File(d.path.substring(0, i))
        }.filter { it.path != internal && it.isDirectory }.distinctBy { it.path }
    }

    fun needsAllFilesAccess(): Boolean = Build.VERSION.SDK_INT >= 30
    fun granted(context: Context): Boolean = when {
        Build.VERSION.SDK_INT >= 30 -> Environment.isExternalStorageManager()
        Build.VERSION.SDK_INT <= 28 ->
            context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED &&
                context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        else -> false
    }
}

private val IMAGE = setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp")
private val VIDEO = setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v")
private val AUDIO = setOf("mp3", "m4a", "aac", "wav", "ogg", "opus", "flac", "amr")
private val DOCS = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "rtf", "odt", "epub")
private val APPS = setOf("apk", "xapk", "apks")
private val ARCHIVES = setOf("zip", "rar", "7z", "tar", "gz")

fun kindOf(name: String): PhoneKind {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when {
        ext in IMAGE -> PhoneKind.Images
        ext in VIDEO -> PhoneKind.Videos
        ext in AUDIO -> PhoneKind.Audio
        ext in DOCS -> PhoneKind.Docs
        ext in APPS -> PhoneKind.Apps
        ext in ARCHIVES -> PhoneKind.Archives
        else -> PhoneKind.Other
    }
}

private fun dirSize(dir: File): Long =
    dir.walkTopDown().onEnter { !Files.isSymbolicLink(it.toPath()) }.filter { it.isFile }.sumOf { it.length() }

object PhoneScanner {
    /**
     * Walks shared storage once. Folders starting with a dot are reported whole as hidden entries and are
     * not searched, so caches do not flood the other lists. The Android folder and symbolic links are skipped.
     * Nothing is logged and nothing leaves the phone.
     */
    suspend fun scan(onProgress: (Int) -> Unit): ScanResult = withContext(Dispatchers.IO) {
        val root = PhoneAccess.root
        val files = ArrayList<PhoneFile>()
        val hidden = ArrayList<PhoneFile>()
        val stack = ArrayDeque<File>()
        stack.addLast(root)
        var seen = 0
        while (stack.isNotEmpty()) {
            ensureActive()
            val dir = stack.removeLast()
            val list = dir.listFiles() ?: continue
            for (f in list) {
                val name = f.name
                if (Files.isSymbolicLink(f.toPath())) continue
                if (f.isDirectory) {
                    if (name == BIN_DIR) continue
                    if (dir == root && name == "Android") continue
                    if (name.startsWith(".")) {
                        hidden += PhoneFile(f.path, dirSize(f), f.lastModified(), PhoneKind.Other, true)
                    } else {
                        stack.addLast(f)
                    }
                } else {
                    val len = f.length()
                    if (name.startsWith(".")) hidden += PhoneFile(f.path, len, f.lastModified(), PhoneKind.Other)
                    else files += PhoneFile(f.path, len, f.lastModified(), kindOf(name))
                    seen++
                    if (seen % 500 == 0) onProgress(seen)
                }
            }
        }
        onProgress(seen)
        ScanResult(files, hidden)
    }

    private fun sha256(file: File): String? = try {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    } catch (e: IOException) {
        null
    }

    /** Files with the same size are compared by a full SHA-256, so only identical copies are grouped. Oldest first. */
    suspend fun findDuplicates(files: List<PhoneFile>, onProgress: (Int, Int) -> Unit): List<List<PhoneFile>> =
        withContext(Dispatchers.IO) {
            val sameSize = files.filter { it.size >= 1024 }.groupBy { it.size }.values.filter { it.size > 1 }
            val total = sameSize.sumOf { it.size }
            var done = 0
            val out = ArrayList<List<PhoneFile>>()
            for (group in sameSize) {
                val byHash = HashMap<String, MutableList<PhoneFile>>()
                for (f in group) {
                    ensureActive()
                    val h = sha256(File(f.path))
                    if (h != null) byHash.getOrPut(h) { ArrayList() }.add(f)
                    done++
                    onProgress(done, total)
                }
                for (same in byHash.values) if (same.size > 1) out += same.sortedBy { it.modified }
            }
            out.sortedByDescending { g -> (g.size - 1) * g[0].size }
        }
}

class BinItem(val id: String, val originalPath: String, val size: Long, val deletedAt: Long, val isDir: Boolean) {
    val name: String get() = originalPath.substringAfterLast('/')
}

/**
 * Files you delete in Nyagro's phone tools are moved here first and removed for good after 30 days.
 * Each item is a renamed copy of the original plus a small note holding where it came from.
 */
object RecycleBin {
    const val KEEP_DAYS = 30
    private const val DAY = 24L * 60 * 60 * 1000

    private fun dir(): File = File(PhoneAccess.root, BIN_DIR).also { it.mkdirs() }

    fun trash(path: String): Boolean {
        val src = File(path)
        if (!src.exists()) return false
        val root = PhoneAccess.root.canonicalPath
        val canon = src.canonicalPath
        if (!canon.startsWith("$root/") || canon.startsWith("$root/$BIN_DIR")) return false
        val id = UUID.randomUUID().toString().replace("-", "")
        val isDir = src.isDirectory
        val size = if (isDir) dirSize(src) else src.length()
        val dst = File(dir(), "$id.bin")
        if (!src.renameTo(dst)) return false
        return try {
            File(dir(), "$id.meta").writeText("${src.path}\n$size\n${System.currentTimeMillis()}\n${if (isDir) 1 else 0}\n")
            true
        } catch (e: IOException) {
            dst.renameTo(src)
            false
        }
    }

    /** Lists what is in the bin, newest first, and removes anything older than 30 days. */
    fun list(): List<BinItem> {
        val out = ArrayList<BinItem>()
        val now = System.currentTimeMillis()
        val metas = dir().listFiles { f -> f.name.endsWith(".meta") } ?: return out
        for (m in metas) {
            val id = m.name.removeSuffix(".meta")
            val bin = File(dir(), "$id.bin")
            val lines = try { m.readLines() } catch (e: IOException) { emptyList() }
            if (lines.size < 4 || !bin.exists()) {
                if (!bin.exists()) m.delete()
                continue
            }
            val at = lines[2].toLongOrNull() ?: 0L
            if (now - at > KEEP_DAYS * DAY) {
                bin.deleteRecursively()
                m.delete()
                continue
            }
            out += BinItem(id, lines[0], lines[1].toLongOrNull() ?: 0L, at, lines[3] == "1")
        }
        return out.sortedByDescending { it.deletedAt }
    }

    fun restore(item: BinItem): Boolean {
        val bin = File(dir(), "${item.id}.bin")
        if (!bin.exists()) return false
        var target = File(item.originalPath)
        target.parentFile?.mkdirs()
        var n = 0
        while (target.exists()) {
            n++
            val nm = item.name
            val dot = nm.lastIndexOf('.')
            val stem = if (dot > 0) nm.substring(0, dot) else nm
            val ext = if (dot > 0) nm.substring(dot) else ""
            target = File(File(item.originalPath).parentFile, "$stem (restored${if (n > 1) " $n" else ""})$ext")
        }
        val ok = bin.renameTo(target)
        if (ok) File(dir(), "${item.id}.meta").delete()
        return ok
    }

    fun deleteForever(item: BinItem) {
        File(dir(), "${item.id}.bin").deleteRecursively()
        File(dir(), "${item.id}.meta").delete()
    }

    fun emptyAll() {
        list().forEach { deleteForever(it) }
    }

    /** Days left before the item is removed for good. */
    fun daysLeft(item: BinItem): Int {
        val left = KEEP_DAYS - ((System.currentTimeMillis() - item.deletedAt) / DAY).toInt()
        return left.coerceIn(0, KEEP_DAYS)
    }
}
