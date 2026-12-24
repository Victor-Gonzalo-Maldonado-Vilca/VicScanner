package com.unsa.vicscanner

import android.app.Application
import android.media.MediaScannerConnection
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.unsa.vicscanner.data.DeviceDoc
import com.unsa.vicscanner.data.DeviceDocs
import com.unsa.vicscanner.data.DocKind
import com.unsa.vicscanner.data.searchable
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class FileSort(val label: String, val order: Comparator<DeviceDoc>) {
    RECENT("Más recientes", compareByDescending<DeviceDoc> { it.modified }.thenBy { it.searchKey }),
    NAME("Nombre", compareBy<DeviceDoc> { it.searchKey }.thenByDescending { it.modified }),
    SIZE("Más pesados", compareByDescending<DeviceDoc> { it.sizeBytes }.thenBy { it.searchKey }),
}

/** Pestaña "Archivos": documentos del teléfono y lo elegido para filtrarlos. Dura mientras la app está abierta. */
class FilesState(private val app: Application) : AndroidViewModel(app) {
    var allowed by mutableStateOf(DeviceDocs.allowed(app))
        private set
    var docs by mutableStateOf<List<DeviceDoc>>(emptyList())
        private set

    /** false hasta terminar la primera búsqueda. */
    var loaded by mutableStateOf(false)
        private set
    private var search: Job? = null

    var query by mutableStateOf("")
    var kind by mutableStateOf<DocKind?>(null)
    var folder by mutableStateOf<String?>(null)
    var sort by mutableStateOf(FileSort.RECENT)

    /** Se pidió ver la lista entera, no solo lo que cabe en la pantalla. */
    var expanded by mutableStateOf(false)

    val filtering get() = query.isNotBlank() || kind != null || folder != null

    /** Carpetas con documentos y cuántos hay en cada una, primero las que tienen más. */
    val folders by derivedStateOf {
        docs.groupingBy { it.folder }.eachCount().toList().sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
    }

    val shown by derivedStateOf {
        val words = searchable(query).split(' ').filter { it.isNotEmpty() }
        docs.filter { doc ->
            (kind == null || doc.kind == kind) && (folder == null || doc.folder == folder) && words.all { it in doc.searchKey }
        }.sortedWith(sort.order)
    }

    fun clearFilters() {
        query = ""
        kind = null
        folder = null
    }

    /** Mira otra vez el permiso y los archivos: pudieron cambiar mientras se usaba otra app. */
    fun refresh() {
        allowed = DeviceDocs.allowed(app)
        search?.cancel()
        if (!allowed) {
            docs = emptyList()
            loaded = false
            return
        }
        search = viewModelScope.launch(Dispatchers.Main) {
            val found = withContext(Dispatchers.IO) { DeviceDocs.find(app) { isActive } }
            show(found)
            loaded = true
        }
    }

    private fun show(list: List<DeviceDoc>) {
        docs = list
        if (folder != null && list.none { it.folder == folder }) folder = null
    }

    fun rename(doc: DeviceDoc, newBase: String) {
        viewModelScope.launch(Dispatchers.Main) {
            try {
                val file = withContext(Dispatchers.IO) { DeviceDocs.rename(doc, newBase) }
                if (file != null) changed(doc, file) else app.toast("No se pudo cambiar el nombre")
            } catch (e: Exception) {
                app.toast(failure("No se pudo cambiar el nombre", e))
            }
        }
    }

    fun delete(doc: DeviceDoc) {
        viewModelScope.launch(Dispatchers.Main) {
            val gone = withContext(Dispatchers.IO) { doc.file.delete() || !doc.file.exists() }
            if (gone) changed(doc, null) else app.toast("No se pudo eliminar el archivo")
        }
    }

    /** Actualiza la lista sin esperar a otra búsqueda y avisa a las demás apps del cambio. */
    private fun changed(old: DeviceDoc, new: File?) {
        show(docs.mapNotNull { if (it.file != old.file) it else new?.let { file -> old.copy(file = file) } })
        MediaScannerConnection.scanFile(app, listOfNotNull(old.file.path, new?.path).toTypedArray(), null, null)
        refresh()
    }
}
