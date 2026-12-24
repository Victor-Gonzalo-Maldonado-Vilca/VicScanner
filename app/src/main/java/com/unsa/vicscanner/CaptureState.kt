package com.unsa.vicscanner

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.unsa.vicscanner.data.CameraPhotos
import com.unsa.vicscanner.data.Images
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import com.unsa.vicscanner.data.PdfRender
import com.unsa.vicscanner.data.ScanQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Lo capturado con la cámara y con el escáner, mientras se decide qué hacer con ello.
 * Es un ViewModel de toda la app: cambiar de pestaña o girar el teléfono no lo pierde.
 */
class CaptureState(private val app: Application) : AndroidViewModel(app) {
    val photos = CameraPhotos(app)

    /** PDF hecho con las fotos. Si se descarta, las fotos siguen en la cámara. */
    var fromCamera by mutableStateOf<Draft?>(null)
        private set

    /** PDF del escáner. No se puede repetir sin volver a escanear: se conserva aunque se cierre la app. */
    var fromScanner by mutableStateOf<Draft?>(null)
        private set

    private val scans = scansDir(app)

    private val recovering = viewModelScope.launch(Dispatchers.Main) {
        withContext(Dispatchers.IO) { recover() }?.let { fromScanner = scanDraft(it) }
    }

    /** Une las fotos en un PDF; `onReady` avisa cuando ya se puede ver. */
    fun createPdf(library: PdfLibrary, quality: ScanQuality, onReady: () -> Unit) {
        if (photos.busy) return
        photos.busy = true
        viewModelScope.launch(Dispatchers.Main) {
            try {
                val list = photos.files.filter { it.exists() }
                val out = library.draft(PdfLibrary.timestampName("Escaneo")) {
                    PdfOps.imagesToPdf(list.size, it, quality.jpeg) { i -> Images.decode(list[i], quality.maxDim) }
                }
                fromCamera = Draft(
                    "PDF creado",
                    "${countOf(out.pages, "página")} · ${out.size}",
                    listOf(out),
                    ifDiscarded = "El PDF se descartará. Las fotos siguen en la cámara, por si quieres cambiar algo.",
                )
                onReady()
            } catch (e: OutOfMemoryError) {
                app.toast("No hay memoria suficiente para tantas fotos")
            } catch (e: Exception) {
                app.toast(failure("No se pudo crear el PDF", e))
            } finally {
                photos.busy = false
            }
        }
    }

    /** El PDF de la cámara ya está guardado: sus fotos sobran. */
    fun cameraSettled() = photos.clear()

    fun closeCamera() {
        fromCamera?.discard()
        fromCamera = null
    }

    /** Recibe el PDF que devuelve el escáner de Google. */
    fun scanned(library: PdfLibrary, uri: Uri) {
        viewModelScope.launch(Dispatchers.Main) {
            recovering.join() // si Android cerró la app mientras se escaneaba, la limpieza no debe borrar lo que llega
            try {
                val doc = withContext(Dispatchers.IO) {
                    val folder = File(scans, System.nanoTime().toString()).apply { mkdirs() }
                    asDoc(library.importUri(uri, PdfLibrary.timestampName("Escaneo"), folder))
                }
                fromScanner?.discard()
                fromScanner = scanDraft(doc)
            } catch (e: Exception) {
                app.toast(failure("No se pudo abrir el escaneo", e))
            }
        }
    }

    /** Ya está guardado: al volver a abrir la app no hay que enseñarlo otra vez. */
    fun scannerSettled() {
        fromScanner?.let { File(it.files[0].parentFile, DONE).createNewFile() }
    }

    fun closeScanner() {
        fromScanner?.discard()
        fromScanner = null
    }

    /** El último escaneo que quedó sin guardar; borra los demás restos. */
    private fun recover(): PdfDoc? {
        val folders = scans.listFiles().orEmpty().sortedByDescending { it.name }
        val pending = folders.firstNotNullOfOrNull { folder ->
            if (File(folder, DONE).exists()) null
            else folder.listFiles().orEmpty().firstOrNull { it.extension == "pdf" }?.let(::asDoc)?.takeIf { it.pages > 0 }
        }
        folders.filter { it != pending?.file?.parentFile }.forEach { it.deleteRecursively() }
        return pending
    }

    private fun asDoc(file: File) = PdfDoc(file, file.lastModified(), file.length(), PdfRender.pageCount(file))

    private fun scanDraft(doc: PdfDoc) = Draft(
        "Documento escaneado",
        "${countOf(doc.pages, "página")} · ${doc.size}",
        listOf(doc),
        ifDiscarded = "El escaneo se perderá y tendrás que volver a escanear el documento.",
    )

    override fun onCleared() {
        fromCamera?.discard()
    }

    companion object {
        private const val DONE = "guardado"
        fun scansDir(context: android.content.Context) = File(context.filesDir, "escaneo")
    }
}
