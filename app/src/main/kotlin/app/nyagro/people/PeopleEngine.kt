package app.nyagro.people

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import app.nyagro.crypto.KeyHierarchy
import app.nyagro.device.PhoneFile
import app.nyagro.device.PhoneKind
import app.nyagro.ui.home.DevMedia
import app.nyagro.ui.home.decodeDeviceImage
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/** One person in the People list. [photos] counts different photos, not faces. */
data class PersonInfo(val id: Int, val name: String, val photos: Int)

data class PeopleState(
    val loaded: Boolean = false,
    val scanning: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val people: List<PersonInfo> = emptyList(),
    val photosLooked: Int = 0,
    val facesFound: Int = 0,
    val error: String? = null,
)

/**
 * Finds faces in the photos on this phone, groups the ones that look like the same person, and keeps the result.
 * Detecting uses Google ML Kit's face detector (its model is inside the app). Comparing uses the FaceNet model.
 * Photos are read on this phone and never uploaded.
 */
class PeopleEngine(
    private val context: Context,
    private val keys: () -> KeyHierarchy,
) {
    private val store = PeopleStore(File(context.noBackupFilesDir, "people"))
    private val lock = Mutex()
    private var data = PeopleData()
    private val centroid = HashMap<Int, FloatArray>()
    private val counts = HashMap<Int, Int>()
    private val faceCache = android.util.LruCache<Int, Bitmap>(80)

    private val _state = MutableStateFlow(PeopleState())
    val state: StateFlow<PeopleState> = _state.asStateFlow()

    suspend fun load() = lock.withLock {
        if (_state.value.loaded) return@withLock
        data = withContext(Dispatchers.IO) { store.load(keys()) }
        rebuildCentroids()
        publish(loaded = true)
    }

    /** Looks at photos not seen before. Can be stopped at any time; the work done so far is kept. */
    suspend fun scan(photos: List<PhoneFile>) {
        val images = photos.filter { it.kind == PhoneKind.Images && !it.isDir }
        val todo = lock.withLock { images.filter { photoKey(it.path, it.uri, it.modified) !in data.done } }
        _state.value = _state.value.copy(scanning = true, done = 0, total = todo.size, error = null)
        val detector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setMinFaceSize(0.08f)
                .build(),
        )
        var embedder: FaceEmbedder? = null
        try {
            val emb = withContext(Dispatchers.Default) { FaceEmbedder(context) }
            embedder = emb
            var sinceSave = 0
            todo.forEachIndexed { index, photo ->
                currentCoroutineContext().ensureActive()
                val found = withContext(Dispatchers.Default) { faces(photo, detector, emb) }
                lock.withLock {
                    found.forEach { f ->
                        f.person = assign(f.vec)
                        data.faces += f
                    }
                    data.done += photoKey(photo.path, photo.uri, photo.modified)
                }
                sinceSave++
                if (sinceSave >= 40) {
                    sinceSave = 0
                    lock.withLock { save(); publish(done = index + 1) }
                } else {
                    _state.value = _state.value.copy(done = index + 1)
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            _state.value = _state.value.copy(error = "Could not scan photos: " + (e.message ?: "unknown error"))
        } finally {
            withContext(kotlinx.coroutines.NonCancellable) {
                lock.withLock {
                    try { save() } catch (_: Exception) { }
                    publish(scanning = false)
                }
                detector.close()
                embedder?.close()
            }
        }
    }

    private suspend fun faces(photo: PhoneFile, detector: com.google.mlkit.vision.face.FaceDetector, embedder: FaceEmbedder): List<FaceRec> {
        val bmp = decodeDeviceImage(context, photo.toMedia()) ?: return emptyList()
        val out = ArrayList<FaceRec>()
        try {
            val result = Tasks.await(detector.process(InputImage.fromBitmap(bmp, 0)))
            for (face in result) {
                val r = face.boundingBox
                if (minOf(r.width(), r.height()) < MIN_FACE_PX) continue
                if (abs(face.headEulerAngleY) > 40f) continue
                val crop = crop(bmp, r) ?: continue
                val vec = embedder.embed(crop)
                if (crop !== bmp) crop.recycle()
                out += FaceRec(
                    photo.path, photo.uri, photo.size, photo.modified,
                    floatArrayOf(r.left.toFloat() / bmp.width, r.top.toFloat() / bmp.height, r.right.toFloat() / bmp.width, r.bottom.toFloat() / bmp.height),
                    vec, 0,
                )
            }
        } catch (_: Exception) {
            // One photo that cannot be read is skipped; it is still marked as looked at.
        }
        return out
    }

    private fun crop(bmp: Bitmap, r: Rect): Bitmap? {
        val m = (maxOf(r.width(), r.height()) * 0.15f).toInt()
        val l = (r.left - m).coerceAtLeast(0)
        val t = (r.top - m).coerceAtLeast(0)
        val rr = (r.right + m).coerceAtMost(bmp.width)
        val b = (r.bottom + m).coerceAtMost(bmp.height)
        if (rr - l < 8 || b - t < 8) return null
        return Bitmap.createBitmap(bmp, l, t, rr - l, b - t)
    }

    // ---- grouping ----

    private fun assign(vec: FloatArray): Int {
        var best = -1
        var bestSim = -1f
        for ((id, c) in centroid) {
            val s = dot(vec, c)
            if (s > bestSim) { bestSim = s; best = id }
        }
        val id = if (best != -1 && bestSim >= MATCH) best else data.nextId++
        addToCentroid(id, vec)
        return id
    }

    private val sums = HashMap<Int, FloatArray>()

    private fun addToCentroid(id: Int, vec: FloatArray) {
        val sum = sums.getOrPut(id) { FloatArray(FaceEmbedder.DIM) }
        for (i in vec.indices) sum[i] += vec[i]
        counts[id] = (counts[id] ?: 0) + 1
        centroid[id] = FaceEmbedder.normalize(sum.copyOf())
    }

    private fun rebuildCentroids() {
        centroid.clear(); counts.clear(); sums.clear()
        data.faces.forEach { addToCentroid(it.person, it.vec) }
    }

    private fun dot(a: FloatArray, b: FloatArray): Float {
        var s = 0f
        for (i in a.indices) s += a[i] * b[i]
        return s
    }

    // ---- what the screen asks for ----

    suspend fun rename(id: Int, name: String) = lock.withLock {
        val clean = name.filter { !it.isISOControl() }.trim().take(40)
        if (clean.isEmpty()) data.names.remove(id) else data.names[id] = clean
        save()
        publish()
    }

    /** Joins two groups that are really the same person. */
    suspend fun merge(from: Int, into: Int) = lock.withLock {
        if (from == into) return@withLock
        data.faces.filter { it.person == from }.forEach { it.person = into }
        data.names.remove(from)
        rebuildCentroids()
        faceCache.evictAll()
        save()
        publish()
    }

    /** Removes everything People knows. The photos themselves are not touched. */
    suspend fun forgetAll() = lock.withLock {
        data = PeopleData()
        centroid.clear(); counts.clear(); sums.clear()
        faceCache.evictAll()
        store.delete()
        publish()
    }

    suspend fun photosOf(id: Int): List<DevMedia> = lock.withLock {
        data.faces.filter { it.person == id }
            .distinctBy { it.photoKey }
            .filter { it.uri != null || File(it.path).isFile }
            .sortedByDescending { it.modified }
            .map { DevMedia(it.path, it.uri, it.path.substringAfterLast('/').ifEmpty { "photo" }, it.size, it.modified, PhoneKind.Images) }
    }

    /** The clearest (largest) face of a person, cut out of its photo. */
    suspend fun faceOf(id: Int): Bitmap? {
        faceCache.get(id)?.let { return it }
        val rec = lock.withLock { data.faces.filter { it.person == id }.maxByOrNull { it.area } } ?: return null
        val bmp = decodeDeviceImage(context, DevMedia(rec.path, rec.uri, "", rec.size, rec.modified, PhoneKind.Images)) ?: return null
        val w = bmp.width
        val h = bmp.height
        val l = (rec.box[0] * w).toInt().coerceIn(0, w - 1)
        val t = (rec.box[1] * h).toInt().coerceIn(0, h - 1)
        val r = (rec.box[2] * w).toInt().coerceIn(l + 1, w)
        val b = (rec.box[3] * h).toInt().coerceIn(t + 1, h)
        val face = withContext(Dispatchers.Default) { Bitmap.createBitmap(bmp, l, t, r - l, b - t) }
        faceCache.put(id, face)
        return face
    }

    private suspend fun save() {
        withContext(Dispatchers.IO) { store.save(data, keys()) }
    }

    private fun publish(loaded: Boolean = _state.value.loaded, scanning: Boolean = _state.value.scanning, done: Int = _state.value.done) {
        val byPerson = data.faces.groupBy { it.person }
        val list = byPerson.map { (id, fs) -> PersonInfo(id, data.names[id] ?: "", fs.distinctBy { it.photoKey }.size) }
            .filter { it.photos >= 2 || it.name.isNotEmpty() }
            .sortedWith(compareByDescending<PersonInfo> { it.name.isNotEmpty() }.thenByDescending { it.photos })
        _state.value = _state.value.copy(
            loaded = loaded, scanning = scanning, done = done, people = list,
            photosLooked = data.done.size, facesFound = data.faces.size,
        )
    }

    private fun PhoneFile.toMedia() = DevMedia(path, uri, path.substringAfterLast('/'), size, modified, PhoneKind.Images)

    companion object {
        /** How alike two faces must be (1.0 is identical) to be called the same person. Tune after testing on real photos. */
        const val MATCH = 0.58f
        private const val MIN_FACE_PX = 60
    }
}
