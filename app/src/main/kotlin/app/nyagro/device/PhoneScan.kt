package app.nyagro.device

import android.Manifest
import android.content.Context
import android.content.ContentUris
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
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
    /** Set only for the Android 10 media list: where to read the file from, since it has no usable path. */
    val uri: String? = null,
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
 * Android 10 gives an app like this one neither, so there the tools read photos, videos and music only, and cannot delete.
 */
object PhoneAccess {
    val root: File get() = Environment.getExternalStorageDirectory()
    fun supported(): Boolean = true
    fun mediaOnly(): Boolean = Build.VERSION.SDK_INT == 29

    /** Roots of removable storage that is mounted now (an SD card or a USB drive), apart from the phone's own storage. */
    fun removableRoots(context: Context): List<File> {
        val internal = root.path
        return context.getExternalFilesDirs(null).orEmpty().filterNotNull().mapNotNull { d ->
            val i = d.path.indexOf("/Android/data")
            if (i <= 0) null else File(d.path.substring(0, i))
        }.filter { it.path != internal && it.isDirectory }.distinctBy { it.path }
    }

    fun allRoots(context: Context): List<File> = listOf(root) + removableRoots(context)

    fun volumeOf(context: Context, path: String): File? =
        allRoots(context).firstOrNull { path.startsWith(it.path + "/") }

    fun needsAllFilesAccess(): Boolean = Build.VERSION.SDK_INT >= 30
    fun granted(context: Context): Boolean {
        fun has(p: String) = context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
        return when {
            Build.VERSION.SDK_INT >= 30 -> Environment.isExternalStorageManager()
            Build.VERSION.SDK_INT == 29 -> has(Manifest.permission.READ_EXTERNAL_STORAGE)
            else -> has(Manifest.permission.READ_EXTERNAL_STORAGE) && has(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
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
    suspend fun scan(context: Context, onProgress: (Int) -> Unit): ScanResult =
        if (PhoneAccess.mediaOnly()) scanMedia(context, onProgress) else scanFiles(context, onProgress)

    /**
     * Walks shared storage once, the phone's own and any SD card. Folders starting with a dot are reported whole as
     * hidden entries and are not searched, so caches do not flood the other lists. The Android folder and symbolic
     * links are skipped. Nothing is logged and nothing leaves the phone.
     */
    private suspend fun scanFiles(context: Context, onProgress: (Int) -> Unit): ScanResult = withContext(Dispatchers.IO) {
        val roots = PhoneAccess.allRoots(context)
        val rootPaths = roots.map { it.path }.toSet()
        val files = ArrayList<PhoneFile>()
        val hidden = ArrayList<PhoneFile>()
        val stack = ArrayDeque<File>()
        roots.forEach { stack.addLast(it) }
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
                    if (dir.path in rootPaths && name == "Android") continue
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

    /** Android 10: photos, videos and music from the media library. Other files and hidden files cannot be seen. */
    private suspend fun scanMedia(context: Context, onProgress: (Int) -> Unit): ScanResult = withContext(Dispatchers.IO) {
        val files = ArrayList<PhoneFile>()
        val sources = listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI to PhoneKind.Images,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI to PhoneKind.Videos,
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to PhoneKind.Audio,
        )
        var seen = 0
        for ((base, kind) in sources) {
            val cols = arrayOf(
                MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns.RELATIVE_PATH,
            )
            context.contentResolver.query(base, cols, null, null, null)?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val iName = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val iSize = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val iDate = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val iRel = c.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
                while (c.moveToNext()) {
                    ensureActive()
                    val name = c.getString(iName) ?: continue
                    val rel = c.getString(iRel) ?: ""
                    files += PhoneFile(
                        "/$rel$name", c.getLong(iSize), c.getLong(iDate) * 1000L, kind,
                        uri = ContentUris.withAppendedId(base, c.getLong(iId)).toString(),
                    )
                    seen++
                    if (seen % 500 == 0) onProgress(seen)
                }
            }
        }
        onProgress(seen)
        ScanResult(files, emptyList())
    }

    private fun sha256(context: Context, f: PhoneFile): String? = try {
        val md = MessageDigest.getInstance("SHA-256")
        val stream = if (f.uri != null) context.contentResolver.openInputStream(Uri.parse(f.uri)) else FileInputStream(File(f.path))
        stream?.use { input ->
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
    } catch (e: SecurityException) {
        null
    }

    /** Files with the same size are compared by a full SHA-256, so only identical copies are grouped. Oldest first. */
    suspend fun findDuplicates(context: Context, files: List<PhoneFile>, onProgress: (Int, Int) -> Unit): List<List<PhoneFile>> =
        withContext(Dispatchers.IO) {
            val sameSize = files.filter { it.size >= 1024 }.groupBy { it.size }.values.filter { it.size > 1 }
            val total = sameSize.sumOf { it.size }
            var done = 0
            val out = ArrayList<List<PhoneFile>>()
            for (group in sameSize) {
                val byHash = HashMap<String, MutableList<PhoneFile>>()
                for (f in group) {
                    ensureActive()
                    val h = sha256(context, f)
                    if (h != null) byHash.getOrPut(h) { ArrayList() }.add(f)
                    done++
                    onProgress(done, total)
                }
                for (same in byHash.values) if (same.size > 1) out += same.sortedBy { it.modified }
            }
            out.sortedByDescending { g -> (g.size - 1) * g[0].size }
        }
}

class BinItem(val id: String, val volume: String, val originalPath: String, val size: Long, val deletedAt: Long, val isDir: Boolean) {
    val name: String get() = originalPath.substringAfterLast('/')
}

/**
 * Files you delete in Nyagro's phone tools are moved here first and removed for good after 30 days.
 * Each storage (the phone's own, an SD card) has its own bin folder, so a move never copies across storages.
 * Each item is a renamed copy of the original plus a small note holding where it came from.
 */
object RecycleBin {
    const val KEEP_DAYS = 30
    private const val DAY = 24L * 60 * 60 * 1000

    private fun binOf(volume: String): File = File(volume, BIN_DIR)

    fun trash(context: Context, path: String): Boolean {
        val src = File(path)
        if (!src.exists()) return false
        val vol = PhoneAccess.volumeOf(context, path) ?: return false
        val root = vol.canonicalPath
        val canon = src.canonicalPath
        if (!canon.startsWith("$root/") || canon.startsWith("$root/$BIN_DIR")) return false
        val bin = binOf(vol.path)
        bin.mkdirs()
        if (!bin.isDirectory) return false
        val id = UUID.randomUUID().toString().replace("-", "")
        val isDir = src.isDirectory
        val size = if (isDir) dirSize(src) else src.length()
        val dst = File(bin, "$id.bin")
        if (!src.renameTo(dst)) return false
        return try {
            File(bin, "$id.meta").writeText("${src.path}\n$size\n${System.currentTimeMillis()}\n${if (isDir) 1 else 0}\n")
            true
        } catch (e: IOException) {
            dst.renameTo(src)
            false
        }
    }

    /** Lists what is in every bin, newest first, and removes anything older than 30 days. */
    fun list(context: Context): List<BinItem> {
        val out = ArrayList<BinItem>()
        val now = System.currentTimeMillis()
        for (vol in PhoneAccess.allRoots(context)) {
            val bin = binOf(vol.path)
            val metas = bin.listFiles { f -> f.name.endsWith(".meta") } ?: continue
            for (m in metas) {
                val id = m.name.removeSuffix(".meta")
                val data = File(bin, "$id.bin")
                val lines = try { m.readLines() } catch (e: IOException) { emptyList() }
                if (lines.size < 4 || !data.exists()) {
                    if (!data.exists()) m.delete()
                    continue
                }
                val at = lines[2].toLongOrNull() ?: 0L
                if (now - at > KEEP_DAYS * DAY) {
                    data.deleteRecursively()
                    m.delete()
                    continue
                }
                out += BinItem(id, vol.path, lines[0], lines[1].toLongOrNull() ?: 0L, at, lines[3] == "1")
            }
        }
        return out.sortedByDescending { it.deletedAt }
    }

    fun restore(item: BinItem): Boolean {
        val bin = binOf(item.volume)
        val data = File(bin, "${item.id}.bin")
        if (!data.exists()) return false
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
        val ok = data.renameTo(target)
        if (ok) File(bin, "${item.id}.meta").delete()
        return ok
    }

    fun deleteForever(item: BinItem) {
        val bin = binOf(item.volume)
        File(bin, "${item.id}.bin").deleteRecursively()
        File(bin, "${item.id}.meta").delete()
    }

    fun emptyAll(context: Context) {
        list(context).forEach { deleteForever(it) }
    }

    /** Days left before the item is removed for good. */
    fun daysLeft(item: BinItem): Int {
        val left = KEEP_DAYS - ((System.currentTimeMillis() - item.deletedAt) / DAY).toInt()
        return left.coerceIn(0, KEEP_DAYS)
    }
}
