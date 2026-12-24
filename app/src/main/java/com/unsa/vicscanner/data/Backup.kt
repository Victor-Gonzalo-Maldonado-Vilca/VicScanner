package com.unsa.vicscanner.data

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.attribute.FileTime
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Copia de seguridad: un .zip normal con los PDF en "documentos/", que también se puede abrir en una PC.
 * Todo es bloqueante.
 */
object Backup {
    private const val MARK = "vicscanner.txt"
    private const val FOLDER = "documentos/"

    fun write(files: List<File>, out: OutputStream, onFile: (Int) -> Unit) {
        ZipOutputStream(out.buffered()).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED) // los PDF ya van comprimidos: más nivel solo tarda más
            zip.putNextEntry(ZipEntry(MARK))
            zip.write("Copia de seguridad de VicScanner\nDocumentos: ${files.size}\n".toByteArray())
            zip.closeEntry()
            files.forEachIndexed { i, file ->
                onFile(i + 1)
                zip.putNextEntry(ZipEntry(FOLDER + file.name).apply { lastModifiedTime = FileTime.fromMillis(file.lastModified()) })
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Lee la copia entera: el formato comprueba que cada archivo esté intacto. Lanza [UserException] si falta algo. */
    fun check(input: InputStream) {
        read(input) { _, _ -> }
    }

    /** Deja los PDF de la copia en `folder`, con su fecha. */
    fun extract(input: InputStream, folder: File, onFile: (Int) -> Unit): List<File> {
        val files = mutableListOf<File>()
        read(input) { entry, data ->
            onFile(files.size + 1)
            // Solo cuenta el nombre: una ruta dentro del zip no puede escribir fuera de la carpeta
            val base = PdfLibrary.cleanName(entry.name.substringAfterLast('/')).ifBlank { "Documento" }
            val own = File(folder, files.size.toString()).apply { mkdirs() }
            val file = File(own, "$base.pdf")
            file.outputStream().use { data.copyTo(it) }
            entry.lastModifiedTime?.let { file.setLastModified(it.toMillis()) }
            files += file
        }
        return files
    }

    private fun read(input: InputStream, onDoc: (ZipEntry, InputStream) -> Unit) {
        var expected = -1
        var found = 0
        try {
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    when {
                        entry.name == MARK -> expected = Regex("Documentos: (\\d+)").find(zip.readBytes().decodeToString())
                            ?.groupValues?.get(1)?.toIntOrNull() ?: -1
                        // La marca va primero: sin ella no hace falta leer un zip ajeno entero
                        expected < 0 -> break
                        entry.name.startsWith(FOLDER) && !entry.isDirectory -> {
                            onDoc(entry, zip)
                            found++
                        }
                    }
                    zip.closeEntry()
                }
            }
        } catch (e: ZipException) {
            throw UserException("la copia está dañada")
        } catch (e: java.io.EOFException) {
            throw UserException("la copia está incompleta")
        }
        if (expected < 0) throw UserException("el archivo no es una copia de VicScanner")
        if (found < expected) throw UserException("la copia está incompleta")
    }
}
