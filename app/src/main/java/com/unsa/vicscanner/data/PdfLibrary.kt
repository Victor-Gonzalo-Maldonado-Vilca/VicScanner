package com.unsa.vicscanner.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Un PDF guardado en la app. `pages` es -1 si está protegido con contraseña. */
data class PdfDoc(
    val file: File,
    val modified: Long,
    val sizeBytes: Long,
    val pages: Int,
) {
    val name: String get() = file.name
    val baseName: String get() = file.name.removeSuffix(".pdf")
    val locked: Boolean get() = pages < 0
    val date: String get() = SimpleDateFormat("d MMM yyyy", Locale.forLanguageTag("es")).format(Date(modified))
    val size: String
        get() = formatSize(sizeBytes)
}

fun formatSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

/** Biblioteca de PDFs: se guardan en el almacenamiento privado de la app (files/docs). */
class PdfLibrary(private val context: Context) {
    val dir: File = File(context.filesDir, "docs").apply { mkdirs() }

    var docs by mutableStateOf<List<PdfDoc>>(emptyList())
        private set

    /** false hasta leer la carpeta por primera vez: así no se confunde "cargando" con "vacío". */
    var loaded by mutableStateOf(false)
        private set

    suspend fun refresh() = withContext(Dispatchers.IO) {
        docs = dir.listFiles { f -> f.isFile && f.name.endsWith(".pdf", ignoreCase = true) }
            .orEmpty()
            .sortedWith(compareByDescending<File> { it.lastModified() }.thenBy { it.name })
            .map { PdfDoc(it, it.lastModified(), it.length(), PdfRender.pageCount(it)) }
        loaded = true
    }

    /** Devuelve un archivo que no existe todavía, con nombre limpio y terminado en .pdf. */
    fun newFile(name: String, folder: File = dir): File {
        val base = cleanName(name).ifBlank { "Documento" }
        var f = File(folder, "$base.pdf")
        var n = 2
        // Tampoco se repite un nombre de la biblioteca, aunque el archivo vaya a otra carpeta
        while (f.exists() || File(dir, f.name).exists()) f = File(folder, "$base ($n).pdf").also { n++ }
        return f
    }

    /** false si ya existe otro archivo con ese nombre. */
    suspend fun rename(doc: PdfDoc, newName: String): Boolean = withContext(Dispatchers.IO) {
        val base = cleanName(newName)
        if (base.isBlank()) return@withContext false
        val target = File(dir, "$base.pdf")
        if (target.exists()) return@withContext false
        val ok = doc.file.renameTo(target)
        refresh()
        ok
    }

    suspend fun delete(doc: PdfDoc) = withContext(Dispatchers.IO) {
        doc.file.delete()
        refresh()
    }

    /** Copia un PDF elegido en el dispositivo a la biblioteca, o a otra carpeta. */
    suspend fun importUri(uri: Uri, nameOverride: String? = null, folder: File = dir): File = withContext(Dispatchers.IO) {
        val name = nameOverride ?: displayName(uri) ?: "Importado"
        val out = newFile(name, folder)
        try {
            context.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "No se pudo abrir el archivo" }
                out.outputStream().use { input.copyTo(it) }
            }
            val header = ByteArray(5)
            out.inputStream().use { it.read(header) }
            if (!String(header, Charsets.US_ASCII).startsWith("%PDF")) throw UserException("el archivo no es un PDF")
        } catch (e: Exception) {
            out.delete()
            throw e
        }
        out
    }

    /** Como importUri, pero si ya hay un PDF idéntico usa ese. Devuelve el archivo y si es nuevo. */
    suspend fun importOrReuse(uri: Uri): Pair<File, Boolean> = withContext(Dispatchers.IO) {
        val out = importUri(uri)
        val same = dir.listFiles().orEmpty().firstOrNull {
            it != out && it.length() == out.length() && sameContent(it, out)
        }
        if (same != null) {
            out.delete()
            same to false
        } else {
            out to true
        }
    }

    /** Guarda en la biblioteca una copia de un PDF temporal; si ya hay uno idéntico, devuelve ese. */
    suspend fun adopt(file: File): File = withContext(Dispatchers.IO) {
        val same = dir.listFiles().orEmpty().firstOrNull { it.length() == file.length() && sameContent(it, file) }
        val out = same ?: newFile(file.name).also { file.copyTo(it) }
        refresh()
        out
    }

    /** Crea un PDF nuevo con ese nombre; si algo falla, no deja un archivo a medias. */
    suspend fun create(name: String, write: (File) -> Unit): File = withContext(Dispatchers.IO) {
        val out = newFile(name)
        try {
            write(out)
        } catch (e: Throwable) {
            out.delete()
            throw e
        }
        refresh()
        out
    }

    private fun sameContent(a: File, b: File): Boolean =
        a.inputStream().buffered().use { x ->
            b.inputStream().buffered().use { y ->
                var byte: Int
                do {
                    byte = x.read()
                    if (byte != y.read()) return false
                } while (byte != -1)
                true
            }
        }

    /** Guarda una copia fuera de la app (destino elegido por el usuario). */
    suspend fun exportTo(doc: PdfDoc, uri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri).use { out ->
            requireNotNull(out) { "No se pudo escribir en el destino" }
            doc.file.inputStream().use { it.copyTo(out) }
        }
    }

    private fun displayName(uri: Uri): String? = displayName(context, uri)

    companion object {
        fun displayName(context: Context, uri: Uri): String? =
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }

        /** Copias temporales sin contraseña de los PDF protegidos; solo existen mientras se ven. */
        fun unlockedDir(context: Context): File = File(context.cacheDir, "abiertos").apply { mkdirs() }

        /** Borra las copias que quedaron si la app se cerró de golpe (y las que dejaba la versión anterior). */
        fun clearUnlocked(context: Context) {
            unlockedDir(context).deleteRecursively()
            context.cacheDir.listFiles { f -> f.isFile && f.name.startsWith("abierto_") }?.forEach { it.delete() }
        }

        /** "Base" + "_sufijo". Si es muy largo se recorta la base, no el final, que es lo que distingue el archivo. */
        fun withSuffix(base: String, suffix: String): String =
            cleanName(base).ifBlank { "Documento" }.take(MAX_NAME - suffix.length - 5) + suffix

        /** Largo máximo de un nombre, sin contar ".pdf". */
        const val MAX_NAME = 80

        fun cleanName(name: String): String =
            name.trim().removeSuffix(".pdf").removeSuffix(".PDF")
                .replace(Regex("[\\\\/:*?\"<>|\\n\\r]"), "_").trim().take(MAX_NAME)

        fun timestampName(prefix: String): String =
            prefix + "_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    }
}
