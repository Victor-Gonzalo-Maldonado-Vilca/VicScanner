package com.unsa.vicscanner

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * Base de las herramientas que trabajan con un solo PDF: recientes, importado y elegido, por separado.
 * Es un ViewModel para que girar el teléfono o cambiar de tema no borre lo elegido ni corte el trabajo.
 */
abstract class PickState(library: PdfLibrary) : ViewModel() {
    /** La pantalla la vuelve a poner cuando Android la recrea. */
    var library by mutableStateOf(library)

    var working by mutableStateOf(false)

    /** Ya se tomó el PDF con el que se abrió la herramienta desde "Archivos". */
    var received = false

    /** Por qué no se pudo usar el último archivo importado. */
    var notice by mutableStateOf<String?>(null)
    
    /** Lo creado, mientras se decide qué hacer con ello. */
    var result by mutableStateOf<Draft?>(null)

    /** Copia temporal del PDF traído del dispositivo: no entra en la biblioteca ni en los recientes. */
    var importedPdf by mutableStateOf<PdfDoc?>(null)
        private set

    protected var selectedFile by mutableStateOf<File?>(null)

    /** Lo que hace la herramienta, para los avisos: "no se puede dividir". */
    abstract val verb: String

    /** Motivo por el que este PDF no sirve aquí (sale atenuado con ese texto), o null si sirve. */
    open fun blocked(doc: PdfDoc): String? = if (doc.locked) "Protegido · No disponible" else null

    /** Lo mismo para un archivo que se acaba de importar; `pages` es -1 si no se pudo abrir. */
    open fun importProblem(pages: Int, needsPassword: Boolean): String? = when {
        pages > 0 -> null
        needsPassword -> "está protegido con contraseña"
        else -> "está dañado"
    }

    /** Los últimos de la app: nunca más de [RECENT_DOCS]. */
    val recentPdfs: List<PdfDoc> get() = library.docs.take(RECENT_DOCS)

    val selectedPdf: PdfDoc?
        get() = selectedFile?.let { file -> (listOfNotNull(importedPdf) + library.docs).firstOrNull { it.file == file } }

    /** El importado y, si se eligió en "Ver todos" uno que no es reciente, también ese. */
    val addedPdfs: List<PdfDoc>
        get() = listOfNotNull(importedPdf) + library.docs.drop(RECENT_DOCS).filter { it.file == selectedFile }

    fun isSelected(doc: PdfDoc) = doc.file == selectedFile

    open fun select(doc: PdfDoc) {
        if (blocked(doc) != null) return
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

    /** Hace un trabajo largo mostrando "Procesando…"; si falla, avisa. */
    fun work(context: Context, block: suspend () -> Unit) {
        val app = context.applicationContext
        viewModelScope.launch(Dispatchers.Main) {
            working = true
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                app.toast("No hay memoria suficiente para este archivo")
            } catch (e: Exception) {
                app.toast(failure("No se pudo $verb", e))
            } finally {
                working = false
            }
        }
    }

    /** Cierra el resultado. Si no se guardó, lo elegido se queda como estaba para poder repetir. */
    fun closeResult() {
        val settled = result?.settled == true
        result?.discard()
        result = null
        if (settled) reset()
    }

    /** Deja la pantalla lista para otro documento. */
    open fun reset() {
        importedPdf?.file?.delete()
        importedPdf = null
        selectedFile = null
        notice = null
    }

    override fun onCleared() {
        if (working) return
        importedPdf?.file?.delete()
        result?.discard()
    }
}
