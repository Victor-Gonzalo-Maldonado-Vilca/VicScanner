package com.unsa.vicscanner

import android.Manifest
import android.app.Activity
import android.app.Instrumentation
import android.content.ClipData
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.unsa.vicscanner.data.CameraPhotos
import com.unsa.vicscanner.data.Images
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import com.unsa.vicscanner.data.PdfRender
import com.unsa.vicscanner.data.ScanQuality
import com.unsa.vicscanner.data.UserException
import com.unsa.vicscanner.data.formatSize
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Maneja la app como lo haría una persona y comprueba el resultado de cada acción. */
@RunWith(AndroidJUnit4::class)
class AppUiTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var docs: File
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun setUp() {
        PdfOps.init(context)
        context.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit().clear().commit()
        CameraPhotos.dir(context).deleteRecursively()
        CaptureState.scansDir(context).deleteRecursively()
        docs = File(context.filesDir, "docs").apply { deleteRecursively(); mkdirs() }
        TestPdfs.make(File(docs, "Informe.pdf"), 3, "INFORME")
        TestPdfs.make(File(docs, "Notas.pdf"), 2, "NOTAS")
        PdfOps.imagesToPdf(2, File(docs, "Fotos.pdf"), 0.97f) { i -> TestPdfs.photo(1200, 1700, i) }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitText("Informe.pdf")
    }

    @After
    fun tearDown() {
        scenario.close()
        docs.deleteRecursively()
    }

    private fun exists(text: String, substring: Boolean = false) =
        rule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty()
    private fun waitText(text: String, timeout: Long = 20_000, substring: Boolean = false) =
        try {
            rule.waitUntil(timeout) { exists(text, substring) }
        } catch (e: ComposeTimeoutException) {
            val seen = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
                .flatMap { it.config[SemanticsProperties.Text] }
            throw AssertionError("No aparece \"$text\". En pantalla: $seen", e)
        }
    private fun file(name: String) = File(docs, name)
    private fun unlockedCopies() = PdfLibrary.unlockedDir(context).listFiles()!!.size
    private fun zoom(page: Int): String? = rule.onAllNodes(hasTestTag("pagina_completa_$page")).fetchSemanticsNodes()
        .firstOrNull()?.config?.getOrNull(SemanticsProperties.StateDescription)
    private fun waitZoom(page: Int, value: String) = rule.waitUntil(10_000) { zoom(page) == value }
    private fun pages(name: String) = PdfOps.pageCount(file(name))
    private fun text(name: String): String = PDDocument.load(file(name)).use { PDFTextStripper().getText(it) }
    private fun rotations(name: String): List<Int> =
        PDDocument.load(file(name)).use { d -> (0 until d.numberOfPages).map { d.getPage(it).rotation } }

    private fun openTool(title: String) {
        rule.onNodeWithText("Funciones").performClick()
        waitText("Funciones PDF")
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(title))
        rule.onNodeWithText(title).performClick()
        rule.onNodeWithTag("aplicar").assertIsDisplayed()
    }

    /** Pulsa el botón principal cuando deja de moverse: al escribir, sube con el teclado. */
    private fun apply() {
        val button = rule.onNodeWithTag("aplicar")
        var last = button.fetchSemanticsNode().boundsInRoot
        var still = 0
        rule.waitUntil(10_000) {
            Thread.sleep(100)
            val now = button.fetchSemanticsNode().boundsInRoot
            still = if (now == last) still + 1 else 0
            last = now
            still >= 6
        }
        button.performClick()
    }

    /* ---------- Inicio ---------- */

    @Test
    fun inicio_muestra_archivos_reales_y_busca() {
        rule.onNodeWithText("Informe.pdf").assertIsDisplayed()
        rule.onNodeWithText("Notas.pdf").assertIsDisplayed()
        assertTrue("debe mostrar el número real de páginas", exists("3 pág. · ", substring = true))
        rule.onNodeWithTag("buscar").performTextInput("nota")
        rule.waitUntil(5_000) { !exists("Informe.pdf") }
        rule.onNodeWithText("Notas.pdf").assertIsDisplayed()
        rule.onNodeWithTag("buscar").performTextReplacement("zzz")
        waitText("No hay archivos que coincidan.")
        rule.onNodeWithContentDescription("Borrar búsqueda").performClick()
        waitText("Informe.pdf")
    }

    private fun shows(name: String): Boolean {
        val list = rule.onAllNodes(hasScrollToNodeAction())[0]
        return runCatching { list.performScrollToNode(hasText(name)) }.isSuccess
    }

    @Test
    fun inicio_muestra_lo_que_cabe_y_ver_mas_el_resto() {
        scenario.close()
        repeat(12) { i -> file("Informe.pdf").copyTo(file("Copia ${i + 10}.pdf")).setLastModified(1_000_000_000_000L - i * 100_000L) }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitText("15")
        assertFalse("el último no cabe", shows("Copia 21.pdf"))
        rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasTestTag("ver_mas"))
        rule.onNodeWithTag("ver_mas").performClick()
        rule.waitForIdle()
        assertTrue("ver más los enseña todos", shows("Copia 21.pdf"))
        shows("Mis documentos")
        rule.onNodeWithText("Ver menos").performClick()
        rule.waitForIdle()
        assertFalse(shows("Copia 21.pdf"))
        shows("Mis documentos")
        rule.onNodeWithTag("buscar").performTextInput("copia 21")
        waitText("Copia 21.pdf") // buscar mira en todos
    }

    @Test
    fun inicio_sin_documentos_explica_como_empezar() {
        scenario.close()
        docs.listFiles()!!.forEach { it.delete() }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitText("Aún no tienes documentos")
        rule.onNodeWithText("Escanear documento").assertIsDisplayed()
        assertTrue("sin documentos no hay nada que buscar", rule.onAllNodes(hasTestTag("buscar")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun los_avisos_de_error_no_muestran_textos_tecnicos() {
        assertEquals("No se pudo abrir: el archivo no es un PDF", failure("No se pudo abrir", UserException("el archivo no es un PDF")))
        assertEquals("No se pudo unir. Inténtalo de nuevo", failure("No se pudo unir", IllegalStateException("Expected token 0x4f")))
        val full = java.io.IOException("write failed", android.system.ErrnoException("write", android.system.OsConstants.ENOSPC))
        assertEquals("No se pudo guardar: no queda espacio en el teléfono", failure("No se pudo guardar", full))
    }

    @Test
    fun renombrar_desde_los_tres_puntos() {
        rule.onNodeWithContentDescription("Opciones de Notas.pdf").performClick()
        rule.onNodeWithText("Renombrar").performClick()
        rule.onNodeWithTag("campo_renombrar").performTextReplacement("Apuntes de clase")
        rule.onNodeWithText("Guardar").performClick()
        waitText("Apuntes de clase.pdf")
        assertTrue(file("Apuntes de clase.pdf").exists())
        assertFalse(file("Notas.pdf").exists())
    }

    @Test
    fun renombrar_a_un_nombre_que_ya_existe_no_pisa_nada() {
        rule.onNodeWithContentDescription("Opciones de Notas.pdf").performClick()
        rule.onNodeWithText("Renombrar").performClick()
        rule.onNodeWithTag("campo_renombrar").performTextReplacement("Informe")
        rule.onNodeWithText("Guardar").performClick()
        rule.waitForIdle()
        Thread.sleep(800)
        assertTrue(file("Notas.pdf").exists())
        assertEquals(3, pages("Informe.pdf"))
        assertEquals(2, pages("Notas.pdf"))
    }

    @Test
    fun eliminar_desde_los_tres_puntos() {
        rule.onNodeWithContentDescription("Opciones de Notas.pdf").performClick()
        rule.onNodeWithText("Eliminar").performClick()
        waitText("Eliminar archivo")
        rule.onNode(hasText("Eliminar") and hasAnyAncestor(isDialog())).performClick()
        rule.waitUntil(5_000) { !exists("Notas.pdf") }
        assertFalse(file("Notas.pdf").exists())
        assertTrue(file("Informe.pdf").exists())
    }

    /* ---------- Visor ---------- */

    @Test
    fun visualizar_muestra_las_paginas() {
        rule.onNodeWithText("Informe.pdf").performClick()
        waitText("1 de 3")
        rule.onNodeWithText("Compartir").assertIsDisplayed()
        rule.onNodeWithContentDescription("Cambiar vista").performClick()
        waitText("1 de 3")
        rule.onNodeWithContentDescription("Atrás").performClick()
        waitText("Mis documentos")
    }

    @Test
    fun ampliar_una_pagina_y_pasar_a_la_siguiente() {
        rule.onNodeWithText("Informe.pdf").performClick()
        waitText("1 de 3")
        rule.onNodeWithTag("pagina_1").performClick()
        waitZoom(1, "Zoom 100 %")
        rule.waitForIdle()
        Thread.sleep(800) // la página tarda un momento en dibujarse

        val page = rule.onNodeWithTag("pagina_completa_1")
        page.performTouchInput { doubleClick() }
        waitZoom(1, "Zoom 250 %")
        page.performTouchInput { swipeLeft() } // ampliada: mueve la página, no pasa a la siguiente
        rule.waitForIdle()
        assertTrue(exists("1 de 3"))
        page.performTouchInput { doubleClick() }
        waitZoom(1, "Zoom 100 %")

        page.performTouchInput {
            pinch(center - Offset(60f, 0f), center - Offset(180f, 0f), center + Offset(60f, 0f), center + Offset(180f, 0f))
        }
        rule.waitUntil(5_000) { zoom(1).let { it != null && it != "Zoom 100 %" } }
        page.performTouchInput { doubleClick() }
        waitZoom(1, "Zoom 100 %")

        page.performTouchInput { swipeLeft() }
        waitText("2 de 3")
        rule.onNodeWithContentDescription("Cerrar página").performClick()
        waitText("Compartir")
    }

    @Test
    fun editar_eliminar_y_rotar_paginas() {
        rule.onNodeWithText("Informe.pdf").performClick()
        waitText("1 de 3")
        rule.onNodeWithText("Editar").performClick()
        rule.onNodeWithTag("pagina_2").performClick()
        waitText("1 página seleccionada")
        rule.onNodeWithText("Eliminar").performClick()
        waitText("¿Eliminar 1 página?")
        rule.onNodeWithText("Cancelar").performClick()
        rule.waitUntil(5_000) { !exists("¿Eliminar 1 página?") }
        assertEquals("cancelar no borra nada", 3, pages("Informe.pdf"))
        rule.onNodeWithText("Eliminar").performClick()
        rule.onNode(hasText("Eliminar") and hasAnyAncestor(isDialog())).performClick()
        waitText("1 de 2")
        assertEquals(2, pages("Informe.pdf"))
        assertFalse(text("Informe.pdf").contains("INFORME pagina 2"))

        rule.onNodeWithTag("pagina_1").performClick()
        waitText("1 página seleccionada")
        rule.onNodeWithText("Rotar", substring = true).performClick()
        rule.waitUntil(15_000) { runCatching { rotations("Informe.pdf") }.getOrNull() == listOf(90, 0) }
        rule.onNodeWithText("Listo").performClick()
        rule.onNodeWithText("Compartir").assertIsDisplayed()
    }

    private fun pageOrder(name: String): List<Int> =
        Regex("pagina (\\d+)").findAll(text(name)).map { it.groupValues[1].toInt() }.toList()

    private fun openSorter(name: String, pages: Int) {
        rule.onNodeWithText(name).performClick()
        waitText("1 de $pages")
        rule.onNodeWithText("Ordenar").performClick()
        rule.onNodeWithText("Guardar orden").assertIsNotEnabled()
        Thread.sleep(500)
    }

    /** Mantiene pulsada una página y la lleva hasta otra (o hasta el borde inferior), con el dedo quieto `hold` ms. */
    private fun dragPage(from: Int, to: Int?, hold: Long = 100) {
        val area = rule.onNodeWithTag("ordenar").fetchSemanticsNode().boundsInRoot
        fun center(page: Int) = rule.onNodeWithTag("orden_$page").fetchSemanticsNode().boundsInRoot.center - area.topLeft
        val start = center(from)
        val end = to?.let { center(it) } ?: Offset(area.width / 2, area.height - 10f)
        val grid = rule.onNodeWithTag("ordenar")
        rule.mainClock.autoAdvance = false // el tiempo pasa solo cuando lo pide la prueba
        grid.performTouchInput { down(start) }
        rule.mainClock.advanceTimeBy(700)
        repeat(10) { i ->
            grid.performTouchInput { moveTo(start + (end - start) * ((i + 1) / 10f)) }
            rule.mainClock.advanceTimeByFrame()
        }
        repeat((hold / 16).toInt()) {
            rule.mainClock.advanceTimeByFrame()
            rule.waitForIdle()
        }
        grid.performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
    }

    @Test
    fun ordenar_arrastrando_y_con_botones() {
        openSorter("Informe.pdf", 3)
        dragPage(3, 1)
        waitText("1 (era 3)")
        rule.onNodeWithTag("orden_1").performClick() // ahora es la segunda
        waitText("Página elegida: 2 de 3")
        rule.onNodeWithText("Después").performClick()
        waitText("3 (era 1)")
        rule.onNodeWithText("Después").assertIsNotEnabled()
        assertEquals("nada cambia hasta guardar", listOf(1, 2, 3), pageOrder("Informe.pdf"))
        rule.onNodeWithText("Guardar orden").performClick()
        waitText("Compartir")
        assertEquals(listOf(3, 2, 1), pageOrder("Informe.pdf"))
    }

    @Test
    fun ordenar_sin_guardar_avisa_y_no_cambia_nada() {
        openSorter("Notas.pdf", 2)
        rule.onNodeWithTag("orden_2").performClick()
        rule.onNodeWithText("Antes").performClick()
        waitText("1 (era 2)")
        rule.onNodeWithContentDescription("Salir de ordenar").performClick()
        waitText("¿Salir sin guardar?")
        rule.onNodeWithText("Salir").performClick()
        waitText("Compartir")
        assertEquals(listOf(1, 2), pageOrder("Notas.pdf"))
    }

    @Test
    fun ordenar_un_pdf_largo_se_desplaza_al_arrastrar() {
        scenario.close()
        TestPdfs.make(File(docs, "Largo.pdf"), 24, "LARGO")
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitText("Largo.pdf")
        openSorter("Largo.pdf", 24)
        dragPage(1, null, hold = 6_000)
        rule.onNodeWithText("Guardar orden").performClick()
        waitText("Compartir")
        val order = pageOrder("Largo.pdf")
        assertEquals((1..24).toList(), order.sorted())
        assertTrue("la página 1 debe acabar en la última fila: $order", order.indexOf(1) >= 21)
        assertEquals("las demás siguen en orden", (2..24).toList(), order - 1)
    }

    @Test
    fun anotar_agrega_la_nota_al_pdf() {
        rule.onNodeWithText("Notas.pdf").performClick()
        waitText("1 de 2")
        rule.onNodeWithText("Anotar").performClick()
        rule.onNodeWithTag("campo_nota").performTextInput("Revisar antes del lunes")
        rule.onNodeWithTag("campo_pagina_nota").performTextReplacement("2")
        rule.onNodeWithText("Añadir nota").performClick()
        rule.waitUntil(15_000) { runCatching { text("Notas.pdf") }.getOrDefault("").contains("Revisar antes del lunes") }
        assertEquals(2, pages("Notas.pdf"))
        assertTrue(text("Notas.pdf").contains("NOTAS pagina 2"))
    }

    @Test
    fun anotar_no_acepta_pagina_inexistente() {
        rule.onNodeWithText("Notas.pdf").performClick()
        waitText("1 de 2")
        rule.onNodeWithText("Anotar").performClick()
        rule.onNodeWithTag("campo_nota").performTextInput("Hola")
        rule.onNodeWithTag("campo_pagina_nota").performTextReplacement("9")
        rule.onNodeWithText("Añadir nota").assertIsNotEnabled()
    }

    /* ---------- Funciones PDF ---------- */

    @Test
    fun unir_dos_pdf_en_el_orden_elegido() {
        openTool("Unir PDF")
        rule.onNodeWithTag("aplicar").assertIsNotEnabled()
        rule.onNodeWithText("Notas.pdf").performClick()
        rule.onNodeWithTag("aplicar").assertIsNotEnabled() // con uno solo no se puede unir
        rule.onNodeWithText("Informe.pdf").performClick()
        applyMerge()
        waitText("Notas_unido.pdf")
        waitText("1 de 5")
        assertEquals(5, pages("Notas_unido.pdf"))
        val t = text("Notas_unido.pdf")
        assertTrue(t.indexOf("NOTAS pagina 1") in 0 until t.indexOf("INFORME pagina 1"))
        assertEquals("los originales no cambian", 3, pages("Informe.pdf"))
    }

    private fun applyMerge() {
        apply()
        waitText("PDF unido", 60_000)
        keep()
        rule.onNodeWithText("Abrir PDF").performClick()
        waitText("Editar")
    }

    /** Guarda en la app el resultado que se está viendo. */
    private fun keep() {
        waitText("Vista previa: todavía no se ha guardado")
        rule.onNodeWithTag("guardar").performClick()
        waitText("Guardado en Mis documentos")
    }

    private fun drafts() = PdfLibrary.draftsDir(context).walk().count { it.isFile }

    /** Contenido de las descargas ya terminadas con ese nombre; después las borra. */
    private fun takeDownloads(name: String): List<ByteArray> {
        val uri = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val resolver = context.contentResolver
        val found = mutableListOf<android.net.Uri>()
        resolver.query(
            uri, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.SIZE),
            "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.IS_PENDING} = 0", arrayOf(name), null,
        )!!.use {
            while (it.moveToNext()) {
                found += ContentUris.withAppendedId(uri, it.getLong(0))
                android.util.Log.i("PruebaDescarga", "$name tamaño anotado: ${it.getLong(1)}")
            }
        }
        return found.map { item ->
            // Se lee el archivo: el tamaño que anota Android puede tardar un instante en actualizarse
            val bytes = resolver.openInputStream(item)!!.use { it.readBytes() }
            android.util.Log.i("PruebaDescarga", "$name tamaño real: ${bytes.size}")
            resolver.delete(item, null, null)
            bytes
        }
    }

    @Test
    fun resultado_sin_guardar_se_descarta_y_conserva_lo_elegido() {
        openTool("Unir PDF")
        rule.onNodeWithText("Notas.pdf").performClick()
        rule.onNodeWithText("Informe.pdf").performClick()
        apply()
        waitText("PDF unido", 60_000)
        waitText("1 de 5")
        assertEquals("todavía no se guarda nada", 3, docs.listFiles()!!.size)
        rule.onNodeWithTag("pagina_1").performClick() // se puede ampliar antes de decidir
        waitZoom(1, "Zoom 100 %")
        rule.onNodeWithContentDescription("Cerrar página").performClick()
        rule.onNodeWithContentDescription("Atrás").performClick()
        waitText("¿Salir sin guardar?")
        rule.onNodeWithText("Cancelar").performClick()
        rule.waitUntil(5_000) { !exists("¿Salir sin guardar?") }
        waitText("PDF unido")
        rule.onNodeWithContentDescription("Atrás").performClick()
        rule.onNodeWithText("Descartar").performClick()
        waitText("Unir 2 PDFs", substring = true)
        assertEquals(listOf("Notas.pdf", "Informe.pdf"), chips(2))
        assertEquals(3, docs.listFiles()!!.size)
        assertEquals("no quedan copias temporales", 0, drafts())
    }

    @Test
    fun resultado_se_descarga_sin_guardarlo_en_la_app() {
        val name = "Prueba descarga.pdf"
        takeDownloads(name)
        openTool("Rotar páginas")
        rule.onNodeWithText("Informe.pdf").performClick()
        rule.onNodeWithTag("campo_nombre").performTextInput("Prueba descarga")
        apply()
        waitText("Páginas rotadas")
        scenario.recreate() // girar el teléfono no pierde el resultado
        waitText("Páginas rotadas")
        rule.onNodeWithText("Descargar").performClick()
        waitText("Guardado en la carpeta Descargas del teléfono")
        rule.onNodeWithText("Descargado").assertIsNotEnabled()
        val copies = takeDownloads(name)
        assertEquals(1, copies.size)
        assertEquals("llega entero", 3, PDDocument.load(copies[0]).use { it.numberOfPages })
        assertEquals("en la app no entra", 3, docs.listFiles()!!.size)
        rule.onNodeWithContentDescription("Atrás").performClick() // ya está a salvo: sale sin preguntar
        waitText("Gira todo el documento o algunas páginas")
        rule.onNodeWithTag("aplicar").assertIsNotEnabled()
        assertEquals(0, drafts())
    }

    @Test
    fun visor_descarga_el_documento() {
        file("Notas.pdf").renameTo(file("Prueba visor.pdf"))
        scenario.recreate()
        waitText("Prueba visor.pdf")
        takeDownloads("Prueba visor.pdf")
        rule.onNodeWithText("Prueba visor.pdf").performClick()
        waitText("1 de 2")
        rule.onNodeWithText("Descargar").performClick()
        var copies = emptyList<ByteArray>()
        rule.waitUntil(10_000) { copies = takeDownloads("Prueba visor.pdf"); copies.isNotEmpty() }
        assertEquals(1, copies.size)
        assertTrue("la copia es idéntica", copies[0].contentEquals(file("Prueba visor.pdf").readBytes()))
    }

    @Test
    fun dividir_comparte_todas_las_partes_juntas() {
        openTool("Dividir PDF")
        rule.onNodeWithText("Informe.pdf").performClick()
        apply()
        waitText("PDF dividido")
        rule.onNodeWithText("Informe_pag_2.pdf").performClick() // cada parte se puede ver
        waitZoom(1, "Zoom 100 %")
        rule.onNodeWithContentDescription("Cerrar página").performClick()
        var sent: Intent? = null
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action != Intent.ACTION_CHOOSER) return null
                @Suppress("DEPRECATION")
                sent = intent.getParcelableExtra(Intent.EXTRA_INTENT)
                return Instrumentation.ActivityResult(Activity.RESULT_OK, null)
            }
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.addMonitor(monitor)
        try {
            rule.onNodeWithText("Compartir").performClick()
            rule.waitUntil(5_000) { sent != null }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
        assertEquals(Intent.ACTION_SEND_MULTIPLE, sent!!.action)
        @Suppress("DEPRECATION")
        assertEquals(3, sent!!.getParcelableArrayListExtra<android.net.Uri>(Intent.EXTRA_STREAM)!!.size)
        assertEquals("compartir no guarda", 3, docs.listFiles()!!.size)
    }
    private fun chip(position: Int): String = rule.onNodeWithTag("ficha_$position").fetchSemanticsNode()
        .config[SemanticsProperties.ContentDescription].joinToString().substringAfter(": ")
    private fun chips(n: Int) = (1..n).map { chip(it) }

    @Test
    fun unir_reordena_con_flechas_y_arrastrando() {
        openTool("Unir PDF")
        for (n in listOf("Notas.pdf", "Informe.pdf", "Fotos.pdf")) rule.onNodeWithText(n).performClick()
        rule.waitForIdle()
        assertEquals(listOf("Notas.pdf", "Informe.pdf", "Fotos.pdf"), chips(3))
        rule.onNodeWithTag("ficha_2").performClick()
        rule.onNodeWithContentDescription("Mover antes").performClick()
        rule.waitUntil(5_000) { chips(2) == listOf("Informe.pdf", "Notas.pdf") }
        rule.onNodeWithContentDescription("Mover antes").assertIsNotEnabled()
        rule.onNode(hasText("Informe.pdf") and hasText("1")).assertIsSelected() // la lista se renumera

        val strip = rule.onNodeWithTag("tira_orden")
        val area = strip.fetchSemanticsNode().boundsInRoot
        val from = rule.onNodeWithTag("ficha_1").fetchSemanticsNode().boundsInRoot.center - area.topLeft
        val to = rule.onNodeWithTag("ficha_2").fetchSemanticsNode().boundsInRoot.center - area.topLeft
        rule.mainClock.autoAdvance = false
        strip.performTouchInput { down(from) }
        rule.mainClock.advanceTimeBy(700)
        repeat(10) { i ->
            strip.performTouchInput { moveTo(from + (to - from) * ((i + 1) / 10f)) }
            rule.mainClock.advanceTimeByFrame()
        }
        strip.performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        rule.waitUntil(5_000) { chips(2) == listOf("Notas.pdf", "Informe.pdf") }
    }

    private val pickers = setOf(Intent.ACTION_OPEN_DOCUMENT, Intent.ACTION_GET_CONTENT, "android.provider.action.PICK_IMAGES")

    /** Responde al selector de archivos del sistema con estos archivos, como si se hubieran elegido ahí. */
    private fun importing(vararg files: File, action: () -> Unit) {
        val uris = files.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) }
        val data = Intent().apply {
            this.data = uris[0]
            clipData = ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        }
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? =
                if (intent.action in pickers) Instrumentation.ActivityResult(Activity.RESULT_OK, data) else null
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.addMonitor(monitor)
        try {
            action()
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    private fun outside(name: String) = File(context.cacheDir, "pruebas/$name").apply { parentFile!!.mkdirs() }

    private fun tapImport() {
        rule.onNodeWithTag("lista_unir").performScrollToNode(hasText("Importar PDF o fotos"))
        rule.onNodeWithText("Importar PDF o fotos").performClick()
    }

    private fun imported() = Images.mergeDir(context, "importados").listFiles()!!.map { it.name }.sorted()

    @Test
    fun unir_importados_van_aparte_y_recientes_no_crece() {
        manyDocs()
        val extra = (1..3).map { TestPdfs.make(outside("Extra $it.pdf"), it, "EXTRA$it") }
        val same = TestPdfs.make(outside("Doc 12.pdf"), 2, "OTRO") // se llama igual que uno de la app
        val photo = outside("Recibo.jpg").apply {
            outputStream().use { TestPdfs.photo(900, 1200, 1).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        }
        openTool("Unir PDF")
        rule.onNodeWithText("Doc 11.pdf").performClick()
        importing(extra[0], extra[1], photo) { tapImport(); waitText("Añadidos (3)") }
        importing(extra[2], same) { tapImport(); waitText("Añadidos (5)") }
        rule.waitUntil(10_000) { !exists("Procesando", substring = true) }
        assertEquals("la biblioteca no cambia", 15, docs.listFiles()!!.size)

        rule.onNodeWithTag("lista_unir").performScrollToNode(hasText("Recientes", substring = true))
        rule.onNodeWithText("Recientes (5)").assertIsDisplayed()
        rule.onNodeWithText("Ver todos (15)").assertIsDisplayed()
        rule.onNodeWithTag("lista_unir").performScrollToNode(hasTestTag("anadidos"))
        rule.onNode(hasText("Extra 1.pdf") and hasText("2")).assertIsSelected()
        rule.onNode(hasText("Extra 2.pdf") and hasText("3")).assertIsSelected()
        rule.onNode(hasText("Recibo.jpg") and hasText("4")).assertIsSelected()
        waitText("Unir 6 archivos", substring = true)

        // Quitar uno renumera los demás y borra solo su copia temporal
        rule.onNodeWithTag("lista_unir").performScrollToNode(hasText("Importar PDF o fotos"))
        rule.onNodeWithContentDescription("Quitar Extra 2.pdf").performClick()
        waitText("Añadidos (4)")
        assertEquals(listOf("Doc 12 (2).pdf", "Extra 1.pdf", "Extra 3.pdf"), imported())
        assertTrue("el original sigue en su sitio", extra[1].exists())
        rule.onNode(hasText("Recibo.jpg") and hasText("3")).assertIsSelected()
        rule.onNode(hasText("Doc 12 (2).pdf") and hasText("5")).assertIsSelected()

        rule.onNodeWithTag("campo_nombre").performTextReplacement("Mezcla")
        applyMerge()
        waitText("Mezcla.pdf")
        assertEquals("1 + 1 + foto + 3 + 2", 8, pages("Mezcla.pdf"))
        val t = text("Mezcla.pdf")
        val order = listOf("DOC11 pagina 1", "EXTRA1 pagina 1", "EXTRA3 pagina 3", "OTRO pagina 2").map { t.indexOf(it) }
        assertTrue("$order", order.all { it >= 0 } && order == order.sorted())
        assertFalse(t.contains("EXTRA2"))
        assertEquals("solo se guarda el unido", 16, docs.listFiles()!!.size)
        rule.waitUntil(5_000) { imported().isEmpty() }
    }

    @Test
    fun unir_conserva_lo_elegido_al_recrear_la_pantalla() {
        val extra = TestPdfs.make(outside("Extra.pdf"), 2, "EXTRA")
        openTool("Unir PDF")
        rule.onNodeWithText("Notas.pdf").performClick()
        importing(extra) { tapImport(); waitText("Añadidos (1)") }
        rule.onNodeWithTag("campo_nombre").performTextReplacement("Girado")
        scenario.recreate() // lo mismo que hace Android al girar o cambiar de tema
        waitText("Unir 2 PDFs", substring = true)
        rule.waitUntil(5_000) { chips(2) == listOf("Notas.pdf", "Extra.pdf") }
        applyMerge()
        waitText("Girado.pdf")
        assertTrue(text("Girado.pdf").contains("EXTRA pagina 2"))
        rule.waitUntil(5_000) { imported().isEmpty() }
    }

    @Test
    fun unir_importa_protegidos_uno_por_uno_y_descarta_danados() {
        val plain = TestPdfs.make(outside("base.pdf"), 1, "BASE")
        val a = outside("Clave A.pdf").also { PdfOps.protect(plain, it, "aaaa") }
        val b = outside("Clave B.pdf").also { PdfOps.protect(plain, it, "bbbb") }
        val bad = outside("Roto.pdf").apply { writeText("%PDF-1.4 no es un PDF") }
        openTool("Unir PDF")
        importing(a, bad, b) { tapImport(); waitText("Este archivo está protegido") }
        waitText("Clave A.pdf", substring = true)
        rule.onNodeWithTag("campo_clave_unir").performTextInput("aaaa")
        rule.onNodeWithText("Desbloquear").performClick()
        rule.waitUntil(10_000) { exists("contraseña de \"Clave B.pdf\"", substring = true) }
        rule.onNodeWithTag("campo_clave_unir").performTextInput("bbbb")
        rule.onNodeWithText("Desbloquear").performClick()
        rule.waitUntil(10_000) { !exists("Este archivo está protegido") }
        rule.onNodeWithTag("lista_unir").performScrollToNode(hasText("Importar PDF o fotos"))
        waitText("Añadidos (2)")
        assertFalse("el dañado no se queda", exists("Roto.pdf"))
        applyMerge()
        waitText("1 de 2")
        assertEquals(2, pages("Clave A_unido.pdf"))
    }

    @Test
    fun unir_vista_previa_con_toque_largo() {
        openTool("Unir PDF")
        rule.onNodeWithText("Informe.pdf").performTouchInput { longClick() }
        rule.onNodeWithTag("vista_previa").assertIsDisplayed()
        waitText("1 de 3")
        assertFalse("mirar no elige", exists("1"))
        rule.onNodeWithText("Elegir").performClick()
        rule.waitUntil(5_000) { exists("1") }
        rule.onNode(hasText("Informe.pdf") and hasText("1")).assertIsSelected()
    }

    @Test
    fun unir_pide_la_contrasena_de_los_protegidos() {
        scenario.close()
        PdfOps.protect(file("Notas.pdf"), file("Secreto.pdf"), "abcd1234")
        file("Danado.pdf").writeText("%PDF-1.4 esto no es un PDF de verdad")
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitText("Secreto.pdf")
        openTool("Unir PDF")
        rule.onNodeWithText("Danado.pdf").performClick()
        Thread.sleep(1_500)
        assertFalse("un PDF dañado no pide contraseña", exists("Este archivo está protegido"))
        rule.onNodeWithText("Danado.pdf").assertIsNotSelected()

        rule.onNodeWithText("Secreto.pdf").performClick()
        waitText("Este archivo está protegido")
        rule.onNodeWithTag("campo_clave_unir").performTextInput("mala")
        rule.onNodeWithText("Desbloquear").performClick()
        waitText("Contraseña incorrecta")
        rule.onNodeWithTag("campo_clave_unir").performTextReplacement("abcd1234")
        rule.onNodeWithText("Desbloquear").performClick()
        rule.waitUntil(10_000) { !exists("Este archivo está protegido") }
        rule.onNodeWithText("Informe.pdf").performClick()
        applyMerge()
        waitText("1 de 5")
        assertEquals(5, pages("Secreto_unido.pdf"))
        assertEquals("el original sigue protegido", -1, PdfRender.pageCount(file("Secreto.pdf")))
        rule.waitUntil(5_000) { Images.mergeDir(context, "abiertos").listFiles()!!.isEmpty() }
    }

    @Test
    fun unir_optimizado_pesa_menos() {
        openTool("Unir PDF")
        rule.onNodeWithText("Fotos.pdf").performClick()
        rule.onNodeWithText("Informe.pdf").performClick()
        rule.onNodeWithTag("optimizar").performClick()
        rule.onNodeWithTag("campo_nombre").performTextReplacement("Ligero")
        apply()
        waitText("PDF unido", 60_000)
        assertTrue(exists("→", substring = true))
        keep()
        assertTrue(file("Ligero.pdf").length() < file("Fotos.pdf").length() * 3 / 4)
        assertEquals(5, pages("Ligero.pdf"))
        assertTrue("el texto sigue siendo texto", text("Ligero.pdf").contains("INFORME pagina 3"))
        rule.onNodeWithText("Abrir PDF").performClick()
        waitText("Editar")
    }

    @Test
    fun unir_numera_y_resume_lo_elegido() {
        openTool("Unir PDF")
        fun number(name: String, n: Int) = rule.onNode(hasText(name) and hasText("$n")).assertIsSelected()
        fun kb(vararg names: String) = formatSize(names.sumOf { file(it).length() })
        rule.onNodeWithText("Notas.pdf").performClick()
        rule.onNodeWithText("Informe.pdf").performClick()
        rule.onNodeWithText("Fotos.pdf").performClick()
        number("Notas.pdf", 1); number("Informe.pdf", 2); number("Fotos.pdf", 3)
        waitText("Unir 3 PDFs · ${kb("Notas.pdf", "Informe.pdf", "Fotos.pdf")}")
        rule.onNodeWithText("Notas.pdf").performClick() // al desmarcar, los demás se recalculan
        rule.onNodeWithText("Notas.pdf").assertIsNotSelected()
        number("Informe.pdf", 1); number("Fotos.pdf", 2)
        waitText("Unir 2 PDFs · ${kb("Informe.pdf", "Fotos.pdf")}")
        rule.onNodeWithText("Fotos.pdf").performClick()
        waitText("Unir")
        rule.onNodeWithTag("aplicar").assertIsNotEnabled()
    }

    @Test
    fun foto_importada_se_convierte_en_una_pagina_para_unir(): Unit = runBlocking {
        val jpg = File(context.cacheDir, "pruebas/Recibo.jpg").apply { parentFile!!.mkdirs() }
        jpg.outputStream().use { TestPdfs.photo(900, 1200, 1).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", jpg)
        val a = Images.toPdfPage(context, uri, ScanQuality.entries.first())
        val b = Images.toPdfPage(context, uri, ScanQuality.entries.first())
        assertEquals(listOf("Recibo.jpg", "Recibo (2).jpg"), listOf(a.name, b.name))
        val out = file("Mezcla.pdf")
        PdfOps.merge(listOf(a.file, file("Informe.pdf"), b.file), out)
        assertEquals(5, PdfOps.pageCount(out))
        assertEquals("la foto no se guarda en la biblioteca", 4, docs.listFiles()!!.size)
        listOf(a, b).forEach { it.file.delete() }
    }

    private fun ranges(text: String) = rule.onNodeWithTag("campo_rangos").performTextReplacement(text)

    @Test
    fun dividir_por_rangos() {
        openTool("Dividir PDF")
        rule.onNodeWithTag("aplicar").assertIsNotEnabled()
        rule.onNodeWithText("Informe.pdf").performClick()
        waitText("Dividir en 3 PDFs")
        for ((text, error) in listOf(
            "1-9" to "El documento solo tiene 3 páginas",
            "0-2" to "Las páginas empiezan en 1",
            "3-1" to "En \"3-1\" el primer número debe ser el menor",
            "1,,2" to "Formato inválido. Usa ej: 1-2, 4",
        )) {
            ranges(text)
            waitText(error)
            rule.onNodeWithTag("aplicar").assertIsNotEnabled()
        }
        ranges("1-3")
        waitText("Crear 1 PDF")
        ranges("1-2, 3")
        waitText("Dividir en 2 PDFs")
        waitText("Generará: Informe_parte_1-2.pdf, Informe_parte_3.pdf")
        apply()
        waitText("PDF dividido")
        waitText("2 archivos")
        keep()
        rule.onNodeWithText("Ver en Inicio").performClick()
        waitText("Mis documentos")
        waitText("Informe_parte_1-2.pdf")
        waitText("Informe_parte_3.pdf")
        assertEquals(2, pages("Informe_parte_1-2.pdf"))
        assertEquals(1, pages("Informe_parte_3.pdf"))
        assertTrue(text("Informe_parte_3.pdf").contains("INFORME pagina 3"))
    }

    @Test
    fun dividir_sin_rangos_crea_un_pdf_por_pagina() {
        openTool("Dividir PDF")
        rule.onNodeWithText("Informe.pdf").performClick()
        rule.onNodeWithTag("campo_base").performTextInput("Tema")
        waitText("Generará: Tema_pag_1.pdf, Tema_pag_2.pdf ... (+1 más)")
        rule.onNodeWithContentDescription("Borrar nombre base").performClick()
        waitText("Generará: Informe_pag_1.pdf", substring = true)
        rule.onNodeWithTag("campo_base").performTextInput("Tema")
        apply()
        waitText("PDF dividido")
        waitText("Tema_pag_3.pdf")
        keep()
        assertEquals(listOf(1, 1, 1), (1..3).map { pages("Tema_pag_$it.pdf") })
    }

    @Test
    fun dividir_no_deja_elegir_los_de_una_pagina() {
        scenario.close()
        TestPdfs.make(file("Hoja.pdf"), 1, "HOJA")
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitText("Hoja.pdf")
        openTool("Dividir PDF")
        waitText("1 pág. · No divisible")
        rule.onNode(hasText("Hoja.pdf") and hasClickAction()).assertIsNotEnabled()
        rule.onNodeWithTag("aplicar").assertIsNotEnabled()
    }

    @Test
    fun dividir_importado_va_aparte_y_se_puede_quitar() {
        manyDocs()
        val good = TestPdfs.make(outside("Notas.pdf"), 4, "FUERA") // en la app ya hay otro Notas.pdf
        val single = TestPdfs.make(outside("Suelta.pdf"), 1, "SUELTA")
        val copies = Images.mergeDir(context, "importado")
        fun copied() = copies.walk().filter { it.isFile }.count()
        fun tap() {
            rule.onNodeWithTag("lista_pdf").performScrollToNode(hasText("Importar del dispositivo"))
            rule.onNodeWithText("Importar del dispositivo").performClick()
        }
        openTool("Dividir PDF")
        importing(single) { tap(); waitText("\"Suelta.pdf\" no se puede dividir: solo tiene una página") }
        assertEquals(0, copied())
        rule.onNodeWithTag("aplicar").assertIsNotEnabled()

        importing(good) { tap(); waitText("Dividir en 4 PDFs") }
        assertFalse("el aviso se quita", exists("Suelta.pdf", substring = true))
        rule.onNodeWithContentDescription("Quitar Notas.pdf").performClick()
        rule.waitUntil(5_000) { !exists("Notas.pdf") }
        assertEquals(0, copied())
        assertTrue("el original sigue en su sitio", good.exists())
        rule.onNodeWithTag("aplicar").assertIsNotEnabled()

        importing(good) { tap(); waitText("Dividir en 4 PDFs") }
        ranges("2-3")
        scenario.recreate() // girar no pierde nada
        waitText("Crear 1 PDF")
        rule.onNodeWithTag("lista_pdf").performScrollToNode(hasText("Recientes (5)"))
        rule.onNodeWithText("Ver todos (15)").assertIsDisplayed()
        apply()
        waitText("1 de 2")
        keep()
        rule.onNodeWithText("Abrir PDF").performClick()
        waitText("Editar")
        assertTrue(text("Notas_parte_2-3.pdf").contains("FUERA pagina 3"))
        assertEquals("solo se guarda la parte", 16, docs.listFiles()!!.size)
        rule.waitUntil(5_000) { copied() == 0 }
    }

    @Test
    fun rotar_todas_las_paginas() {
        openTool("Rotar páginas")
        rule.onNodeWithText("Informe.pdf").performClick()
        rule.onNodeWithText("180°").performClick()
        apply()
        waitText("Informe_rotado.pdf")
        keep()
        assertEquals(listOf(180, 180, 180), rotations("Informe_rotado.pdf"))
        assertEquals(listOf(0, 0, 0), rotations("Informe.pdf"))
    }

    @Test
    fun rotar_solo_algunas_paginas() {
        openTool("Rotar páginas")
        rule.onNodeWithText("Informe.pdf").performClick()
        waitText("Rotar 3 páginas")
        rule.onNodeWithTag("campo_paginas").performTextInput("4")
        waitText("El documento solo tiene 3 páginas")
        rule.onNodeWithTag("aplicar").assertIsNotEnabled()
        rule.onNodeWithTag("campo_paginas").performTextReplacement("1, 3")
        waitText("Rotar 2 páginas")
        rule.onNodeWithTag("campo_nombre").performTextInput("Girado")
        apply()
        waitText("2 páginas giradas")
        keep()
        assertEquals(listOf(90, 0, 90), rotations("Girado.pdf"))
    }

    @Test
    fun imagenes_se_ordenan_y_se_quitan_antes_de_crear() {
        fun photo(name: String, w: Int, h: Int) = outside(name).apply {
            outputStream().use { TestPdfs.photo(w, h, 1).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        }
        val files = listOf(photo("Uno.jpg", 600, 800), photo("Dos.jpg", 800, 600), photo("Tres.jpg", 600, 800))
        openTool("Imágenes a PDF")
        rule.onNodeWithTag("aplicar").assertIsNotEnabled()
        importing(*files.toTypedArray()) {
            rule.onNodeWithText("Elegir de la galería").performClick()
            waitText("Crear PDF con 3 fotos")
        }
        rule.onNodeWithContentDescription("Quitar foto 3").performClick()
        waitText("Crear PDF con 2 fotos")
        rule.onNodeWithTag("ficha_2").performClick()
        rule.onNodeWithContentDescription("Mover antes").performClick()
        rule.waitUntil(5_000) { chips(2) == listOf("Dos.jpg", "Uno.jpg") }
        rule.onNodeWithTag("campo_nombre").performTextInput("Album")
        apply()
        waitText("PDF creado", 60_000)
        keep()
        val sizes = PdfRender.pageSizes(file("Album.pdf"))
        assertEquals("la horizontal va primero", listOf(true, false), sizes.map { it.first > it.second })
        assertTrue("las originales no se tocan", files.all { it.exists() })
    }

    @Test
    fun visualizar_importado_lo_guarda_una_sola_vez() {
        val extra = TestPdfs.make(outside("Libro.pdf"), 4, "LIBRO")
        fun openIt() {
            openTool("Visualizar PDF")
            importing(extra) {
                rule.onNodeWithTag("lista_pdf").performScrollToNode(hasText("Importar del dispositivo"))
                rule.onNodeWithText("Importar del dispositivo").performClick()
                rule.waitUntil(10_000) { exists("Abrir PDF") }
            }
            assertEquals("elegirlo no guarda nada", before, docs.listFiles()!!.size)
            apply()
            waitText("1 de 4")
        }
        before = 3
        openIt()
        assertEquals(4, docs.listFiles()!!.size)
        rule.onNodeWithContentDescription("Atrás").performClick()
        waitText("Funciones PDF")
        before = 4
        openIt()
        assertEquals("ya estaba guardado", 4, docs.listFiles()!!.size)
    }
    private var before = 0

    @Test
    fun comprimir_reduce_un_pdf_de_fotos() {
        openTool("Comprimir")
        rule.onNodeWithText("Fotos.pdf").performClick()
        rule.onNodeWithText("Máxima compresión").performClick()
        apply()
        waitText("Fotos_comprimido.pdf", 60_000)
        keep()
        val before = file("Fotos.pdf").length()
        val after = file("Fotos_comprimido.pdf").length()
        assertTrue("debe pesar menos: $before -> $after", after < before / 2)
        assertEquals(2, pages("Fotos_comprimido.pdf"))
    }

    @Test
    fun comprimir_no_guarda_si_no_reduce() {
        openTool("Comprimir")
        rule.onNodeWithText("Informe.pdf").performClick()
        apply()
        Thread.sleep(1500)
        rule.waitUntil(30_000) { !exists("Procesando", substring = true) }
        Thread.sleep(500)
        assertFalse("un PDF de texto no mejora al convertirlo en imágenes", exists("PDF comprimido"))
        assertEquals(0, drafts())
    }

    @Test
    fun proteger_y_abrir_con_contrasena() {
        openTool("Proteger PDF")
        rule.onNodeWithText("Notas.pdf").performClick()
        rule.onNodeWithTag("campo_clave").performTextInput("abc")
        rule.onNodeWithTag("aplicar").assertIsNotEnabled() // muy corta
        waitText("Usa al menos 4 caracteres")
        rule.onNodeWithTag("campo_clave").performTextReplacement("abcd1234")
        rule.onNodeWithTag("campo_clave_repetida").performTextInput("abcd12")
        waitText("Las contraseñas no coinciden")
        rule.onNodeWithTag("aplicar").assertIsNotEnabled()
        rule.onNodeWithTag("campo_clave_repetida").performTextReplacement("abcd1234")
        apply()
        waitText("PDF protegido")
        waitText("1 de 2") // se ve sin pedir la contraseña que se acaba de poner
        keep()
        rule.onNodeWithText("Abrir PDF").performClick()
        waitText("Este PDF está protegido")
        assertEquals(-1, PdfRender.pageCount(file("Notas_protegido.pdf")))
        rule.onNodeWithTag("campo_abrir_clave").performTextInput("equivocada")
        rule.onNodeWithText("Abrir").performClick()
        waitText("Contraseña incorrecta")
        rule.onNodeWithTag("campo_abrir_clave").performTextReplacement("abcd1234")
        rule.onNodeWithText("Abrir").performClick()
        waitText("1 de 2")
        rule.onNodeWithText("Editar").assertIsNotEnabled()
        assertEquals("la copia sin contraseña existe mientras se ve", 1, unlockedCopies())
        rule.onNodeWithTag("pagina_1").performClick() // también se puede ampliar
        waitZoom(1, "Zoom 100 %")
        rule.onNodeWithContentDescription("Cerrar página").performClick()
        rule.onNodeWithContentDescription("Atrás").performClick()
        waitText("Funciones PDF")
        rule.waitUntil(5_000) { unlockedCopies() == 0 }
    }

    @Test
    fun al_iniciar_borra_copias_sin_contrasena_olvidadas() {
        scenario.close()
        File(context.cacheDir, "abierto_viejo.pdf").writeText("x")
        File(PdfLibrary.unlockedDir(context), "otro.pdf").writeText("x")
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitText("Informe.pdf")
        assertEquals(0, unlockedCopies())
        assertFalse(File(context.cacheDir, "abierto_viejo.pdf").exists())
    }

    /** Puntos oscuros en una zona de la página, dada en proporción a ella (0..1). */
    private fun ink(name: String, page: Int, x: ClosedFloatingPointRange<Float>, y: ClosedFloatingPointRange<Float>): Int {
        val bmp = PdfRender.renderPage(file(name), page, 600)
        var dark = 0
        for (px in (x.start * bmp.width).toInt() until (x.endInclusive * bmp.width).toInt() step 2)
            for (py in (y.start * bmp.height).toInt() until (y.endInclusive * bmp.height).toInt() step 2)
                if (Color.red(bmp.getPixel(px, py)) < 128) dark++
        return dark
    }

    private fun drawSignature() {
        rule.onNodeWithText("Dibujar").performClick()
        rule.onNodeWithTag("firma").performTouchInput {
            down(Offset(60f, height * 0.7f))
            moveTo(Offset(width * 0.3f, height * 0.25f))
            moveTo(Offset(width * 0.5f, height * 0.75f))
            moveTo(Offset(width * 0.7f, height * 0.3f))
            moveTo(Offset(width - 60f, height * 0.6f))
            up()
        }
        rule.onNodeWithText("Usar firma").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("firma_puesta")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun placed() = rule.onNodeWithTag("firma_puesta").fetchSemanticsNode().boundsInRoot
    private fun sheet() = rule.onNodeWithTag("pagina_firma").fetchSemanticsNode().boundsInRoot

    @Test
    fun firmar_desde_el_visor() {
        rule.onNodeWithText("Informe.pdf").performClick()
        waitText("1 de 3")
        rule.onNodeWithText("Firmar").performClick()
        waitText("Página 1 de 3")
        rule.onNodeWithTag("aplicar").assertIsNotEnabled() // falta la firma
        repeat(2) { rule.onNodeWithContentDescription("Página siguiente").performClick() }
        drawSignature()
        assertTrue("aparece abajo a la derecha", placed().center.x > sheet().center.x && placed().center.y > sheet().center.y)
        // Un toque la lleva a otro sitio y luego se arrastra
        rule.onNodeWithTag("pagina_firma").performTouchInput { click(Offset(width * 0.3f, height * 0.4f)) }
        rule.waitUntil(5_000) { placed().center.y < sheet().center.y }
        val before = placed().center
        rule.onNodeWithTag("pagina_firma").performTouchInput {
            swipe(Offset(width * 0.3f, height * 0.4f), Offset(width * 0.3f, height * 0.6f), 400)
        }
        rule.waitUntil(5_000) { placed().center.y > before.y + sheet().height * 0.1f }
        val at = (placed().center - sheet().topLeft).let { Offset(it.x / sheet().width, it.y / sheet().height) }
        waitText("Firmar página 3")
        apply()
        waitText("PDF firmado")
        keep()
        val x = at.x - 0.15f..at.x + 0.15f
        val y = at.y - 0.06f..at.y + 0.06f
        assertTrue("la firma queda donde se puso", ink("Informe_firmado.pdf", 2, x, y) > 20)
        assertEquals("y no en la esquina", 0, ink("Informe_firmado.pdf", 2, 0.5f..1f, 0.8f..1f))
        assertEquals("la página 1 no se firma", 0, ink("Informe_firmado.pdf", 0, x, y))
        assertEquals("el original queda intacto", 0, ink("Informe.pdf", 2, x, y))
        rule.onNodeWithText("Abrir PDF").performClick()
        waitText("1 de 3")
    }

    @Test
    fun firmar_con_una_foto_de_la_galeria() {
        val photo = outside("firma.jpg").apply { outputStream().use { TestPdfs.paperSignature().compress(Bitmap.CompressFormat.JPEG, 90, it) } }
        openTool("Firmar PDF")
        rule.onNodeWithText("Notas.pdf").performClick()
        rule.onNodeWithText("Continuar").performClick()
        waitText("Página 1 de 2")
        importing(photo) {
            rule.onNodeWithText("Galería").performClick()
            waitText("Quitar el fondo del papel")
        }
        val clean = placed()
        rule.onNodeWithTag("quitar_fondo").performClick() // con el papel, la imagen tiene otra forma
        rule.waitUntil(10_000) { kotlin.math.abs(placed().height - clean.height) > 5f }
        rule.onNodeWithTag("quitar_fondo").performClick()
        rule.waitUntil(10_000) { kotlin.math.abs(placed().height - clean.height) < 2f }
        scenario.recreate() // girar el teléfono no pierde la firma
        waitText("Firmar página 1")
        // Con dos dedos se agranda
        rule.onNodeWithTag("pagina_firma").performTouchInput {
            pinch(center - Offset(40f, 0f), center - Offset(160f, 0f), center + Offset(40f, 0f), center + Offset(160f, 0f))
        }
        rule.waitUntil(5_000) { placed().width > clean.width * 1.3f }
        apply()
        waitText("PDF firmado")
        keep()
        assertTrue(ink("Notas_firmado.pdf", 0, 0.3f..1f, 0.6f..1f) > 20)
        // Al volver, queda lista para otro documento
        rule.onNodeWithContentDescription("Atrás").performClick()
        waitText("Elige el PDF que deseas firmar")
        waitText("Notas_firmado.pdf")
    }

    @Test
    fun firmar_volver_deja_elegir_otro_documento() {
        openTool("Firmar PDF")
        rule.onNodeWithTag("aplicar").assertIsNotEnabled()
        rule.onNodeWithText("Notas.pdf").performClick()
        rule.onNodeWithText("Continuar").performClick()
        waitText("Página 1 de 2")
        rule.onNodeWithContentDescription("Atrás").performClick()
        waitText("Elige el PDF que deseas firmar")
        rule.onNodeWithText("Informe.pdf").performClick()
        rule.onNodeWithText("Continuar").performClick()
        waitText("Página 1 de 3")
    }

    @Test
    fun visualizar_desde_funciones() {
        openTool("Visualizar PDF")
        rule.onNodeWithText("Notas.pdf").performClick()
        apply()
        waitText("1 de 2")
    }

    /* ---------- Cámara ---------- */

    @Test
    fun camara_toma_fotos_y_crea_el_pdf() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        rule.onNodeWithText("Cámara").performClick()
        waitText("Apunta al documento y toma la foto")
        Thread.sleep(2500) // la cámara tarda en abrirse
        rule.onNodeWithTag("obturador").performClick()
        waitText("1 página capturada", 30_000)
        rule.onNodeWithTag("obturador").performClick()
        waitText("2 páginas capturadas", 30_000)
        rule.onNodeWithText("Crear PDF (2)").performClick()
        waitText("PDF creado", 60_000)
        waitText("1 de 2")
        assertEquals("todavía no se guarda nada", 3, docs.listFiles()!!.size)

        // Descartar el PDF no borra las fotos
        rule.onNodeWithContentDescription("Atrás").performClick()
        waitText("Las fotos siguen en la cámara", substring = true)
        rule.onNodeWithText("Descartar").performClick()
        waitText("2 páginas capturadas")
        assertEquals(0, drafts())
        rule.onNodeWithText("Crear PDF (2)").performClick()
        waitText("PDF creado", 60_000)
        scenario.recreate() // girar el teléfono no lo pierde
        waitText("PDF creado")
        keep()
        rule.waitUntil(5_000) { CameraPhotos.dir(context).listFiles()!!.isEmpty() }
        rule.onNodeWithText("Abrir PDF").performClick()
        waitText("Editar")
        rule.onNodeWithContentDescription("Atrás").performClick()
        waitText("Apunta al documento y toma la foto")
        val created = docs.listFiles()!!.single { it.name.startsWith("Escaneo_") }
        assertEquals(2, PdfOps.pageCount(created))
        assertTrue("el PDF debe contener las fotos", created.length() > 20_000)
    }

    @Test
    fun camara_quita_solo_la_foto_elegida() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        rule.onNodeWithText("Cámara").performClick()
        waitText("Apunta al documento y toma la foto")
        Thread.sleep(2500)
        for (n in 1..3) {
            rule.onNodeWithTag("obturador").performClick()
            waitText(countOf(n, "página capturada", "páginas capturadas"), 30_000)
        }
        fun photos() = CameraPhotos.dir(context).listFiles()!!.map { it.name }.sorted()
        val before = photos()
        assertEquals(3, before.size)

        rule.onNodeWithText("Descartar").performClick() // con varias fotos, pregunta antes
        waitText("¿Descartar las 3 fotos?")
        rule.onNodeWithText("Cancelar").performClick()

        rule.onNodeWithTag("foto_2").performClick()
        waitText("Foto 2 de 3")
        rule.onNodeWithText("Quitar esta foto").performClick()
        waitText("Foto 2 de 2")
        assertEquals("solo se borra la segunda", listOf(before[0], before[2]), photos())
        rule.onNodeWithContentDescription("Volver a la cámara").performClick()
        waitText("Crear PDF (2)")

        rule.onNodeWithTag("foto_1").performClick()
        waitText("Foto 1 de 2")
        rule.onNodeWithText("Quitar esta foto").performClick()
        waitText("Foto 1 de 1")
        rule.onNodeWithText("Quitar esta foto").performClick() // al quitar la última vuelve a la cámara
        waitText("Apunta al documento y toma la foto")
        assertEquals(0, photos().size)
    }

    @Test
    fun camara_conserva_las_fotos_al_cambiar_de_pestana_y_al_cerrar() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        rule.onNodeWithText("Cámara").performClick()
        waitText("Apunta al documento y toma la foto")
        Thread.sleep(2500)
        for (n in 1..2) {
            rule.onNodeWithTag("obturador").performClick()
            waitText(countOf(n, "página capturada", "páginas capturadas"), 30_000)
        }
        rule.onNodeWithText("Ajustes").performClick()
        waitText("Tema")
        rule.onNodeWithText("Cámara").performClick()
        waitText("2 páginas capturadas")

        scenario.close()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitText("Informe.pdf")
        rule.onNodeWithText("Cámara").performClick()
        waitText("2 páginas capturadas")
        rule.onNodeWithText("Crear PDF (2)").performClick()
        waitText("PDF creado", 60_000)
        assertEquals("sin guardar, las fotos siguen", 2, CameraPhotos.dir(context).listFiles()!!.size)
        keep()
        rule.waitUntil(5_000) { CameraPhotos.dir(context).listFiles()!!.isEmpty() }
        rule.onNodeWithContentDescription("Atrás").performClick() // ya está guardado: vuelve sin preguntar
        waitText("Apunta al documento y toma la foto")
        assertEquals("al guardar el PDF ya no quedan fotos sueltas", 0, CameraPhotos.dir(context).listFiles()!!.size)
    }

    /* ---------- Escáner ---------- */

    /** Entrega a la app un PDF como lo hace el escáner de Google, que no se puede manejar desde aquí. */
    private fun scan(pages: Int) {
        val pdf = TestPdfs.make(outside("Escaner.pdf"), pages, "ESCANEO")
        scenario.onActivity { ViewModelProvider(it)[CaptureState::class.java].scanned(PdfLibrary(context), android.net.Uri.fromFile(pdf)) }
        waitText("Documento escaneado")
    }

    private fun relaunch() {
        scenario.close()
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @Test
    fun escaneo_se_revisa_y_se_guarda() {
        scan(2)
        waitText("1 de 2")
        assertFalse("ocupa toda la pantalla", exists("Funciones"))
        assertEquals("todavía no se guarda nada", 3, docs.listFiles()!!.size)
        relaunch() // cerrar la app no pierde el escaneo
        waitText("Documento escaneado")
        keep()
        val saved = docs.listFiles()!!.single { it.name.startsWith("Escaneo_") }
        assertEquals(2, PdfOps.pageCount(saved))
        relaunch()
        waitText(saved.name)
        assertFalse("ya guardado, no vuelve a salir", exists("Documento escaneado"))
        rule.waitUntil(5_000) { CaptureState.scansDir(context).listFiles().orEmpty().isEmpty() }
    }

    @Test
    fun escaneo_descartado_no_deja_nada() {
        scan(1)
        rule.onNodeWithContentDescription("Atrás").performClick()
        waitText("tendrás que volver a escanear", substring = true)
        rule.onNodeWithText("Descartar").performClick()
        waitText("Mis documentos")
        assertEquals(3, docs.listFiles()!!.size)
        assertEquals(0, CaptureState.scansDir(context).walk().count { it.isFile })
        scan(2)
        keep()
        rule.onNodeWithText("Abrir PDF").performClick()
        waitText("Editar")
        rule.onNodeWithContentDescription("Atrás").performClick()
        waitText("Mis documentos")
    }

    /* ---------- Lista corta de documentos ---------- */

    /** Doce PDF, "Doc 12" el más reciente; los tres de siempre quedan como los más antiguos. */
    private fun manyDocs() {
        scenario.close()
        val now = System.currentTimeMillis()
        docs.listFiles()!!.forEach { it.setLastModified(now - 90_000_000) }
        for (n in 1..12) TestPdfs.make(file("Doc $n.pdf"), 1, "DOC$n").setLastModified(now - (12 - n) * 60_000)
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitText("Doc 12.pdf")
    }

    @Test
    fun herramientas_muestran_cinco_recientes_y_ver_todos_busca() {
        manyDocs()
        openTool("Dividir PDF")
        for (n in 8..12) assertTrue("falta Doc $n", exists("Doc $n.pdf"))
        assertFalse(exists("Doc 7.pdf"))
        rule.onNodeWithText("Ver todos (15)").performClick()
        waitText("Mis documentos")
        rule.onNodeWithTag("buscar_todos").performTextInput("informe")
        waitText("Informe.pdf")
        rule.onNodeWithText("Informe.pdf").performClick()
        rule.waitUntil(5_000) { !exists("Mis documentos") }
        assertTrue("el elegido queda a la vista aunque no sea reciente", exists("Informe.pdf"))
        rule.onNodeWithTag("campo_rangos").performTextInput("1-2")
        apply()
        waitText("Informe_parte_1-2.pdf")
        keep()
        assertEquals(2, pages("Informe_parte_1-2.pdf"))
    }

    @Test
    fun unir_eligiendo_varios_desde_ver_todos() {
        manyDocs()
        openTool("Unir PDF")
        rule.onNodeWithText("Doc 12.pdf").performClick()
        rule.onNodeWithText("Ver todos (15)").performClick()
        rule.onNodeWithTag("buscar_todos").performTextInput("Notas")
        rule.waitUntil(5_000) { exists("Notas.pdf") }
        rule.onNodeWithText("Notas.pdf").performClick()
        rule.onNodeWithText("Listo (2)").performClick()
        rule.waitUntil(5_000) { !exists("Mis documentos") }
        applyMerge()
        waitText("Doc 12_unido.pdf")
        val t = text("Doc 12_unido.pdf")
        assertTrue(t.indexOf("DOC12 pagina 1") in 0 until t.indexOf("NOTAS pagina 1"))
    }

    /* ---------- Abrir con ---------- */

    private fun openFromOutside(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf").setPackage(context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
        Thread.sleep(1_500) // mientras cambia de pantalla no hay interfaz que consultar
    }

    @Test
    fun abrir_con_guarda_una_copia_y_no_la_repite() {
        val outside = TestPdfs.make(File(context.cacheDir, "pruebas/Recibido.pdf"), 4, "RECIBIDO")
        openFromOutside(outside)
        waitText("1 de 4")
        assertEquals(4, pages("Recibido.pdf"))
        rule.onNodeWithContentDescription("Atrás").performClick()
        waitText("Mis documentos")

        openFromOutside(outside)
        waitText("1 de 4")
        assertEquals("no debe duplicar el mismo PDF", 4, docs.listFiles()!!.size)
    }

    @Test
    fun abrir_con_rechaza_lo_que_no_es_pdf() {
        val fake = File(context.cacheDir, "pruebas/falso.pdf").apply { parentFile!!.mkdirs(); writeText("hola") }
        openFromOutside(fake)
        Thread.sleep(2_000)
        assertEquals(3, docs.listFiles()!!.size)
        waitText("Mis documentos")
    }

    /* ---------- Reconocer texto ---------- */

    @Test
    fun reconocer_texto_lo_muestra_y_crea_un_pdf_con_texto() {
        scenario.close()
        PdfOps.imagesToPdf(1, file("Hoja.pdf")) { TestPdfs.scannedPage("Contrato de alquiler", "La renta mensual es 850 soles") }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitText("Hoja.pdf")
        openTool("Reconocer texto")
        rule.onNodeWithText("Hoja.pdf").performClick()
        rule.onNodeWithText("Reconocer 1 página").performClick()
        waitText("Texto reconocido", 60_000)
        waitText("renta mensual es 850", substring = true)
        rule.onNodeWithText("Copiar").performClick()
        rule.waitForIdle()

        rule.onNodeWithTag("crear_pdf_texto").performClick()
        waitText("PDF con texto", 60_000)
        rule.onNodeWithContentDescription("Atrás").performClick()
        rule.onNodeWithText("Descartar").performClick()
        waitText("Texto reconocido") // el texto sigue ahí
        rule.onNodeWithTag("crear_pdf_texto").performClick()
        waitText("PDF con texto", 60_000)
        keep()
        assertTrue(text("Hoja_texto.pdf").contains("renta mensual es 850"))
        assertEquals("el original no cambia", "", text("Hoja.pdf").trim())
    }

    @Test
    fun reconocer_texto_usa_el_que_ya_trae_el_pdf() {
        openTool("Reconocer texto")
        rule.onNodeWithText("Informe.pdf").performClick()
        rule.onNodeWithText("Reconocer 3 páginas").performClick()
        waitText("INFORME pagina 1", 60_000, substring = true)
        waitText("Este PDF ya tiene texto", substring = true)
        rule.onNodeWithContentDescription("Atrás").performClick()
        waitText("Elige el PDF que deseas leer")

        // Sin nada que leer lo explica
        rule.onNodeWithText("Fotos.pdf").performClick()
        rule.onNodeWithTag("aplicar").performClick()
        waitText("Texto reconocido", 60_000)
    }

    /* ---------- Archivos ---------- */

    private val phone = File(Environment.getExternalStorageDirectory(), "Download/VicPruebas")

    /** Deja documentos en Descargas, da el permiso y abre la pestaña con solo esos a la vista. */
    private fun openFiles() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("appops set ${context.packageName} MANAGE_EXTERNAL_STORAGE allow").use { pipe ->
                ParcelFileDescriptor.AutoCloseInputStream(pipe).use { it.readBytes() }
            }
        rule.waitUntil(5_000) { Environment.isExternalStorageManager() }
        phone.deleteRecursively()
        phone.mkdirs()
        TestPdfs.make(File(phone, "vicprueba práctica.pdf"), 3, "PRACTICA")
        File(phone, "vicprueba tarea.docx").writeText("texto")
        File(phone, "vicprueba roto.pdf").writeText("esto no es un PDF")
        rule.onNodeWithText("Archivos").performClick()
        waitText("Todas las carpetas")
        rule.onNodeWithTag("buscar_archivos").performTextInput("vicprueba")
        waitText("3 resultados")
    }

    @Test
    fun archivos_busca_y_filtra_los_del_telefono() {
        try {
            openFiles()
            rule.onNodeWithTag("buscar_archivos").performTextReplacement("PRACTICA vicprueba") // sin tilde y en otro orden
            waitText("1 resultado")
            rule.onNodeWithText("vicprueba práctica.pdf").assertIsDisplayed()
            rule.onNodeWithTag("buscar_archivos").performTextReplacement("vicprueba")
            rule.onNodeWithText("Word").performClick()
            waitText("1 resultado")
            rule.onNodeWithText("vicprueba tarea.docx").assertIsDisplayed()
            rule.onNodeWithText("Excel").performClick()
            waitText("No hay archivos que coincidan.")
            rule.onNodeWithText("PDF").performClick()
            waitText("2 resultados")

            // Lo elegido sigue ahí al volver de otra pestaña
            rule.onNodeWithText("Ajustes").performClick()
            waitText("Tema")
            rule.onNodeWithText("Archivos").performClick()
            waitText("2 resultados")
        } finally {
            phone.deleteRecursively()
        }
    }

    @Test
    fun archivos_muestra_lo_que_cabe_y_ver_mas_el_resto() {
        try {
            openFiles()
            repeat(12) { i -> File(phone, "largo ${i + 10}.csv").writeText("a,b") }
            rule.onNodeWithTag("buscar_archivos").performTextReplacement("")
            rule.onNodeWithText("Ajustes").performClick()
            waitText("Tema")
            rule.onNodeWithText("Archivos").performClick() // al volver se buscan los nuevos
            rule.onNodeWithText("Excel").performClick()
            rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("ver_mas")).fetchSemanticsNodes().isNotEmpty() }
            fun rows() = rule.onAllNodes(hasText("largo", substring = true)).fetchSemanticsNodes().size
            val before = rows()
            assertTrue("se ven $before", before in 3..11)
            rule.onNodeWithTag("ver_mas").performClick()
            waitText("Ver menos")
            rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("ver_mas")).fetchSemanticsNodes().isEmpty() }
            rule.onNodeWithText("Ver menos").performClick()
            rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("ver_mas")).fetchSemanticsNodes().isNotEmpty() }
        } finally {
            phone.deleteRecursively()
        }
    }

    @Test
    fun archivos_abre_y_usa_un_pdf_sin_tocar_el_original() {
        try {
            openFiles()
            val original = File(phone, "vicprueba práctica.pdf")
            val before = original.readBytes()
            rule.onNodeWithText(original.name).performClick()
            waitText("1 de 3")
            assertEquals("verlo no lo importa", 3, docs.listFiles()!!.size)
            rule.onNodeWithText("Usar en una función").performClick()
            rule.onNodeWithText("Rotar páginas").performClick()
            waitText("Rotar", substring = true)
            rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("anadidos")).fetchSemanticsNodes().isNotEmpty() }
            apply()
            waitText("Guardar en la app", 60_000)
            keep()
            assertEquals(4, docs.listFiles()!!.size)
            assertTrue("el original no cambia", before.contentEquals(original.readBytes()))
            rule.onNodeWithText("Abrir PDF").performClick()
            waitText("Editar") // el nuevo sí se puede editar
            rule.onNodeWithContentDescription("Atrás").performClick()
            waitText("Usar en una función")
            rule.onNodeWithContentDescription("Atrás").performClick()
            waitText("3 resultados")
            rule.onNodeWithContentDescription("Opciones de ${original.name}").performClick()
            rule.onNodeWithText("Guardar en VicScanner").performClick()
            rule.waitUntil(10_000) { file(original.name).exists() }
            rule.waitForIdle()

            rule.onNodeWithText("vicprueba roto.pdf").performClick()
            Thread.sleep(1_500)
            waitText("3 resultados") // un PDF dañado avisa y vuelve a la lista
        } finally {
            phone.deleteRecursively()
        }
    }

    @Test
    fun archivos_renombra_y_elimina_del_telefono() {
        try {
            openFiles()
            rule.onNodeWithContentDescription("Opciones de vicprueba tarea.docx").performClick()
            rule.onNodeWithText("Renombrar").performClick()
            rule.onNodeWithTag("campo_renombrar").performTextReplacement("vicprueba final")
            rule.onNodeWithText("Guardar").performClick()
            waitText("vicprueba final.docx")
            assertTrue(File(phone, "vicprueba final.docx").exists())
            assertFalse(File(phone, "vicprueba tarea.docx").exists())

            rule.onNodeWithContentDescription("Opciones de vicprueba final.docx").performClick()
            rule.onNodeWithText("Eliminar").performClick()
            waitText("Eliminar del teléfono")
            rule.onNodeWithText("Cancelar").performClick()
            assertTrue("cancelar no borra nada", File(phone, "vicprueba final.docx").exists())
            rule.onNodeWithContentDescription("Opciones de vicprueba final.docx").performClick()
            rule.onNodeWithText("Eliminar").performClick()
            rule.onNode(hasText("Eliminar") and hasAnyAncestor(isDialog())).performClick()
            waitText("2 resultados")
            assertFalse(File(phone, "vicprueba final.docx").exists())
        } finally {
            phone.deleteRecursively()
        }
    }

    @Test
    fun camara_desaparece_en_cuanto_se_cambia_de_pestana() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        rule.onNodeWithText("Cámara").performClick()
        waitText("Apunta al documento y toma la foto")
        Thread.sleep(2_000)
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Ajustes").performClick()
        repeat(5) { rule.mainClock.advanceTimeByFrame() } // unos 80 ms
        assertTrue("ya se ve la otra pestaña", exists("Tema"))
        assertFalse("la cámara sigue de fondo", exists("Apunta al documento y toma la foto"))
        rule.mainClock.autoAdvance = true
    }

    /* ---------- Ajustes ---------- */

    @Test
    fun novedades_muestra_la_version_actual() {
        assertEquals("falta la entrada de esta versión en Changelog.kt", BuildConfig.VERSION_NAME, releases.first().version)
        rule.onNodeWithText("Ajustes").performClick()
        waitText("VicScanner ${BuildConfig.VERSION_NAME}", substring = true)
        rule.onNodeWithText("Novedades").performScrollTo().performClick()
        waitText(releases.first().title)
        rule.onNodeWithText("Actual").assertIsDisplayed()
    }

    @Test
    fun ajustes_comparte_la_app() {
        var sent: Intent? = null
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action != Intent.ACTION_CHOOSER) return null
                @Suppress("DEPRECATION")
                sent = intent.getParcelableExtra(Intent.EXTRA_INTENT)
                return Instrumentation.ActivityResult(Activity.RESULT_OK, null)
            }
        }
        val old = File(context.cacheDir, "app/VicScanner-1.0.apk").apply { parentFile!!.mkdirs(); writeText("vieja") }
        rule.onNodeWithText("Ajustes").performClick()
        waitText("Tema")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.addMonitor(monitor)
        try {
            rule.onNodeWithText("Compartir VicScanner").performScrollTo().performClick()
            rule.waitUntil(20_000) { sent != null }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
        assertEquals(Intent.ACTION_SEND, sent!!.action)
        assertEquals("application/vnd.android.package-archive", sent!!.type)
        @Suppress("DEPRECATION")
        val uri = sent!!.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)!!
        assertEquals("VicScanner-${BuildConfig.VERSION_NAME}.apk", PdfLibrary.displayName(context, uri))
        // Lo que recibe la otra app es el mismo APK instalado, completo
        val installed = File(context.applicationInfo.sourceDir)
        val same = context.contentResolver.openInputStream(uri)!!.buffered().use { a ->
            installed.inputStream().buffered().use { b ->
                val x = ByteArray(1 shl 16)
                val y = ByteArray(1 shl 16)
                val da = java.io.DataInputStream(b)
                var ok = true
                while (ok) {
                    val n = a.read(x)
                    if (n < 0) { ok = b.read() < 0; break }
                    da.readFully(y, 0, n)
                    ok = (0 until n).all { x[it] == y[it] }
                }
                ok
            }
        }
        assertTrue("el APK enviado no es igual al instalado", same)
        assertFalse("queda la copia de otra versión", old.exists())
        waitText("Envía la app a otra persona", substring = true)
    }

    @Test
    fun ajustes_guarda_tema_y_calidad() {
        rule.onNodeWithText("Ajustes").performClick()
        waitText("Tema")
        rule.onNodeWithText("Oscuro").performScrollTo().performClick()
        rule.onNodeWithText("Baja").performScrollTo().performClick()
        rule.waitForIdle()
        val sp = context.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
        assertEquals("DARK", sp.getString("theme", null))
        assertEquals("LOW", sp.getString("quality", null))
        waitText("3 documentos · ", 5_000, substring = true)
    }
}
