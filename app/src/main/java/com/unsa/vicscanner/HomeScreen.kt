package com.unsa.vicscanner

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    library: PdfLibrary,
    padding: PaddingValues,
    onOpen: (String) -> Unit,
    onCamera: () -> Unit,
    onScan: () -> Unit,
    onImages: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<PdfDoc?>(null) }
    var deleting by remember { mutableStateOf<PdfDoc?>(null) }
    var exporting by remember { mutableStateOf<PdfDoc?>(null) }
    val download = rememberDownload(scope)
    val docs = library.docs
    val filtered = docs.filter { it.name.contains(query.trim(), ignoreCase = true) }

    val saveCopy = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val doc = exporting
        exporting = null
        if (uri != null && doc != null) scope.launch(Dispatchers.Main) {
            try {
                library.exportTo(doc, uri)
                context.toast("Copia guardada")
            } catch (e: Exception) {
                context.toast(failure("No se pudo guardar la copia", e))
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
    ) {
        item {
            ScreenTitle("VicScanner", "Escanea, guarda y comparte tus documentos")
            Spacer(Modifier.height(16.dp))
            ScanCard(onScan)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction("Tomar foto", Icons.Outlined.CameraAlt, onCamera, Modifier.weight(1f).fillMaxHeight())
                QuickAction("Imágenes a PDF", Icons.Outlined.Image, onImages, Modifier.weight(1f).fillMaxHeight())
            }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Mis documentos",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                if (docs.isNotEmpty()) Text(
                    if (query.isBlank()) "${docs.size}" else countOf(filtered.size, "resultado"),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))
        }
        if (docs.isNotEmpty()) item {
            TextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().testTag("buscar"),
                placeholder = { Text("Buscar por nombre") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                        Icon(Icons.Outlined.Close, "Borrar búsqueda")
                    }
                },
                singleLine = true,
                shape = ButtonShape,
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            )
            Spacer(Modifier.height(12.dp))
        }
        if (library.loaded && filtered.isEmpty()) item {
            if (docs.isEmpty()) {
                EmptyMessage(
                    Icons.Outlined.Description,
                    "Aún no tienes documentos",
                    "Escanea una hoja, toma una foto o convierte imágenes. Tus PDF aparecerán aquí.",
                )
            } else {
                EmptyMessage(Icons.Outlined.SearchOff, "No hay archivos que coincidan.", "Prueba con otra parte del nombre.")
            }
        }
        items(filtered, key = { it.name }) { doc ->
            DocRow(
                doc = doc,
                onOpen = { onOpen(doc.name) },
                onRename = { renaming = doc },
                onShare = { context.sharePdf(doc.file) },
                onDownload = { download(listOf(doc.file)) {} },
                onSaveCopy = {
                    exporting = doc
                    saveCopy.launch(doc.name)
                },
                onDelete = { deleting = doc },
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    renaming?.let { doc ->
        var text by remember(doc.name) { mutableStateOf(doc.baseName) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Renombrar") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    suffix = { Text(".pdf") },
                    modifier = Modifier.testTag("campo_renombrar"),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = text.isNotBlank() && text.trim() != doc.baseName,
                    onClick = {
                        renaming = null
                        scope.launch(Dispatchers.Main) {
                            if (!library.rename(doc, text)) context.toast("Ya existe un archivo con ese nombre")
                        }
                    },
                ) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancelar") } },
        )
    }

    deleting?.let { doc ->
        DangerDialog(
            title = "Eliminar archivo",
            text = "Se eliminará \"${doc.name}\" del teléfono. No se puede deshacer.",
            confirm = "Eliminar",
            onConfirm = {
                deleting = null
                scope.launch(Dispatchers.Main) { library.delete(doc) }
            },
            onDismiss = { deleting = null },
        )
    }
}

/** Acción principal: explica en qué se diferencia de tomar una foto. */
@Composable
private fun ScanCard(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = ButtonShape,
        color = colors.primary,
        contentColor = colors.onPrimary,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.DocumentScanner, null, Modifier.size(32.dp))
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text("Escanear documento", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text("Detecta los bordes y endereza la hoja", fontSize = 13.sp)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
        }
    }
}

@Composable
private fun QuickAction(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = ButtonShape,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        modifier = modifier,
    ) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(24.dp), tint = colors.primary)
            Spacer(Modifier.width(10.dp))
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
        }
    }
}

@Composable
private fun EmptyMessage(icon: ImageVector, title: String, text: String) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(48.dp), tint = muted)
        Spacer(Modifier.height(12.dp))
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(text, fontSize = 14.sp, color = muted, textAlign = TextAlign.Center)
    }
}

@Composable
private fun DocRow(
    doc: PdfDoc,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onDownload: () -> Unit,
    onSaveCopy: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(12.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            PdfThumb(
                file = doc.file,
                page = 0,
                widthPx = 160,
                locked = doc.locked,
                modifier = Modifier.size(width = 42.dp, height = 54.dp),
                corner = 4.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(doc.name, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "${if (doc.locked) "Protegido" else "${doc.pages} pág."} · ${doc.size} · ${doc.date}",
                    fontSize = 13.sp,
                    color = colors.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Opciones de ${doc.name}") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    MenuItem("Abrir", Icons.Outlined.Visibility) { menu = false; onOpen() }
                    MenuItem("Compartir", Icons.Outlined.Share) { menu = false; onShare() }
                    MenuItem("Descargar", Icons.Outlined.FileDownload) { menu = false; onDownload() }
                    MenuItem("Guardar en otra carpeta", Icons.Outlined.FolderOpen) { menu = false; onSaveCopy() }
                    MenuItem("Renombrar", Icons.Outlined.Edit) { menu = false; onRename() }
                    HorizontalDivider()
                    MenuItem("Eliminar", Icons.Outlined.Delete, colors.error) { menu = false; onDelete() }
                }
            }
        }
    }
}

@Composable
private fun MenuItem(
    label: String,
    icon: ImageVector,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label, color = color) },
        leadingIcon = { Icon(icon, null, tint = color) },
        onClick = onClick,
    )
}
