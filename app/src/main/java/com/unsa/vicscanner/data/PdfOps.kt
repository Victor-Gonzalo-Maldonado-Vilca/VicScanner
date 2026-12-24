package com.unsa.vicscanner.data

import android.content.Context
import android.graphics.Bitmap
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDPageTree
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.IOException
import kotlin.math.hypot

/**
 * Operaciones sobre PDF. Todas son bloqueantes: llamarlas fuera del hilo principal.
 * La entrada y la salida deben ser archivos distintos (usar [inPlace] para modificar uno).
 */
object PdfOps {

    fun init(context: Context) = PDFBoxResourceLoader.init(context.applicationContext)

    /**
     * "1-3, 5, 7-9" -> rangos con base 0. Vacío = una parte por página.
     * Lanza IllegalArgumentException con un mensaje en español si algo no es válido.
     */
    fun parseRanges(text: String, pageCount: Int): List<IntRange> {
        if (text.isBlank()) return (0 until pageCount).map { it..it }
        return text.split(",").map { raw ->
            val part = raw.trim()
            val m = Regex("^(\\d+)(?:\\s*-\\s*(\\d+))?$").matchEntire(part)
                ?: throw IllegalArgumentException("Formato inválido. Usa ej: 1-2, 4")
            // Un número larguísimo no cabe en Int: cuenta como fuera del documento
            val a = m.groupValues[1].toIntOrNull() ?: Int.MAX_VALUE
            val b = m.groupValues[2].ifEmpty { m.groupValues[1] }.toIntOrNull() ?: Int.MAX_VALUE
            require(a >= 1 && b >= 1) { "Las páginas empiezan en 1" }
            require(maxOf(a, b) <= pageCount) {
                if (pageCount == 1) "El documento solo tiene 1 página" else "El documento solo tiene $pageCount páginas"
            }
            require(a <= b) { "En \"$part\" el primer número debe ser el menor" }
            (a - 1)..(b - 1)
        }
    }

    fun pageCount(file: File): Int = PDDocument.load(file).use { it.numberOfPages }

    fun merge(inputs: List<File>, out: File) {
        require(inputs.size >= 2) { "Elige al menos dos PDF" }
        PDFMergerUtility().apply {
            inputs.forEach { addSource(it) }
            destinationFileName = out.absolutePath
            mergeDocuments(MemoryUsageSetting.setupMainMemoryOnly())
        }
    }

    /** Crea un PDF por cada rango. `outFor(n)` da el archivo de la parte n (desde 1). */
    fun split(input: File, ranges: List<IntRange>, outFor: (Int) -> File): List<File> =
        PDDocument.load(input).use { src ->
            ranges.mapIndexed { i, range ->
                val out = outFor(i + 1)
                PDDocument().use { part ->
                    for (p in range) part.importPage(src.getPage(p))
                    part.save(out)
                }
                out
            }
        }

    /** Gira las páginas indicadas (todas si `pages` es null) en múltiplos de 90°. */
    fun rotate(input: File, out: File, degrees: Int, pages: Set<Int>? = null) {
        require(degrees % 90 == 0) { "El giro debe ser múltiplo de 90" }
        PDDocument.load(input).use { doc ->
            for (i in 0 until doc.numberOfPages) {
                if (pages == null || i in pages) {
                    val page = doc.getPage(i)
                    page.rotation = ((page.rotation + degrees) % 360 + 360) % 360
                }
            }
            doc.save(out)
        }
    }

    fun deletePages(input: File, out: File, pages: Set<Int>) {
        PDDocument.load(input).use { doc ->
            require(pages.size < doc.numberOfPages) { "No se pueden eliminar todas las páginas" }
            pages.sortedDescending().forEach { doc.removePage(it) }
            doc.save(out)
        }
    }

    /** Cambia el orden de las páginas: `order` lleva todas las páginas originales (desde 0), sin repetir. */
    fun reorder(input: File, out: File, order: List<Int>) {
        PDDocument.load(input).use { doc ->
            require(order.sorted() == (0 until doc.numberOfPages).toList()) { "El orden no incluye todas las páginas" }
            val root = doc.documentCatalog.pages.cosObject
            // Se mueven las mismas páginas, no copias: así siguen funcionando los marcadores y los enlaces internos
            val pages = order.map { doc.getPage(it).cosObject }
            // Lo que una página hereda de su grupo (tamaño, giro, fuentes) se anota en ella antes de sacarla
            val inherited = listOf(COSName.RESOURCES, COSName.MEDIA_BOX, COSName.CROP_BOX, COSName.ROTATE)
            pages.forEach { page ->
                inherited.forEach { key ->
                    PDPageTree.getInheritableAttribute(page, key)?.let { page.setItem(key, it) }
                }
            }
            val kids = COSArray()
            pages.forEach { page ->
                page.setItem(COSName.PARENT, root)
                kids.add(page)
            }
            root.setItem(COSName.KIDS, kids)
            root.setInt(COSName.COUNT, pages.size)
            doc.save(out)
        }
    }

    fun protect(input: File, out: File, password: String) {
        require(password.isNotEmpty()) { "Escribe una contraseña" }
        PDDocument.load(input).use { doc ->
            val policy = StandardProtectionPolicy(password, password, AccessPermission())
            policy.encryptionKeyLength = 128
            doc.protect(policy)
            doc.save(out)
        }
    }

    /** true si hace falta contraseña para abrirlo; false si se abre o está dañado. */
    fun needsPassword(file: File): Boolean = try {
        PDDocument.load(file).close()
        false
    } catch (e: InvalidPasswordException) {
        true
    } catch (e: IOException) {
        false
    }

    /** Quita la contraseña. Lanza InvalidPasswordException si no es correcta. */
    fun unlock(input: File, out: File, password: String) {
        PDDocument.load(input, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            doc.save(out)
        }
    }

    /** Un PDF con una imagen por página (A4, vertical u horizontal según la imagen). */
    fun imagesToPdf(count: Int, out: File, quality: Float = 0.85f, load: (Int) -> Bitmap) {
        require(count > 0) { "No hay imágenes" }
        PDDocument().use { doc ->
            for (i in 0 until count) {
                val bmp = load(i)
                val landscape = bmp.width > bmp.height
                val a4 = PDRectangle.A4
                val box = if (landscape) PDRectangle(a4.height, a4.width) else a4
                val page = PDPage(box)
                doc.addPage(page)
                val image = JPEGFactory.createFromImage(doc, bmp, quality)
                val margin = 18f
                val k = minOf((box.width - 2 * margin) / bmp.width, (box.height - 2 * margin) / bmp.height)
                val w = bmp.width * k
                val h = bmp.height * k
                PDPageContentStream(doc, page).use {
                    it.drawImage(image, (box.width - w) / 2, (box.height - h) / 2, w, h)
                }
                bmp.recycle()
            }
            doc.save(out)
        }
    }

    /**
     * Comprime convirtiendo cada página en una imagen JPEG.
     * Reduce mucho los PDF escaneados; el texto deja de ser seleccionable.
     */
    fun compress(input: File, out: File, scale: Float, quality: Float) {
        val sizes = PdfRender.pageSizes(input)
        PDDocument().use { doc ->
            sizes.forEachIndexed { i, (wPt, hPt) ->
                val bmp = PdfRender.renderPage(input, i, (wPt * scale).toInt())
                val page = PDPage(PDRectangle(wPt.toFloat(), hPt.toFloat()))
                doc.addPage(page)
                val image = JPEGFactory.createFromImage(doc, bmp, quality)
                PDPageContentStream(doc, page).use { it.drawImage(image, 0f, 0f, wPt.toFloat(), hPt.toFloat()) }
                bmp.recycle()
            }
            doc.save(out)
        }
    }

    /**
     * Reduce las imágenes grandes de un PDF ya guardado; el texto y los dibujos no se tocan.
     * Si no se gana nada, el archivo queda como estaba.
     */
    fun optimizeImages(file: File, maxDim: Int = 2000, quality: Float = 0.6f) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        try {
            PDDocument.load(file).use { doc ->
                val done = HashMap<COSBase, PDImageXObject?>()
                for (page in doc.pages) page.resources?.let { shrinkImages(doc, it, maxDim, quality, done, 0) }
                if (done.values.all { it == null }) return
                doc.save(tmp)
            }
            if (tmp.length() < file.length() && !(file.delete() && tmp.renameTo(file))) {
                throw IllegalStateException("No se pudo guardar el archivo")
            }
        } finally {
            tmp.delete()
        }
    }

    /** `done` recuerda lo ya visto (null = se deja igual), porque varias páginas pueden usar la misma imagen. */
    private fun shrinkImages(
        doc: PDDocument, res: PDResources, maxDim: Int, quality: Float, done: MutableMap<COSBase, PDImageXObject?>, depth: Int,
    ) {
        for (name in res.xObjectNames.toList()) {
            val item = try { res.getXObject(name) } catch (e: IOException) { continue }
            if (item is PDFormXObject && depth < 5) {
                item.resources?.let { shrinkImages(doc, it, maxDim, quality, done, depth + 1) }
            } else if (item is PDImageXObject) {
                val key = item.cosObject
                if (key !in done) done[key] = smaller(doc, item, maxDim, quality)
                done[key]?.let { res.put(name, it) }
            }
        }
    }

    private fun smaller(doc: PDDocument, image: PDImageXObject, maxDim: Int, quality: Float): PDImageXObject? {
        val dict = image.cosObject
        val size = dict.getLong(COSName.LENGTH)
        // Las de máscara simple, un solo bit o colores poco comunes se dejan como están
        val special = listOf(COSName.MASK, COSName.DECODE).any { dict.containsKey(it) }
        val alpha = dict.getCOSStream(COSName.SMASK)
        if (alpha != null && alpha.containsKey(COSName.MATTE)) return null
        if (size < 40_000 || special || image.isStencil || image.bitsPerComponent != 8) return null
        return try {
            if (image.colorSpace.name !in setOf("DeviceRGB", "DeviceGray", "ICCBased", "CalRGB", "CalGray") ||
                image.colorSpace.numberOfComponents !in setOf(1, 3)
            ) return null
            val original = image.opaqueImage ?: return null
            val k = maxDim.toFloat() / maxOf(original.width, original.height)
            val bmp = if (k >= 1f) original
            else Bitmap.createScaledBitmap(original, (original.width * k).toInt().coerceAtLeast(1), (original.height * k).toInt().coerceAtLeast(1), true)
            val out = JPEGFactory.createFromImage(doc, bmp, quality)
            if (bmp !== original) bmp.recycle()
            original.recycle()
            alpha?.let { out.cosObject.setItem(COSName.SMASK, it) } // la transparencia se conserva
            out.takeIf { it.cosObject.getLong(COSName.LENGTH) < size * 9 / 10 }
        } catch (e: IOException) {
            null // formato que Android no sabe leer: se queda igual
        }
    }

    /**
     * Estampa la imagen de la firma en una página. (x, y) es su centro y `width` su ancho, en proporción
     * a la página tal como se ve (0..1, desde arriba a la izquierda).
     */
    fun sign(input: File, out: File, signature: Bitmap, pageIndex: Int, x: Float, y: Float, width: Float) {
        PDDocument.load(input).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Esa página no existe" }
            val image = LosslessFactory.createFromImage(doc, signature)
            drawOnPage(doc, doc.getPage(pageIndex)) { cs, pageW, pageH ->
                val w = pageW * width
                val h = w * signature.height / signature.width
                cs.drawImage(image, pageW * x - w / 2, pageH * (1 - y) - h / 2, w, h)
            }
            doc.save(out)
        }
    }

    /**
     * Pone el texto leído encima de las páginas escaneadas, invisible y cada palabra en su sitio:
     * se ve igual, pero se puede buscar y seleccionar.
     */
    fun addText(input: File, out: File, pages: List<ReadPage>) {
        PDDocument.load(input).use { doc ->
            require(pages.size == doc.numberOfPages) { "El texto no corresponde a este documento" }
            val font = PDType1Font.HELVETICA
            pages.forEachIndexed { i, read ->
                if (read.words.isNotEmpty()) drawOnPage(doc, doc.getPage(i)) { cs, width, height ->
                    cs.beginText()
                    cs.setRenderingMode(RenderingMode.NEITHER)
                    for (word in read.words) {
                        val text = sanitize(word.text, font)
                        val x = word.bottomLeft.x * width
                        val y = (1 - word.bottomLeft.y) * height
                        // La línea de base y la altura siguen la inclinación de la palabra en la foto
                        val alongX = word.bottomRight.x * width - x
                        val alongY = (1 - word.bottomRight.y) * height - y
                        val upX = word.topLeft.x * width - x
                        val upY = (1 - word.topLeft.y) * height - y
                        val size = hypot(upX, upY)
                        val natural = font.getStringWidth(text) / 1000f
                        if (text.isEmpty() || size < 1f || natural <= 0f) continue
                        cs.setFont(font, 1f)
                        // El 20 % de abajo es para las letras que bajan de la línea (g, p, q)
                        cs.setTextMatrix(Matrix(alongX / natural, alongY / natural, upX, upY, x + upX * 0.2f, y + upY * 0.2f))
                        cs.showText("$text ")
                    }
                    cs.endText()
                }
            }
            doc.save(out)
        }
    }

    /** Dibuja sobre la página como se ve: aunque esté girada, el origen es abajo a la izquierda y lo dibujado sale derecho. */
    private fun drawOnPage(doc: PDDocument, page: PDPage, draw: (cs: PDPageContentStream, width: Float, height: Float) -> Unit) {
        val box = page.cropBox
        val rotation = (page.rotation % 360 + 360) % 360
        val matrix = when (rotation) {
            90 -> Matrix(0f, 1f, -1f, 0f, box.upperRightX, box.lowerLeftY)
            180 -> Matrix(-1f, 0f, 0f, -1f, box.upperRightX, box.upperRightY)
            270 -> Matrix(0f, -1f, 1f, 0f, box.lowerLeftX, box.upperRightY)
            else -> Matrix(1f, 0f, 0f, 1f, box.lowerLeftX, box.lowerLeftY)
        }
        val sideways = rotation == 90 || rotation == 270
        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            cs.transform(matrix)
            if (sideways) draw(cs, box.height, box.width) else draw(cs, box.width, box.height)
        }
    }

    /** Escribe una nota de texto (en rojo) arriba o abajo de una página. */
    fun annotate(input: File, out: File, pageIndex: Int, text: String, top: Boolean) {
        require(text.isNotBlank()) { "Escribe la nota" }
        PDDocument.load(input).use { doc ->
            require(pageIndex in 0 until doc.numberOfPages) { "Esa página no existe" }
            val font = PDType1Font.HELVETICA_BOLD
            val size = 12f
            val margin = 36f
            val leading = size * 1.3f
            drawOnPage(doc, doc.getPage(pageIndex)) { cs, width, height ->
                val lines = wrap(sanitize(text, font), font, size, width - 2 * margin)
                val startY = if (top) height - margin - size else margin + leading * (lines.size - 1)
                cs.beginText()
                cs.setFont(font, size)
                @Suppress("DEPRECATION")
                cs.setNonStrokingColor(200, 30, 30)
                cs.newLineAtOffset(margin, startY)
                lines.forEachIndexed { i, line ->
                    if (i > 0) cs.newLineAtOffset(0f, -leading)
                    cs.showText(line)
                }
                cs.endText()
            }
            doc.save(out)
        }
    }

    /** Aplica una operación sobre el mismo archivo (escribe en un temporal y lo reemplaza). */
    fun inPlace(file: File, op: (input: File, out: File) -> Unit) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        try {
            op(file, tmp)
            if (!file.delete() || !tmp.renameTo(file)) throw IllegalStateException("No se pudo guardar el archivo")
        } finally {
            tmp.delete()
        }
    }

    // La fuente estándar solo tiene caracteres latinos: lo demás se cambia por "?".
    private fun sanitize(text: String, font: PDType1Font): String =
        text.replace(Regex("\\s+"), " ").trim().map { ch ->
            try {
                font.encode(ch.toString())
                ch
            } catch (e: Exception) {
                '?'
            }
        }.joinToString("")

    private fun wrap(text: String, font: PDType1Font, size: Float, maxWidth: Float): List<String> {
        val lines = mutableListOf<String>()
        var current = ""
        for (word in text.split(" ")) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (font.getStringWidth(candidate) / 1000f * size <= maxWidth || current.isEmpty()) {
                current = candidate
            } else {
                lines += current
                current = word
            }
        }
        if (current.isNotEmpty()) lines += current
        return lines.take(6)
    }
}
