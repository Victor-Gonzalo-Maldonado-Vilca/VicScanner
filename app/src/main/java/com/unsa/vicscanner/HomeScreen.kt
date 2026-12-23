package com.unsa.vicscanner

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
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
    val docs = library.docs
    val filtered = docs.filter { it.name.contains(query, ignoreCase = true) }

    val saveCopy = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val doc = exporting
        exporting = null
        if (uri != null && doc != null) scope.launch(Dispatchers.Main) {
            try {
                library.exportTo(doc, uri)
                context.toast("Copia guardada")
            } catch (e: Exception) {
                context.toast("No se pudo guardar: ${e.message}")
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
    ) {
        item {
            TextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().testTag("buscar"),
                placeholder = { Text("Buscar archivos...") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            )
            Spacer(Modifier.height(16.dp))
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction("Escanear PDF", Icons.Outlined.DocumentScanner, onScan, Modifier.weight(1f), main = true)
                QuickAction("Tomar Foto", Icons.Outlined.CameraAlt, onCamera, Modifier.weight(1f))
                QuickAction("Imágenes a PDF", Icons.Outlined.Image, onImages, Modifier.weight(1f))
            }
            Spacer(Modifier.height(20.dp))
            Text("Archivos Recientes", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
        }
        if (filtered.isEmpty()) {
            item {
                Text(
                    if (docs.isEmpty()) "Aún no tienes documentos. Escanea uno o usa las Funciones PDF para importar."
                    else "No hay archivos que coincidan.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
        }
        items(filtered, key = { it.name }) { doc ->
            DocRow(
                doc = doc,
                onOpen = { onOpen(doc.name) },
                onRename = { renaming = doc },
                onShare = { context.sharePdf(doc.file) },
                onSaveCopy = {
                    exporting = doc
                    saveCopy.launch(doc.name)
                },
                onDelete = { deleting = doc },
            )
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
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Eliminar archivo") },
            text = { Text("¿Eliminar \"${doc.name}\"? No se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    scope.launch(Dispatchers.Main) { library.delete(doc) }
                }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } },
        )
    }
}

/** Acción rápida de Inicio; la principal va en el color de la app. */
@Composable
private fun QuickAction(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier, main: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = onClick,
        modifier = modifier.height(108.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (main) colors.primary else colors.primaryContainer,
            contentColor = if (main) colors.onPrimary else colors.onPrimaryContainer,
        ),
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, null, Modifier.size(32.dp))
            Spacer(Modifier.height(10.dp))
            Text(
                label,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DocRow(
    doc: PdfDoc,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onSaveCopy: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PdfThumb(
            file = doc.file,
            page = 0,
            widthPx = 160,
            locked = doc.locked,
            modifier = Modifier.size(width = 48.dp, height = 62.dp),
            corner = 4.dp,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(doc.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(doc.date, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                if (doc.locked) "${doc.size} · protegido" else "${doc.size} · ${doc.pages} pág.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Opciones de ${doc.name}") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                MenuItem("Visualizar", Icons.Outlined.Visibility) { menu = false; onOpen() }
                MenuItem("Renombrar", Icons.Outlined.Edit) { menu = false; onRename() }
                MenuItem("Compartir", Icons.Outlined.Share) { menu = false; onShare() }
                MenuItem("Guardar copia", Icons.Outlined.SaveAlt) { menu = false; onSaveCopy() }
                MenuItem("Eliminar", Icons.Outlined.Delete) { menu = false; onDelete() }
            }
        }
    }
}

@Composable
private fun MenuItem(label: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(label) }, leadingIcon = { Icon(icon, null) }, onClick = onClick)
}
