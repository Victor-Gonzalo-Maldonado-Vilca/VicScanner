package com.unsa.vicscanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import java.io.File

/** PDFs e imágenes de prueba generados en el propio dispositivo. */
object TestPdfs {
    /** PDF A4 con `pages` páginas; cada una dice "<label> pagina N". */
    fun make(file: File, pages: Int, label: String): File {
        val doc = PdfDocument()
        val paint = Paint().apply { textSize = 28f; color = Color.BLACK }
        for (i in 1..pages) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, i).create())
            page.canvas.drawText("$label pagina $i", 60f, 120f, paint)
            page.canvas.drawRect(60f, 160f, 535f, 164f, paint)
            doc.finishPage(page)
        }
        file.parentFile?.mkdirs()
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }

    /** Foto falsa con mucho detalle (para que comprimir tenga efecto). */
    fun photo(width: Int, height: Int, seed: Int): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(240, 236, 228))
        val paint = Paint()
        val rnd = java.util.Random(seed.toLong())
        repeat(1500) {
            paint.color = Color.rgb(rnd.nextInt(256), rnd.nextInt(256), rnd.nextInt(256))
            canvas.drawCircle(rnd.nextInt(width).toFloat(), rnd.nextInt(height).toFloat(), 6f + rnd.nextInt(30), paint)
        }
        return bmp
    }
}
