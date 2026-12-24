package com.unsa.vicscanner

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.unsa.vicscanner.data.CameraPhotos
import com.unsa.vicscanner.data.Images
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import com.unsa.vicscanner.data.ScanQuality
import com.unsa.vicscanner.ui.theme.Sky
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Cámara: cada foto es una página; "Crear PDF" las junta en un documento. */
@Composable
fun CameraScreen(
    padding: PaddingValues,
    library: PdfLibrary,
    photos: CameraPhotos,
    appScope: CoroutineScope,
    quality: ScanQuality,
    onCreated: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) askPermission.launch(Manifest.permission.CAMERA) }

    val captures = photos.files
    LaunchedEffect(Unit) { photos.sync() }
    var flash by remember { mutableStateOf(false) }
    var reviewing by remember { mutableStateOf<Int?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val busy = photos.busy
    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build() }
    LaunchedEffect(flash) {
        imageCapture.flashMode = if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
    }

    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        appScope.launch(Dispatchers.Main) {
            try {
                Images.copyToCache(context, uris).forEach { photos.add(it) }
            } catch (e: Exception) {
                context.toast(failure("No se pudieron importar las fotos", e))
            }
        }
    }

    fun takePhoto() {
        val file = Images.newCaptureFile(context)
        photos.busy = true
        imageCapture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    photos.busy = false
                    try {
                        photos.add(file)
                    } catch (e: Exception) {
                        context.toast(failure("No se pudo guardar la foto", e))
                    }
                }

                override fun onError(e: ImageCaptureException) {
                    photos.busy = false
                    context.toast(failure("No se pudo tomar la foto", e))
                }
            },
        )
    }

    fun createPdf() {
        // En el ámbito de la app: si se cambia de pestaña mientras tanto, el PDF se termina igual
        appScope.launch(Dispatchers.Main) {
            photos.busy = true
            try {
                val list = captures.filter { it.exists() }
                val out = library.newFile(PdfLibrary.timestampName("Escaneo"))
                withContext(Dispatchers.IO) {
                    PdfOps.imagesToPdf(list.size, out, quality.jpeg) { i -> Images.decode(list[i], quality.maxDim) }
                }
                list.forEach { photos.remove(it) }
                library.refresh()
                context.toast("PDF creado con ${countOf(list.size, "página")}")
                onCreated(out.name)
            } catch (e: Exception) {
                context.toast(failure("No se pudo crear el PDF", e))
            } finally {
                photos.busy = false
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF1B242D)).padding(padding)) {
        if (!granted) {
            Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "VicScanner necesita permiso para usar la cámara y fotografiar tus documentos.",
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Permitir cámara", onClick = { askPermission.launch(Manifest.permission.CAMERA) })
                TextButton(onClick = {
                    pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Usar fotos de la galería", color = Color.White) }
            }
        } else {
            val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
            DisposableEffect(lifecycleOwner) {
                val future = ProcessCameraProvider.getInstance(context)
                future.addListener({
                    try {
                        val provider = future.get()
                        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                    } catch (e: Exception) {
                        context.toast(failure("No se pudo abrir la cámara", e))
                    }
                }, ContextCompat.getMainExecutor(context))
                onDispose { runCatching { future.get().unbindAll() } }
            }
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        }

        Text(
            if (captures.isEmpty()) "Apunta al documento y toma la foto" else countOf(captures.size, "página capturada", "páginas capturadas"),
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp)
                .background(Color(0x99000000), CircleShape)
                .padding(horizontal = 14.dp, vertical = 6.dp),
        )

        val roundButton = Modifier.size(54.dp).background(Color(0x99000000), CircleShape)
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 20.dp)) {
            if (captures.isNotEmpty()) {
                PhotoStrip(captures, enabled = !busy, onOpen = { reviewing = it })
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Button(
                        enabled = !busy,
                        onClick = { if (captures.size > 1) confirmDiscard = true else photos.clear() },
                        shape = ButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0x99000000),
                            contentColor = Color.White,
                            disabledContainerColor = Color(0x66000000),
                            disabledContentColor = Color.LightGray,
                        ),
                        modifier = Modifier.height(54.dp),
                    ) { Text("Descartar", fontWeight = FontWeight.SemiBold) }
                    Spacer(Modifier.size(12.dp))
                    PrimaryButton(
                        "Crear PDF (${captures.size})",
                        onClick = { createPdf() },
                        icon = Icons.Outlined.PictureAsPdf,
                        enabled = !busy,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(modifier = roundButton, onClick = {
                    pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) {
                    Icon(Icons.Outlined.PhotoLibrary, "Galería", tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Box(
                    Modifier
                        .size(76.dp)
                        .border(4.dp, Color.White, CircleShape)
                        .padding(6.dp)
                        .background(if (granted && !busy) Sky else Color.Gray, CircleShape)
                        .testTag("obturador")
                        .semantics { contentDescription = "Tomar foto" }
                        .clickable(enabled = granted && !busy) { takePhoto() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (busy) CircularProgressIndicator(Modifier.size(28.dp), color = Color.White, strokeWidth = 3.dp)
                }
                IconButton(modifier = roundButton, enabled = granted, onClick = { flash = !flash }) {
                    Icon(
                        if (flash) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
                        if (flash) "Flash activado" else "Flash apagado",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }

        reviewing?.let { start ->
            PhotoReview(
                photos = captures,
                start = start,
                onRemove = { photo ->
                    photos.remove(photo)
                    if (captures.isEmpty()) reviewing = null
                },
                onClose = { reviewing = null },
            )
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("¿Descartar las ${captures.size} fotos?") },
            text = { Text("Para quitar solo una, tócala en la fila de miniaturas.") },
            confirmButton = {
                TextButton(onClick = { confirmDiscard = false; photos.clear() }) { Text("Descartar todas") }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Cancelar") } },
        )
    }
}
