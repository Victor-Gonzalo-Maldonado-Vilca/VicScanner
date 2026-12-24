package com.unsa.vicscanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import com.unsa.vicscanner.data.PdfRender
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lo que se puede hacer con un PDF del teléfono: aquí no se edita, para no tocar el original. */
class OutsideActions(val onTool: (Tool) -> Unit, val onSave: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(doc: PdfDoc, library: PdfLibrary, onBack: () -> Unit, onSign: () -> Unit, outside: OutsideActions? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    var singleColumn by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<Int>()) }
    var sorting by remember { mutableStateOf(false) }
    var annotating by remember { mutableStateOf(false) }
    val download = rememberDownload(scope)
    var downloading by remember { mutableStateOf(false) }
    var choosingTool by remember { mutableStateOf(false) }
    var deletingPages by remember { mutableStateOf(false) }

    var fullPage by remember(doc.name) { mutableStateOf<Int?>(null) }
    val gridState = rememberLazyGridState()

    // Si el PDF tiene contraseña, se abre una copia temporal sin protección, que se borra al salir.
    var unlocked by remember(doc.name) { mutableStateOf<File?>(null) }
    DisposableEffect(doc.name) {
        onDispose { unlocked?.delete() }
    }
    var unlockedPages by remember(doc.name) { mutableStateOf(0) }
    val needsPassword = doc.locked && unlocked == null
    val renderFile = unlocked ?: doc.file
    val pages = if (doc.locked) unlockedPages else doc.pages

    fun modify(done: String, onDone: () -> Unit = {}, op: (File, File) -> Unit) {
        scope.launch(Dispatchers.Main) {
            working = true
            try {
                withContext(Dispatchers.IO) { PdfOps.inPlace(doc.file, op) }
                library.refresh()
                context.toast(done)
                onDone()
            } catch (e: Exception) {
                context.toast(failure("No se pudo guardar el cambio", e))
            } finally {
                working = false
                selected = emptySet()
            }
        }
    }

    fullPage?.let { page ->
        PageViewer(renderFile, pages, page, onClose = { fullPage = null })
        return
    }

    if (sorting) {
        PageSorter(
            file = doc.file,
            pages = pages,
            working = working,
            onClose = { sorting = false },
            onSave = { order ->
                modify("Orden guardado", onDone = { sorting = false }) { i, o -> PdfOps.reorder(i, o, order) }
            },
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        topBar = {
            ToolTopBar(
                title = doc.name,
                subtitle = if (needsPassword) "Protegido con contraseña · ${doc.size}" else "${countOf(pages, "página")} · ${doc.size}",
                onBack = onBack,
            ) {
                if (!needsPassword) IconButton(onClick = { singleColumn = !singleColumn }) {
                    Icon(
                        if (singleColumn) Icons.Outlined.GridView else Icons.Outlined.ViewAgenda,
                        "Cambiar vista",
                    )
                }
            }
        },
        bottomBar = {
            BottomPanel {
                if (editing) {
                    Text(
                        if (selected.isEmpty()) "Toca las páginas que quieras rotar o eliminar"
                        else countOf(selected.size, "página seleccionada", "páginas seleccionadas"),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ActionTile(
                            "Rotar",
                            Icons.AutoMirrored.Outlined.RotateRight,
                            enabled = selected.isNotEmpty() && !working,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val sel = selected
                                modify("Páginas rotadas") { i, o -> PdfOps.rotate(i, o, 90, sel) }
                            },
                        )
                        ActionTile(
                            "Eliminar",
                            Icons.Outlined.Delete,
                            enabled = selected.isNotEmpty() && selected.size < pages && !working,
                            container = MaterialTheme.colorScheme.errorContainer,
                            content = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                            onClick = { deletingPages = true },
                        )
                        ActionTile(
                            "Listo",
                            Icons.Outlined.Check,
                            container = MaterialTheme.colorScheme.primary,
                            content = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.weight(1f),
                            onClick = { editing = false; selected = emptySet() },
                        )
                    }
                } else if (outside != null) {
                    SecondaryButton("Usar en una función", Icons.Outlined.Build, { choosingTool = true }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton("Guardar", Icons.Outlined.SaveAlt, outside.onSave, Modifier.weight(1f))
                        PrimaryButton("Compartir", { context.sharePdf(doc.file) }, Modifier.weight(1f), Icons.Outlined.Share)
                    }
                    Text(
                        "Guardar pone una copia en Mis documentos para editarla",
                        fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val free = !doc.locked
                    if (!free) {
                        Text(
                            "Los PDF con contraseña solo se pueden ver, descargar y compartir",
                            fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionTile("Editar", Icons.Outlined.Edit, { editing = true }, Modifier.weight(1f), enabled = free)
                        ActionTile("Ordenar", Icons.Outlined.SwapVert, { sorting = true }, Modifier.weight(1f), enabled = free && pages > 1 && !working)
                        ActionTile("Firmar", Icons.Outlined.Draw, onSign, Modifier.weight(1f), enabled = free)
                        ActionTile("Anotar", Icons.Outlined.EditNote, { annotating = true }, Modifier.weight(1f), enabled = free)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        SecondaryButton(
                            "Descargar",
                            Icons.Outlined.FileDownload,
                            onClick = {
                                downloading = true
                                download(listOf(doc.file)) { downloading = false }
                            },
                            enabled = !downloading,
                            modifier = Modifier.weight(1f),
                        )
                        PrimaryButton(
                            "Compartir",
                            onClick = { context.sharePdf(doc.file) },
                            icon = Icons.Outlined.Share,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
    ) { inner ->
        if (needsPassword) {
            PasswordPrompt(
                modifier = Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner).imePadding(),
                onSubmit = { password ->
                    val out = File(PdfLibrary.unlockedDir(context), doc.name)
                    try {
                        withContext(Dispatchers.IO) { PdfOps.unlock(doc.file, out, password) }
                        unlockedPages = PdfRender.pageCount(out)
                        unlocked = out
                        true
                    } catch (e: InvalidPasswordException) {
                        false
                    } catch (e: Exception) {
                        context.toast(failure("No se pudo abrir", e))
                        false
                    } finally {
                        if (unlocked != out) out.delete()
                    }
                },
            )
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(if (singleColumn) 1 else 2),
                modifier = Modifier.fillMaxSize().padding(inner),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(pages.coerceAtLeast(0)) { index ->
                    val isSelected = index in selected
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PdfThumb(
                            file = renderFile,
                            page = index,
                            widthPx = if (singleColumn) 1000 else 500,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.72f)
                                .testTag("pagina_${index + 1}")
                                .then(
                                    if (isSelected) Modifier.border(
                                        BorderStroke(3.dp, MaterialTheme.colorScheme.primary),
                                        RoundedCornerShape(6.dp),
                                    ) else Modifier
                                )
                                .clickable(onClickLabel = if (editing) "Seleccionar" else "Ampliar página") {
                                    if (editing) selected = if (isSelected) selected - index else selected + index
                                    else fullPage = index
                                },
                        )
                        Text(
                            "${index + 1} de $pages",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }

    if (choosingTool && outside != null) {
        FileToolsSheet(onPick = { choosingTool = false; outside.onTool(it) }, onDismiss = { choosingTool = false })
    }

    if (deletingPages) {
        val sel = selected
        DangerDialog(
            title = "¿Eliminar ${countOf(sel.size, "página")}?",
            text = "${if (sel.size == 1) "Se quitará" else "Se quitarán"} de \"${doc.name}\". No se puede deshacer.",
            confirm = "Eliminar",
            onConfirm = {
                deletingPages = false
                modify("Páginas eliminadas") { i, o -> PdfOps.deletePages(i, o, sel) }
            },
            onDismiss = { deletingPages = false },
        )
    }

    if (annotating) {
        var pageText by remember { mutableStateOf("1") }
        var note by remember { mutableStateOf("") }
        var top by remember { mutableStateOf(true) }
        val pageNum = pageText.toIntOrNull()
        AppDialog(
            title = "Añadir una nota",
            confirm = "Añadir nota",
            enabled = note.isNotBlank() && pageNum != null && pageNum in 1..pages,
            onConfirm = {
                annotating = false
                val p = pageNum!! - 1
                val isTop = top
                val text = note
                modify("Nota añadida") { i, o -> PdfOps.annotate(i, o, p, text, isTop) }
            },
            onDismiss = { annotating = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("El texto se escribe en rojo sobre la página.")
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Nota") },
                    modifier = Modifier.fillMaxWidth().testTag("campo_nota"),
                )
                OutlinedTextField(
                    value = pageText,
                    onValueChange = { pageText = it.filter(Char::isDigit).take(4) },
                    label = { Text("Página") },
                    isError = pageNum == null || pageNum !in 1..pages,
                    supportingText = { Text(if (pages == 1) "Solo hay una página" else "Un número del 1 al $pages") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("campo_pagina_nota"),
                )
                OptionBar(listOf("Arriba", "Abajo"), if (top) 0 else 1) { top = it == 0 }
            }
        }
    }
}

@Composable
private fun PasswordPrompt(modifier: Modifier, onSubmit: suspend (String) -> Boolean) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    Column(
        modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.Lock, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        SheetTitle("Este PDF está protegido")
        Spacer(Modifier.height(12.dp))
        PasswordField(
            value = password,
            onChange = { password = it; wrong = false },
            help = if (wrong) "Contraseña incorrecta" else null,
            isError = wrong,
            modifier = Modifier.testTag("campo_abrir_clave"),
        )
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            "Abrir",
            onClick = {
                scope.launch(Dispatchers.Main) {
                    busy = true
                    wrong = !onSubmit(password)
                    busy = false
                }
            },
            enabled = password.isNotEmpty() && !busy,
            working = busy,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
