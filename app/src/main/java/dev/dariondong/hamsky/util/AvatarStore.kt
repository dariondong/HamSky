package dev.dariondong.hamsky.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** Copies a picked profile image into app-private storage and downsizes it. */
object AvatarStore {
    private const val MAX_DIMENSION = 512
    private const val JPEG_QUALITY = 88

    fun saveFromUri(context: Context, uri: Uri): String? {
        val bitmap = runCatching { decodeBitmap(context, uri) }.getOrNull() ?: return null
        val dir = File(context.filesDir, "avatar").apply { mkdirs() }
        val target = File(dir, "avatar-${System.currentTimeMillis()}.jpg")
        val saved = runCatching {
            FileOutputStream(target).use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
            }
        }.getOrDefault(false)
        if (!bitmap.isRecycled) bitmap.recycle()
        if (!saved) {
            target.delete()
            return null
        }
        dir.listFiles()?.forEach { file -> if (file != target) file.delete() }
        return target.absolutePath
    }

    fun clear(context: Context) {
        File(context.filesDir, "avatar").listFiles()?.forEach { it.delete() }
    }

    private fun decodeBitmap(context: Context, uri: Uri): Bitmap? {
        return if (Build.VERSION.SDK_INT >= 28) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val width = info.size.width
                val height = info.size.height
                val scale = MAX_DIMENSION.toFloat() / max(width, height).toFloat()
                if (scale < 1f) {
                    decoder.setTargetSize(
                        (width * scale).roundToInt().coerceAtLeast(1),
                        (height * scale).roundToInt().coerceAtLeast(1),
                    )
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val width = bounds.outWidth
            val height = bounds.outHeight
            if (width <= 0 || height <= 0) return null
            var sample = 1
            while (width / sample > MAX_DIMENSION || height / sample > MAX_DIMENSION) sample *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            }
        }
    }
}
