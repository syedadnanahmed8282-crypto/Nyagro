package app.nyagro.sync

import android.content.Context
import android.net.Uri
import app.nyagro.crypto.KeyHierarchy
import app.nyagro.device.BIN_DIR
import app.nyagro.device.PhoneAccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.util.UUID

/** Called by the app when one of the engine's uploads ends. */
class SyncHook(val done: (String) -> Unit, val failed: () -> Unit)

/** A file in the cloud, as the engine needs to know it. */
class CloudFile(val id: String, val name: String, val size: Long, val folder: String, val created: Long)

/** What the engine needs from the rest of the app. */
class SyncHost(
    val ready: () -> Boolean,
    val blocked: () -> String?,
    val refresh: suspend () -> Unit,
    val upload: (File, String, SyncHook) -> Unit,
    val findCloud: (name: String, size: Long, folder: String) -> String?,
    val replaceOld: (String) -> Unit,
    val isInterrupted: (String) -> Boolean,
    val cloudFiles: () -> List<CloudFile>,
    val download: (String, File, SyncHook) -> Unit,
    /** 0 in the cloud, 1 in the cloud trash, 2 gone from the cloud, 3 not known right now (the list is not loaded). */
    val cloudStatus: (String) -> Int,
    /** Moves a phone file to Nyagro's Recycle bin. True when it was moved. */
    val binLocal: (File) -> Boolean,
)

data class FolderInfo(val id: String, val path: String, val cloud: String, val enabled: Boolean, val synced: Int, val twoWay: Boolean = true, val syncDeletes: Boolean = false)

data class SyncState(
    val loaded: Boolean = false,
    val folders: List<FolderInfo> = emptyList(),
    val running: Boolean = false,
    val total: Int = 0,
    val sent: Int = 0,
    val failed: Int = 0,
    val message: String? = null,
)

/**
 * Backs up chosen phone folders to the cloud, one way: phone to cloud. A file that was already sent is not sent again,
 * a changed file is sent as a new version and the old version goes to the cloud trash, and a file deleted on the phone is
 * left alone in the cloud. Everything it remembers stays on this phone, sealed.
 */
class SyncEngine(
    private val context: Context,
    dir: File,
    private val scope: CoroutineScope,
    private val keys: () -> KeyHierarchy,
    private val host: SyncHost,
) {
    private class Candidate(val path: String, val size: Long, val modified: Long, val cloud: String, val prev: String, val hex: String = "")
    private val Candidate.down: Boolean get() = hex.isNotEmpty()

    private val store = SyncStore(dir)
    private val lock = Mutex()
    private var data = SyncData()
    private var loaded = false
    private val queue = ArrayDeque<Candidate>()
    private val inFlight = HashSet<String>()
    private val failedPaths = HashSet<String>()
    private var active = 0
    private var running = false
    private var runTotal = 0
    private var runSent = 0
    private var runFailed = 0
    private var runCloudTrashed = 0
    private var runPhoneBinned = 0
    private var guardNote: String? = null
    private var message: String? = null

    private val _state = MutableStateFlow(SyncState())
    val state: StateFlow<SyncState> = _state.asStateFlow()

    private fun publish() {
        val folders = data.folders.map { f ->
            val prefix = f.path + "/"
            FolderInfo(f.id, f.path, f.cloudFolder, f.enabled, data.entries.count { (p, e) -> e.hex.isNotEmpty() && p.startsWith(prefix) }, f.twoWay, f.syncDeletes)
        }
        _state.value = SyncState(loaded, folders, running, runTotal, runSent, runFailed, message)
    }

    private fun saveLocked() {
        try {
            store.save(data, keys())
        } catch (_: Exception) {
        }
    }

    suspend fun load() {
        withContext(Dispatchers.IO) {
            lock.withLock {
                if (!loaded) {
                    data = try { store.load(keys()) } catch (_: Exception) { SyncData() }
                    loaded = true
                }
                publish()
            }
        }
    }

    fun hasEnabledFolders(): Boolean = _state.value.folders.any { it.enabled }

    /** Returns a message when the folder cannot be added, or null when it was added. */
    suspend fun addFolder(path: String, cloud: String, existing: Boolean): String? = withContext(Dispatchers.IO) {
        load()
        lock.withLock {
            val dirF = File(path)
            val clean = cleanCloudName(cloud)
            when {
                !dirF.isDirectory -> "That folder cannot be read."
                clean == null -> "Use a name without empty parts, and no part starting with a dot."
                PhoneAccess.allRoots(context).any { it.path == dirF.path } || dirF.name.startsWith(".") || dirF.name == BIN_DIR ->
                    "Choose a folder inside your storage, not the whole storage."
                data.folders.any { path == it.path || path.startsWith(it.path + "/") || it.path.startsWith("$path/") } ->
                    "This folder, or one around or inside it, is already backed up."
                else -> {
                    data.folders += SyncFolder(UUID.randomUUID().toString(), dirF.path, clean, if (existing) 0L else System.currentTimeMillis(), true)
                    saveLocked()
                    publish()
                    null
                }
            }
        }
    }

    suspend fun removeFolder(id: String) {
        withContext(Dispatchers.IO) {
            lock.withLock {
                val f = data.folders.firstOrNull { it.id == id } ?: return@withLock
                data.folders.remove(f)
                val prefix = f.path + "/"
                data.entries.keys.removeAll { it.startsWith(prefix) }
                queue.removeAll { it.path.startsWith(prefix) }
                saveLocked()
                publish()
            }
        }
    }

    suspend fun setTwoWay(id: String, on: Boolean) {
        withContext(Dispatchers.IO) {
            lock.withLock {
                data.folders.firstOrNull { it.id == id }?.twoWay = on
                saveLocked()
                publish()
            }
        }
    }

    suspend fun setSyncDeletes(id: String, on: Boolean) {
        withContext(Dispatchers.IO) {
            lock.withLock {
                data.folders.firstOrNull { it.id == id }?.syncDeletes = on
                saveLocked()
                publish()
            }
        }
    }

    suspend fun setEnabled(id: String, on: Boolean) {
        withContext(Dispatchers.IO) {
            lock.withLock {
                data.folders.firstOrNull { it.id == id }?.enabled = on
                saveLocked()
                publish()
            }
        }
    }

    /** Stops sending more files. Files already travelling finish; they can be cancelled in Transfers. */
    fun stop() {
        scope.launch(Dispatchers.IO) {
            lock.withLock {
                queue.clear()
                running = false
                message = "Stopped."
                publish()
            }
        }
    }

    /** Looks at every enabled folder and sends what is new or changed. [manual] also retries files that failed before. */
    suspend fun syncNow(manual: Boolean) {
        load()
        val snapshot: Pair<List<SyncFolder>, Map<String, SyncEntry>>? = lock.withLock {
            when {
                running -> null
                data.folders.none { it.enabled } -> {
                    if (manual) { message = "Add a folder first."; publish() }
                    null
                }
                !PhoneAccess.granted(context) || PhoneAccess.mediaOnly() -> {
                    if (manual) { message = "Folder sync needs access to all files on this phone."; publish() }
                    null
                }
                !host.ready() -> {
                    if (manual) { message = "Your cloud is not ready yet. Try again in a moment."; publish() }
                    null
                }
                host.blocked() != null -> {
                    message = BLOCKED
                    publish()
                    null
                }
                else -> {
                    running = true
                    message = "Looking for new files…"
                    runTotal = 0; runSent = 0; runFailed = 0; runCloudTrashed = 0; runPhoneBinned = 0; guardNote = null
                    if (manual) failedPaths.clear()
                    publish()
                    Pair(
                        data.folders.filter { it.enabled }.map { SyncFolder(it.id, it.path, it.cloudFolder, it.since, true, it.twoWay, it.syncDeletes) },
                        HashMap(data.entries),
                    )
                }
            }
        }
        if (snapshot == null) return
        val folders = snapshot.first
        val entries = snapshot.second
        try {
            withContext(Dispatchers.IO) { host.refresh() }
            val found = withContext(Dispatchers.IO) { scan(folders, entries) }
            lock.withLock {
                val removed = applyDeletionsLocked(folders, manual)
                for (c in found) {
                    if (c.path in inFlight || c.path in failedPaths) continue
                    if (host.isInterrupted(Uri.fromFile(File(c.path)).toString())) continue
                    val have = host.findCloud(c.path.substringAfterLast('/'), c.size, c.cloud)
                    if (have != null && have != c.prev) {
                        // The same file is already in that cloud folder (sent by hand or by an earlier sync).
                        data.entries[c.path] = SyncEntry(c.size, c.modified, have, "")
                        continue
                    }
                    queue.addLast(c)
                }
                queueDownloadsLocked(folders, removed)
                runTotal = queue.size
                saveLocked()
                pumpLocked()
                publish()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            lock.withLock { running = false; publish() }
            throw e
        } catch (e: Exception) {
            lock.withLock {
                running = false
                message = "Could not look through the folders: " + (e.message ?: "unknown error")
                publish()
            }
        }
    }

    /**
     * Deletions follow in both directions, only for folders with "Sync deletions" on, and always through a trash:
     * deleted on the phone -> the cloud file goes to the cloud trash (30 days);
     * in the cloud trash -> the phone file goes to Nyagro's Recycle bin (30 days).
     * A phone file edited since the last sync is never removed because of a cloud deletion; it is sent again instead.
     * When many files vanish at once on an automatic run, nothing is removed until the person taps Sync now.
     * Returns the cloud files handled here, so they are not brought back in the same run.
     */
    private fun applyDeletionsLocked(folders: List<SyncFolder>, manual: Boolean): Set<String> {
        val handled = HashSet<String>()
        try { app.nyagro.device.RecycleBin.list(context) } catch (_: Exception) { } // also clears items older than 30 days
        for (f in folders) {
            if (!f.syncDeletes) continue
            val root = File(f.path)
            // A missing or unreadable folder (an SD card taken out, access removed) must never look like "everything deleted".
            if (!root.isDirectory || root.listFiles() == null) continue
            val mounted = try { android.os.Environment.getExternalStorageState(root) == android.os.Environment.MEDIA_MOUNTED } catch (_: Exception) { true }
            if (!mounted) continue
            val prefix = f.path + "/"
            val mine = data.entries.filter { (p, e) -> e.hex.isNotEmpty() && p.startsWith(prefix) }
            val cloudDeleted = ArrayList<String>()
            val phoneDeleted = ArrayList<String>()
            val forget = ArrayList<String>()
            for ((path, e) in mine) {
                val missing = !File(path).exists()
                val status = host.cloudStatus(e.hex)
                if (status == 3) continue
                if (status == 0) {
                    if (missing) phoneDeleted += path
                } else if (missing) {
                    forget += path
                } else if (status == 1) {
                    cloudDeleted += path
                }
            }
            forget.forEach { data.entries.remove(it) }
            val limit = maxOf(10, mine.size * 3 / 10)
            if (!manual && (phoneDeleted.size > limit || cloudDeleted.size > limit)) {
                guardNote = "Many files disappeared at once (${phoneDeleted.size + cloudDeleted.size}), so none were removed on the other side. Tap Sync now to confirm."
                continue
            }
            for (path in phoneDeleted) {
                val e = data.entries[path] ?: continue
                try {
                    host.replaceOld(e.hex)
                    handled += e.hex
                    data.entries.remove(path)
                    runCloudTrashed++
                } catch (_: Exception) {
                }
            }
            for (path in cloudDeleted) {
                val e = data.entries[path] ?: continue
                val file = File(path)
                handled += e.hex
                val unchanged = file.isFile && file.length() == e.size && file.lastModified() == e.modified
                if (unchanged) {
                    if (host.binLocal(file)) {
                        data.entries.remove(path)
                        runPhoneBinned++
                    }
                } else {
                    data.entries.remove(path) // edited since: keep it, and it is sent again as a new file
                }
            }
        }
        saveLocked()
        return handled
    }

    /** Cloud files in a linked cloud folder that this phone has never seen are saved into the matching phone folder. */
    private fun queueDownloadsLocked(folders: List<SyncFolder>, skip: Set<String>) {
        val wanted = folders.filter { it.twoWay }
        if (wanted.isEmpty()) return
        val known = HashSet<String>(skip)
        for (e in data.entries.values) {
            if (e.hex.isNotEmpty()) known += e.hex
            if (e.prev.isNotEmpty()) known += e.prev
        }
        val cloud = try { host.cloudFiles() } catch (_: Exception) { return }
        for (f in wanted) {
            val rootDir = File(f.path)
            val rootCanon = try { rootDir.canonicalPath } catch (_: Exception) { continue }
            for (cf in cloud) {
                if (cf.id in known || cf.created < f.since) continue
                if (cf.folder != f.cloudFolder && !cf.folder.startsWith(f.cloudFolder + "/")) continue
                val parts = cf.folder.removePrefix(f.cloudFolder).split('/').filter { it.isNotEmpty() }
                if (parts.any { it == "." || it == ".." || it.startsWith(".") }) continue
                var dir = rootDir
                for (part in parts) dir = File(dir, part.replace('\\', '_'))
                var target = File(dir, safeFileName(cf.name))
                val canon = try { target.canonicalPath } catch (_: Exception) { continue }
                if (!canon.startsWith("$rootCanon/")) continue
                if (target.exists()) {
                    if (target.isFile && target.length() == cf.size) {
                        // The same file is already here: remember it, do not copy it again.
                        data.entries[target.path] = SyncEntry(target.length(), target.lastModified(), cf.id, "")
                        known += cf.id
                        continue
                    }
                    target = freeName(target)
                }
                if (queue.any { it.path == target.path }) continue
                queue.addLast(Candidate(target.path, cf.size, 0L, cf.folder, "", cf.id))
                known += cf.id
            }
        }
    }

    private fun safeFileName(raw: String): String {
        val cleaned = raw.map { if (it == '/' || it == '\\' || it.code < 32) '_' else it }.joinToString("").trim()
        val base = if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") "file" else cleaned
        return if (base.length <= 120) base else base.take(100) + "." + base.substringAfterLast('.', "").take(15)
    }

    private fun freeName(f: File): File {
        val stem = f.name.substringBeforeLast('.', f.name)
        val ext = if (f.name.contains('.')) "." + f.name.substringAfterLast('.') else ""
        var n = 1
        while (n < 1000) {
            val c = File(f.parentFile, "$stem ($n)$ext")
            if (!c.exists()) return c
            n++
        }
        return f
    }

    private fun scan(folders: List<SyncFolder>, entries: Map<String, SyncEntry>): List<Candidate> {
        val now = System.currentTimeMillis()
        val out = ArrayList<Candidate>()
        for (f in folders) {
            val root = File(f.path)
            if (!root.isDirectory) continue
            val walk = root.walkTopDown()
                .onEnter { d -> d == root || (!d.name.startsWith(".") && d.name != BIN_DIR && !Files.isSymbolicLink(d.toPath())) }
                .maxDepth(MAX_DEPTH)
            for (file in walk) {
                if (!file.isFile || !eligible(file, now)) continue
                val mod = file.lastModified()
                if (mod < f.since) continue
                val size = file.length()
                val e = entries[file.path]
                if (e != null && e.size == size && e.modified == mod && e.hex.isNotEmpty()) continue
                val rel = file.parentFile?.relativeTo(root)?.path.orEmpty().replace('\\', '/')
                val cloud = if (rel.isEmpty()) f.cloudFolder else f.cloudFolder + "/" + rel
                out += Candidate(file.path, size, mod, cloud, if (e == null) "" else e.hex.ifEmpty { e.prev })
            }
        }
        return out
    }

    private fun eligible(f: File, now: Long): Boolean {
        val name = f.name
        if (name.startsWith(".")) return false
        if (name.substringAfterLast('.', "").lowercase() in SKIP_EXT) return false
        val mod = f.lastModified()
        // A file changed in the last minute may still be written, so it waits for the next round.
        return mod > 0 && now - mod >= SETTLE_MS && f.length() > 0
    }

    /** Sends the next files, a few at a time. Call with the lock held. */
    private fun pumpLocked() {
        while (active < MAX_ACTIVE && queue.isNotEmpty()) {
            if (host.blocked() != null) {
                queue.clear()
                message = BLOCKED
                break
            }
            val c = queue.removeFirst()
            val file = File(c.path)
            if (c.down) {
                val space = try { file.parentFile?.let { var d: File? = it; while (d != null && !d.exists()) d = d.parentFile; d?.usableSpace } } catch (_: Exception) { null }
                if (space != null && space < c.size + MIN_FREE) {
                    runFailed++
                    message = "Not enough free space on this phone to bring cloud files here."
                    continue
                }
                inFlight += c.path
                active++
                host.download(c.hex, file, SyncHook(done = { hex -> onDone(c.path, hex, true) }, failed = { onFailed(c.path) }))
                continue
            }
            if (!file.isFile || file.length() != c.size || file.lastModified() != c.modified) {
                runTotal = (runTotal - 1).coerceAtLeast(0) // changed meanwhile: the next round picks it up
                continue
            }
            data.entries[c.path] = SyncEntry(c.size, c.modified, "", c.prev)
            inFlight += c.path
            active++
            host.upload(file, c.cloud, SyncHook(done = { hex -> onDone(c.path, hex) }, failed = { onFailed(c.path) }))
        }
        finishIfIdleLocked()
    }

    private fun finishIfIdleLocked() {
        if (active == 0 && queue.isEmpty() && running) {
            running = false
            val parts = ArrayList<String>()
            if (message == BLOCKED) {
                parts += BLOCKED
            } else {
                if (runSent > 0) parts += "Synced $runSent files."
                if (runCloudTrashed > 0) parts += "$runCloudTrashed moved to the cloud trash."
                if (runPhoneBinned > 0) parts += "$runPhoneBinned moved to the phone Recycle bin."
                if (runFailed > 0) parts += message?.takeIf { it.startsWith("Not enough") } ?: "$runFailed files could not be synced. Tap Sync now to try again."
                guardNote?.let { parts += it }
            }
            message = if (parts.isEmpty()) "Everything is up to date." else parts.joinToString(" ")
            saveLocked()
        }
    }

    private fun onDone(path: String, hex: String, download: Boolean = false) {
        scope.launch(Dispatchers.IO) {
            lock.withLock {
                inFlight -= path
                active = (active - 1).coerceAtLeast(0)
                failedPaths -= path
                val e = data.entries[path]
                if (download) {
                    val f = File(path)
                    data.entries[path] = SyncEntry(f.length(), f.lastModified(), hex, "")
                    runSent++
                    saveLocked()
                } else if (e != null) {
                    val prev = e.prev
                    e.hex = hex
                    e.prev = ""
                    if (prev.isNotEmpty() && prev != hex) {
                        try { host.replaceOld(prev) } catch (_: Exception) { }
                    }
                    runSent++
                    saveLocked()
                }
                if (running) pumpLocked()
                publish()
            }
        }
    }

    private fun onFailed(path: String) {
        scope.launch(Dispatchers.IO) {
            lock.withLock {
                inFlight -= path
                active = (active - 1).coerceAtLeast(0)
                failedPaths += path
                runFailed++
                if (running) pumpLocked()
                publish()
            }
        }
    }

    companion object {
        private const val MAX_ACTIVE = 3
        private const val MIN_FREE = 200L * 1024 * 1024
        private const val MAX_DEPTH = 6
        private const val SETTLE_MS = 60_000L
        private const val BLOCKED = "Waiting: Wi-Fi only or charging only is on and not met. Tap Sync now when it is."
        private val SKIP_EXT = setOf("tmp", "part", "crdownload", "temp", "download", "partial", "nomedia", "pending", "trashed")

        /** A cloud folder name made of plain parts. A part starting with a dot is reserved for the vault and the trash. */
        fun cleanCloudName(raw: String): String? {
            val parts = raw.trim().replace('\\', '/').trim('/').split('/').map { it.trim() }
            if (parts.isEmpty() || parts.any { it.isEmpty() || it.startsWith(".") || it.length > 60 }) return null
            val joined = parts.joinToString("/")
            return if (joined.length > 120) null else joined
        }
    }
}
