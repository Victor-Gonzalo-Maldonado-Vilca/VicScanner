package com.unsa.vicscanner

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import java.io.File

/** "Dividir PDF": elegir un documento y separarlo por rangos o página por página. */
@Composable
fun SplitScreen(library: PdfLibrary, incoming: File?, onBack: () -> Unit, onOpen: (String) -> Unit, onHome: () -> Unit) {
    val context = LocalContext.current
    val state = viewModel { SplitState(library) }
    val working = state.working

    state.result?.let { draft ->
        ResultScreen(draft, library, state.viewModelScope, onOpen, onHome, onClose = state::closeResult)
        return
    }

    val doc = state.selectedPdf
    val parsed = state.parsedRanges
    val error = parsed.exceptionOrNull()?.message
    val outputs = state.outputNames

    fun split() {
        val source = doc ?: return
        val parts = parsed.getOrNull() ?: return
        val names = outputs
        state.work(context) {
            val made = state.library.draft { newFile -> PdfOps.split(source.file, parts) { n -> newFile(names[n - 1]) } }
            state.result = Draft(
                title = if (made.size == 1) "PDF creado" else "PDF dividido",
                detail = if (made.size == 1) "${countOf(made[0].pages, "página")} · ${made[0].size}" else "Toca un archivo para verlo",
                docs = made,
            )
        }
    }

    PickScreen(
        title = "Dividir PDF",
        subtitle = "Separa un documento por páginas o rangos",
        hint = "Elige el PDF que deseas dividir (mínimo 2 páginas)",
        state = state,
        library = library,
        onBack = onBack,
        incoming = incoming,
    ) {
        PanelFields {
            OutlinedTextField(
                value = state.ranges,
                onValueChange = { state.ranges = it },
                label = { Text("Rangos de páginas") },
                placeholder = { Text("Ej: 1-2, 3, 4-5") },
                supportingText = { Text(error ?: "Cada rango crea un PDF. Vacío: un PDF por página.") },
                isError = error != null,
                singleLine = true,
                enabled = !working,
                trailingIcon = { ClearButton(state.ranges, "Borrar rangos") { state.ranges = "" } },
                modifier = Modifier.fillMaxWidth().testTag("campo_rangos"),
            )
            OutlinedTextField(
                value = state.baseName,
                onValueChange = { state.baseName = it },
                label = { Text("Nombre base (opcional)") },
                placeholder = { doc?.let { Text(it.baseName, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                supportingText = {
                    if (outputs.isNotEmpty()) Text(
                        "Generará: " + outputs.take(2).joinToString { shorten(it) } +
                            if (outputs.size > 2) " ... (+${outputs.size - 2} más)" else "",
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("previa_nombres"),
                    )
                },
                singleLine = true,
                enabled = !working,
                leadingIcon = { Icon(Icons.Outlined.Edit, null, Modifier.size(20.dp)) },
                trailingIcon = { ClearButton(state.baseName, "Borrar nombre base") { state.baseName = "" } },
                modifier = Modifier.fillMaxWidth().testTag("campo_base"),
            )
        }
        Spacer(Modifier.height(8.dp))
        PrimaryButton(
            text = when (outputs.size) {
                0 -> "Dividir"
                1 -> "Crear 1 PDF"
                else -> "Dividir en ${outputs.size} PDFs"
            },
            icon = Tool.SPLIT.icon,
            onClick = { split() },
            enabled = outputs.isNotEmpty() && !working,
            working = working,
            modifier = Modifier.fillMaxWidth().testTag("aplicar"),
        )
    }
}

/** Acorta por el medio: el final ("_parte_1-2.pdf") es lo que interesa ver. */
private fun shorten(name: String, max: Int = 36): String =
    if (name.length <= max) name else name.take(max - 21) + "…" + name.takeLast(20)
