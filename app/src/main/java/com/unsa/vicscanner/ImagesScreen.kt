package com.unsa.vicscanner

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.unsa.vicscanner.data.Images
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import com.unsa.vicscanner.data.ScanQuality
import com.unsa.vicscanner.data.formatSize
import java.io.File
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Fotos elegidas para "Imágenes a PDF", en orden. Son copias temporales. */
class ImagesState(library: PdfLibrary) : PickState(library) {
    override val verb = "crear el PDF"

    /** Rutas de las copias, en el orden de las páginas. */
    val photos = mutableStateListOf<String>()
    private val names = HashMap<String, String>()
    var outName by mutableStateOf("")

    /** Se fija al entrar para que el nombre sugerido no cambie mientras se mira. */
    val suggested = PdfLibrary.timestampName("Imagenes")

    fun add(file: File, name: String) {
        names[file.path] = name
        photos.add(file.path)
    }

    fun name(path: String) = names[path] ?: "Foto"

    fun removePhoto(path: String) {
        photos.remove(path)
        File(path).delete()
    }

    override fun blocked(doc: PdfDoc): String? = null

    override fun reset() {
        super.reset()
        photos.forEach { File(it).delete() }
        photos.clear()
        outName = ""
    }

    override fun onCleared() {
        super.onCleared()
        if (!working) photos.forEach { File(it).delete() }
    }
}

/** "Imágenes a PDF": cada foto es una página; se pueden ordenar y quitar antes de crearlo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImagesScreen(library: PdfLibrary, quality: ScanQuality, onBack: () -> Unit, onOpen: (String) -> Unit, onHome: () -> Unit) {
    val context = LocalContext.current
    val state = viewModel { ImagesState(library) }
    LaunchedEffect(library) { state.library = library }
    val photos = state.photos
    val working = state.working
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) state.work(context) {
            var bad = 0
            for (uri in uris) {
                val file = Images.copyToCache(context, listOf(uri)).firstOrNull()
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                if (file != null) BitmapFactory.decodeFile(file.path, bounds)
                if (file == null || bounds.outWidth <= 0) {
                    file?.delete()
                    bad++
                } else {
                    state.add(file, PdfLibrary.displayName(context, uri) ?: "Foto")
                }
            }
            if (bad > 0) context.toast(if (bad == 1) "Una imagen no se pudo leer" else "$bad imágenes no se pudieron leer")
        }
    }

    fun create() {
        val list = photos.map { File(it) }
        val name = state.outName.ifBlank { state.suggested }
        state.work(context) {
            val out = state.library.create(name) {
                PdfOps.imagesToPdf(list.size, it, quality.jpeg) { i -> Images.decode(list[i], quality.maxDim) }
            }
            state.result = Done(out.name, "${pageCount(list.size)} · ${formatSize(out.length())}")
        }
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = { ToolTopBar("Imágenes a PDF", "Convierte fotos de tu galería en un PDF", onBack) },
        bottomBar = {
            BottomPanel {
                if (photos.size >= 2 && !WindowInsets.isImeVisible) {
                    OrderStrip(photos, enabled = !working, label = state::name) { path ->
                        Photo(File(path), 120, null, ContentScale.Crop, Modifier.clip(RoundedCornerShape(4.dp)))
                    }
                    Spacer(Modifier.height(10.dp))
                }
                NameField(state.outName, state.suggested, enabled = !working) { state.outName = it }
                Spacer(Modifier.height(12.dp))
                PrimaryButton(
                    text = when (photos.size) {
                        0 -> "Crear PDF"
                        1 -> "Crear PDF con 1 foto"
                        else -> "Crear PDF con ${photos.size} fotos"
                    },
                    icon = Tool.IMAGES.icon,
                    onClick = { create() },
                    enabled = photos.isNotEmpty() && !working,
                    working = working,
                    modifier = Modifier.fillMaxWidth().testTag("aplicar"),
                )
            }
        },
    ) { inner ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Fotos (${photos.size})", fontWeight = FontWeight.SemiBold)
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    if (photos.isEmpty()) "Cada foto será una página, en el orden en que las agregues"
                    else "Cada foto es una página · cambia el orden en la tira de abajo",
                    fontSize = 13.sp,
                    color = muted,
                )
            }
            itemsIndexed(photos, key = { _, path -> path }) { index, path ->
                val shape = RoundedCornerShape(12.dp)
                Box(
                    Modifier
                        .animateItem()
                        .aspectRatio(0.75f)
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
                ) {
                    Photo(File(path), 400, "Página ${index + 1}: ${state.name(path)}", ContentScale.Crop)
                    Text(
                        "${index + 1}",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                    IconButton(
                        onClick = { state.removePhoto(path) },
                        enabled = !working,
                        modifier = Modifier.align(Alignment.TopEnd),
                    ) {
                        Box(Modifier.size(26.dp).background(Color(0x99000000), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Close, "Quitar foto ${index + 1}", Modifier.size(16.dp), tint = Color.White)
                        }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                DashedButton(
                    if (photos.isEmpty()) "Elegir de la galería" else "Agregar más fotos",
                    Icons.Outlined.AddPhotoAlternate,
                    enabled = !working,
                    onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    state.result?.let { done ->
        ResultSheet(
            title = "PDF creado",
            done = done,
            library = library,
            onOpen = { state.result = null; onOpen(it) },
            onHome = { state.result = null; onHome() },
            onDismiss = { state.result = null; state.reset() },
        )
    }
}

private fun pageCount(n: Int) = if (n == 1) "1 página" else "$n páginas"
