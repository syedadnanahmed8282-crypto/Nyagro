package app.nyagro.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.ByteArrayOutputStream

/** Picture helpers: previews, scaled decoding and compression. Everything works in memory. */
object Thumbnails {
    private const val THUMB_SIDE = 360

    /** A small JPEG preview for an image or a video, or null when the file has none. */
    fun make(context: Context, uri: Uri, mime: String): ByteArray? = try {
        val bmp = when {
            mime.startsWith("image/") -> decode(context, uri, THUMB_SIDE)
            mime.startsWith("video/") -> videoFrame(context, uri)
            else -> null
        }
        bmp?.let { toJpeg(it, 80) }
    } catch (e: Exception) {
        null
    }

    fun decodeBytes(bytes: ByteArray): Bitmap? = try {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (e: Exception) {
        null
    }

    /** Re-encodes a picture as JPEG at most [maxSide] pixels wide or high. Returns null if it cannot be read. */
    fun compress(context: Context, uri: Uri, maxSide: Int, quality: Int): ByteArray? = try {
        decode(context, uri, maxSide)?.let { toJpeg(it, quality) }
    } catch (e: Exception) {
        null
    }

    /** Decodes with sub-sampling and fixes the orientation from the picture's EXIF tag. */
    private fun decode(context: Context, uri: Uri, maxSide: Int): Bitmap? {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val longest = maxOf(bmp.width, bmp.height)
        if (longest > maxSide) {
            val f = maxSide.toFloat() / longest
            bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * f).toInt().coerceAtLeast(1), (bmp.height * f).toInt().coerceAtLeast(1), true)
        }
        val orientation = try {
            cr.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        } catch (e: Exception) {
            null
        } ?: ExifInterface.ORIENTATION_NORMAL
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            else -> return bmp
        }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    private fun videoFrame(context: Context, uri: Uri): Bitmap? {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri)
            val frame = r.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return null
            val longest = maxOf(frame.width, frame.height)
            if (longest <= THUMB_SIDE) return frame
            val f = THUMB_SIDE.toFloat() / longest
            return Bitmap.createScaledBitmap(frame, (frame.width * f).toInt().coerceAtLeast(1), (frame.height * f).toInt().coerceAtLeast(1), true)
        } finally {
            r.release()
        }
    }

    private fun toJpeg(bmp: Bitmap, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }
}
