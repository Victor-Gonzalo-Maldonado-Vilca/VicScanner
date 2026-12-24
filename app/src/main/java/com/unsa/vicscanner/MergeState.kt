package com.unsa.vicscanner

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary

/**
 * Lo que se elige en "Unir PDF". Los recientes, los importados y los elegidos van en listas separadas.
 * Es un ViewModel para que girar el teléfono o cambiar de tema no borre lo elegido ni corte el trabajo.
 */
class MergeState(library: PdfLibrary) : ViewModel() {
    /** La pantalla la vuelve a poner cuando Android la recrea. */
    var library by mutableStateOf(library)

    var working by mutableStateOf(false)

    /** Ya se tomó el PDF con el que se abrió la herramienta desde "Archivos". */
    var received = false

    /** Nombre escrito a mano; null = el sugerido. */
    var customName by mutableStateOf<String?>(null)
    var optimize by mutableStateOf(false)
    var result by mutableStateOf<Draft?>(null)

    /** PDF que esperan su contraseña. */
    val asking = mutableStateListOf<PdfDoc>()

    /** Archivos traídos del dispositivo: copias temporales que no entran en la biblioteca ni en los recientes. */
    val importedPdfs = mutableStateListOf<PdfDoc>()

    /** Nombres de los elegidos (de cualquier lista), en el orden en que se unirán. */
    val selectedPdfs = mutableStateListOf<String>()

    /** Copias sin contraseña de los PDF protegidos que ya se desbloquearon. */
    private val unlocked = mutableStateMapOf<String, PdfDoc>()

    val savedPdfs: List<PdfDoc> get() = library.docs.map { unlocked[it.name] ?: it }

    /** Los últimos de la app: nunca más de [RECENT_DOCS], se importe lo que se importe. */
    val recentPdfs: List<PdfDoc> get() = savedPdfs.take(RECENT_DOCS)

    /** Importados y, detrás, los elegidos desde "Ver todos" que no están entre los recientes. */
    val addedPdfs: List<PdfDoc>
        get() = imported + savedPdfs.drop(RECENT_DOCS).filter { it.name in selectedPdfs }

    private val imported get() = importedPdfs.map { unlocked[it.name] ?: it }

    /** Los elegidos, en su orden, vengan de donde vengan. */
    val chosen: List<PdfDoc>
        get() {
            val byName = (imported + savedPdfs).associateBy { it.name }
            return selectedPdfs.mapNotNull { byName[it] }
        }

    fun find(name: String): PdfDoc? = (imported + savedPdfs).firstOrNull { it.name == name }

    fun position(name: String): Int = selectedPdfs.indexOf(name) + 1

    fun select(name: String) {
        if (name !in selectedPdfs) selectedPdfs.add(name)
    }

    fun import(doc: PdfDoc) {
        importedPdfs.add(doc)
        if (!doc.locked) select(doc.name)
    }

    fun unlock(name: String, open: PdfDoc) {
        unlocked[name] = open
        select(name)
    }

    /** Quita un añadido: si es importado, también borra su copia temporal (nunca el archivo original). */
    fun remove(name: String) {
        selectedPdfs.remove(name)
        importedPdfs.firstOrNull { it.name == name }?.let { doc ->
            importedPdfs.remove(doc)
            doc.file.delete()
            unlocked.remove(name)?.file?.delete()
        }
    }

    override fun onCleared() {
        if (working) return
        deleteTempFiles()
        result?.discard()
    }

    private fun deleteTempFiles() = (importedPdfs + unlocked.values).forEach { it.file.delete() }

    /** Cierra el resultado. Si no se guardó, lo elegido se queda como estaba para poder repetir. */
    fun closeResult() {
        val settled = result?.settled == true
        result?.discard()
        result = null
        if (settled) reset()
    }

    /** Deja la pantalla lista para otra unión. */
    fun reset() {
        deleteTempFiles()
        selectedPdfs.clear()
        importedPdfs.clear()
        unlocked.clear()
        customName = null
    }
}
