package com.unsa.vicscanner

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps

const val MIN_PASSWORD = 4

/** Opciones de las herramientas sencillas: Visualizar, Comprimir, Rotar y Proteger. */
class ToolState(library: PdfLibrary, val tool: Tool) : PickState(library) {
    /** Visualizar no crea nada: abre directamente este documento. */
    var opened by mutableStateOf<String?>(null)
    var outName by mutableStateOf("")
    var level by mutableStateOf(1)
    var degrees by mutableStateOf(90)
    var pagesText by mutableStateOf("")
    var password by mutableStateOf("")
    var repeated by mutableStateOf("")

    override val verb = tool.action.lowercase()

    override fun blocked(doc: PdfDoc): String? = when {
        !doc.locked || tool == Tool.VIEW -> null // el visor pide la contraseña
        tool == Tool.PROTECT -> "Ya está protegido"
        else -> super.blocked(doc)
    }

    override fun importProblem(pages: Int, needsPassword: Boolean): String? = when {
        needsPassword && tool == Tool.VIEW -> null
        needsPassword && tool == Tool.PROTECT -> "ya tiene contraseña"
        else -> super.importProblem(pages, needsPassword)
    }

    private val suffix = when (tool) {
        Tool.COMPRESS -> "_comprimido"
        Tool.ROTATE -> "_rotado"
        else -> "_protegido"
    }

    val suggested: String get() = selectedPdf?.let { PdfLibrary.withSuffix(it.baseName, suffix) }.orEmpty()

    /** Páginas que se girarán (desde 0), o el motivo por el que lo escrito no vale. Vacío = todas. */
    val pagesToRotate: Result<Set<Int>>
        get() = runCatching {
            if (pagesText.isBlank()) (0 until (selectedPdf?.pages ?: 0)).toSet()
            else PdfOps.parseRanges(pagesText, selectedPdf?.pages ?: Int.MAX_VALUE).let { ranges ->
                if (selectedPdf == null) emptySet() else ranges.flatten().toSet()
            }
        }

    /** Solo avisa cuando ya se escribió algo. */
    val passwordError: String?
        get() = if (password.isNotEmpty() && password.length < MIN_PASSWORD) "Usa al menos $MIN_PASSWORD caracteres" else null

    val repeatError: String?
        get() = if (repeated.isNotEmpty() && repeated != password) "Las contraseñas no coinciden" else null

    val ready: Boolean
        get() = !working && selectedPdf != null && when (tool) {
            Tool.ROTATE -> pagesToRotate.getOrNull().orEmpty().isNotEmpty()
            Tool.PROTECT -> password.length >= MIN_PASSWORD && repeated == password
            else -> true
        }

    override fun reset() {
        super.reset()
        outName = ""
        pagesText = ""
        password = ""
        repeated = ""
    }
}
