package app.nyagro.people

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Turns a face picture into 128 numbers that are close together for the same person.
 * Runs on this phone with the FaceNet model in the app's assets (input 160x160 colour, output 128 numbers).
 * Nothing leaves the phone.
 */
class FaceEmbedder(context: Context) : AutoCloseable {
    private val interpreter: Interpreter
    private val input = ByteBuffer.allocateDirect(SIZE * SIZE * 3 * 4).order(ByteOrder.nativeOrder())
    private val output = Array(1) { FloatArray(DIM) }

    init {
        val bytes = context.assets.open(MODEL).use { it.readBytes() }
        val model = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        model.put(bytes)
        model.rewind()
        interpreter = Interpreter(model, Interpreter.Options().apply { setNumThreads(2) })
    }

    /** The face as a unit-length vector, so two faces can be compared with a simple dot product. */
    @Synchronized
    fun embed(face: Bitmap): FloatArray {
        val scaled = Bitmap.createScaledBitmap(face, SIZE, SIZE, true)
        val px = IntArray(SIZE * SIZE)
        scaled.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        if (scaled !== face) scaled.recycle()
        val n = px.size * 3
        var sum = 0.0
        for (p in px) sum += ((p shr 16) and 0xFF) + ((p shr 8) and 0xFF) + (p and 0xFF)
        val mean = sum / n
        var sq = 0.0
        for (p in px) {
            val r = ((p shr 16) and 0xFF) - mean
            val g = ((p shr 8) and 0xFF) - mean
            val b = (p and 0xFF) - mean
            sq += r * r + g * g + b * b
        }
        val std = maxOf(sqrt(sq / n), 1.0 / sqrt(n.toDouble()))
        input.rewind()
        for (p in px) {
            input.putFloat((((p shr 16) and 0xFF) - mean).toFloat() / std.toFloat())
            input.putFloat((((p shr 8) and 0xFF) - mean).toFloat() / std.toFloat())
            input.putFloat(((p and 0xFF) - mean).toFloat() / std.toFloat())
        }
        input.rewind()
        interpreter.run(input, output)
        return normalize(output[0].copyOf())
    }

    override fun close() {
        interpreter.close()
    }

    companion object {
        const val MODEL = "facenet.tflite"
        const val SIZE = 160
        const val DIM = 128

        fun normalize(v: FloatArray): FloatArray {
            var s = 0.0
            for (x in v) s += x * x
            val n = sqrt(s).toFloat().coerceAtLeast(1e-9f)
            for (i in v.indices) v[i] = v[i] / n
            return v
        }
    }
}
