package app.nyagro.ui.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.device.PhoneKind
import app.nyagro.device.kindOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File

/** A coloured square with the file's extension: zip, apk, pdf and so on. Used where there is no picture. */
@Composable
fun FileBadge(name: String, modifier: Modifier = Modifier, size: Dp = 44.dp, radius: Dp = 14.dp) {
    val ext = name.substringAfterLast('.', "").lowercase()
    val (fg, bg, bg2) = badgeColors(ext)
    val label = if (ext.isEmpty()) "FILE" else ext.take(4).uppercase()
    Box(
        modifier.size(size).clip(RoundedCornerShape(radius)).background(Brush.linearGradient(listOf(bg, bg2))),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = fg, fontWeight = FontWeight.ExtraBold, fontSize = if (label.length > 3) 10.sp else 12.sp, maxLines = 1)
    }
}

private fun badgeColors(ext: String): Triple<Color, Color, Color> = when (ext) {
    "zip", "rar", "7z", "tar", "gz", "bz2", "xz" -> Triple(Color(0xFFB45309), Color(0xFFFFF7ED), Color(0xFFFAD9B5))
    "apk", "xapk", "apks", "aab" -> Triple(Color(0xFF15803D), Color(0xFFF0FDF4), Color(0xFFBBF0CE))
    "pdf" -> Triple(Color(0xFFB91C1C), Color(0xFFFEF2F2), Color(0xFFF9C6C6))
    "doc", "docx", "odt", "rtf", "txt", "md" -> Triple(Color(0xFF1D4ED8), Color(0xFFF1F6FF), Color(0xFFC7D9FA))
    "xls", "xlsx", "csv", "ods" -> Triple(Color(0xFF047857), Color(0xFFF0FDF9), Color(0xFFB5ECD9))
    "ppt", "pptx", "odp" -> Triple(Color(0xFFC2410C), Color(0xFFFFF5EE), Color(0xFFFAD0B5))
    "jpg", "jpeg", "png", "gif", "webp", "heic", "bmp" -> Triple(Color(0xFF0E7C8C), Color(0xFFF0FAFC), Color(0xFFC5E8EE))
    "mp4", "mkv", "avi", "mov", "webm", "3gp" -> Triple(Color(0xFF4457D8), Color(0xFFF4F6FF), Color(0xFFD3DAFA))
    "mp3", "m4a", "wav", "flac", "ogg", "aac" -> Triple(Color(0xFF7A3FD1), Color(0xFFF7F2FF), Color(0xFFE2D5FA))
    else -> Triple(Color(0xFF1573CF), Color(0xFFF3F9FF), Color(0xFFCBE3FB))
}

/** Small pictures for files on this phone: photos, video frames and the icon inside an APK. Kept in memory only. */
object DeviceThumbs {
    private val cache = LruCache<String, Bitmap>(96)
    private val slots = Semaphore(3)

    suspend fun load(context: Context, path: String, size: Int = 160, uri: String? = null): Bitmap? {
        val key = (uri ?: path) + "@" + size
        cache.get(key)?.let { return it }
        val bmp = slots.withPermit {
            withContext(Dispatchers.IO) {
                try {
                    if (uri != null) {
                        // Android 10 lists media by address only, so the system makes the small picture.
                        return@withContext if (android.os.Build.VERSION.SDK_INT >= 29) {
                            context.contentResolver.loadThumbnail(android.net.Uri.parse(uri), android.util.Size(size, size), null)
                        } else {
                            null
                        }
                    }
                    when (kindOf(path.substringAfterLast('/'))) {
                        PhoneKind.Images -> image(path, size)
                        PhoneKind.Videos -> video(path, size)
                        PhoneKind.Apps -> if (path.endsWith(".apk", true)) apk(context, path, size) else null
                        else -> null
                    }
                } catch (_: Throwable) {
                    null
                }
            }
        }
        if (bmp != null) cache.put(key, bmp)
        return bmp
    }

    private fun image(path: String, size: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= size && bounds.outHeight / (sample * 2) >= size) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun video(path: String, size: Int): Bitmap? {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(path)
            val frame = r.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: r.getFrameAtTime(0L) ?: return null
            val scale = size.toFloat() / maxOf(frame.width, frame.height)
            return if (scale < 1f) Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt().coerceAtLeast(1), (frame.height * scale).toInt().coerceAtLeast(1), true) else frame
        } finally {
            try { r.release() } catch (_: Throwable) {}
        }
    }

    private fun apk(context: Context, path: String, size: Int): Bitmap? {
        val pm = context.packageManager
        val info = pm.getPackageArchiveInfo(path, 0) ?: return null
        val app = info.applicationInfo ?: return null
        app.sourceDir = path
        app.publicSourceDir = path
        val icon = app.loadIcon(pm) ?: return null
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        icon.setBounds(0, 0, size, size)
        icon.draw(canvas)
        return bmp
    }
}

/** A file on this phone: its picture when it has one, otherwise the coloured extension badge. */
@Composable
fun DeviceThumb(path: String, name: String, modifier: Modifier = Modifier, size: Dp = 44.dp, radius: Dp = 14.dp) {
    val context = LocalContext.current
    val kind = kindOf(name)
    val visual = kind == PhoneKind.Images || kind == PhoneKind.Videos || (kind == PhoneKind.Apps && name.endsWith(".apk", true))
    val bmp by produceState<Bitmap?>(initialValue = null, path) {
        value = if (visual && File(path).isFile) DeviceThumbs.load(context, path) else null
    }
    val b = bmp
    if (b != null) {
        Image(
            b.asImageBitmap(), null,
            modifier.size(size).clip(RoundedCornerShape(radius)),
            contentScale = if (kind == PhoneKind.Apps) ContentScale.Fit else ContentScale.Crop,
        )
    } else {
        FileBadge(name, modifier, size, radius)
    }
}
