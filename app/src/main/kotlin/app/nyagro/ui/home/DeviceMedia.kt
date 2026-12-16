package app.nyagro.ui.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.webkit.MimeTypeMap
import app.nyagro.device.PhoneFile
import app.nyagro.device.PhoneKind
import app.nyagro.device.kindOf
import app.nyagro.transfer.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/** Ids that start with this belong to a file on this phone, not to the cloud. */
const val DEV_PREFIX = "dev:"

fun isDevId(id: String) = id.startsWith(DEV_PREFIX)

/**
 * A photo, video or song that lives on this phone (internal storage or SD card).
 * It opens in the same viewer and player as cloud files, so both look and work the same.
 */
data class DevMedia(
    val path: String,
    val uri: String?,
    val name: String,
    val size: Long,
    val modified: Long,
    val kind: PhoneKind,
) {
    val id: String get() = DEV_PREFIX + (uri ?: path)

    /** What the player reads from: a file path, or a content:// address on Android 10. */
    val source: String get() = uri ?: path

    val mime: String
        get() {
            val ext = name.substringAfterLast('.', "").lowercase()
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
            return when (kind) {
                PhoneKind.Images -> "image/jpeg"
                PhoneKind.Videos -> "video/mp4"
                PhoneKind.Audio -> "audio/mpeg"
                else -> "application/octet-stream"
            }
        }

    val folder: String get() = path.substringBeforeLast('/', "").substringAfterLast('/')

    /** A stand-in cloud row, so the existing lists and thumbnails can show this file. */
    fun toItem() = FileItem(id, name, mime, size, modified, 1, folder, true)
}

fun PhoneFile.toDev(): DevMedia =
    DevMedia(path, uri, path.substringAfterLast('/').ifEmpty { "file" }, size, modified, kind)

fun Song.toDev(): DevMedia {
    val ext = path.substringAfterLast('.', "").lowercase().takeIf { it.length in 2..4 } ?: "mp3"
    val onDisk = path.startsWith("/") && File(path).isFile
    return DevMedia(path, if (onDisk) null else uri, "$title.$ext", size, 0L, PhoneKind.Audio)
}

fun mediaKindOf(name: String): PhoneKind = kindOf(name)

/** A picture from this phone, reduced to a size the screen can hold, and turned upright. */
suspend fun decodeDeviceImage(context: Context, m: DevMedia): Bitmap? = withContext(Dispatchers.IO) {
    try {
        fun open(): InputStream? =
            if (m.uri != null) context.contentResolver.openInputStream(Uri.parse(m.uri)) else File(m.path).inputStream()
        if (m.kind == PhoneKind.Videos) return@withContext DeviceThumbs.load(context, m.path, 1024, m.uri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return@withContext DeviceThumbs.load(context, m.path, 1024, m.uri)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 1600 || bounds.outHeight / (sample * 2) >= 1600) sample *= 2
        val bmp = open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: return@withContext null
        val turn = try {
            open()?.use {
                when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Throwable) {
            0f
        }
        if (turn == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(turn) }, true)
    } catch (_: Throwable) {
        null
    }
}
