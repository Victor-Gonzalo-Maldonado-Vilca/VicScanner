package com.unsa.vicscanner.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Fotos tomadas que todavía no son un PDF. Se guardan en el almacenamiento privado de la app,
 * así que siguen ahí al cambiar de pestaña o al cerrar la app. Usar siempre desde el hilo principal.
 */
class CameraPhotos(context: Context) {
    private val dir = dir(context).apply { mkdirs() }
    private var last = 0

    val files = mutableStateListOf<File>()

    /** true mientras se toma una foto o se crea el PDF. */
    var busy by mutableStateOf(false)

    /** Pone la lista de acuerdo con lo que hay guardado. */
    suspend fun sync() {
        if (busy) return
        val saved = withContext(Dispatchers.IO) { dir.listFiles().orEmpty().sortedBy { it.name } }
        if (busy) return
        files.removeAll { !it.exists() }
        saved.filter { it.exists() && it !in files }.forEach { files.add(it) }
        files.sortBy { it.name }
    }

    /** Añade al final una foto ya completa, moviéndola desde la carpeta temporal. */
    fun add(temp: File) {
        val newest = dir.list().orEmpty().mapNotNull { it.removeSurrounding("foto_", ".jpg").toIntOrNull() }.maxOrNull() ?: 0
        last = maxOf(last, newest) + 1
        val file = File(dir, "foto_%06d.jpg".format(java.util.Locale.US, last))
        check(temp.renameTo(file)) { "no se pudo guardar la foto" }
        files.add(file)
    }

    fun remove(photo: File) {
        files.remove(photo)
        photo.delete()
    }

    fun clear() {
        files.forEach { it.delete() }
        files.clear()
    }

    companion object {
        fun dir(context: Context) = File(context.filesDir, "camara")
    }
}
