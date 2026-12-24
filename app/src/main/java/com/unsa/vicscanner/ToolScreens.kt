package com.unsa.vicscanner

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unsa.vicscanner.data.Images
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import com.unsa.vicscanner.data.Place
import com.unsa.vicscanner.data.ScanQuality
import com.unsa.vicscanner.data.formatSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/* ---------- Pestaña "Funciones PDF" ---------- */
@Composable
fun ToolsScreen(padding: PaddingValues, onTool: (Tool) -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Text("Herramientas PDF", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("Gestión y edición local de documentos", fontSize = 14.sp, color = muted)
            }
        }
        ToolGroup.entries.forEach { group ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    group.label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    color = muted,
                    modifier = Modifier.padding(top = 6.dp).semantics { heading() },
                )
            }
            items(Tool.entries.filter { it.group == group }) { tool -> ToolCard(tool) { onTool(tool) } }
        }
    }
}

@Composable
private fun ToolCard(tool: Tool, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(12.dp)) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) { Icon(tool.icon, null, Modifier.size(22.dp)) }
            }
            Spacer(Modifier.height(8.dp))
            Text(tool.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                tool.summary,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val compressLevels = listOf(
    Triple("Alta calidad", 2.0f, 0.80f),
    Triple("Media", 1.5f, 0.60f),
    Triple("Máxima compresión", 1.1f, 0.40f),
)

/* ---------- Pantalla de una herramienta ---------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolScreen(
    tool: Tool,
    preselected: String?,
    library: PdfLibrary,
    quality: ScanQuality,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onHome: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val multi = tool == Tool.MERGE
    val selected = remember { mutableStateListOf<String>().apply { preselected?.let { add(it) } } }
    var working by remember { mutableStateOf(false) }

    // Opciones de cada herramienta
    var ranges by remember { mutableStateOf("") }
    var level by remember { mutableStateOf(1) }
    var degrees by remember { mutableStateOf(90) }
    var password by remember { mutableStateOf("") }
    var pageText by remember { mutableStateOf("1") }
    var place by remember { mutableStateOf(Place.BOTTOM_RIGHT) }
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    val images = remember { mutableStateListOf<File>() }
    // Fotos añadidas al unir: solo existen mientras se está en esta pantalla, no se guardan en la biblioteca
    val photos = remember { mutableStateListOf<PdfDoc>() }
    DisposableEffect(Unit) { onDispose { if (!working) photos.forEach { it.file.delete() } } }
    var showAll by remember { mutableStateOf(false) }
    var outName by remember { mutableStateOf("") }

    fun select(name: String) {
        if (multi) {
            if (name in selected) selected.remove(name) else selected.add(name)
        } else {
            selected.clear()
            selected.add(name)
        }
    }

    val importPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        scope.launch(Dispatchers.Main) {
            working = true
            try {
                for (uri in uris) {
                    try {
                        val name = if (multi && context.contentResolver.getType(uri)?.startsWith("image/") == true) {
                            val photo = Images.toPdfPage(context, uri, quality)
                            photos.add(photo)
                            photo.name
                        } else {
                            library.importUri(uri).name.also { library.refresh() }
                        }
                        if (name !in selected) select(name)
                    } catch (e: Exception) {
                        context.toast("No se pudo importar: ${e.message}")
                    }
                }
            } finally {
                working = false
            }
        }
    }
    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        scope.launch(Dispatchers.Main) { images.addAll(Images.copyToCache(context, uris)) }
    }

    val usable: (PdfDoc) -> Boolean = { !it.locked || tool == Tool.VIEW }
    val allDocs = photos + library.docs
    val docsByName = allDocs.associateBy { it.name }
    val chosen = selected.mapNotNull { docsByName[it] }
    val first = chosen.firstOrNull()
    val quick = photos + quickDocs(library.docs, selected, usable)
    val pageNum = pageText.toIntOrNull()
    val ready = !working && when (tool) {
        Tool.MERGE -> chosen.size >= 2
        Tool.IMAGES -> images.isNotEmpty()
        Tool.PROTECT -> first != null && password.length >= 4
        Tool.SIGN -> first != null && strokes.any { it.size > 1 } && pageNum != null && pageNum in 1..first.pages
        else -> first != null
    }

    fun run() {
        scope.launch(Dispatchers.Main) {
            working = true
            try {
                var message = "Listo"
                val results: List<File> = withContext(Dispatchers.IO) {
                    when (tool) {
                        Tool.VIEW -> listOf(first!!.file)
                        Tool.MERGE -> {
                            val out = library.newFile(outName.ifBlank { chosen[0].file.nameWithoutExtension + "_unido" })
                            PdfOps.merge(chosen.map { it.file }, out)
                            message = "Se unieron ${chosen.size} documentos"
                            listOf(out)
                        }
                        Tool.SPLIT -> {
                            val parts = PdfOps.parseRanges(ranges, first!!.pages)
                            val files = PdfOps.split(first.file, parts) { n -> library.newFile("${first.baseName}_parte$n") }
                            message = "Se crearon ${files.size} PDF"
                            files
                        }
                        Tool.COMPRESS -> {
                            val (_, scale, jpeg) = compressLevels[level]
                            val out = library.newFile(first!!.baseName + "_comprimido")
                            PdfOps.compress(first.file, out, scale, jpeg)
                            if (out.length() >= first.file.length()) {
                                out.delete()
                                message = "Este PDF ya está optimizado: no se pudo reducir más"
                                emptyList()
                            } else {
                                val saved = 100 - out.length() * 100 / first.file.length()
                                message = "Reducido un $saved % (${first.size} → ${out.length() / 1024} KB)"
                                listOf(out)
                            }
                        }
                        Tool.IMAGES -> {
                            val out = library.newFile(outName.ifBlank { PdfLibrary.timestampName("Imagenes") })
                            val list = images.toList()
                            PdfOps.imagesToPdf(list.size, out, quality.jpeg) { i -> Images.decode(list[i], quality.maxDim) }
                            list.forEach { it.delete() }
                            message = "PDF creado con ${list.size} imagen(es)"
                            listOf(out)
                        }
                        Tool.SIGN -> {
                            val bmp = strokesToBitmap(strokes.toList()) ?: throw IllegalArgumentException("Dibuja la firma")
                            val out = library.newFile(first!!.baseName + "_firmado")
                            PdfOps.sign(first.file, out, bmp, pageNum!! - 1, place)
                            message = "PDF firmado"
                            listOf(out)
                        }
                        Tool.ROTATE -> {
                            val out = library.newFile(first!!.baseName + "_rotado")
                            PdfOps.rotate(first.file, out, degrees)
                            message = "Páginas rotadas $degrees°"
                            listOf(out)
                        }
                        Tool.PROTECT -> {
                            val out = library.newFile(first!!.baseName + "_protegido")
                            PdfOps.protect(first.file, out, password)
                            message = "PDF protegido con contraseña"
                            listOf(out)
                        }
                    }
                }
                library.refresh()
                if (tool != Tool.VIEW) context.toast(message)
                when (results.size) {
                    0 -> Unit
                    1 -> onOpen(results[0].name)
                    else -> onHome()
                }
            } catch (e: Exception) {
                context.toast("Error: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                working = false
            }
        }
    }

    // Al unir, el botón resume lo elegido
    val action = if (multi && chosen.size >= 2) {
        val photosOnly = chosen.all { it in photos }
        val kind = if (photosOnly) "fotos" else if (chosen.any { it in photos }) "archivos" else "PDFs"
        "${tool.action} (${chosen.size} $kind · ${formatSize(chosen.sumOf { it.sizeBytes })})"
    } else tool.action

    Scaffold(
        modifier = Modifier.imePadding(), // el teclado no tapa ni los campos ni el botón
        topBar = {
            TopAppBar(
                title = { Text(tool.title) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Atrás") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            BottomPanel {
                PrimaryButton(
                    text = action,
                    icon = tool.icon,
                    onClick = { run() },
                    enabled = ready,
                    working = working,
                    modifier = Modifier.fillMaxWidth().testTag("aplicar"),
                )
            }
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (tool == Tool.IMAGES) {
                item {
                    Text("Elige las fotos. Cada una será una página, en el orden en que las agregues.")
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton("Elegir imágenes", Icons.Outlined.Image, modifier = Modifier.fillMaxWidth(), onClick = {
                        pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    })
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (images.isEmpty()) "Ninguna imagen elegida" else "${images.size} imagen(es) lista(s)",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (images.isNotEmpty()) TextButton(onClick = { images.forEach { it.delete() }; images.clear() }) {
                        Text("Quitar todas")
                    }
                }
            } else {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (multi) "Elige los PDF en el orden en que se unirán" else "Elige el PDF",
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        if (allDocs.size > quick.size) {
                            TextButton(onClick = { showAll = true }) { Text("Ver todos (${allDocs.size})") }
                        }
                    }
                }
                if (allDocs.isEmpty()) {
                    item {
                        Text(
                            "No hay documentos en la app. Importa uno del dispositivo.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(quick, key = { it.name }) { doc ->
                    PickRow(
                        doc = doc,
                        order = selected.indexOf(doc.name) + 1,
                        showOrder = multi,
                        enabled = usable(doc),
                        onClick = { select(doc.name) },
                    )
                }
                item {
                    Spacer(Modifier.height(4.dp))
                    SecondaryButton(
                        if (multi) "Importar PDF o fotos" else "Importar del dispositivo",
                        Icons.Outlined.FileOpen,
                        onClick = {
                            importPdf.launch(if (multi) arrayOf("application/pdf", "image/*") else arrayOf("application/pdf"))
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (tool) {
                        Tool.MERGE, Tool.IMAGES -> OutlinedTextField(
                            value = outName,
                            onValueChange = { outName = it },
                            label = { Text("Nombre del nuevo PDF (opcional)") },
                            singleLine = true,
                            suffix = { Text(".pdf") },
                            modifier = Modifier.fillMaxWidth().testTag("campo_nombre"),
                        )
                        Tool.SPLIT -> {
                            OutlinedTextField(
                                value = ranges,
                                onValueChange = { ranges = it },
                                label = { Text("Rangos de páginas") },
                                placeholder = { Text("Ej.: 1-3, 4-6, 7") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("campo_rangos"),
                            )
                            Text(
                                "Cada rango crea un PDF. Si lo dejas vacío, se crea un PDF por cada página." +
                                    (first?.let { " Este documento tiene ${it.pages} páginas." } ?: ""),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                        Tool.COMPRESS -> {
                            OptionBar(compressLevels.map { it.first }, level) { level = it }
                            Text(
                                "Las páginas se guardan como imágenes: reduce mucho los PDF escaneados, " +
                                    "pero el texto ya no se podrá seleccionar. El original no se modifica.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                        Tool.ROTATE -> OptionBar(listOf("90° derecha", "180°", "90° izquierda"), listOf(90, 180, 270).indexOf(degrees)) {
                            degrees = listOf(90, 180, 270)[it]
                        }
                        Tool.PROTECT -> {
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("Contraseña (mínimo 4 caracteres)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth().testTag("campo_clave"),
                            )
                            Text(
                                "Guárdala bien: sin la contraseña no se puede abrir el PDF protegido.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                        Tool.SIGN -> {
                            SignaturePad(strokes)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { strokes.clear() }) { Text("Borrar firma") }
                                Spacer(Modifier.weight(1f))
                                OutlinedTextField(
                                    value = pageText,
                                    onValueChange = { pageText = it.filter(Char::isDigit).take(4) },
                                    label = { Text("Página") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.width(110.dp).testTag("campo_pagina"),
                                )
                            }
                            OptionBar(
                                listOf(Place.BOTTOM_LEFT, Place.BOTTOM_CENTER, Place.BOTTOM_RIGHT).map { it.label },
                                listOf(Place.BOTTOM_LEFT, Place.BOTTOM_CENTER, Place.BOTTOM_RIGHT).indexOf(place),
                            ) { place = listOf(Place.BOTTOM_LEFT, Place.BOTTOM_CENTER, Place.BOTTOM_RIGHT)[it] }
                        }
                        Tool.VIEW -> Unit
                    }
                }
            }
        }
    }

    if (showAll) {
        AllDocsSheet(
            docs = allDocs,
            selected = selected,
            multi = multi,
            usable = usable,
            onPick = { name ->
                select(name)
                if (!multi) showAll = false
            },
            onDismiss = { showAll = false },
        )
    }
}
