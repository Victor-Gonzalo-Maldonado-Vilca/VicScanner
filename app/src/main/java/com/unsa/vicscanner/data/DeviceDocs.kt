package com.unsa.vicscanner.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Tipos de documento que se buscan en el teléfono. `tag` es lo que se lee en el icono. */
enum class DocKind(val label: String, val tag: String, val extensions: Set<String>) {
    PDF("PDF", "PDF", setOf("pdf")),
    WORD("Word", "DOC", setOf("doc", "docx", "odt", "rtf")),
    EXCEL("Excel", "XLS", setOf("xls", "xlsx", "xlsm", "ods", "csv")),
    SLIDES("PowerPoint", "PPT", setOf("ppt", "pptx", "ppsx", "odp")),
    TEXT("Texto", "TXT", setOf("txt", "md"));

    companion object {
        private val byExtension = entries.flatMap { kind -> kind.extensions.map { it to kind } }.toMap()
        fun of(fileName: String): DocKind? = byExtension[fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)]
    }
}

/** Un documento guardado en el teléfono, fuera de VicScanner. `folder` es la carpeta tal como la conoce la gente. */
data class DeviceDoc(val file: File, val kind: DocKind, val folder: String, val modified: Long, val sizeBytes: Long) {
    val name: String get() = file.name
    val size: String get() = formatSize(sizeBytes)
    val date: String get() = SimpleDateFormat("d MMM yyyy", Locale.forLanguageTag("es")).format(Date(modified))
    val mime: String get() = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase(Locale.ROOT)) ?: "*/*"

    /** Nombre sin tildes ni mayúsculas, para buscar. */
    val searchKey: String = searchable(file.name)
}

private val accents = Regex("\\p{Mn}+")

fun searchable(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(accents, "").lowercase(Locale.ROOT)

/** Busca los documentos del almacenamiento del teléfono y de la tarjeta SD. Nunca los modifica. */
object DeviceDocs {
    /** Permisos hasta Android 10; desde Android 11 es un ajuste aparte ("Acceso a todos los archivos"). */
    val oldPermissions = arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)

    fun allowed(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager()
        else oldPermissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    /** La raíz del teléfono primero y, si hay, la de la tarjeta SD. */
    fun roots(context: Context): List<File> =
        context.getExternalFilesDirs(null).filterNotNull().map { File(it.path.substringBefore("/Android/")) }.distinct()

    /** Bloqueante. `keepGoing` permite dejarlo a medias. */
    fun find(context: Context, keepGoing: () -> Boolean): List<DeviceDoc> =
        roots(context).flatMapIndexed { i, root -> findIn(root, sdCard = i > 0, keepGoing) }

    fun findIn(root: File, sdCard: Boolean, keepGoing: () -> Boolean = { true }): List<DeviceDoc> {
        val found = mutableListOf<DeviceDoc>()
        // Carpetas privadas de las apps: Android no deja verlas
        val private = setOf(File(root, "Android/data").toPath(), File(root, "Android/obb").toPath())
        Files.walkFileTree(root.toPath(), object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult = when {
                !keepGoing() -> FileVisitResult.TERMINATE
                dir == root.toPath() -> FileVisitResult.CONTINUE
                // Lo oculto son papeleras, miniaturas y datos internos
                dir in private || dir.fileName.toString().startsWith(".") -> FileVisitResult.SKIP_SUBTREE
                else -> FileVisitResult.CONTINUE
            }

            override fun visitFile(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                val name = path.fileName.toString()
                val kind = DocKind.of(name)
                if (kind != null && attrs.isRegularFile && attrs.size() > 0 && !name.startsWith(".")) {
                    val file = path.toFile()
                    found += DeviceDoc(file, kind, folderName(file, root, sdCard), attrs.lastModifiedTime().toMillis(), attrs.size())
                }
                return FileVisitResult.CONTINUE
            }

            // Una carpeta que no se puede leer no impide ver las demás
            override fun visitFileFailed(path: Path, e: IOException) = FileVisitResult.CONTINUE
            override fun postVisitDirectory(dir: Path, e: IOException?) = FileVisitResult.CONTINUE
        })
        return found
    }

    fun folderName(file: File, root: File, sdCard: Boolean): String {
        if (sdCard) return "Tarjeta SD"
        val path = file.relativeTo(root).path
        return when {
            path.startsWith("Android/media/com.whatsapp.w4b/") -> "WhatsApp Business"
            path.startsWith("Android/media/com.whatsapp/") -> "WhatsApp"
            path.startsWith("Android/media/") -> path.split('/')[2]
            '/' !in path -> "Almacenamiento interno"
            else -> when (val top = path.substringBefore('/')) {
                "Download", "Downloads" -> "Descargas"
                "Documents" -> "Documentos"
                "DCIM" -> "Cámara"
                "Pictures" -> "Imágenes"
                "Music" -> "Música"
                "Movies" -> "Videos"
                else -> top
            }
        }
    }

    /** Cambia el nombre sin tocar la extensión. null si no se pudo; lanza [UserException] si el nombre está ocupado. */
    fun rename(doc: DeviceDoc, newBase: String): File? {
        val base = newBase.trim().trimStart('.').replace(Regex("[\\\\/:*?\"<>|\\n\\r]"), "_").trim()
        if (base.isEmpty()) return null
        val target = File(doc.file.parentFile, "$base.${doc.file.extension}")
        val onlyCase = target.path.equals(doc.file.path, ignoreCase = true)
        if (target.exists() && !onlyCase) throw UserException("ya existe un archivo con ese nombre")
        return target.takeIf { doc.file.renameTo(it) }
    }
}
