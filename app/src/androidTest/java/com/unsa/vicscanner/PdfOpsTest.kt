package com.unsa.vicscanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Looper
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.unsa.vicscanner.data.Backup
import com.unsa.vicscanner.data.DeviceDocs
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import com.unsa.vicscanner.data.PdfRender
import com.unsa.vicscanner.data.ReadPage
import com.unsa.vicscanner.data.ReadWord
import com.unsa.vicscanner.data.SignatureImage
import com.unsa.vicscanner.data.TextReader
import com.unsa.vicscanner.data.UserException
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Pruebas de cada operación de PDF, ejecutadas en el dispositivo. */
@RunWith(AndroidJUnit4::class)
class PdfOpsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var dir: File

    @Before
    fun setUp() {
        PdfOps.init(context)
        dir = File(context.cacheDir, "pruebas").apply { deleteRecursively(); mkdirs() }
    }

    private fun f(name: String) = File(dir, name)
    private fun text(file: File): String = PDDocument.load(file).use { PDFTextStripper().getText(it) }
    /** Números de página en el orden en que aparecen (en hojas giradas el texto sale con las letras separadas). */
    private fun order(file: File): List<Int> =
        Regex("DOCpagina(\\d)").findAll(text(file).replace(Regex("\\s"), "")).map { it.groupValues[1].toInt() }.toList()
    private fun rotations(file: File): List<Int> =
        PDDocument.load(file).use { d -> (0 until d.numberOfPages).map { d.getPage(it).rotation } }

    @Test
    fun rangos_validos() {
        assertEquals(listOf(0..2, 4..4, 6..8), PdfOps.parseRanges("1-3, 5, 7-9", 9))
        assertEquals(listOf(0..0, 1..1, 2..2), PdfOps.parseRanges("  ", 3))
    }

    @Test
    fun rangos_invalidos() {
        assertThrows(IllegalArgumentException::class.java) { PdfOps.parseRanges("1-9", 5) }
        assertThrows(IllegalArgumentException::class.java) { PdfOps.parseRanges("0-2", 5) }
        assertThrows(IllegalArgumentException::class.java) { PdfOps.parseRanges("3-1", 5) }
        assertThrows(IllegalArgumentException::class.java) { PdfOps.parseRanges("abc", 5) }
        assertThrows(IllegalArgumentException::class.java) { PdfOps.parseRanges("1,,2", 5) }
        val huge = assertThrows(IllegalArgumentException::class.java) { PdfOps.parseRanges("99999999999", 5) }
        assertEquals("El documento solo tiene 5 páginas", huge.message)
    }

    @Test
    fun unir_conserva_paginas_y_orden() {
        val a = TestPdfs.make(f("a.pdf"), 3, "ALFA")
        val b = TestPdfs.make(f("b.pdf"), 2, "BETA")
        val out = f("unido.pdf")
        PdfOps.merge(listOf(b, a), out)
        assertEquals(5, PdfOps.pageCount(out))
        assertEquals(5, PdfRender.pageCount(out))
        val t = text(out)
        assertTrue(t.contains("BETA pagina 2") && t.contains("ALFA pagina 3"))
        assertTrue("BETA debe ir antes que ALFA", t.indexOf("BETA pagina 1") < t.indexOf("ALFA pagina 1"))
    }

    @Test
    fun dividir_por_rangos() {
        val a = TestPdfs.make(f("a.pdf"), 6, "DOC")
        val parts = PdfOps.split(a, PdfOps.parseRanges("1-2, 3-5, 6", 6)) { n -> f("parte$n.pdf") }
        assertEquals(listOf(2, 3, 1), parts.map { PdfOps.pageCount(it) })
        assertTrue(text(parts[1]).contains("DOC pagina 3"))
        assertTrue(text(parts[1]).contains("DOC pagina 5"))
        assertFalse(text(parts[1]).contains("DOC pagina 6"))
        assertTrue(text(parts[2]).contains("DOC pagina 6"))
    }

    @Test
    fun nombres_al_dividir() {
        val parts = listOf(0..1, 2..2, 2..2)
        assertEquals(
            listOf("Tema_parte_1-2 (2).pdf", "Tema_parte_3.pdf", "Tema_parte_3 (2).pdf"),
            splitNames("Tema", parts, byPage = false, taken = setOf("Tema_parte_1-2.pdf")),
        )
        assertEquals(listOf("A_B_pag_1.pdf"), splitNames("A/B.pdf", listOf(0..0), byPage = true, taken = emptySet()))
        // Con un nombre muy largo no se pierde lo que distingue cada parte
        val long = splitNames("x".repeat(200), parts, byPage = false, taken = emptySet())
        assertTrue(long[0].endsWith("_parte_1-2.pdf") && long[1].endsWith("_parte_3.pdf"))
        assertEquals("se guarda con el mismo nombre", long, long.map { PdfLibrary.cleanName(it) + ".pdf" })
    }

    @Test
    fun dividir_cada_pagina() {
        val a = TestPdfs.make(f("a.pdf"), 4, "DOC")
        val parts = PdfOps.split(a, PdfOps.parseRanges("", 4)) { n -> f("p$n.pdf") }
        assertEquals(4, parts.size)
        assertTrue(parts.all { PdfOps.pageCount(it) == 1 })
    }

    @Test
    fun rotar_todas_y_solo_algunas() {
        val a = TestPdfs.make(f("a.pdf"), 3, "DOC")
        val all = f("rot.pdf")
        PdfOps.rotate(a, all, 90)
        assertEquals(listOf(90, 90, 90), rotations(all))
        val some = f("rot2.pdf")
        PdfOps.rotate(all, some, 270, setOf(1))
        assertEquals(listOf(90, 0, 90), rotations(some))
        // El visor del sistema debe ver la página girada (más ancha que alta)
        val (w, h) = PdfRender.pageSizes(all)[0]
        assertTrue("la página rotada debe ser apaisada", w > h)
    }

    @Test
    fun eliminar_paginas() {
        val a = TestPdfs.make(f("a.pdf"), 4, "DOC")
        val out = f("menos.pdf")
        PdfOps.deletePages(a, out, setOf(0, 2))
        assertEquals(2, PdfOps.pageCount(out))
        val t = text(out)
        assertTrue(t.contains("DOC pagina 2") && t.contains("DOC pagina 4"))
        assertFalse(t.contains("DOC pagina 1") || t.contains("DOC pagina 3"))
        assertThrows(IllegalArgumentException::class.java) { PdfOps.deletePages(a, f("x.pdf"), setOf(0, 1, 2, 3)) }
    }

    @Test
    fun reordenar_paginas() {
        val a = TestPdfs.make(f("a.pdf"), 4, "DOC")
        // El tamaño y el giro se heredan del grupo de páginas, y un marcador apunta a la página 3
        PDDocument.load(a).use { doc ->
            val root = doc.documentCatalog.pages.cosObject
            val group = COSDictionary()
            group.setItem(COSName.TYPE, COSName.PAGES)
            group.setItem(COSName.PARENT, root)
            group.setInt(COSName.ROTATE, 90)
            group.setItem(COSName.MEDIA_BOX, PDRectangle(700f, 900f))
            group.setInt(COSName.COUNT, 2)
            val pages = (0 until 4).map { doc.getPage(it).cosObject }
            pages.take(2).forEach {
                it.removeItem(COSName.MEDIA_BOX)
                it.removeItem(COSName.ROTATE)
                it.setItem(COSName.PARENT, group)
            }
            group.setItem(COSName.KIDS, COSArray().apply { add(pages[0]); add(pages[1]) })
            root.setItem(COSName.KIDS, COSArray().apply { add(group); add(pages[2]); add(pages[3]) })
            val mark = PDOutlineItem().apply { title = "Marca"; setDestination(doc.getPage(2)) }
            doc.documentCatalog.documentOutline = PDDocumentOutline().apply { addLast(mark) }
            doc.save(f("grupos.pdf"))
        }
        assertEquals("el PDF de partida conserva sus páginas", listOf(1, 2, 3, 4), order(f("grupos.pdf")))
        val out = f("orden.pdf")
        PdfOps.reorder(f("grupos.pdf"), out, listOf(2, 0, 3, 1))
        assertEquals(listOf(3, 1, 4, 2), order(out))
        assertEquals(listOf(0, 90, 0, 90), rotations(out))
        PDDocument.load(out).use { doc ->
            assertEquals(4, doc.numberOfPages)
            assertEquals(700f, doc.getPage(1).mediaBox.width)
            val target = doc.documentCatalog.documentOutline.firstChild.findDestinationPage(doc)
            assertEquals("el marcador sigue a su página", 0, doc.pages.indexOf(target))
        }
        assertEquals("el visor del sistema debe abrirlo", 4, PdfRender.pageCount(out))
        assertEquals("la página heredada conserva tamaño y giro", 900 to 700, PdfRender.pageSizes(out)[1])
        assertThrows(IllegalArgumentException::class.java) { PdfOps.reorder(a, f("x.pdf"), listOf(0, 1, 2)) }
        assertThrows(IllegalArgumentException::class.java) { PdfOps.reorder(a, f("x.pdf"), listOf(0, 1, 2, 2)) }
    }

    @Test
    fun optimizar_reduce_imagenes_y_conserva_texto_y_orientacion() {
        val photos = f("fotos.pdf")
        PdfOps.imagesToPdf(2, photos, 0.97f) { i -> if (i == 0) TestPdfs.photo(2400, 1700, i) else TestPdfs.photo(1200, 1700, i) }
        val out = f("junto.pdf")
        PdfOps.merge(listOf(photos, TestPdfs.make(f("a.pdf"), 1, "TEXTO")), out)
        val before = out.length()
        PdfOps.optimizeImages(out)
        assertTrue("$before -> ${out.length()}", out.length() < before * 3 / 4)
        assertTrue(text(out).contains("TEXTO pagina 1"))
        val sizes = PdfRender.pageSizes(out)
        assertTrue("cada página conserva su orientación", sizes[0].first > sizes[0].second && sizes[1].first < sizes[1].second)

        val plain = TestPdfs.make(f("b.pdf"), 2, "SOLO")
        val bytes = plain.readBytes()
        PdfOps.optimizeImages(plain)
        assertTrue("sin imágenes no cambia nada", bytes.contentEquals(plain.readBytes()))
    }

    @Test
    fun proteger_y_abrir_con_contrasena() {
        val a = TestPdfs.make(f("a.pdf"), 2, "SECRETO")
        val locked = f("protegido.pdf")
        PdfOps.protect(a, locked, "clave123")
        assertEquals("el sistema no debe poder abrirlo sin clave", -1, PdfRender.pageCount(locked))
        assertThrows(InvalidPasswordException::class.java) { PDDocument.load(locked).close() }
        assertThrows(InvalidPasswordException::class.java) { PdfOps.unlock(locked, f("mal.pdf"), "otra") }
        val open = f("abierto.pdf")
        PdfOps.unlock(locked, open, "clave123")
        assertEquals(2, PdfRender.pageCount(open))
        assertTrue(text(open).contains("SECRETO pagina 2"))
    }

    @Test
    fun imagenes_a_pdf() {
        val out = f("fotos.pdf")
        val sizes = listOf(800 to 1200, 1200 to 800, 600 to 600)
        PdfOps.imagesToPdf(sizes.size, out, 0.8f) { i -> TestPdfs.photo(sizes[i].first, sizes[i].second, i) }
        assertEquals(3, PdfOps.pageCount(out))
        val pages = PdfRender.pageSizes(out)
        assertTrue("vertical", pages[0].first < pages[0].second)
        assertTrue("horizontal", pages[1].first > pages[1].second)
        assertNotNull(PdfRender.renderPage(out, 0, 300))
    }

    @Test
    fun comprimir_reduce_pdf_de_fotos() {
        val big = f("grande.pdf")
        PdfOps.imagesToPdf(3, big, 0.98f) { i -> TestPdfs.photo(1800, 2500, i) }
        val small = f("chico.pdf")
        PdfOps.compress(big, small, 1.1f, 0.4f)
        assertEquals(3, PdfOps.pageCount(small))
        assertTrue("debe pesar menos: ${big.length()} -> ${small.length()}", small.length() < big.length() / 2)
        assertEquals(PdfRender.pageSizes(big), PdfRender.pageSizes(small))
    }

    /** Una firma mitad roja (izquierda) y mitad azul: así se ve también si sale girada. */
    @Test
    fun firmar_en_cualquier_lugar_y_derecha_aunque_la_pagina_este_girada() {
        val firma = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
            Canvas(this).drawRect(100f, 0f, 200f, 100f, Paint().apply { color = Color.BLUE })
        }
        for (degrees in listOf(0, 90, 180, 270)) {
            val a = f("a$degrees.pdf")
            PdfOps.rotate(TestPdfs.make(f("base.pdf"), 2, "CONTRATO"), a, degrees)
            val out = f("firmado$degrees.pdf")
            PdfOps.sign(a, out, firma, 1, x = 0.6f, y = 0.7f, width = 0.4f)
            assertEquals(2, PdfOps.pageCount(out))
            val bmp = PdfRender.renderPage(out, 1, 600)
            val halfH = 0.4f * 600 / 2 / 2
            fun at(dx: Float, dy: Float) = bmp.getPixel((600 * 0.6f + dx).toInt(), (bmp.height * 0.7f + dy).toInt())
            for (dy in listOf(-halfH + 5, halfH - 5)) {
                assertEquals("$degrees izquierda", Color.RED, at(-115f, dy))
                assertEquals("$degrees derecha", Color.BLUE, at(115f, dy))
            }
            for ((dx, dy) in listOf(-126f to 0f, 126f to 0f, 0f to halfH + 6, 0f to -halfH - 6)) {
                assertFalse("$degrees no se sale", at(dx, dy) in setOf(Color.RED, Color.BLUE))
            }
            val other = PdfRender.renderPage(out, 0, 600)
            assertFalse("la otra página sigue igual", other.getPixel(300, (other.height * 0.7f).toInt()) in setOf(Color.RED, Color.BLUE))
        }
        assertThrows(IllegalArgumentException::class.java) { PdfOps.sign(f("a0.pdf"), f("x.pdf"), firma, 5, 0.5f, 0.5f, 0.3f) }
    }

    @Test
    fun foto_de_una_firma_pierde_el_papel() {
        val cut = SignatureImage.removePaper(TestPdfs.paperSignature())!!
        // Se recorta a la firma (de 300,350 a 900,500, más el margen)
        assertTrue("${cut.width}x${cut.height}", cut.width in 600..660 && cut.height in 150..200)
        assertEquals("papel claro, transparente", 0, Color.alpha(cut.getPixel(5, 5)))
        assertEquals("papel en sombra, transparente", 0, Color.alpha(cut.getPixel(cut.width - 6, 5)))
        val ink = (0 until cut.height).count { Color.alpha(cut.getPixel(cut.width / 4, it)) > 200 }
        assertTrue("la tinta queda: $ink", ink in 8..20)
        val blank = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        assertEquals("sin tinta no hay firma", null, SignatureImage.removePaper(blank))
    }

    @Test
    fun anotar_sale_derecho_en_paginas_giradas() {
        val a = f("girada.pdf")
        PdfOps.rotate(TestPdfs.make(f("base.pdf"), 1, "DOC"), a, 90)
        val out = f("nota.pdf")
        PdfOps.annotate(a, out, 0, "Nota de prueba bastante larga", top = true)
        val bmp = PdfRender.renderPage(out, 0, 842)
        val red = mutableListOf<Pair<Int, Int>>()
        for (x in 0 until bmp.width) for (y in 0 until bmp.height) {
            val p = bmp.getPixel(x, y)
            if (Color.red(p) > 150 && Color.green(p) < 90 && Color.blue(p) < 90) red += x to y
        }
        assertTrue("hay nota", red.size > 50)
        val w = red.maxOf { it.first } - red.minOf { it.first }
        val h = red.maxOf { it.second } - red.minOf { it.second }
        assertTrue("horizontal y arriba: $w x $h", w > h * 4 && red.maxOf { it.second } < 80)
    }

    @Test
    fun anotar_escribe_texto_con_tildes() {
        val a = TestPdfs.make(f("a.pdf"), 2, "INFORME")
        val out = f("nota.pdf")
        PdfOps.annotate(a, out, 0, "Revisión pendiente: año 2026 ✔", top = true)
        val t = text(out)
        assertTrue(t, t.contains("Revisión pendiente: año 2026"))
        assertTrue(t.contains("INFORME pagina 1"))
        assertEquals(2, PdfOps.pageCount(out))
    }

    @Test
    fun modificar_en_el_mismo_archivo() {
        val a = TestPdfs.make(f("a.pdf"), 3, "DOC")
        PdfOps.inPlace(a) { i, o -> PdfOps.deletePages(i, o, setOf(1)) }
        assertEquals(2, PdfOps.pageCount(a))
        assertFalse(File(dir, "a.pdf.tmp").exists())
    }

    /** Si la lista cambia desde otro hilo mientras se dibuja, la app se cierra. */
    @Test
    fun biblioteca_avisa_a_la_interfaz_en_su_hilo(): Unit = runBlocking {
        val lib = PdfLibrary(context)
        val threads = mutableListOf<Boolean>()
        val observer = Snapshot.registerGlobalWriteObserver {
            synchronized(threads) { threads += Looper.myLooper() == Looper.getMainLooper() }
        }
        try {
            lib.refresh()
        } finally {
            observer.dispose()
        }
        assertTrue("la lista se actualizó", lib.loaded && threads.isNotEmpty())
        assertTrue("siempre en el hilo de la interfaz", threads.all { it })
    }

    @Test
    fun biblioteca_listar_renombrar_eliminar(): Unit = runBlocking {
        val lib = PdfLibrary(context)
        lib.dir.listFiles()?.forEach { it.delete() }
        TestPdfs.make(lib.newFile("Uno"), 1, "UNO")
        TestPdfs.make(lib.newFile("Dos"), 2, "DOS")
        lib.refresh()
        assertEquals(setOf("Uno.pdf", "Dos.pdf"), lib.docs.map { it.name }.toSet())
        assertEquals(2, lib.docs.first { it.name == "Dos.pdf" }.pages)
        // No se pisa un archivo existente
        assertEquals("Uno (2).pdf", lib.newFile("Uno").name)
        assertFalse("no debe renombrar a un nombre que ya existe", lib.rename(lib.docs.first { it.name == "Uno.pdf" }, "Dos"))
        assertTrue(lib.rename(lib.docs.first { it.name == "Uno.pdf" }, "Mi: informe/final"))
        assertTrue(lib.docs.any { it.name == "Mi_ informe_final.pdf" })
        lib.delete(lib.docs.first { it.name == "Dos.pdf" })
        assertEquals(listOf("Mi_ informe_final.pdf"), lib.docs.map { it.name })
        lib.dir.listFiles()?.forEach { it.delete() }
        Unit
    }

    @Test
    fun documentos_del_telefono_se_encuentran_y_se_renombran() {
        val root = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "telefono").apply { deleteRecursively() }
        fun put(path: String) = File(root, path).apply { parentFile!!.mkdirs(); writeText("x") }
        put("suelto.PDF")
        val doc = put("Download/Tarea.docx")
        put("Download/Otra.docx")
        put("Android/media/com.whatsapp/WhatsApp/Media/Notas.xlsx")
        put("Download/foto.jpg")
        put("Download/.trashed-1-viejo.pdf")
        put(".papelera/oculto.pdf")
        put("Android/data/otra.app/privado.pdf")
        try {
            val found = DeviceDocs.findIn(root, sdCard = false)
            assertEquals(
                mapOf("suelto.PDF" to "Almacenamiento interno", "Tarea.docx" to "Descargas", "Otra.docx" to "Descargas", "Notas.xlsx" to "WhatsApp"),
                found.associate { it.name to it.folder },
            )
            val item = found.first { it.file == doc }
            val taken = runCatching { DeviceDocs.rename(item, "Otra") }
            assertTrue("no pisa otro archivo", taken.isFailure && doc.exists())
            assertEquals("Final_1.docx", DeviceDocs.rename(item, " Final/1 ")!!.name)
        } finally {
            root.deleteRecursively()
        }
    }

    private fun words(file: File) = PDDocument.load(file).use { PDFTextStripper().getText(it) }

    @Test
    fun reconocer_texto_de_un_escaneo_y_crear_un_pdf_que_se_puede_buscar() {
        val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "ocr").apply { deleteRecursively(); mkdirs() }
        try {
            val scan = File(folder, "escaneo.pdf")
            PdfOps.imagesToPdf(2, scan) { i ->
                if (i == 0) TestPdfs.scannedPage("Contrato de alquiler", "La renta mensual es 850 soles") else TestPdfs.scannedPage()
            }
            val turned = File(folder, "girado.pdf")
            // Escaneada de lado y enderezada con Rotar: lo que cuenta es cómo se ve
            PdfOps.imagesToPdf(1, turned) {
                val page = TestPdfs.scannedPage("Contrato de alquiler")
                android.graphics.Bitmap.createBitmap(page, 0, 0, page.width, page.height, android.graphics.Matrix().apply { postRotate(-90f) }, true)
            }
            val straight = File(folder, "derecho.pdf").also { PdfOps.rotate(turned, it, 90) }

            assertEquals("un escaneo no trae texto", "", words(scan).trim())
            val seen = mutableListOf<Int>()
            val pages = TextReader.read(scan) { seen += it }
            assertEquals(listOf(1, 2), seen)
            assertTrue(pages[0].text, pages[0].text.contains("renta mensual es 850"))
            assertEquals("", pages[1].text)

            val out = File(folder, "con texto.pdf").also { PdfOps.addText(scan, it, pages) }
            assertTrue(words(out), words(out).contains("La renta mensual es 850 soles"))
            assertTrue("se ve igual", PdfRender.renderPage(scan, 0, 600).sameAs(PdfRender.renderPage(out, 0, 600)))

            val outTurned = File(folder, "girado con texto.pdf").also { PdfOps.addText(straight, it, TextReader.read(straight) {}) }
            assertTrue(words(outTurned), words(outTurned).contains("Contrato de alquiler"))
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun el_texto_invisible_queda_encima_de_cada_palabra() {
        val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "ocr2").apply { deleteRecursively(); mkdirs() }
        try {
            val blank = TestPdfs.make(File(folder, "base.pdf"), 1, "X")
            fun p(x: Float, y: Float) = android.graphics.PointF(x, y)
            val page = ReadPage("Prueba", listOf(ReadWord("Prueba", p(0.5f, 0.6f), p(0.7f, 0.6f), p(0.5f, 0.57f))))
            val out = File(folder, "out.pdf").also { PdfOps.addText(blank, it, listOf(page)) }
            val letters = mutableListOf<com.tom_roush.pdfbox.text.TextPosition>()
            PDDocument.load(out).use { doc ->
                object : PDFTextStripper() {
                    override fun writeString(text: String, positions: MutableList<com.tom_roush.pdfbox.text.TextPosition>) {
                        if (text.contains("Prueba")) letters += positions
                    }
                }.getText(doc)
            }
            assertEquals(595 * 0.5f, letters.first().xDirAdj, 3f)
            assertEquals(595 * 0.7f, letters[5].let { it.xDirAdj + it.widthDirAdj }, 3f)
            assertEquals(842 * 0.594f, letters.first().yDirAdj, 3f)
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun copia_de_seguridad_se_guarda_y_se_recupera_sin_repetir(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.cacheDir, "copia").apply { deleteRecursively(); mkdirs() }
        val library = PdfLibrary(context)
        library.dir.listFiles()!!.forEach { it.delete() }
        try {
            val a = TestPdfs.make(File(library.dir, "Informe año 2026.pdf"), 2, "INFORME").apply { setLastModified(1_700_000_000_000) }
            val b = TestPdfs.make(File(library.dir, "Notas.pdf"), 1, "NOTAS")
            val original = a.readBytes()
            val zip = File(folder, "copia.zip")
            Backup.write(listOf(a, b), zip.outputStream()) {}
            Backup.check(zip.inputStream())

            // Se pierde uno, y otro con el mismo nombre tiene ahora otro contenido
            a.delete()
            TestPdfs.make(b, 3, "OTRAS NOTAS")
            suspend fun recover() = library.restore(Backup.extract(zip.inputStream(), File(folder, "x").apply { deleteRecursively() }) {})
            assertEquals(2, recover())
            assertTrue(original.contentEquals(a.readBytes()))
            assertEquals("conserva la fecha", 1_700_000_000_000, a.lastModified())
            assertEquals("no pisa el que ya estaba", 3, PdfOps.pageCount(b))
            assertEquals(1, PdfOps.pageCount(File(library.dir, "Notas (2).pdf")))
            assertEquals("la segunda vez no repite nada", 0, recover())
            assertEquals(3, library.docs.size)
        } finally {
            folder.deleteRecursively()
            library.dir.listFiles()!!.forEach { it.delete() }
        }
    }

    @Test
    fun copia_de_seguridad_rechaza_archivos_ajenos_cortados_y_rutas_peligrosas() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.cacheDir, "copia2").apply { deleteRecursively(); mkdirs() }
        fun problem(file: File) = runCatching { Backup.check(file.inputStream()) }.exceptionOrNull().let { it as? UserException }?.message
        fun zip(name: String, vararg entries: Pair<String, String>) = File(folder, name).also { file ->
            java.util.zip.ZipOutputStream(file.outputStream()).use { z ->
                entries.forEach { (path, text) -> z.putNextEntry(java.util.zip.ZipEntry(path)); z.write(text.toByteArray()); z.closeEntry() }
            }
        }
        try {
            assertEquals("el archivo no es una copia de VicScanner", problem(File(folder, "texto.zip").apply { writeText("hola") }))
            assertEquals("el archivo no es una copia de VicScanner", problem(zip("ajeno.zip", "foto.txt" to "x")))
            assertEquals("la copia está incompleta", problem(zip("falta.zip", "vicscanner.txt" to "Documentos: 2", "documentos/a.pdf" to "x")))

            val whole = File(folder, "entera.zip")
            Backup.write(List(3) { TestPdfs.make(File(folder, "nota..$it.pdf"), 5, "D$it") }, whole.outputStream()) {}
            assertEquals("un nombre con puntos seguidos es normal", null, problem(whole))
            val cut = File(folder, "cortada.zip").apply { writeBytes(whole.readBytes().let { it.copyOf(it.size / 2) }) }
            assertTrue("" + problem(cut), problem(cut) != null)

            val out = File(folder, "salida")
            // Las versiones nuevas de Android ya rechazan estas rutas; en las demás se usa solo el nombre
            val files = runCatching { Backup.extract(zip("malo.zip", "vicscanner.txt" to "Documentos: 1", "documentos/../../fuera.pdf" to "x").inputStream(), out) {} }
            assertTrue(files.isFailure || files.getOrThrow().single().canonicalPath.startsWith(out.canonicalPath))
            assertFalse(File(folder, "fuera.pdf").exists())
        } finally {
            folder.deleteRecursively()
        }
    }
}
