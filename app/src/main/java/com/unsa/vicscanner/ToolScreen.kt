package com.unsa.vicscanner

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import com.unsa.vicscanner.data.formatSize
import java.io.File

private class Level(val label: String, val detail: String, val apply: (input: File, out: File) -> Unit)

private val levels = listOf(
    Level("Alta calidad", "Reduce un poco las imágenes. El texto se conserva.") { input, out ->
        input.copyTo(out, overwrite = true)
        PdfOps.optimizeImages(out, maxDim = 2400, quality = 0.75f)
    },
    Level("Media", "Reduce más las imágenes. El texto se conserva.") { input, out ->
        input.copyTo(out, overwrite = true)
        PdfOps.optimizeImages(out, maxDim = 1600, quality = 0.55f)
    },
    Level("Máxima compresión", "Cada página pasa a ser una imagen: el texto ya no se podrá seleccionar.") { input, out ->
        PdfOps.compress(input, out, 1.1f, 0.40f)
    },
)

/** Visualizar, Comprimir, Rotar y Proteger: eligen un PDF y tienen pocas opciones. */
@Composable
fun ToolScreen(tool: Tool, library: PdfLibrary, onBack: () -> Unit, onOpen: (String) -> Unit, onHome: () -> Unit) {
    val context = LocalContext.current
    val state = viewModel { ToolState(library, tool) }
    val doc = state.selectedPdf

    fun run() {
        val source = doc ?: return
        val name = state.outName.ifBlank { state.suggested }
        state.work(context) {
            when (tool) {
                Tool.VIEW -> {
                    // El visor trabaja con los PDF de la app: uno importado se guarda (o se usa el que ya sea idéntico)
                    val file = if (source.file == state.importedPdf?.file) state.library.adopt(source.file) else source.file
                    state.result = Done(file.name, "")
                }
                Tool.COMPRESS -> {
                    val out = state.library.create(name) { levels[state.level].apply(source.file, it) }
                    if (out.length() >= source.sizeBytes) {
                        out.delete()
                        state.library.refresh()
                        context.toast(
                            "No se pudo reducir más" + if (state.level < levels.lastIndex) ". Prueba con Máxima compresión" else "",
                        )
                    } else {
                        val saved = 100 - out.length() * 100 / source.sizeBytes
                        state.result = Done(out.name, "${source.size} → ${formatSize(out.length())} ($saved % menos)")
                    }
                }
                Tool.ROTATE -> {
                    val pages = state.pagesToRotate.getOrThrow()
                    val out = state.library.create(name) { PdfOps.rotate(source.file, it, state.degrees, pages) }
                    state.result = Done(out.name, if (pages.size == 1) "1 página girada" else "${pages.size} páginas giradas")
                }
                Tool.PROTECT -> {
                    val password = state.password
                    val out = state.library.create(name) { PdfOps.protect(source.file, it, password) }
                    state.result = Done(out.name, "Pedirá la contraseña al abrirlo. El original sigue sin ella.")
                }
                else -> Unit
            }
        }
    }

    val action = when {
        doc == null -> tool.action
        tool == Tool.VIEW -> "Abrir PDF"
        tool == Tool.COMPRESS -> "Comprimir · ${doc.size}"
        tool == Tool.ROTATE -> {
            val n = state.pagesToRotate.getOrNull().orEmpty().size
            if (n == 0) tool.action else if (n == 1) "Rotar 1 página" else "Rotar $n páginas"
        }
        else -> "Proteger con contraseña"
    }

    PickScreen(
        title = tool.title,
        subtitle = when (tool) {
            Tool.VIEW -> "Lee un documento página por página"
            Tool.COMPRESS -> "Reduce el tamaño de un documento"
            Tool.ROTATE -> "Gira todo el documento o algunas páginas"
            else -> "Pide una contraseña para abrirlo"
        },
        hint = "Elige el PDF que deseas " + if (tool == Tool.VIEW) "ver" else state.verb,
        state = state,
        library = library,
        onBack = onBack,
    ) {
        if (tool != Tool.VIEW) {
            PanelFields {
                when (tool) {
                    Tool.COMPRESS -> {
                        OptionBar(levels.map { it.label }, state.level) { state.level = it }
                        Text(
                            levels[state.level].detail,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                        )
                    }
                    Tool.ROTATE -> RotateOptions(state)
                    else -> PasswordFields(state)
                }
                NameField(state.outName, state.suggested, enabled = !state.working) { state.outName = it }
            }
            Spacer(Modifier.height(12.dp))
        }
        PrimaryButton(
            text = action,
            icon = tool.icon,
            onClick = { run() },
            enabled = state.ready,
            working = state.working,
            modifier = Modifier.fillMaxWidth().testTag("aplicar"),
        )
    }

    state.result?.let { done ->
        if (tool == Tool.VIEW) {
            LaunchedEffect(done) {
                state.result = null
                onOpen(done.name)
            }
        } else ResultSheet(
            title = when (tool) {
                Tool.COMPRESS -> "PDF comprimido"
                Tool.ROTATE -> "Páginas rotadas"
                else -> "PDF protegido"
            },
            done = done,
            library = library,
            onOpen = { state.result = null; onOpen(it) },
            onHome = { state.result = null; onHome() },
            onDismiss = { state.result = null; state.reset() },
        )
    }
}

@Composable
private fun RotateOptions(state: ToolState) {
    val doc = state.selectedPdf
    val error = state.pagesToRotate.exceptionOrNull()?.message
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (doc != null) {
            // Cómo quedará la primera página que se gira
            val page = state.pagesToRotate.getOrNull()?.minOrNull() ?: 0
            val angle by animateFloatAsState(if (state.degrees == 270) -90f else state.degrees.toFloat(), label = "giro")
            Column(Modifier.size(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PdfThumb(doc.file, page, 160, Modifier.size(width = 45.dp, height = 64.dp).rotate(angle), corner = 3.dp)
            }
            Spacer(Modifier.width(12.dp))
        }
        OptionBar(listOf("90° derecha", "180°", "90° izquierda"), listOf(90, 180, 270).indexOf(state.degrees)) {
            state.degrees = listOf(90, 180, 270)[it]
        }
    }
    OutlinedTextField(
        value = state.pagesText,
        onValueChange = { state.pagesText = it },
        label = { Text("Páginas a girar") },
        placeholder = { Text("Ej: 1-2, 4") },
        supportingText = { Text(error ?: "Vacío: se giran todas.") },
        isError = error != null,
        singleLine = true,
        enabled = !state.working,
        shape = ButtonShape,
        trailingIcon = { ClearButton(state.pagesText, "Borrar páginas") { state.pagesText = "" } },
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("campo_paginas"),
    )
}

@Composable
private fun PasswordFields(state: ToolState) {
    var visible by remember { mutableStateOf(false) }
    val transformation = if (visible) VisualTransformation.None else PasswordVisualTransformation()
    val keyboard = KeyboardOptions(keyboardType = KeyboardType.Password)
    OutlinedTextField(
        value = state.password,
        onValueChange = { state.password = it },
        label = { Text("Contraseña") },
        supportingText = { Text(state.passwordError ?: "Guárdala bien: sin ella no se puede abrir.") },
        isError = state.passwordError != null,
        singleLine = true,
        enabled = !state.working,
        shape = ButtonShape,
        visualTransformation = transformation,
        keyboardOptions = keyboard,
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    if (visible) "Ocultar contraseña" else "Mostrar contraseña",
                )
            }
        },
        modifier = Modifier.fillMaxWidth().testTag("campo_clave"),
    )
    OutlinedTextField(
        value = state.repeated,
        onValueChange = { state.repeated = it },
        label = { Text("Repite la contraseña") },
        supportingText = state.repeatError?.let { { Text(it) } },
        isError = state.repeatError != null,
        singleLine = true,
        enabled = !state.working,
        shape = ButtonShape,
        visualTransformation = transformation,
        keyboardOptions = keyboard,
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("campo_clave_repetida"),
    )
}
