package com.unsa.vicscanner

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import java.io.File

/** Un PDF de una página no se puede dividir (y uno protegido o dañado tampoco: pages es negativo). */
val PdfDoc.divisible: Boolean get() = pages > 1

/** Lo que se elige en "Dividir PDF". Es un ViewModel para que girar el teléfono no borre nada. */
class SplitState(library: PdfLibrary) : ViewModel() {
    /** La pantalla la vuelve a poner cuando Android la recrea. */
    var library by mutableStateOf(library)

    var working by mutableStateOf(false)
    var ranges by mutableStateOf("")
    var baseName by mutableStateOf("")

    /** Por qué no se pudo usar el último archivo importado. */
    var notice by mutableStateOf<String?>(null)

    /** PDF creados: cuando deja de ser null, la pantalla se cierra. */
    var created by mutableStateOf<List<String>?>(null)

    /** Copia temporal del PDF traído del dispositivo: no entra en la biblioteca ni en los recientes. */
    var importedPdf by mutableStateOf<PdfDoc?>(null)
        private set

    private var selectedFile by mutableStateOf<File?>(null)

    /** Los últimos de la app: nunca más de [RECENT_DOCS]. */
    val recentPdfs: List<PdfDoc> get() = library.docs.take(RECENT_DOCS)

    val selectedPdf: PdfDoc?
        get() = selectedFile?.let { file -> (listOfNotNull(importedPdf) + library.docs).firstOrNull { it.file == file } }

    /** El importado y, si se eligió en "Ver todos" uno que no es reciente, también ese. */
    val addedPdfs: List<PdfDoc>
        get() = listOfNotNull(importedPdf) + library.docs.drop(RECENT_DOCS).filter { it.file == selectedFile }

    /** Rangos escritos, o el motivo por el que no valen. Sin PDF elegido solo se mira el formato. */
    val parsedRanges: Result<List<IntRange>>
        get() = runCatching {
            if (ranges.isBlank() && selectedPdf == null) emptyList()
            else PdfOps.parseRanges(ranges, selectedPdf?.pages ?: Int.MAX_VALUE)
        }

    /** Nombres de los PDF que se crearán, sin repetir los que ya hay en la app. */
    val outputNames: List<String>
        get() {
            val doc = selectedPdf ?: return emptyList()
            val parts = parsedRanges.getOrNull() ?: return emptyList()
            val taken = library.docs.mapTo(HashSet()) { it.name }
            return splitNames(baseName.ifBlank { doc.baseName }, parts, byPage = ranges.isBlank(), taken)
        }

    fun isSelected(doc: PdfDoc) = doc.file == selectedFile

    fun select(doc: PdfDoc) {
        if (!doc.divisible) return
        selectedFile = doc.file
        notice = null
    }

    /** Solo hay un importado: el nuevo sustituye al anterior y queda elegido. */
    fun import(doc: PdfDoc) {
        importedPdf?.file?.takeIf { it != doc.file }?.delete()
        importedPdf = doc
        select(doc)
    }

    /** Quita un añadido; si es el importado, borra también su copia temporal (nunca el original). */
    fun remove(doc: PdfDoc) {
        if (isSelected(doc)) selectedFile = null
        if (doc.file == importedPdf?.file) {
            importedPdf = null
            doc.file.delete()
        }
    }

    override fun onCleared() {
        if (!working) importedPdf?.file?.delete()
    }
}

/** "Base_parte_1-2.pdf" por cada rango, o "Base_pag_1.pdf" si va página por página. */
fun splitNames(base: String, ranges: List<IntRange>, byPage: Boolean, taken: Set<String>): List<String> {
    val used = taken.toHashSet()
    return ranges.map { range ->
        val from = range.first + 1
        val to = range.last + 1
        val suffix = if (byPage) "_pag_$from" else if (from == to) "_parte_$from" else "_parte_$from-$to"
        // Si el nombre es muy largo se recorta la base, no el final, que es lo que distingue las partes
        val name = PdfLibrary.cleanName(base).ifBlank { "Documento" }.take(PdfLibrary.MAX_NAME - suffix.length - 5) + suffix
        var free = "$name.pdf"
        var n = 2
        while (!used.add(free)) free = "$name (${n++}).pdf"
        free
    }
}
