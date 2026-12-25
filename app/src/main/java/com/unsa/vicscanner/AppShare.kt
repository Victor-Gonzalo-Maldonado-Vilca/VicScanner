package com.unsa.vicscanner

import android.content.Context
import java.io.File
import java.io.IOException

/** Comparte la propia app: el mismo APK con el que se instaló. */
object AppShare {
    const val MIME = "application/vnd.android.package-archive"

    /** El APK instalado; null si la tienda la instaló en partes, porque una sola no serviría en otro teléfono. */
    fun source(context: Context): File? = context.applicationInfo.run {
        if (splitSourceDirs.isNullOrEmpty()) File(sourceDir) else null
    }

    /** Copia el APK con un nombre claro ("base.apk" no dice qué es) y borra el de versiones anteriores. */
    fun prepare(context: Context, apk: File): File {
        val folder = File(context.cacheDir, "app").apply { mkdirs() }
        val copy = File(folder, "VicScanner-${BuildConfig.VERSION_NAME}.apk")
        val partial = File(folder, "copia.tmp")
        try {
            apk.copyTo(partial, overwrite = true)
            // Se cambia de golpe: si otra app aún lee la copia de antes, no recibe un archivo a medias
            if (!partial.renameTo(copy)) throw IOException("sin copia")
        } finally {
            partial.delete()
        }
        folder.listFiles()?.filter { it != copy }?.forEach { it.delete() }
        return copy
    }
}
