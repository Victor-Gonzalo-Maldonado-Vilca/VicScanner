package com.unsa.vicscanner

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unsa.vicscanner.data.Images
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import com.unsa.vicscanner.data.PdfRender
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pantalla común de las herramientas de un solo PDF: la lista para elegirlo y, abajo, un panel con las opciones. */
@Composable
fun PickScreen(
    title: String,
    subtitle: String,
    hint: String,
    state: PickState,
    library: PdfLibrary,
    onBack: () -> Unit,
    incoming: File? = null,
    panel: @Composable ColumnScope.() -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(library) { state.library = library }
    val working = state.working
    var showAll by remember { mutableStateOf(false) }
    val recents = state.recentPdfs
    val added = state.addedPdfs
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) state.work(context) { state.importFrom(context, uri) }
    }
    LaunchedEffect(incoming) {
        if (incoming != null && !state.received) {
            state.received = true
            state.work(context) { state.importFrom(context, Uri.fromFile(incoming), incoming.name) }
        }
    }

    Scaffold(
        modifier = Modifier.imePadding(), // el teclado no tapa ni los campos ni el botón
        topBar = { ToolTopBar(title, subtitle, onBack) },
        bottomBar = { BottomPanel(panel) },
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner).testTag("lista_pdf"),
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
                Text(hint, fontSize = 13.sp, color = muted)
            }
            if (library.loaded && library.docs.isEmpty()) item {
                EmptyMessage(Icons.Outlined.Description, "Aún no tienes documentos", "Puedes importar uno del dispositivo.")
            }
            items(recents, key = { it.name }) { doc ->
                val blocked = state.blocked(doc)
                PickRow(
                    doc = doc,
                    order = if (state.isSelected(doc)) 1 else 0,
                    showOrder = false,
                    enabled = blocked == null && !working,
                    onClick = { state.select(doc) },
                    nameLines = 1,
                    blocked = blocked,
                )
            }
            if (added.isNotEmpty()) item(key = "/anadidos") {
                Column(Modifier.testTag("anadidos"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    added.forEach { doc ->
                        AddedRow(
                            doc = doc,
                            order = if (state.isSelected(doc)) 1 else 0,
                            enabled = !working,
                            onClick = { state.select(doc) },
                            onRemove = { state.remove(doc) },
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
            selected = listOfNotNull(state.selectedPdf?.takeIf { it.file != state.importedPdf?.file }?.name),
            multi = false,
            usable = { state.blocked(it) == null },
            onPick = { name ->
                library.docs.firstOrNull { it.name == name }?.let { state.select(it) }
                showAll = false
            },
            onDismiss = { showAll = false },
            nameLines = 1,
            blocked = state::blocked,
        )
    }
}

/** Campos del panel inferior: en pantallas bajas se desplazan, para que el botón siempre quede a la vista. */
@Composable
fun ColumnScope.PanelFields(content: @Composable ColumnScope.() -> Unit) {
    val max = (LocalConfiguration.current.screenHeightDp * 0.45f).dp
    Column(
        Modifier.weight(1f, fill = false).heightIn(max = max).verticalScroll(rememberScrollState()),
        content = content,
    )
}

/** Copia el PDF para trabajar con él y lo deja elegido, o explica por qué no sirve. */
private suspend fun PickState.importFrom(context: Context, uri: Uri, knownName: String? = null) {
    notice = null
    try {
        val folder = Images.mergeDir(context, "importado")
        val copy = library.importUri(uri, knownName, folder)
        val name = knownName ?: PdfLibrary.displayName(context, uri) ?: copy.name
        val pages = withContext(Dispatchers.IO) { PdfRender.pageCount(copy) }
        val problem = importProblem(
            pages,
            needsPassword = pages < 0 && withContext(Dispatchers.IO) { PdfOps.needsPassword(copy) },
        )
        if (problem == null) {
            // Cada copia en su carpeta: conserva su nombre aunque en la app haya otro igual
            val own = File(folder, System.nanoTime().toString()).apply { mkdirs() }
            val file = File(own, PdfLibrary.cleanName(name).ifBlank { "Importado" } + ".pdf")
            check(copy.renameTo(file)) { "no se pudo copiar" }
            import(PdfDoc(file, file.lastModified(), file.length(), pages))
        } else {
            copy.delete()
            notice = "\"$name\" no se puede $verb: $problem"
        }
    } catch (e: Exception) {
        notice = failure("No se pudo importar", e)
    }
}
