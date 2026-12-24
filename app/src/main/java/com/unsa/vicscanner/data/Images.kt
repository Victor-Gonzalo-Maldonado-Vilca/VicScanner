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

    /** Copias temporales para unir: fotos ya convertidas o PDF abiertos con su contraseña. */
    fun mergeDir(context: Context, kind: String): File = File(capturesDir(context), "unir/$kind").apply { mkdirs() }

    /** Borra las imágenes temporales que quedaron de una sesión anterior. */
    fun clearTemp(context: Context) {
        capturesDir(context).listFiles()?.forEach { it.deleteRecursively() }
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

    /** Convierte una foto en un PDF temporal de una página, que conserva el nombre de la foto ("IMG_1.jpg"). */
    suspend fun toPdfPage(context: Context, uri: Uri, quality: ScanQuality): PdfDoc = withContext(Dispatchers.IO) {
        val image = copyToCache(context, listOf(uri)).firstOrNull() ?: throw IllegalArgumentException("no se pudo leer la foto")
        val dir = mergeDir(context, "fotos")
        val original = File(PdfLibrary.cleanName(PdfLibrary.displayName(context, uri) ?: "").ifBlank { "Foto.jpg" })
        val ext = original.extension.ifBlank { "jpg" }
        var out = File(dir, "${original.nameWithoutExtension}.$ext")
        var n = 2
        while (out.exists()) out = File(dir, "${original.nameWithoutExtension} (${n++}).$ext")
        try {
            PdfOps.imagesToPdf(1, out, quality.jpeg) { decode(image, quality.maxDim) }
        } catch (e: Exception) {
            out.delete()
            throw e
        } finally {
            image.delete()
        }
        PdfDoc(out, out.lastModified(), out.length(), 1)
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
