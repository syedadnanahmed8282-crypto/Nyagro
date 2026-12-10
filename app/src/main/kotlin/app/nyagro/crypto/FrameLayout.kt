package app.nyagro.crypto

/**
 * Geometry of an encrypted file. All sizes derive from [plainSize]; nothing is length-prefixed.
 * Plaintext is cut into frames of [frameSize]; every frame is sealed independently (AES-GCM, +16 bytes).
 * Frames are grouped into upload chunks of [framesPerChunk] frames.
 * An empty file still has exactly one (empty, final) frame.
 */
class FrameLayout(
    val plainSize: Long,
    val frameSize: Int = DEFAULT_FRAME_SIZE,
    val framesPerChunk: Int = DEFAULT_FRAMES_PER_CHUNK,
) {
    init {
        require(plainSize >= 0) { "plainSize < 0" }
        require(frameSize > 0) { "frameSize <= 0" }
        require(framesPerChunk > 0) { "framesPerChunk <= 0" }
    }

    val frameCount: Long = if (plainSize == 0L) 1L else (plainSize + frameSize - 1) / frameSize
    val chunkCount: Int = ((frameCount + framesPerChunk - 1) / framesPerChunk).toInt()
    val cipherSize: Long = plainSize + frameCount * TAG_OVERHEAD

    fun framePlainLength(frame: Long): Int {
        require(frame in 0 until frameCount) { "frame out of range" }
        return if (frame < frameCount - 1) frameSize else (plainSize - (frameCount - 1) * frameSize).toInt()
    }

    fun frameCipherLength(frame: Long): Int = framePlainLength(frame) + TAG_OVERHEAD

    fun isFinalFrame(frame: Long): Boolean = frame == frameCount - 1

    fun chunkFrames(chunk: Int): LongRange {
        require(chunk in 0 until chunkCount) { "chunk out of range" }
        val first = chunk.toLong() * framesPerChunk
        return first..minOf(first + framesPerChunk - 1, frameCount - 1)
    }

    fun chunkPlainLength(chunk: Int): Long = chunkFrames(chunk).sumOf { framePlainLength(it).toLong() }

    fun chunkCipherLength(chunk: Int): Long = chunkPlainLength(chunk) + chunkFrames(chunk).count() * TAG_OVERHEAD

    /** Frame that contains plaintext byte [offset] (for seeking). */
    fun frameForOffset(offset: Long): Long {
        require(offset in 0..maxOf(plainSize - 1, 0)) { "offset out of range" }
        return offset / frameSize
    }

    companion object {
        const val TAG_OVERHEAD = AesGcm.TAG_LEN
        const val DEFAULT_FRAME_SIZE = 1 shl 20
        const val DEFAULT_FRAMES_PER_CHUNK = 16
    }
}
