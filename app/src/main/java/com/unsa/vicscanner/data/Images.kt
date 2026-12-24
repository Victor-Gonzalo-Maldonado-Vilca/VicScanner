package com.unsa.vicscanner.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object Images {
    fun capturesDir(context: Context): File = File(context.cacheDir, "captures").apply { mkdirs() }

    /** Borra las imágenes temporales que quedaron de una sesión anterior. */
    fun clearTemp(context: Context) {
        capturesDir(context).listFiles()?.forEach { it.delete() }
    }

    fun newCaptureFile(context: Context): File =
        File(capturesDir(context), "img_${System.currentTimeMillis()}_${(0..9999).random()}.jpg")

    /** Copia a la caché las imágenes elegidas en la galería. */
    suspend fun copyToCache(context: Context, uris: List<Uri>): List<File> = withContext(Dispatchers.IO) {
        uris.mapNotNull { uri ->
            try {
                val out = newCaptureFile(context)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    out.outputStream().use { input.copyTo(it) }
                }
                if (out.length() > 0) out else null
            } catch (e: Exception) {
                null
            }
        }
    }

    /** Carga la imagen reducida (lado mayor <= maxDim) y ya girada según su EXIF. */
    fun decode(file: File, maxDim: Int = 2200): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDim) sample *= 2
        val bmp = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw IllegalArgumentException("No se pudo leer la imagen")
        val degrees = when (
            ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        ) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bmp
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees) }, true)
        if (rotated !== bmp) bmp.recycle()
        return rotated
    }
}
