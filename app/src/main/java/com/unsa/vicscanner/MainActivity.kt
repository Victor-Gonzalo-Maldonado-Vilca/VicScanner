package com.unsa.vicscanner

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.withResumed
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.unsa.vicscanner.data.Images
import com.unsa.vicscanner.data.PdfDoc
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import com.unsa.vicscanner.data.PdfRender
import com.unsa.vicscanner.data.Prefs
import com.unsa.vicscanner.data.ThemeMode
import com.unsa.vicscanner.ui.theme.VicScannerTheme
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    /** PDF recibido con "Abrir con" que falta mostrar. */
    private var pendingOpen by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_OPEN)?.let { pendingOpen = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) pendingOpen = intent.getStringExtra(EXTRA_OPEN)
        PdfOps.init(this)
        PdfLibrary.clearUnlocked(this)
        if (savedInstanceState == null) Images.clearTemp(this)
        enableEdgeToEdge()
        setContent {
            val prefs = remember { Prefs(applicationContext) }
            val dark = when (prefs.theme) {
                ThemeMode.AUTO -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            VicScannerTheme(darkTheme = dark) {
                VicScannerApp(prefs, pendingOpen, onOpened = { pendingOpen = null })
            }
        }
    }

    companion object {
        const val EXTRA_OPEN = "abrir"
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Inicio", Icons.Outlined.Home),
    Tab("files", "Archivos", Icons.Outlined.Folder),
    Tab("camera", "Cámara", Icons.Outlined.CameraAlt),
    Tab("tools", "Funciones", Icons.Outlined.PictureAsPdf),
    Tab("settings", "Ajustes", Icons.Outlined.Settings),
)

@Composable
fun VicScannerApp(prefs: Prefs, pendingOpen: String?, onOpened: () -> Unit) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val library = remember { PdfLibrary(context.applicationContext) }
    val captures = viewModel<CaptureState>()
    val files = viewModel<FilesState>()
    LaunchedEffect(Unit) { library.refresh() }

    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    // El resultado de la cámara o del escáner ocupa toda la pantalla, como en las herramientas
    val result = when (route) {
        "home" -> captures.fromScanner
        "camera" -> captures.fromCamera
        else -> null
    }
    val showBars = route in tabs.map { it.route } && result == null

    // Iconos de la barra de estado: blancos sobre la cámara (fondo oscuro siempre) y en tema oscuro
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val lightStatusIcons = darkTheme || (route == "camera" && result == null)
    SideEffect {
        context.findActivity()?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !lightStatusIcons
        }
    }
    val openViewer: (String) -> Unit = { name -> nav.navigate("viewer/${Uri.encode(name)}") }

    val openTool: (Tool, File) -> Unit = { tool, file -> nav.navigate("tool/${tool.id}?file=${Uri.encode(file.path)}") }
    val saveToLibrary: (File) -> Unit = { file ->
        scope.launch(Dispatchers.Main) {
            try {
                val (saved, isNew) = library.importOrReuse(Uri.fromFile(file), file.name)
                library.refresh()
                context.toast(if (isNew) "Guardado en Mis documentos" else "Ya lo tenías en Mis documentos: ${saved.name}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                context.toast(failure("No se pudo guardar", e))
            }
        }
    }

    val ready = route != null
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(pendingOpen, ready) {
        if (pendingOpen != null && ready) {
            library.refresh()
            // Cambiar de pantalla mientras la app se está cerrando haría fallar la navegación
            lifecycle.withResumed {
                if (library.docs.any { it.name == pendingOpen }) openViewer(pendingOpen)
                onOpened()
            }
        }
    }

    // Escáner de documentos de Google (detecta bordes y endereza la hoja)
    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pdf = GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pdf
            if (pdf != null) captures.scanned(library, pdf.uri)
        }
    }
    val startScan: () -> Unit = {
        val activity = context.findActivity()
        if (activity != null) {
            val options = GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build()
            GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
                .addOnSuccessListener { scanLauncher.launch(IntentSenderRequest.Builder(it).build()) }
                .addOnFailureListener {
                    context.toast("El escáner de Google no está disponible ahora. Puedes usar la pestaña Cámara")
                }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { if (showBars) BottomBar(nav, route) },
    ) { padding ->
        NavHost(
            nav,
            startDestination = "home",
            enterTransition = { if (withCamera()) EnterTransition.None else fadeIn(tween(FADE)) },
            exitTransition = { if (withCamera()) ExitTransition.None else fadeOut(tween(FADE)) },
        ) {
            composable("home") {
                val draft = captures.fromScanner
                if (draft != null) {
                    LaunchedEffect(draft.settled) { if (draft.settled) captures.scannerSettled() }
                    CaptureResult(draft, library, captures, openViewer, onClose = captures::closeScanner)
                } else {
                    HomeScreen(
                        library = library,
                        padding = padding,
                        onOpen = openViewer,
                        onCamera = { navigateTab(nav, "camera") },
                        onScan = startScan,
                        onImages = { nav.navigate("tool/${Tool.IMAGES.id}") },
                    )
                }
            }
            composable("camera") {
                val draft = captures.fromCamera
                if (draft != null) {
                    LaunchedEffect(draft.settled) { if (draft.settled) captures.cameraSettled() }
                    CaptureResult(draft, library, captures, openViewer, onClose = captures::closeCamera)
                } else {
                    CameraScreen(padding, captures.photos, scope, onCreate = {
                        captures.createPdf(library, prefs.quality) {
                            // Si mientras tanto se pasó a otra pestaña, no se interrumpe lo que se está haciendo
                            if (nav.currentDestination?.route != "camera") context.toast("Tu PDF está listo en la pestaña Cámara")
                        }
                    })
                }
            }
            composable("files") { FilesScreen(files, padding, onOpenPdf = { nav.navigate("device?path=${Uri.encode(it.path)}") }, openTool, saveToLibrary) }
            composable("device?path={path}") { entry ->
                val file = remember { File(entry.arguments?.getString("path").orEmpty()) }
                DeviceViewer(
                    file,
                    library,
                    onBack = { nav.popBackStack() },
                    OutsideActions(onTool = { openTool(it, file) }, onSave = { saveToLibrary(file) }),
                )
            }
            composable("tools") {
                ToolsScreen(padding) { tool -> nav.navigate("tool/${tool.id}") }
            }
            composable("settings") { SettingsScreen(padding, prefs, library) }
            composable("viewer/{name}") { entry ->
                val name = entry.arguments?.getString("name")
                val doc = library.docs.firstOrNull { it.name == name }
                if (doc == null) {
                    LaunchedEffect(Unit) { nav.popBackStack() }
                } else {
                    ViewerScreen(
                        doc = doc,
                        library = library,
                        onBack = { nav.popBackStack() },
                        onSign = { nav.navigate("tool/${Tool.SIGN.id}?doc=${Uri.encode(doc.name)}") },
                    )
                }
            }
            composable(
                "tool/{id}?doc={doc}&file={file}",
                arguments = listOf(
                    navArgument("doc") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("file") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                val tool = Tool.byId(entry.arguments?.getString("id"))
                val incoming = remember { entry.arguments?.getString("file")?.let(::File) }
                val back: () -> Unit = { nav.popBackStack() }
                val open: (String) -> Unit = { name ->
                    nav.popBackStack()
                    openViewer(name)
                }
                val home: () -> Unit = {
                    // Desde "Archivos" se cierra también el visor: al volver a esa pestaña se ve la lista
                    if (incoming == null || !nav.popBackStack("files", inclusive = false)) nav.popBackStack()
                    navigateTab(nav, "home")
                }
                when (tool) {
                    null -> LaunchedEffect(Unit) { nav.popBackStack() }
                    Tool.MERGE -> MergeScreen(library, prefs.quality, incoming, back, open, home)
                    Tool.SPLIT -> SplitScreen(library, incoming, back, open, home)
                    Tool.OCR -> OcrScreen(library, incoming, back, open, home)
                    Tool.IMAGES -> ImagesScreen(library, prefs.quality, back, open, home)
                    Tool.SIGN -> SignScreen(entry.arguments?.getString("doc"), library, incoming, back, open, home)
                    Tool.VIEW, Tool.COMPRESS, Tool.ROTATE, Tool.PROTECT -> ToolScreen(tool, library, incoming, back, open, home)
                }
            }
        }
    }
}

/** Duración del cambio entre pantallas, en milisegundos. */
private const val FADE = 180

/** Al entrar o salir de la cámara no hay fundido: su imagen se quedaría un momento detrás de la otra pantalla. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.withCamera() =
    initialState.destination.route == "camera" || targetState.destination.route == "camera"

/** Visor de un PDF del teléfono, sin importarlo. */
@Composable
private fun DeviceViewer(file: File, library: PdfLibrary, onBack: () -> Unit, actions: OutsideActions) {
    val context = LocalContext.current
    val doc by produceState<PdfDoc?>(null, file) {
        val pages = withContext(Dispatchers.IO) {
            PdfRender.pageCount(file).takeIf { it > 0 || PdfOps.needsPassword(file) }
        }
        // Cambiar de pantalla solo se puede desde el hilo de la interfaz
        withContext(Dispatchers.Main) {
            if (pages != null) value = PdfDoc(file, file.lastModified(), file.length(), pages) else {
                context.toast(if (file.exists()) "Este PDF está dañado y no se puede abrir" else "El archivo ya no está en el teléfono")
                onBack()
            }
        }
    }
    doc?.let { ViewerScreen(it, library, onBack, onSign = {}, outside = actions) }
        ?: Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

/** Vista previa de lo capturado: al terminar se vuelve a la misma pestaña. */
@Composable
private fun CaptureResult(draft: Draft, library: PdfLibrary, captures: CaptureState, openViewer: (String) -> Unit, onClose: () -> Unit) {
    ResultScreen(
        draft,
        library,
        captures.viewModelScope,
        onOpen = { name ->
            onClose()
            openViewer(name)
        },
        onHome = onClose,
        onClose = onClose,
    )
}

@Composable
private fun BottomBar(nav: NavHostController, current: String?) {
    val colors = MaterialTheme.colorScheme
    val line = colors.outlineVariant
    // Con letra muy grande el nombre deja de crecer: son cinco pestañas y se cortaría
    val labelSize = with(LocalDensity.current) { minOf(12.sp.toPx(), 14.dp.toPx()).toSp() }
    NavigationBar(
        containerColor = colors.surface,
        tonalElevation = 0.dp,
        modifier = Modifier.drawWithContent {
            drawContent()
            drawLine(line, Offset.Zero, Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
        },
    ) {
        tabs.forEach { tab ->
            NavigationBarItem(
                selected = current == tab.route,
                onClick = { navigateTab(nav, tab.route) },
                icon = { Icon(tab.icon, null) },
                label = { Text(tab.label, fontSize = labelSize, softWrap = false, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.primary,
                    selectedTextColor = colors.primary,
                    indicatorColor = colors.primaryContainer,
                    unselectedIconColor = colors.onSurfaceVariant,
                    unselectedTextColor = colors.onSurfaceVariant,
                ),
            )
        }
    }
}

private fun navigateTab(nav: NavHostController, route: String) {
    nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
