package com.unsa.vicscanner

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.unsa.vicscanner.data.PdfLibrary
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Android no deja pasar textos enormes entre apps: a partir de aquí se usa un archivo. */
private const val MAX_SHARED_TEXT = 100_000

/** "Reconocer texto": convierte lo escaneado en texto que se puede copiar y buscar. */
@Composable
fun OcrScreen(library: PdfLibrary, incoming: File?, onBack: () -> Unit, onOpen: (String) -> Unit, onHome: () -> Unit) {
    val context = LocalContext.current
    val state = viewModel { OcrState(library) }
    state.result?.let { draft ->
        ResultScreen(draft, library, state.viewModelScope, onOpen, onHome, onClose = state::closeResult)
        return
    }
    state.found?.let { read ->
        TextResult(state, read)
        return
    }
    val doc = state.selectedPdf

    PickScreen(
        title = "Reconocer texto",
        subtitle = "Copia el texto de un escaneo",
        hint = "Elige el PDF que deseas leer",
        state = state,
        library = library,
        onBack = onBack,
        incoming = incoming,
    ) {
        val total = doc?.pages ?: 0
        if (state.reading > 0 && total > 0) {
            Text("Leyendo la página ${state.reading} de $total…", fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { (state.reading - 1f) / total }, modifier = Modifier.fillMaxWidth())
        } else {
            Text(
                "Se lee en tu teléfono, sin Internet. Funciona mejor con letra impresa, hojas derechas y fotos nítidas.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = if (doc == null) Tool.OCR.action else "Reconocer ${countOf(total, "página")}",
            icon = Tool.OCR.icon,
            onClick = { state.read(context) },
            enabled = doc != null && !state.working,
            working = state.working,
            modifier = Modifier.fillMaxWidth().testTag("aplicar"),
        )
    }
}

@Composable
private fun TextResult(state: OcrState, read: ReadText) {
    val context = LocalContext.current
    val scope = state.viewModelScope
    val download = rememberDownload(scope)
    val colors = MaterialTheme.colorScheme
    val back = { if (!state.working) state.found = null }
    BackHandler(onBack = back)

    fun withFile(use: (File) -> Unit) {
        scope.launch(Dispatchers.Main) {
            try {
                use(state.textFile(context, read))
            } catch (e: Exception) {
                context.toast(failure("No se pudo guardar el texto", e))
            }
        }
    }

    Scaffold(
        containerColor = colors.background,
        topBar = { ToolTopBar("Texto reconocido", read.source.name, back) },
        bottomBar = {
            if (!read.isEmpty) BottomPanel {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionTile("Copiar", Icons.Outlined.ContentCopy, { context.copyText(read.full) }, Modifier.weight(1f))
                    ActionTile("Compartir", Icons.Outlined.Share, {
                        if (read.full.length <= MAX_SHARED_TEXT) context.shareText(read.full)
                        else withFile { context.shareFile(it, "text/plain", "Compartir texto") }
                    }, Modifier.weight(1f))
                    ActionTile("Bajar .txt", Icons.Outlined.FileDownload, { withFile { download(listOf(it)) {} } }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                if (read.canAddText) PrimaryButton(
                    "Crear PDF con texto",
                    icon = Icons.Outlined.PictureAsPdf,
                    onClick = { state.createPdf(context) },
                    enabled = !state.working,
                    working = state.working,
                    modifier = Modifier.fillMaxWidth().testTag("crear_pdf_texto"),
                ) else Text(
                    "Este PDF ya tiene texto: puedes buscar en él con cualquier lector.",
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) { inner ->
        LazyColumn(
            Modifier.fillMaxSize().padding(inner).testTag("texto_reconocido"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (read.isEmpty) item {
                EmptyMessage(
                    Icons.Outlined.SearchOff,
                    "No se encontró texto",
                    "Si la hoja está de lado, gírala con Rotar páginas. Si se ve borrosa, vuelve a escanearla con más luz.",
                )
            } else {
                item {
                    Text(
                        "Revisa el texto: puede tener errores. Mantén pulsada una palabra para copiar solo una parte.",
                        fontSize = 13.sp,
                        color = colors.onSurfaceVariant,
                    )
                }
                itemsIndexed(read.pages) { i, page ->
                    Column {
                        if (read.pages.size > 1) SectionTitle("Página ${i + 1}", Modifier.padding(bottom = 6.dp))
                        Surface(
                            shape = CardShape,
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (page.text.isBlank()) Text("Sin texto", Modifier.padding(16.dp), color = colors.onSurfaceVariant)
                            else SelectionContainer { Text(page.text, Modifier.padding(16.dp)) }
                        }
                    }
                }
            }
        }
    }
}

private fun Context.copyText(text: String) {
    if (text.length > MAX_SHARED_TEXT) return toast("Es demasiado texto para copiarlo de una vez. Descárgalo como .txt")
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Texto reconocido", text))
    // Desde Android 13 el sistema ya muestra su propio aviso
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) toast("Texto copiado")
}

private fun Context.shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(send, "Compartir texto"))
}
