package com.unsa.vicscanner

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.unsa.vicscanner.data.Images
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import com.unsa.vicscanner.data.PdfRender
import com.unsa.vicscanner.ui.theme.Blue
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** "Firmar PDF": elegir el documento y poner la firma, dibujada o en foto, donde se quiera. */
@Composable
fun SignScreen(
    preselected: String?,
    library: PdfLibrary,
    incoming: File?,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onHome: () -> Unit,
) {
    val state = viewModel { SignState(library, preselected) }
    LaunchedEffect(library) { state.library = library }
    state.result?.let { draft ->
        ResultScreen(draft, library, state.viewModelScope, onOpen, onHome, onClose = {
            // Si se vino del visor y ya está guardado, se vuelve a él
            val leave = state.direct && draft.settled
            if (leave) onBack() else state.closeResult()
        })
        return
    }

    val doc = state.selectedPdf

    if (state.placing && doc != null) {
        val back = { if (state.direct) onBack() else state.placing = false }
        BackHandler(enabled = !state.direct, onBack = back)
        PlaceSignature(state, doc, onBack = back)
    } else {
        PickScreen(
            title = "Firmar PDF",
            subtitle = "Dibuja tu firma o usa una foto",
            hint = "Elige el PDF que deseas firmar",
            state = state,
            library = library,
            onBack = onBack,
            incoming = incoming,
        ) {
            PrimaryButton(
                text = "Continuar",
                icon = Tool.SIGN.icon,
                onClick = { state.placing = true },
                enabled = doc != null && !state.working,
                working = state.working,
                modifier = Modifier.fillMaxWidth().testTag("aplicar"),
            )
        }
    }
}

@Composable
private fun PlaceSignature(state: SignState, doc: PdfDoc, onBack: () -> Unit) {
    val context = LocalContext.current
    var drawing by remember { mutableStateOf(false) }
    val signature = state.signature
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    fun usePhoto(load: suspend () -> Bitmap, clean: Boolean) = state.work(context) {
        val original = load()
        val prepared = withContext(Dispatchers.Default) { state.preparePhoto(original, clean) }
        state.usePhoto(original, prepared ?: original, clean && prepared != null)
        if (prepared == null) context.toast("No se pudo separar la firma del papel: se usa la foto tal cual. Prueba con más luz")
    }

    fun loadPhoto(uri: Uri) = usePhoto({
        val file = Images.copyToCache(context, listOf(uri)).firstOrNull() ?: throw com.unsa.vicscanner.data.UserException("no se pudo leer la foto")
        withContext(Dispatchers.IO) { try { Images.decode(file, 1400) } finally { file.delete() } }
    }, clean = true)

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) loadPhoto(uri) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = state.capture
        state.capture = null
        if (ok && file != null) usePhoto({
            withContext(Dispatchers.IO) { try { Images.decode(file, 1400) } finally { file.delete() } }
        }, clean = true) else file?.delete()
    }
    fun openCamera() {
        val file = Images.newCaptureFile(context)
        state.capture = file
        try {
            camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
        } catch (e: android.content.ActivityNotFoundException) {
            state.capture = null
            context.toast("No hay ninguna app de cámara")
        }
    }
    // Android exige el permiso también para abrir la cámara del sistema, porque la app lo declara
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) openCamera() else context.toast("Sin permiso de cámara puedes elegir una foto de la galería")
    }

    fun sign() {
        val image = signature ?: return
        val page = state.page
        val (x, y, width) = Triple(state.x, state.y, state.width)
        state.work(context) {
            val out = state.library.draft(PdfLibrary.withSuffix(doc.baseName, "_firmado")) {
                PdfOps.sign(doc.file, it, image, page, x, y, width)
            }
            state.result = Draft("PDF firmado", "Firma en la página ${page + 1}. El original no cambia.", listOf(out))
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        topBar = { ToolTopBar("Firmar PDF", doc.name, onBack) },
        bottomBar = {
            BottomPanel {
                if (doc.pages > 1) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { state.page-- }, enabled = state.page > 0 && !state.working) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Página anterior")
                    }
                    Text(
                        "Página ${state.page + 1} de ${doc.pages}",
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { state.page++ }, enabled = state.page < doc.pages - 1 && !state.working) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Página siguiente")
                    }
                }
                if (signature == null) {
                    Text(
                        "Pon tu firma y luego muévela a donde quieras. Para la foto, firma en papel blanco.",
                        fontSize = 13.sp,
                        color = muted,
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val tile = Modifier.weight(1f)
                        ActionTile("Dibujar", Icons.Outlined.Draw, { drawing = true }, tile, enabled = !state.working)
                        ActionTile("Galería", Icons.Outlined.Image, {
                            gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }, tile, enabled = !state.working)
                        ActionTile("Cámara", Icons.Outlined.CameraAlt, {
                            val permission = Manifest.permission.CAMERA
                            if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) openCamera()
                            else askCamera.launch(permission)
                        }, tile, enabled = !state.working)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Tamaño", fontWeight = FontWeight.Medium)
                        Slider(
                            value = state.width,
                            onValueChange = { state.resize(it) },
                            valueRange = SignState.MIN_WIDTH..1f,
                            enabled = !state.working,
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                                .semantics { contentDescription = "Tamaño de la firma" },
                        )
                        TextButton(onClick = { state.clearSignature() }, enabled = !state.working) { Text("Cambiar") }
                    }
                    state.photo?.let { photo ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .toggleable(state.removePaper, enabled = !state.working, role = Role.Switch) { clean ->
                                    usePhoto({ photo }, clean)
                                }
                                .testTag("quitar_fondo"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Quitar el fondo del papel", fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Switch(checked = state.removePaper, onCheckedChange = null, enabled = !state.working)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                PrimaryButton(
                    text = if (signature == null) "Firmar" else "Firmar página ${state.page + 1}",
                    icon = Tool.SIGN.icon,
                    onClick = { sign() },
                    enabled = signature != null && !state.working,
                    working = state.working,
                    modifier = Modifier.fillMaxWidth().testTag("aplicar"),
                )
            }
        },
    ) { inner ->
        SignPage(state, doc, Modifier.fillMaxSize().padding(inner).padding(16.dp))
    }

    if (drawing) DrawDialog(
        onUse = { bitmap -> drawing = false; state.useDrawing(bitmap) },
        onDismiss = { drawing = false },
    )
}

/** La página, con la firma encima: se arrastra, se lleva con un toque y se agranda con dos dedos. */
@Composable
private fun SignPage(state: SignState, doc: PdfDoc, modifier: Modifier) {
    val image by produceState<Bitmap?>(null, doc.file, state.page) { value = PdfRender.page(doc.file, state.page, 1200) }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val bitmap = image ?: return@BoxWithConstraints
        val ratio = bitmap.height.toFloat() / bitmap.width
        LaunchedEffect(ratio) { state.setPageRatio(ratio) }
        val pageWidth = minOf(maxWidth, maxHeight / ratio)
        val pageHeight = pageWidth * ratio
        Box(
            Modifier
                .size(pageWidth, pageHeight)
                .shadow(3.dp)
                .background(Color.White)
                .testTag("pagina_firma")
                .pointerInput(state) {
                    detectTapGestures {
                        if (state.signature != null && !state.working) state.moveTo(it.x / size.width, it.y / size.height)
                    }
                }
                .pointerInput(state) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (state.signature == null || state.working) return@detectTransformGestures
                        if (zoom != 1f) state.resize(state.width * zoom)
                        state.moveTo(state.x + pan.x / size.width, state.y + pan.y / size.height)
                    }
                },
        ) {
            Image(bitmap.asImageBitmap(), "Página ${state.page + 1}", Modifier.fillMaxSize())
            state.signature?.let { signature ->
                val w = pageWidth * state.width
                val h = w * (signature.height.toFloat() / signature.width)
                Image(
                    signature.asImageBitmap(),
                    "Tu firma",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .offset(pageWidth * state.x - w / 2, pageHeight * state.y - h / 2)
                        .size(w, h)
                        .border(1.dp, Blue, RoundedCornerShape(2.dp))
                        .testTag("firma_puesta"),
                )
            }
        }
    }
}

@Composable
private fun DrawDialog(onUse: (Bitmap) -> Unit, onDismiss: () -> Unit) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Column(Modifier.padding(16.dp)) {
                SheetTitle("Dibuja tu firma")
                Spacer(Modifier.height(12.dp))
                SignaturePad(strokes)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { strokes.clear() }, enabled = strokes.isNotEmpty()) { Text("Borrar") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                    Spacer(Modifier.width(4.dp))
                    TextButton(
                        onClick = { strokesToBitmap(strokes.toList())?.let(onUse) },
                        enabled = strokes.any { it.size > 1 },
                    ) { Text("Usar firma") }
                }
            }
        }
    }
}
