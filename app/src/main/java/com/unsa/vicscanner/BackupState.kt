package com.unsa.vicscanner

import android.app.Application
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.unsa.vicscanner.data.Backup
import com.unsa.vicscanner.data.Images
import com.unsa.vicscanner.data.PdfLibrary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Copia de seguridad en marcha; sigue aunque se cambie de pestaña o se gire el teléfono. */
class BackupState(private val app: Application) : AndroidViewModel(app) {
    /** Lo que se está haciendo ("Guardando 3 de 20…"); null = nada. */
    var progress by mutableStateOf<String?>(null)
        private set

    /** Cómo terminó: título y explicación. */
    var outcome by mutableStateOf<Pair<String, String>?>(null)

    val fileName: String get() = "VicScanner_copia_${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.zip"

    fun save(library: PdfLibrary, target: Uri) = run("No se pudo guardar la copia") {
        val files = library.docs.map { it.file }
        try {
            // "wt" vacía antes el archivo, por si se elige una copia anterior más grande
            val out = app.contentResolver.openOutputStream(target, "wt") ?: throw IllegalStateException("sin destino")
            Backup.write(files, out) { progress = "Guardando $it de ${files.size}…" }
            progress = "Comprobando la copia…"
            val back = app.contentResolver.openInputStream(target) ?: throw IllegalStateException("sin copia")
            Backup.check(back)
        } catch (e: Throwable) {
            // No se deja una copia a medias que parezca buena
            withContext(NonCancellable) { runCatching { DocumentsContract.deleteDocument(app.contentResolver, target) } }
            throw e
        }
        "Copia guardada" to "${countOf(files.size, "documento")}, comprobados uno por uno. " +
            "Guárdala fuera del teléfono, por ejemplo en Drive o en una PC. No tiene contraseña: quien tenga el archivo puede ver tus documentos."
    }

    fun restore(library: PdfLibrary, source: Uri) = run("No se pudo recuperar la copia") {
        val folder = Images.mergeDir(app, "recuperar").apply { deleteRecursively(); mkdirs() }
        try {
            progress = "Leyendo la copia…"
            val input = app.contentResolver.openInputStream(source) ?: throw IllegalStateException("sin copia")
            val files = Backup.extract(input, folder) { progress = "Leyendo el documento $it…" }
            progress = "Guardando los documentos…"
            val added = library.restore(files)
            val same = files.size - added
            val already = if (same == 1) "1 ya estaba en la app y no se repitió." else "$same ya estaban en la app y no se repitieron."
            when {
                added == 0 -> "No faltaba nada" to "Todos los documentos de la copia ya estaban en la app."
                same == 0 -> "Copia recuperada" to "${countOf(added, "documento")} de vuelta en Inicio."
                else -> "Copia recuperada" to "${countOf(added, "documento")} de vuelta en Inicio. $already"
            }
        } finally {
            withContext(NonCancellable) { folder.deleteRecursively() }
        }
    }

    private fun run(problem: String, block: suspend () -> Pair<String, String>) {
        if (progress != null) return
        progress = "Preparando…"
        viewModelScope.launch(Dispatchers.Main) {
            try {
                outcome = withContext(Dispatchers.IO) { block() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                outcome = problem to failure(problem, e).removePrefix(problem).trimStart(':', '.', ' ').replaceFirstChar { it.uppercase() } + "."
            } finally {
                progress = null
            }
        }
    }
}
