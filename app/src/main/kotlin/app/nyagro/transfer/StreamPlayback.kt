package app.nyagro.transfer

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.IOException

/** The player's reader for a [StreamSource]: it asks for byte ranges, the source fetches and decrypts what is needed. */
@OptIn(UnstableApi::class)
class StreamDataSource(private val source: StreamSource) : BaseDataSource(false) {
    private var current: Uri? = null
    private var position = 0L
    private var remaining = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        current = dataSpec.uri
        transferInitializing(dataSpec)
        position = dataSpec.position
        if (position > source.size) throw IOException("Position is past the end of the file.")
        remaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) minOf(dataSpec.length, source.size - position) else source.size - position
        opened = true
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val n = source.read(position, buffer, offset, minOf(length.toLong(), remaining).toInt())
        if (n <= 0) return C.RESULT_END_OF_INPUT
        position += n
        remaining -= n
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = current

    override fun close() {
        current = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }
}

/**
 * Connects the screen that plays and the full-screen window to the file being streamed.
 * A "stream://" path means: read from here instead of from a file on the phone.
 */
object StreamBridge {
    private const val PREFIX = "stream://"

    @Volatile
    private var source: StreamSource? = null

    @Volatile
    private var hex: String = ""

    fun attach(hexId: String, s: StreamSource) {
        source = s
        hex = hexId
    }

    fun release() {
        source = null
        hex = ""
    }

    fun pathFor(hexId: String, name: String) = PREFIX + hexId + "/" + Uri.encode(name)

    fun isStream(path: String) = path.startsWith(PREFIX)

    @OptIn(UnstableApi::class)
    fun factoryFor(path: String): DataSource.Factory? {
        if (!isStream(path)) return null
        val s = source ?: return null
        if (path.removePrefix(PREFIX).substringBefore('/') != hex) return null
        return DataSource.Factory { StreamDataSource(s) }
    }
}
