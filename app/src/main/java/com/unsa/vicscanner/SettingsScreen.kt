package com.unsa.vicscanner

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.Prefs
import com.unsa.vicscanner.data.ScanQuality
import com.unsa.vicscanner.data.ThemeMode
import com.unsa.vicscanner.data.formatSize
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(padding: PaddingValues, prefs: Prefs, library: PdfLibrary) {
    val backup = viewModel<BackupState>()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) backup.save(library, uri)
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) backup.restore(library, uri)
    }
    var showChangelog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appFile = remember { AppShare.source(context) }
    var sharing by remember { mutableStateOf(false) }
    var shareProblem by remember { mutableStateOf<String?>(null) }
    fun shareApp() {
        val apk = appFile ?: return
        sharing = true
        scope.launch {
            try {
                val copy = withContext(Dispatchers.IO) { AppShare.prepare(context, apk) }
                context.shareFile(copy, AppShare.MIME, "Compartir VicScanner")
            } catch (e: IOException) {
                shareProblem = failure("No se pudo preparar la app", e) + "."
            } finally {
                sharing = false
            }
        }
    }
    val docs = library.docs
    Column(
        Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScreenTitle("Ajustes", "Aspecto, calidad y datos de la app")

        Section("Tema") {
            ThemeMode.entries.forEach { mode ->
                Option(mode.label, mode.detail, prefs.theme == mode) { prefs.updateTheme(mode) }
            }
        }
        Section("Calidad de las fotos en el PDF") {
            ScanQuality.entries.forEach { q ->
                Option(q.label, q.detail, prefs.quality == q) { prefs.updateQuality(q) }
            }
        }
        Section("Almacenamiento") {
            Info(
                Icons.Outlined.Folder,
                "${countOf(docs.size, "documento")} · ${formatSize(docs.sumOf { it.sizeBytes })}",
                "Se guardan solo en este teléfono. Si desinstalas la app se borran: haz antes una copia de seguridad.",
            )
            Info(
                Icons.Outlined.Backup,
                "Guardar copia de seguridad",
                if (docs.isEmpty()) "Todavía no tienes documentos" else "Todos tus documentos en un solo archivo",
                onClick = { save.launch(backup.fileName) }.takeIf { docs.isNotEmpty() && backup.progress == null },
            )
            Info(
                Icons.Outlined.Restore,
                "Recuperar copia",
                "Trae de vuelta los documentos. Los que ya tienes no se tocan",
                // Algunos gestores de archivos no reconocen el tipo de los .zip
                onClick = { restore.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
                    .takeIf { backup.progress == null },
            )
        }
        Section("Acerca de") {
            Info(Icons.Outlined.Info, "VicScanner ${BuildConfig.VERSION_NAME}", "Gratis y sin anuncios")
            Info(Icons.Outlined.AutoAwesome, "Novedades", "Lo que cambia en cada versión", onClick = { showChangelog = true })
            if (appFile != null) Info(
                Icons.Outlined.Share,
                "Compartir VicScanner",
                if (sharing) "Preparando la app…" else "Envía la app a otra persona (${formatSize(appFile.length())}). Tus documentos no se incluyen",
                onClick = ::shareApp.takeIf { !sharing },
            )
        }
    }
    backup.progress?.let { text ->
        AlertDialog(
            onDismissRequest = {}, // cerrar la app a medias dejaría la copia incompleta
            containerColor = MaterialTheme.colorScheme.surface,
            title = { SheetTitle("Copia de seguridad") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                    Text(text, Modifier.padding(start = 16.dp))
                }
            },
            confirmButton = {},
        )
    }
    backup.outcome?.let { (title, text) ->
        AppDialog(title, confirm = "Entendido", dismiss = null, onConfirm = { backup.outcome = null }, onDismiss = { backup.outcome = null }) {
            Text(text)
        }
    }
    shareProblem?.let { text ->
        AppDialog("Compartir VicScanner", confirm = "Entendido", dismiss = null, onConfirm = { shareProblem = null }, onDismiss = { shareProblem = null }) {
            Text(text)
        }
    }
    if (showChangelog) ChangelogSheet(onDismiss = { showChangelog = false })
}

/** Apartado de Ajustes: título y una tarjeta con sus filas. */
@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column {
        SectionTitle(title, Modifier.padding(bottom = 8.dp))
        Surface(
            shape = CardShape,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(vertical = 4.dp), content = content)
        }
    }
}

@Composable
private fun Option(label: String, detail: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 16.dp)) {
            Text(label)
            if (detail != null) Text(detail, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Fila con icono y explicación; con flecha si se puede pulsar. */
@Composable
private fun Info(icon: ImageVector, title: String, detail: String, onClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = colors.primary)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(title)
            Text(detail, fontSize = 13.sp, color = colors.onSurfaceVariant)
        }
        if (onClick != null) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
    }
}
