package com.unsa.vicscanner.data

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Dibuja páginas de PDF con el renderizador del sistema (PdfRenderer). */
object PdfRender {
    private val mutex = Mutex()
    private val cache = object : LruCache<String, Bitmap>(32 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Número de páginas, o -1 si no se puede abrir (protegido con contraseña o dañado). */
    fun pageCount(file: File): Int = try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { it.pageCount }
        }
    } catch (e: Exception) {
        -1
    }

    /** Imagen de una página con el ancho indicado en píxeles (con caché). */
    suspend fun page(file: File, index: Int, widthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = "${file.absolutePath}|${file.lastModified()}|${file.length()}|$index|$widthPx"
        cache.get(key)?.let { return@withContext it }
        mutex.withLock {
            try {
                renderPage(file, index, widthPx).also { cache.put(key, it) }
            } catch (e: Exception) {
                null
            }
        }
    }

    /** Sin caché; lo usa también "Comprimir". */
    fun renderPage(file: File, index: Int, widthPx: Int): Bitmap =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                renderer.openPage(index).use { page ->
                    val w = widthPx.coerceAtLeast(1)
                    val h = (w.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }

    /** Tamaño de cada página en puntos (1/72 de pulgada). */
    fun pageSizes(file: File): List<Pair<Int, Int>> =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { r ->
                (0 until r.pageCount).map { i -> r.openPage(i).use { it.width to it.height } }
            }
        }
}
