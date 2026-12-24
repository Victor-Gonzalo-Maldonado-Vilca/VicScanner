package com.unsa.vicscanner

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.unsa.vicscanner.data.Images
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import com.unsa.vicscanner.data.PdfRender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** "Dividir PDF": elegir un documento y separarlo por rangos o página por página. */
@Composable
fun SplitScreen(library: PdfLibrary, onBack: () -> Unit, onOpen: (String) -> Unit, onHome: () -> Unit) {
    val context = LocalContext.current
    val state = viewModel { SplitState(library) }
    LaunchedEffect(library) { state.library = library }
    val scope = state.viewModelScope
    val working = state.working
    var showAll by remember { mutableStateOf(false) }

    val doc = state.selectedPdf
    val recents = state.recentPdfs
    val added = state.addedPdfs
    val parsed = state.parsedRanges
    val error = parsed.exceptionOrNull()?.message
    val outputs = state.outputNames
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    val created = state.created
    LaunchedEffect(created) {
        if (created == null) return@LaunchedEffect
        state.created = null
        if (created.size == 1) onOpen(created[0]) else onHome()
    }

    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch(Dispatchers.Main) {
            state.working = true
            state.notice = null
            try {
                val folder = Images.mergeDir(context, "dividir")
                val copy = library.importUri(uri, folder = folder)
                val name = PdfLibrary.displayName(context, uri) ?: copy.name
                val pages = withContext(Dispatchers.IO) { PdfRender.pageCount(copy) }
                if (pages > 1) {
                    // Cada copia en su carpeta: conserva su nombre aunque en la app haya otro igual
                    val own = File(folder, System.nanoTime().toString()).apply { mkdirs() }
                    val file = File(own, PdfLibrary.cleanName(name).ifBlank { "Importado" } + ".pdf")
                    check(copy.renameTo(file)) { "no se pudo copiar" }
                    state.import(PdfDoc(file, file.lastModified(), file.length(), pages))
                } else {
                    val locked = withContext(Dispatchers.IO) { PdfOps.needsPassword(copy) }
                    copy.delete()
                    state.notice = "\"$name\" no se puede dividir: " + when {
                        pages == 1 -> "solo tiene una página"
                        locked -> "está protegido con contraseña"
                        else -> "está dañado"
                    }
                }
            } catch (e: Exception) {
                state.notice = "No se pudo importar: ${e.message}"
            } finally {
                state.working = false
            }
        }
    }

    fun split() {
        val source = doc ?: return
        val parts = parsed.getOrNull() ?: return
        scope.launch(Dispatchers.Main) {
            state.working = true
            val files = mutableListOf<File>()
            try {
                withContext(Dispatchers.IO) {
                    PdfOps.split(source.file, parts) { n -> state.library.newFile(outputs[n - 1]).also { files.add(it) } }
                }
                state.library.refresh()
                context.toast(if (files.size == 1) "PDF creado" else "Se crearon ${files.size} PDF")
                state.created = files.map { it.name }
            } catch (e: OutOfMemoryError) {
                files.forEach { it.delete() }
                context.toast("No hay memoria suficiente para dividir este archivo")
            } catch (e: Exception) {
                files.forEach { it.delete() } // no se dejan partes a medias
                context.toast("No se pudo dividir: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                state.working = false
            }
        }
    }

    Scaffold(
        modifier = Modifier.imePadding(), // el teclado no tapa ni los campos ni el botón
        topBar = { ToolTopBar("Dividir PDF", "Separa un documento por páginas o rangos", onBack) },
        bottomBar = {
            BottomPanel {
                // En pantallas bajas se desplazan los campos; el botón siempre queda a la vista
                val maxFields = (LocalConfiguration.current.screenHeightDp * 0.45f).dp
                Column(Modifier.weight(1f, fill = false).heightIn(max = maxFields).verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = state.ranges,
                        onValueChange = { state.ranges = it },
                        label = { Text("Rangos de páginas") },
                        placeholder = { Text("Ej: 1-2, 3, 4-5") },
                        supportingText = { Text(error ?: "Cada rango crea un PDF. Vacío: un PDF por página.") },
                        isError = error != null,
                        singleLine = true,
                        enabled = !working,
                        shape = ButtonShape,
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
                        shape = ButtonShape,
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
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner).testTag("lista_dividir"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Recientes (${recents.size})", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (library.docs.size > recents.size) {
                        TextButton(onClick = { showAll = true }) { Text("Ver todos (${library.docs.size})") }
                    }
                }
                Text("Elige el PDF que deseas dividir (mínimo 2 páginas)", fontSize = 13.sp, color = muted)
            }
            if (library.docs.isEmpty()) item {
                Text("Aún no hay documentos en la app. Puedes importar uno del dispositivo.", color = muted)
            }
            items(recents, key = { it.name }) { item ->
                PickRow(
                    doc = item,
                    order = if (state.isSelected(item)) 1 else 0,
                    showOrder = false,
                    enabled = item.divisible && !working,
                    onClick = { state.select(item) },
                    nameLines = 1,
                    blocked = notDivisible(item),
                )
            }
            if (added.isNotEmpty()) item(key = "/anadidos") {
                Column(Modifier.testTag("anadidos"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    added.forEach { item ->
                        AddedRow(
                            doc = item,
                            order = if (state.isSelected(item)) 1 else 0,
                            enabled = !working,
                            onClick = { state.select(item) },
                            onRemove = { state.remove(item) },
                            showOrder = false,
                        )
                    }
                }
            }
            state.notice?.let { text ->
                item(key = "/aviso") {
                    Text(
                        text,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            item(key = "/importar") {
                DashedButton(
                    "Importar del dispositivo",
                    Icons.Outlined.FileOpen,
                    enabled = !working,
                    onClick = { import.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showAll) {
        AllDocsSheet(
            docs = library.docs,
            selected = listOfNotNull(doc?.takeIf { it.file != state.importedPdf?.file }?.name),
            multi = false,
            usable = { it.divisible },
            onPick = { name ->
                library.docs.firstOrNull { it.name == name }?.let { state.select(it) }
                showAll = false
            },
            onDismiss = { showAll = false },
            nameLines = 1,
            blocked = ::notDivisible,
        )
    }
}

private fun notDivisible(doc: PdfDoc): String? = when {
    doc.locked -> "Protegido · No divisible"
    doc.pages <= 1 -> "${doc.pages} pág. · No divisible"
    else -> null
}

/** Acorta por el medio: el final ("_parte_1-2.pdf") es lo que interesa ver. */
private fun shorten(name: String, max: Int = 36): String =
    if (name.length <= max) name else name.take(max - 21) + "…" + name.takeLast(20)

@Composable
private fun ClearButton(value: String, label: String, onClear: () -> Unit) {
    if (value.isNotEmpty()) IconButton(onClick = onClear) { Icon(Icons.Outlined.Close, label, Modifier.size(20.dp)) }
}
