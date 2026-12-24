package com.unsa.vicscanner.data

import android.graphics.PointF
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.IOException

/** Palabra leída en una imagen y su sitio: las esquinas de abajo y la altura, en proporción a la página como se ve (0..1). */
class ReadWord(val text: String, val bottomLeft: PointF, val bottomRight: PointF, val topLeft: PointF)

/** Texto de una página. `words` solo lleva algo si se leyó de la imagen; vacío si el PDF ya traía el texto. */
class ReadPage(val text: String, val words: List<ReadWord>)

/** Lee el texto de un PDF sin salir del teléfono: el modelo de reconocimiento va dentro de la app. */
object TextReader {
    /** Lado mayor de la imagen que se analiza: más grande es más lento y casi no mejora. */
    private const val LONG_SIDE = 2400

    /** Bloqueante. `onPage` recibe la página que empieza (desde 1); si lanza una excepción, se deja de leer. */
    fun read(file: File, onPage: (Int) -> Unit): List<ReadPage> {
        val sizes = PdfRender.pageSizes(file)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            PDDocument.load(file).use { doc ->
                return sizes.mapIndexed { i, (w, h) ->
                    onPage(i + 1)
                    val own = ownText(doc, i)
                    // Una hoja escaneada puede llevar una nota o un sello con texto: eso no cuenta como texto de la página
                    if (own.length >= if (hasScan(doc.getPage(i))) 100 else 10) return@mapIndexed ReadPage(own, emptyList())
                    val bmp = PdfRender.renderPage(file, i, if (w >= h) LONG_SIDE else LONG_SIDE * w / h.coerceAtLeast(1))
                    try {
                        val found = Tasks.await(recognizer.process(InputImage.fromBitmap(bmp, 0)))
                        fun place(p: android.graphics.Point) = PointF(p.x.toFloat() / bmp.width, p.y.toFloat() / bmp.height)
                        val words = found.textBlocks.flatMap { it.lines }.flatMap { it.elements }.mapNotNull { word ->
                            word.cornerPoints?.let { c -> ReadWord(word.text, place(c[3]), place(c[2]), place(c[0])) }
                        }
                        ReadPage(found.textBlocks.joinToString("\n\n") { it.text }, words)
                    } finally {
                        bmp.recycle()
                    }
                }
            }
        } finally {
            recognizer.close()
        }
    }

    private fun ownText(doc: PDDocument, index: Int): String = try {
        PDFTextStripper().apply { startPage = index + 1; endPage = index + 1; sortByPosition = true }.getText(doc).trim()
    } catch (e: IOException) {
        "" // fuente que no se entiende: se lee de la imagen
    }

    private fun hasScan(page: PDPage): Boolean {
        val res = page.resources ?: return false
        return res.xObjectNames.any { name ->
            val item = try { res.getXObject(name) } catch (e: IOException) { null }
            item is PDImageXObject && item.width.toLong() * item.height > 500_000
        }
    }
}
