package com.unsa.vicscanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import com.unsa.vicscanner.data.PdfRender
import com.unsa.vicscanner.data.Place
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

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

    @Test
    fun firmar_estampa_la_firma_en_la_pagina() {
        val a = TestPdfs.make(f("a.pdf"), 2, "CONTRATO")
        val firma = Bitmap.createBitmap(400, 160, Bitmap.Config.ARGB_8888)
        Canvas(firma).drawLine(10f, 150f, 390f, 10f, Paint().apply { color = Color.rgb(16, 35, 63); strokeWidth = 12f })
        val out = f("firmado.pdf")
        PdfOps.sign(a, out, firma, 1, Place.BOTTOM_RIGHT)
        assertEquals(2, PdfOps.pageCount(out))
        assertTrue(text(out).contains("CONTRATO pagina 2"))
        // La esquina inferior derecha de la página 2 ya no es toda blanca; la página 1 sigue igual
        fun inkBottomRight(file: File, page: Int): Int {
            val bmp = PdfRender.renderPage(file, page, 595)
            var dark = 0
            for (x in 330 until 570 step 2) for (y in 690 until 815 step 2) {
                if (Color.red(bmp.getPixel(x, y)) < 128) dark++
            }
            return dark
        }
        assertEquals(0, inkBottomRight(a, 1))
        assertEquals(0, inkBottomRight(out, 0))
        assertTrue("debe haber tinta de la firma", inkBottomRight(out, 1) > 20)
        assertThrows(IllegalArgumentException::class.java) { PdfOps.sign(a, f("x.pdf"), firma, 5, Place.BOTTOM_LEFT) }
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
}
