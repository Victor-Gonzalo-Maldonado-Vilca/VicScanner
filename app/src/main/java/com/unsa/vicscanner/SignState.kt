package com.unsa.vicscanner

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.SignatureImage
import java.io.File

/**
 * "Firmar PDF": primero se elige el documento y luego se coloca la firma sobre la página.
 * La posición y el ancho van en proporción a la página tal como se ve (0..1).
 */
class SignState(library: PdfLibrary, preselected: String?) : PickState(library) {
    override val verb = "firmar"

    /** true si se llegó desde el visor: el documento ya está elegido. */
    val direct = preselected != null

    /** Colocando la firma (segundo paso). */
    var placing by mutableStateOf(direct)
    var page by mutableStateOf(0)

    /** Foto sin tocar, para poder volver a ponerle o quitarle el fondo. */
    var photo by mutableStateOf<Bitmap?>(null)
        private set
    var signature by mutableStateOf<Bitmap?>(null)
        private set
    var removePaper by mutableStateOf(true)
        private set

    var x by mutableStateOf(0f)
        private set
    var y by mutableStateOf(0f)
        private set
    var width by mutableStateOf(0f)
        private set

    /** Alto / ancho de la página que se ve. */
    private var pageRatio = 1.414f

    /** Foto que está tomando la cámara del sistema. */
    var capture: File? = null

    init {
        if (preselected != null) selectedFile = File(library.dir, preselected)
    }

    override fun select(doc: PdfDoc) {
        if (!isSelected(doc)) page = 0
        super.select(doc)
    }

    private fun height(width: Float = this.width): Float =
        signature?.let { width * it.height / it.width / pageRatio } ?: 0f

    fun setPageRatio(ratio: Float) {
        pageRatio = ratio
        if (signature != null) resize(width)
    }

    fun useDrawing(bitmap: Bitmap) {
        photo = null
        put(bitmap)
    }

    /** Bloqueante. null si en la foto no se distingue ninguna firma. */
    fun preparePhoto(bitmap: Bitmap, clean: Boolean): Bitmap? = if (clean) SignatureImage.removePaper(bitmap) else bitmap

    fun usePhoto(original: Bitmap, prepared: Bitmap, clean: Boolean) {
        photo = original
        removePaper = clean
        put(prepared)
    }

    private fun put(bitmap: Bitmap) {
        val first = signature == null
        signature = bitmap
        if (first) {
            // Donde se suele firmar: abajo a la derecha
            resize(minOf(0.35f, 0.35f * 0.15f / height(0.35f)))
            moveTo(0.94f - width / 2, 0.95f - height() / 2)
        } else {
            resize(width)
        }
    }

    fun clearSignature() {
        signature = null
        photo = null
    }

    fun resize(to: Float) {
        val max = minOf(1f, 1f / height(1f))
        width = to.coerceIn(minOf(MIN_WIDTH, max), max)
        moveTo(x, y)
    }

    /** Centro de la firma; nunca se sale de la página. */
    fun moveTo(toX: Float, toY: Float) {
        val halfW = (width / 2).coerceAtMost(0.5f)
        val halfH = (height() / 2).coerceAtMost(0.5f)
        x = toX.coerceIn(halfW, 1f - halfW)
        y = toY.coerceIn(halfH, 1f - halfH)
    }

    override fun reset() {
        super.reset()
        clearSignature()
        placing = false
        page = 0
    }

    override fun onCleared() {
        super.onCleared()
        capture?.delete()
    }

    companion object {
        const val MIN_WIDTH = 0.08f
    }
}
