package com.unsa.vicscanner

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.unsa.vicscanner.data.Images
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import com.unsa.vicscanner.data.PdfRender
import com.unsa.vicscanner.data.ScanQuality
import com.unsa.vicscanner.data.formatSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** "Unir PDF": elegir documentos y fotos, ordenarlos y juntarlos en un archivo. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MergeScreen(
    library: PdfLibrary,
    quality: ScanQuality,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onHome: () -> Unit,
) {
    val context = LocalContext.current
    val state = viewModel { MergeState(library) }
    LaunchedEffect(library) { state.library = library }
    val scope = state.viewModelScope
    val working = state.working
    val optimize = state.optimize
    var showAll by remember { mutableStateOf(false) }

    val chosen = state.chosen
    val recents = state.recentPdfs
    val added = state.addedPdfs
    val suggested = chosen.firstOrNull()?.let { it.file.nameWithoutExtension + "_unido" }.orEmpty()
    val name = state.customName ?: suggested

    /** El PDF no se puede abrir tal cual: o tiene contraseña, y se pide, o está dañado. */
    suspend fun ask(doc: PdfDoc) {
        if (withContext(Dispatchers.IO) { PdfOps.needsPassword(doc.file) }) {
            if (doc !in state.asking) state.asking.add(doc)
        } else {
            context.toast("\"${doc.name}\" está dañado y no se puede unir")
            state.remove(doc.name)
        }
    }

    fun toggle(docName: String) {
        val doc = state.find(docName) ?: return
        when {
            docName in state.selectedPdfs -> state.selectedPdfs.remove(docName)
            doc.locked -> scope.launch(Dispatchers.Main) { ask(doc) }
            else -> state.select(docName)
        }
    }

    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        scope.launch(Dispatchers.Main) {
            state.working = true
            for (uri in uris) {
                try {
                    val doc = if (context.contentResolver.getType(uri)?.startsWith("image/") == true) {
                        Images.toPdfPage(context, uri, quality)
                    } else {
                        val file = library.importUri(uri, folder = Images.mergeDir(context, "importados"))
                        val pages = withContext(Dispatchers.IO) { PdfRender.pageCount(file) }
                        PdfDoc(file, file.lastModified(), file.length(), pages)
                    }
                    state.import(doc)
                    if (doc.locked) ask(doc)
                } catch (e: Exception) {
                    context.toast("No se pudo importar: ${e.message}")
                }
            }
            state.working = false
        }
    }

    fun merge() {
        val list = chosen
        val outName = name.ifBlank { suggested }
        val small = optimize
        scope.launch(Dispatchers.Main) {
            state.working = true
            try {
                val lost = list.firstOrNull { !it.file.exists() }
                require(lost == null) { "ya no se encuentra \"${lost?.name}\"" }
                var before = 0L
                val out = withContext(Dispatchers.IO) {
                    val out = library.newFile(outName)
                    try {
                        PdfOps.merge(list.map { it.file }, out)
                        before = out.length()
                        if (small) PdfOps.optimizeImages(out)
                    } catch (e: Throwable) {
                        out.delete()
                        throw e
                    }
                    out
                }
                state.library.refresh()
                val pages = state.library.docs.firstOrNull { it.name == out.name }?.pages ?: list.sumOf { it.pages }
                val size = when {
                    !small -> formatSize(out.length())
                    out.length() < before -> "${formatSize(before)} → ${formatSize(out.length())}"
                    else -> "${formatSize(out.length())} (no se pudo reducir más)"
                }
                state.result = Merged(out.name, "$pages páginas · $size")
            } catch (e: OutOfMemoryError) {
                context.toast("No hay memoria suficiente para unir archivos tan grandes")
            } catch (e: Exception) {
                context.toast("No se pudo unir: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                state.working = false
            }
        }
    }

    val action = if (chosen.size < 2) "Unir" else {
        val kind = when {
            chosen.all { it.isPhoto } -> "fotos"
            chosen.any { it.isPhoto } -> "archivos"
            else -> "PDFs"
        }
        "Unir ${chosen.size} $kind · ${formatSize(chosen.sumOf { it.sizeBytes })}"
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text("Unir PDF", fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
                            Text("Combina varios documentos en un solo archivo", fontSize = 13.sp, lineHeight = 16.sp, color = muted, maxLines = 1)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Atrás") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
        bottomBar = {
            BottomPanel {
                // Con el teclado abierto solo quedan el nombre y el botón, para dejar sitio
                val typing = WindowInsets.isImeVisible
                if (chosen.size >= 2 && !typing) {
                    OrderStrip(state.selectedPdfs, enabled = !working)
                    Spacer(Modifier.height(10.dp))
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { state.customName = it },
                    label = { Text("Nombre del nuevo PDF") },
                    placeholder = { if (suggested.isNotEmpty()) Text(suggested, maxLines = 1) },
                    singleLine = true,
                    enabled = !working,
                    shape = ButtonShape,
                    leadingIcon = { Icon(Icons.Outlined.Edit, null, Modifier.size(20.dp)) },
                    trailingIcon = {
                        if (name.isNotEmpty()) IconButton(onClick = { state.customName = "" }) {
                            Icon(Icons.Outlined.Close, "Borrar nombre", Modifier.size(20.dp))
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("campo_nombre"),
                )
                if (!typing) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .toggleable(optimize, enabled = !working, role = Role.Switch) { state.optimize = it }
                            .testTag("optimizar"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Optimizar tamaño", fontWeight = FontWeight.Medium)
                            Text(
                                if (optimize) "Reduce las imágenes; el texto no cambia" else "Mantiene la calidad original",
                                fontSize = 13.sp,
                                color = muted,
                            )
                        }
                        Switch(checked = optimize, onCheckedChange = null, enabled = !working, modifier = Modifier.padding(vertical = 8.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    text = action,
                    icon = Tool.MERGE.icon,
                    onClick = { merge() },
                    enabled = chosen.size >= 2 && !working,
                    working = working,
                    modifier = Modifier.fillMaxWidth().testTag("aplicar"),
                )
            }
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner).testTag("lista_unir"),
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
                Text("Toca en orden para unir · mantén pulsado para ver", fontSize = 13.sp, color = muted)
            }
            if (library.docs.isEmpty()) item {
                Text("Aún no hay documentos en la app. Puedes importarlos del dispositivo.", color = muted)
            }
            items(recents, key = { it.name }) { doc ->
                PickRow(
                    doc = doc,
                    order = state.position(doc.name),
                    showOrder = true,
                    enabled = !working,
                    onClick = { toggle(doc.name) },
                )
            }
            if (added.isNotEmpty()) {
                item(key = "/anadidos") {
                    Text("Añadidos (${added.size})", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                }
                item(key = "/lista_anadidos") {
                    Column(Modifier.testTag("anadidos"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        added.forEach { doc ->
                            key(doc.name) {
                                AddedRow(
                                    doc = doc,
                                    order = state.position(doc.name),
                                    enabled = !working,
                                    onClick = { toggle(doc.name) },
                                    onRemove = { state.remove(doc.name) },
                                )
                            }
                        }
                    }
                }
            }
            item {
                DashedButton(
                    "Importar PDF o fotos",
                    Icons.Outlined.FileOpen,
                    enabled = !working,
                    onClick = { import.launch(arrayOf("application/pdf", "image/*")) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showAll) {
        AllDocsSheet(
            docs = state.savedPdfs,
            selected = state.selectedPdfs,
            multi = true,
            usable = { true },
            onPick = { toggle(it) },
            onDismiss = { showAll = false },
        )
    }

    state.asking.firstOrNull()?.let { doc -> key(doc.name) {
        UnlockDialog(
            doc = doc,
            onUnlocked = { open ->
                state.unlock(doc.name, open)
                state.asking.remove(doc)
            },
            onDismiss = { state.asking.remove(doc) },
        )
    } }

    state.result?.let { merged ->
        MergedSheet(
            merged = merged,
            onOpen = { state.result = null; onOpen(merged.name) },
            onShare = { library.docs.firstOrNull { it.name == merged.name }?.let { context.sharePdf(it.file) } },
            onHome = { state.result = null; onHome() },
            onDismiss = {
                state.result = null
                state.reset()
            },
        )
    }
}

private val PdfDoc.isPhoto get() = !file.extension.equals("pdf", ignoreCase = true)

/** Avisa de que el PDF tiene contraseña y permite escribirla para poder unirlo. */
@Composable
private fun UnlockDialog(doc: PdfDoc, onUnlocked: (PdfDoc) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Lock, null) },
        title = { Text("Este archivo está protegido") },
        text = {
            Column {
                Text("Escribe la contraseña de \"${doc.name}\" para poder unirlo. El PDF unido no tendrá contraseña.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; error = null },
                    label = { Text("Contraseña") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = { error?.let { Text(it) } },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("campo_clave_unir"),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = password.isNotEmpty() && !busy,
                onClick = {
                    scope.launch(Dispatchers.Main) {
                        busy = true
                        val out = File(Images.mergeDir(context, "abiertos"), doc.name)
                        try {
                            val pages = withContext(Dispatchers.IO) {
                                PdfOps.unlock(doc.file, out, password)
                                PdfRender.pageCount(out)
                            }
                            require(pages > 0)
                            onUnlocked(PdfDoc(out, doc.modified, doc.sizeBytes, pages))
                        } catch (e: InvalidPasswordException) {
                            out.delete()
                            error = "Contraseña incorrecta"
                        } catch (e: Exception) {
                            out.delete()
                            error = "No se puede leer: el archivo puede estar dañado"
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text("Desbloquear") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MergedSheet(
    merged: Merged,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onHome: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Outlined.CheckCircle, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(10.dp))
            Text("PDF unido", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(merged.name, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            Text(merged.detail, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(18.dp))
            PrimaryButton("Abrir PDF", onClick = onOpen, icon = Icons.Outlined.Visibility, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Row {
                SecondaryButton("Compartir", Icons.Outlined.Share, onShare, Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                SecondaryButton("Ver en Inicio", Icons.Outlined.Home, onHome, Modifier.weight(1f))
            }
        }
    }
}
