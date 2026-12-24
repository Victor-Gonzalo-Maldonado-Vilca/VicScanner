package com.unsa.vicscanner

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps

/** Un PDF de una página no se puede dividir (y uno protegido o dañado tampoco: pages es negativo). */
val PdfDoc.divisible: Boolean get() = pages > 1

/** Lo que se elige en "Dividir PDF". */
class SplitState(library: PdfLibrary) : PickState(library) {
    var ranges by mutableStateOf("")
    var baseName by mutableStateOf("")

    /** PDF creados: cuando deja de ser null, la pantalla se cierra. */
    var created by mutableStateOf<List<String>?>(null)

    override val verb = "dividir"

    override fun blocked(doc: PdfDoc): String? = when {
        doc.locked -> "Protegido · No divisible"
        !doc.divisible -> "${doc.pages} pág. · No divisible"
        else -> null
    }

    override fun importProblem(pages: Int, needsPassword: Boolean): String? =
        if (pages == 1) "solo tiene una página" else super.importProblem(pages, needsPassword)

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
}

/** "Base_parte_1-2.pdf" por cada rango, o "Base_pag_1.pdf" si va página por página. */
fun splitNames(base: String, ranges: List<IntRange>, byPage: Boolean, taken: Set<String>): List<String> {
    val used = taken.toHashSet()
    return ranges.map { range ->
        val from = range.first + 1
        val to = range.last + 1
        val suffix = if (byPage) "_pag_$from" else if (from == to) "_parte_$from" else "_parte_$from-$to"
        val name = PdfLibrary.withSuffix(base, suffix)
        var free = "$name.pdf"
        var n = 2
        while (!used.add(free)) free = "$name (${n++}).pdf"
        free
    }
}
