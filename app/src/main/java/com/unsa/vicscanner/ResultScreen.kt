package com.unsa.vicscanner

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unsa.vicscanner.data.Downloads
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * Lo que creó una herramienta y aún no se ha guardado: son archivos temporales, todos en una carpeta propia.
 * `preview` es lo que se enseña cuando el resultado no se puede abrir sin contraseña.
 */
class Draft(
    val title: String,
    val detail: String,
    val docs: List<PdfDoc>,
    val preview: PdfDoc = docs.first(),
    /** Qué pasa si se sale sin guardar. */
    val ifDiscarded: String = (if (docs.size == 1) "El PDF nuevo se descartará." else "Los PDF nuevos se descartarán.") +
        " Lo que elegiste sigue aquí, por si quieres cambiar algo y repetir.",
) {
    var working by mutableStateOf(false)

    /** Nombres con los que se guardó en la app; null = todavía no. */
    var saved by mutableStateOf<List<String>?>(null)
    var downloaded by mutableStateOf(false)

    /** Ya está a salvo en algún sitio: se puede salir sin preguntar. */
    val settled: Boolean get() = saved != null || downloaded

    val files: List<File> get() = docs.map { it.file }

    fun discard() {
        docs.first().file.parentFile?.deleteRecursively()
    }
}

/** Resultado de una herramienta: primero se mira y luego se decide si guardarlo, descargarlo o compartirlo. */
@Composable
fun ResultScreen(
    draft: Draft,
    library: PdfLibrary,
    scope: CoroutineScope,
    onOpen: (String) -> Unit,
    onHome: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val download = rememberDownload(scope)
    var viewing by remember(draft) { mutableStateOf<Pair<PdfDoc, Int>?>(null) }
    var confirmExit by remember(draft) { mutableStateOf(false) }
    val single = draft.docs.size == 1
    val saved = draft.saved

    viewing?.let { (doc, page) ->
        PageViewer(doc.file, doc.pages, page, onClose = { viewing = null })
        return
    }

    val back = { if (!draft.working) { if (draft.settled) onClose() else confirmExit = true } }
    BackHandler(onBack = back)

    fun save() {
        draft.working = true
        scope.launch(Dispatchers.Main) {
            try {
                draft.saved = library.keep(draft.files).map { it.name }
            } catch (e: Exception) {
                context.toast(failure("No se pudo guardar", e))
            } finally {
                draft.working = false
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        topBar = {
            ToolTopBar(
                title = draft.title,
                subtitle = if (single) draft.docs[0].name else countOf(draft.docs.size, "archivo"),
                onBack = back,
            )
        },
        bottomBar = {
            BottomPanel {
                Text(
                    when {
                        saved != null && draft.downloaded -> "Guardado en Mis documentos y en Descargas"
                        saved != null -> "Guardado en Mis documentos"
                        draft.downloaded -> "Guardado en la carpeta Descargas del teléfono"
                        else -> "Vista previa: todavía no se ha guardado"
                    },
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    color = if (draft.settled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton(
                        if (draft.downloaded) "Descargado" else "Descargar",
                        if (draft.downloaded) Icons.Outlined.Check else Icons.Outlined.FileDownload,
                        onClick = {
                            draft.working = true
                            download(draft.files) { ok ->
                                draft.working = false
                                if (ok) draft.downloaded = true
                            }
                        },
                        enabled = !draft.working && !draft.downloaded,
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        "Compartir",
                        Icons.Outlined.Share,
                        onClick = { context.sharePdfs(draft.files) },
                        enabled = !draft.working,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                val wide = Modifier.fillMaxWidth()
                when {
                    saved == null -> PrimaryButton(
                        if (single) "Guardar en la app" else "Guardar los ${draft.docs.size} en la app",
                        onClick = { save() },
                        icon = Icons.Outlined.Save,
                        enabled = !draft.working,
                        working = draft.working,
                        modifier = wide.testTag("guardar"),
                    )
                    single -> PrimaryButton("Abrir PDF", { onOpen(saved[0]) }, wide, Icons.Outlined.Visibility, !draft.working)
                    else -> PrimaryButton("Ver en Inicio", onHome, wide, Icons.Outlined.Home, !draft.working)
                }
            }
        },
    ) { inner ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (single) 2 else 1),
            modifier = Modifier.fillMaxSize().padding(inner).testTag("resultado"),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(if (single) 12.dp else 8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(draft.detail, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (single) {
                val doc = draft.preview
                items(doc.pages.coerceAtLeast(0)) { index ->
                    PageCard(doc, index) { viewing = doc to index }
                }
            } else {
                items(draft.docs, key = { it.name }) { doc ->
                    PickRow(doc, order = 0, showOrder = false, enabled = true, onClick = { viewing = doc to 0 }, selectable = false)
                }
            }
        }
    }

    if (confirmExit) DangerDialog(
        title = "¿Salir sin guardar?",
        text = draft.ifDiscarded,
        confirm = "Descartar",
        onConfirm = { confirmExit = false; onClose() },
        onDismiss = { confirmExit = false },
    )
}

@Composable
private fun PageCard(doc: PdfDoc, index: Int, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PdfThumb(
            file = doc.file,
            page = index,
            widthPx = 500,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .testTag("pagina_${index + 1}")
                .clickable(onClickLabel = "Ampliar página", onClick = onClick),
        )
        Text(
            "${index + 1} de ${doc.pages}",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Devuelve una función que copia archivos en Descargas, pidiendo permiso si hace falta, y dice si salió bien. */
@Composable
fun rememberDownload(scope: CoroutineScope): (List<File>, (Boolean) -> Unit) -> Unit {
    val context = LocalContext.current.applicationContext
    var waiting by remember { mutableStateOf<Pair<List<File>, (Boolean) -> Unit>?>(null) }

    fun start(files: List<File>, onEnd: (Boolean) -> Unit) {
        scope.launch(Dispatchers.Main) {
            var ok = false
            try {
                Downloads.save(context, files)
                ok = true
                context.toast(if (files.size == 1) "Guardado en Descargas" else "${files.size} archivos guardados en Descargas")
            } catch (e: Exception) {
                context.toast(failure("No se pudo descargar", e))
            } finally {
                onEnd(ok)
            }
        }
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val (files, onEnd) = waiting ?: return@rememberLauncherForActivityResult
        waiting = null
        if (granted) start(files, onEnd) else {
            context.toast("Sin ese permiso no se puede descargar. Puedes usar Compartir")
            onEnd(false)
        }
    }
    return { files, onEnd ->
        if (Downloads.needsPermission(context)) {
            waiting = files to onEnd
            ask.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            start(files, onEnd)
        }
    }
}
