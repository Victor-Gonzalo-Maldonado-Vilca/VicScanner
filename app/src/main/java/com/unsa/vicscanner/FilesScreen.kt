package com.unsa.vicscanner

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.unsa.vicscanner.data.DeviceDoc
import com.unsa.vicscanner.data.DeviceDocs
import com.unsa.vicscanner.data.DocKind
import java.io.File

/** Funciones que se pueden usar con un PDF del teléfono. */
private val fileTools = listOf(Tool.MERGE, Tool.SPLIT, Tool.OCR, Tool.COMPRESS, Tool.SIGN, Tool.ROTATE, Tool.PROTECT)

/** Pestaña "Archivos": busca y abre los documentos de todo el teléfono. */
@Composable
fun FilesScreen(
    state: FilesState,
    padding: PaddingValues,
    onOpenPdf: (File) -> Unit,
    onTool: (Tool, File) -> Unit,
    onSave: (File) -> Unit,
) {
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) {
        state.refresh()
        onPauseOrDispose { }
    }
    if (!state.allowed) {
        AskAccess(padding, onAllowed = state::refresh)
        return
    }

    var renaming by remember { mutableStateOf<DeviceDoc?>(null) }
    var deleting by remember { mutableStateOf<DeviceDoc?>(null) }
    var details by remember { mutableStateOf<DeviceDoc?>(null) }
    var using by remember { mutableStateOf<DeviceDoc?>(null) }
    val shown = state.shown
    val short = rememberShortList(row = 70.dp)
    // Al buscar por nombre se ven todas las coincidencias
    val searching = state.query.isNotBlank()
    val visible = if (state.expanded || searching) shown.size else short.visible(shown.size)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding).then(short.list).testTag("lista_archivos"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
    ) {
        item(key = "/cabecera") {
            Column(short.header) {
                ScreenTitle("Archivos", "Los documentos de todo tu teléfono")
                Spacer(Modifier.height(16.dp))
                SearchField(state.query, { state.query = it }, Modifier.testTag("buscar_archivos"))
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    KindChip("Todos", state.kind == null) { state.kind = null }
                    DocKind.entries.forEach { kind -> KindChip(kind.label, state.kind == kind) { state.kind = kind } }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice(state.folder ?: "Todas las carpetas", Icons.Outlined.Folder, Modifier.weight(1f).testTag("carpeta")) { close ->
                        CheckItem("Todas las carpetas", state.folder == null) { state.folder = null; close() }
                        state.folders.forEach { (name, count) ->
                            CheckItem("$name ($count)", state.folder == name) { state.folder = name; close() }
                        }
                    }
                    Choice(state.sort.label, Icons.Outlined.SwapVert, Modifier.weight(1f).testTag("orden")) { close ->
                        FileSort.entries.forEach { sort -> CheckItem(sort.label, state.sort == sort) { state.sort = sort; close() } }
                    }
                }
                Spacer(Modifier.height(14.dp))
                if (state.loaded && state.docs.isNotEmpty()) {
                    ListCount(
                        countOf(shown.size, if (state.filtering) "resultado" else "documento"),
                        showLess = state.expanded && !searching && short.visible(shown.size) < shown.size,
                        onLess = { state.expanded = false },
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        if (!state.loaded) item(key = "/cargando") {
            Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Buscando documentos…", color = muted)
            }
        } else if (shown.isEmpty()) item(key = "/vacio") {
            if (state.docs.isEmpty()) {
                EmptyMessage(Icons.Outlined.FolderOff, "No hay documentos en el teléfono", "Aquí aparecerán los PDF, Word, Excel, PowerPoint y textos que descargues o recibas.")
            } else {
                EmptyMessage(Icons.Outlined.SearchOff, "No hay archivos que coincidan.", "Prueba con otro nombre, tipo o carpeta.")
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    PrimaryButton("Quitar filtros", onClick = state::clearFilters)
                }
            }
        }
        items(shown.take(visible), key = { it.file.path }) { doc ->
            val isPdf = doc.kind == DocKind.PDF
            val open = { if (isPdf) onOpenPdf(doc.file) else context.openWithOtherApp(doc) }
            FileRow(doc, open) { close ->
                MenuItem("Abrir", Icons.Outlined.Visibility) { close(); open() }
                if (isPdf) {
                    MenuItem("Usar en una función", Icons.Outlined.Build) { close(); using = doc }
                    MenuItem("Guardar en VicScanner", Icons.Outlined.SaveAlt) { close(); onSave(doc.file) }
                }
                MenuItem("Compartir", Icons.Outlined.Share) { close(); context.shareFile(doc.file, doc.mime) }
                MenuItem("Detalles", Icons.Outlined.Info) { close(); details = doc }
                MenuItem("Renombrar", Icons.Outlined.Edit) { close(); renaming = doc }
                HorizontalDivider()
                MenuItem("Eliminar", Icons.Outlined.Delete, MaterialTheme.colorScheme.error) { close(); deleting = doc }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (visible < shown.size) item(key = "/mas") { MoreButton(shown.size - visible) { state.expanded = true } }
    }

    using?.let { doc -> FileToolsSheet(onPick = { using = null; onTool(it, doc.file) }, onDismiss = { using = null }) }

    renaming?.let { doc ->
        val current = doc.file.nameWithoutExtension
        var text by remember(doc.file) { mutableStateOf(current) }
        AppDialog(
            title = "Renombrar",
            confirm = "Guardar",
            enabled = text.isNotBlank() && text.trim() != current,
            onConfirm = { renaming = null; state.rename(doc, text) },
            onDismiss = { renaming = null },
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                suffix = { Text(".${doc.file.extension}") },
                modifier = Modifier.fillMaxWidth().testTag("campo_renombrar"),
            )
        }
    }

    deleting?.let { doc ->
        DangerDialog(
            title = "Eliminar del teléfono",
            text = "Se borrará el archivo original \"${doc.name}\" (${doc.folder}). No se puede deshacer.",
            confirm = "Eliminar",
            onConfirm = { deleting = null; state.delete(doc) },
            onDismiss = { deleting = null },
        )
    }

    details?.let { doc ->
        AppDialog("Detalles", confirm = "Cerrar", dismiss = null, onConfirm = { details = null }, onDismiss = { details = null }) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Detail("Nombre", doc.name)
                Detail("Tipo", doc.kind.label)
                Detail("Tamaño", doc.size)
                Detail("Modificado", doc.date)
                Detail("Ubicación", doc.file.parent.orEmpty())
            }
        }
    }
}

/** Explica para qué es el permiso antes de pedirlo. */
@SuppressLint("InlinedApi") // el ajuste solo se abre desde Android 11
@Composable
private fun AskAccess(padding: PaddingValues, onAllowed: () -> Unit) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        val activity = context.findActivity()
        when {
            granted.isNotEmpty() && granted.values.all { it } -> onAllowed()
            // Si ya se rechazó varias veces, Android no vuelve a preguntar: solo queda el ajuste
            activity != null && granted.keys.none { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) } ->
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, context.packageUri()))
        }
    }
    Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
        ScreenTitle("Archivos", "Los documentos de todo tu teléfono")
        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.FolderOpen, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp))
            SheetTitle("Encuentra tus documentos")
            Spacer(Modifier.height(8.dp))
            Text(
                "Busca y abre los PDF, Word, Excel, PowerPoint y textos de Descargas, WhatsApp y otras carpetas.\n\n" +
                    "Para eso Android pide que permitas el acceso a los archivos. VicScanner no los envía a ningún sitio, " +
                    "y solo cambia uno si tú lo renombras o lo eliminas.",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            PrimaryButton(
                "Permitir acceso",
                icon = Icons.Outlined.Check,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) ask.launch(DeviceDocs.oldPermissions)
                    else try {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, context.packageUri()))
                    } catch (e: ActivityNotFoundException) {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    }
                },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) "Es opcional: el resto de la app funciona igual sin este permiso."
                else "Activa el interruptor en la pantalla que se abre y vuelve atrás. Es opcional: el resto de la app funciona igual sin él.",
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun Context.packageUri(): Uri = "package:$packageName".toUri()

/** Elegir con qué función usar un PDF del teléfono. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileToolsSheet(onPick: (Tool) -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            SheetTitle("Usar en una función")
            Text("Se trabaja con una copia: el archivo original no cambia.", fontSize = 13.sp, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            fileTools.forEach { tool ->
                Surface(onClick = { onPick(tool) }, shape = CardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.heightIn(min = 60.dp).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(tool.icon, null, tint = colors.primary)
                        Column(Modifier.padding(start = 16.dp)) {
                            Text(tool.title, fontWeight = FontWeight.Medium)
                            Text(tool.summary, fontSize = 13.sp, color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KindChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onClick,
        shape = CardShape,
        color = if (selected) colors.primary else colors.surfaceVariant,
        contentColor = if (selected) colors.onPrimary else colors.onSurfaceVariant,
        modifier = Modifier.heightIn(min = 44.dp),
    ) {
        Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/** Botón que muestra lo elegido y abre un menú para cambiarlo. */
@Composable
private fun Choice(label: String, icon: ImageVector, modifier: Modifier, menu: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box(modifier) {
        Surface(
            onClick = { open = true },
            shape = CardShape,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.heightIn(min = 48.dp).padding(start = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(18.dp), tint = colors.primary)
                Text(label, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 8.dp))
                Icon(Icons.Outlined.ArrowDropDown, null, tint = colors.onSurfaceVariant)
            }
        }
        AppMenu(open, { open = false }) { menu { open = false } }
    }
}

@Composable
private fun CheckItem(label: String, selected: Boolean, onClick: () -> Unit) =
    MenuItem(label, if (selected) Icons.Outlined.Check else null, onClick = onClick)

@Composable
private fun AppMenu(open: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    DropdownMenu(open, onDismiss, containerColor = colors.surface, border = BorderStroke(1.dp, colors.outlineVariant)) { content() }
}

@Composable
private fun FileRow(doc: DeviceDoc, onOpen: () -> Unit, menu: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onOpen,
        shape = CardShape,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            KindTile(doc.kind)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(doc.name, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "${doc.folder} · ${doc.size} · ${doc.date}",
                    fontSize = 13.sp,
                    color = colors.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { open = true }) { Icon(Icons.Outlined.MoreVert, "Opciones de ${doc.name}") }
                AppMenu(open, { open = false }) { menu { open = false } }
            }
        }
    }
}

/** Colores con los que se reconoce cada tipo de documento. */
private fun DocKind.color() = when (this) {
    DocKind.PDF -> Color(0xFFC62828)
    DocKind.WORD -> Color(0xFF1D5FBF)
    DocKind.EXCEL -> Color(0xFF1B7A43)
    DocKind.SLIDES -> Color(0xFFC2410C)
    DocKind.TEXT -> Color(0xFF55637A)
}

@Composable
private fun KindTile(kind: DocKind) {
    Surface(shape = RoundedCornerShape(8.dp), color = kind.color(), contentColor = Color.White, modifier = Modifier.size(44.dp)) {
        Box(contentAlignment = Alignment.Center) {
            // En dp: es parte del icono y no debe salirse de él con letra grande
            val size = with(LocalDensity.current) { 13.dp.toSp() }
            Text(kind.tag, fontSize = size, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun Detail(label: String, value: String) {
    Column {
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** Word, Excel y los demás los abre la app que tenga instalada el teléfono. */
private fun Context.openWithOtherApp(doc: DeviceDoc) {
    try {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", doc.file)
        startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, doc.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    } catch (e: ActivityNotFoundException) {
        toast("No tienes una app para abrir archivos de ${doc.kind.label}")
    } catch (e: Exception) {
        toast(failure("No se pudo abrir", e))
    }
}
