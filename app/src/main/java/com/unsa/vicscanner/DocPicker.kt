package com.unsa.vicscanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unsa.vicscanner.data.PdfDoc

/** Cuántos PDF recientes se ofrecen directamente en cada herramienta. */
const val RECENT_DOCS = 5

/** Todos los PDF de la app, con buscador. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllDocsSheet(
    docs: List<PdfDoc>,
    selected: List<String>,
    multi: Boolean,
    usable: (PdfDoc) -> Boolean,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    nameLines: Int = 2,
    blocked: (PdfDoc) -> String? = { null },
) {
    var query by remember { mutableStateOf("") }
    val found = docs.filter { it.name.contains(query.trim(), ignoreCase = true) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f).padding(horizontal = 16.dp)) {
            SheetTitle("Mis documentos")
            SearchField(query, { query = it }, Modifier.padding(vertical = 12.dp).testTag("buscar_todos"))
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().testTag("todos"),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (found.isEmpty()) item {
                    EmptyMessage(Icons.Outlined.SearchOff, "No hay archivos que coincidan.", "Prueba con otra parte del nombre.")
                }
                items(found, key = { it.name }) { doc ->
                    PickRow(
                        doc = doc,
                        order = selected.indexOf(doc.name) + 1,
                        showOrder = multi,
                        enabled = usable(doc),
                        onClick = { onPick(doc.name) },
                        nameLines = nameLines,
                        blocked = blocked(doc),
                    )
                }
            }
            if (multi) PrimaryButton(
                if (selected.isEmpty()) "Listo" else "Listo (${selected.size})",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            )
        }
    }
}

/** Fila compacta de un archivo añadido, con botón para quitarlo. Con un toque largo se ve en grande. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AddedRow(
    doc: PdfDoc,
    order: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    showOrder: Boolean = true,
) {
    val isSelected = order > 0
    val colors = MaterialTheme.colorScheme
    var preview by remember { mutableStateOf(false) }
    Surface(
        shape = CardShape,
        color = if (isSelected) colors.primaryContainer else colors.surface,
        border = if (isSelected) BorderStroke(1.5.dp, colors.primary) else BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .combinedClickable(
                enabled = enabled,
                onLongClickLabel = "Vista previa",
                onLongClick = { preview = true },
                onClick = onClick,
            )
            .semantics { selected = isSelected },
    ) {
        Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            SelectMark(order, showOrder)
            Text(
                doc.name,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
            )
            Text(if (doc.locked) "Protegido" else "${doc.pages} pág.", fontSize = 12.sp, color = colors.onSurfaceVariant)
            IconButton(onClick = onRemove, enabled = enabled) {
                Icon(Icons.Outlined.Close, "Quitar ${doc.name}", Modifier.size(18.dp))
            }
        }
    }
    if (preview) DocPreview(doc, isSelected, onToggle = onClick, onDismiss = { preview = false })
}

/**
 * Una fila para elegir un PDF. Con un toque largo se ve en grande.
 * `blocked` es el motivo por el que no se puede usar: la fila sale atenuada con ese texto.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PickRow(
    doc: PdfDoc,
    order: Int,
    showOrder: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    nameLines: Int = 2,
    blocked: String? = null,
    selectable: Boolean = true,
) {
    val fade = Modifier.alpha(if (blocked != null) 0.5f else 1f)
    val isSelected = order > 0
    val colors = MaterialTheme.colorScheme
    var preview by remember { mutableStateOf(false) }
    Surface(
        shape = CardShape,
        color = if (isSelected) colors.primaryContainer else colors.surface,
        border = if (isSelected) BorderStroke(1.5.dp, colors.primary) else BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .combinedClickable(
                enabled = enabled,
                onLongClickLabel = "Vista previa",
                onLongClick = { preview = true },
                onClick = onClick,
            )
            .semantics { selected = isSelected },
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            PdfThumb(doc.file, 0, 120, fade.size(width = 36.dp, height = 46.dp), locked = doc.locked, corner = 4.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(doc.name, fontWeight = FontWeight.Medium, maxLines = nameLines, overflow = TextOverflow.Ellipsis, modifier = fade)
                Text(
                    when {
                        blocked != null -> blocked
                        doc.locked && !enabled -> "Protegido: no se puede usar aquí"
                        doc.locked -> "Protegido con contraseña"
                        else -> "${doc.pages} pág. · ${doc.size}"
                    },
                    fontSize = 13.sp,
                    color = if (blocked != null) colors.error else colors.onSurfaceVariant,
                )
            }
            if (isSelected || (selectable && enabled && blocked == null)) SelectMark(order, showOrder)
        }
    }
    if (preview) DocPreview(doc, isSelected, onToggle = onClick, onDismiss = { preview = false })
}
