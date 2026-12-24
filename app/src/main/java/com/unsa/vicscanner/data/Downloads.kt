package com.unsa.vicscanner.data

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Copias en la carpeta Descargas del teléfono. */
object Downloads {
    /** Hasta Android 9 hace falta permiso; desde Android 10, no. */
    fun needsPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED

    /** Descarga todos o ninguno: si uno falla, quita los que ya había copiado. */
    suspend fun save(context: Context, files: List<File>) = withContext(Dispatchers.IO) {
        val undo = mutableListOf<() -> Unit>()
        try {
            for (file in files) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) toMediaStore(context, file, undo) else toFolder(context, file, undo)
            }
        } catch (e: Throwable) {
            undo.forEach { runCatching(it) }
            throw e
        }
    }

    private fun mime(file: File) = if (file.extension == "txt") "text/plain" else "application/pdf"

    /** Si ya hay una descarga con ese nombre, Android le añade un número. */
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun toMediaStore(context: Context, file: File, undo: MutableList<() -> Unit>) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime(file))
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri: Uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IOException("sin destino")
        undo += { resolver.delete(uri, null, null) }
        (resolver.openOutputStream(uri) ?: throw IOException("sin destino")).use { out ->
            file.inputStream().use { it.copyTo(out) }
        }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
    }

    @Suppress("DEPRECATION") // la forma nueva no existe en estas versiones de Android
    private fun toFolder(context: Context, file: File, undo: MutableList<() -> Unit>) {
        val folder = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() }
        var out = File(folder, file.name)
        var n = 1
        while (out.exists()) out = File(folder, "${file.nameWithoutExtension} (${n++}).${file.extension}")
        undo += { out.delete() }
        file.copyTo(out)
        MediaScannerConnection.scanFile(context, arrayOf(out.path), arrayOf(mime(file)), null)
    }
}
