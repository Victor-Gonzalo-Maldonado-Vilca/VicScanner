package com.unsa.vicscanner

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import com.unsa.vicscanner.data.ReadPage
import com.unsa.vicscanner.data.TextReader
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Texto leído de un documento. */
class ReadText(val source: PdfDoc, val pages: List<ReadPage>) {
    val isEmpty = pages.all { it.text.isBlank() }

    /** Alguna página era solo imagen: vale la pena crear un PDF con texto. */
    val canAddText = pages.any { it.words.isNotEmpty() }

    /** Todo seguido, para copiar o guardar. */
    val full: String = if (pages.size == 1) pages[0].text else pages.withIndex().filter { it.value.text.isNotBlank() }
        .joinToString("\n\n") { (i, page) -> "Página ${i + 1}\n\n${page.text}" }
}

/** "Reconocer texto": elegir un PDF, leerlo y decidir qué hacer con el texto. */
class OcrState(library: PdfLibrary) : PickState(library) {
    override val verb = "leer"

    /** Página que se está leyendo; 0 = ninguna. */
    var reading by mutableStateOf(0)
        private set
    var found by mutableStateOf<ReadText?>(null)

    fun read(context: Context) {
        val doc = selectedPdf ?: return
        work(context) {
            try {
                val pages = withContext(Dispatchers.IO) {
                    TextReader.read(doc.file) { page ->
                        ensureActive() // si se sale de la pantalla, no sigue leyendo
                        reading = page
                    }
                }
                found = ReadText(doc, pages)
            } finally {
                reading = 0
            }
        }
    }

    fun createPdf(context: Context) {
        val read = found ?: return
        work(context) {
            val out = library.draft(PdfLibrary.withSuffix(read.source.baseName, "_texto")) {
                PdfOps.addText(read.source.file, it, read.pages)
            }
            result = Draft(
                "PDF con texto",
                "Se ve igual que el original, y ahora puedes buscar y seleccionar palabras al abrirlo en un lector de PDF.",
                listOf(out),
                ifDiscarded = "El PDF nuevo se descartará. El texto reconocido sigue aquí.",
            )
        }
    }

    /** Escribe el texto en un archivo temporal, para guardarlo en Descargas o compartirlo. */
    suspend fun textFile(context: Context, read: ReadText): File = withContext(Dispatchers.IO) {
        val folder = File(PdfLibrary.draftsDir(context), "texto").apply { deleteRecursively(); mkdirs() }
        File(folder, PdfLibrary.cleanName(read.source.baseName) + ".txt").apply { writeText(read.full) }
    }

    override fun reset() {
        super.reset()
        found = null
    }
}
