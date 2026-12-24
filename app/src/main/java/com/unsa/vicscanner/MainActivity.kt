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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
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
import com.unsa.vicscanner.data.CameraPhotos
import com.unsa.vicscanner.data.Images
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.PdfOps
import com.unsa.vicscanner.data.Prefs
import com.unsa.vicscanner.data.ThemeMode
import com.unsa.vicscanner.ui.theme.VicScannerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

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
    val photos = remember { CameraPhotos(context.applicationContext) }
    LaunchedEffect(Unit) { library.refresh() }

    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val showBars = route in tabs.map { it.route }

    // Iconos de la barra de estado: blancos sobre la cámara y el visor (fondo oscuro siempre) y en tema oscuro
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val lightStatusIcons = darkTheme || route == "camera" || route == "viewer/{name}"
    SideEffect {
        context.findActivity()?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !lightStatusIcons
        }
    }
    val openViewer: (String) -> Unit = { name -> nav.navigate("viewer/${Uri.encode(name)}") }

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
            if (pdf != null) scope.launch(Dispatchers.Main) {
                try {
                    val file = library.importUri(pdf.uri, PdfLibrary.timestampName("Escaneo"))
                    library.refresh()
                    context.toast("Escaneo guardado (${pdf.pageCount} página(s))")
                    openViewer(file.name)
                } catch (e: Exception) {
                    context.toast("No se pudo guardar el escaneo: ${e.message}")
                }
            }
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
                    context.toast("El escáner de Google no está disponible: ${it.message}. Usa la pestaña Cámara.")
                }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { if (showBars) BottomBar(nav, route) },
        floatingActionButton = {
            if (route == "home") {
                FloatingActionButton(
                    onClick = { navigateTab(nav, "camera") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(Icons.Outlined.CameraAlt, "Abrir cámara")
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = "home") {
            composable("home") {
                HomeScreen(
                    library = library,
                    padding = padding,
                    onOpen = openViewer,
                    onCamera = { navigateTab(nav, "camera") },
                    onScan = startScan,
                    onImages = { nav.navigate("tool/${Tool.IMAGES.id}") },
                )
            }
            composable("camera") {
                CameraScreen(padding, library, photos, scope, prefs.quality, onCreated = { name ->
                    // Si mientras tanto se pasó a otra pestaña, no se interrumpe lo que se está haciendo
                    if (nav.currentDestination?.route == "camera") openViewer(name)
                })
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
                "tool/{id}?doc={doc}",
                arguments = listOf(
                    navArgument("doc") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                val tool = Tool.byId(entry.arguments?.getString("id"))
                if (tool == null) {
                    LaunchedEffect(Unit) { nav.popBackStack() }
                } else if (tool == Tool.MERGE) {
                    MergeScreen(
                        library = library,
                        quality = prefs.quality,
                        onBack = { nav.popBackStack() },
                        onOpen = { name ->
                            nav.popBackStack()
                            openViewer(name)
                        },
                        onHome = {
                            nav.popBackStack()
                            navigateTab(nav, "home")
                        },
                    )
                } else if (tool == Tool.SPLIT) {
                    SplitScreen(
                        library = library,
                        onBack = { nav.popBackStack() },
                        onOpen = { name ->
                            nav.popBackStack()
                            openViewer(name)
                        },
                        onHome = {
                            nav.popBackStack()
                            navigateTab(nav, "home")
                        },
                    )
                } else {
                    ToolScreen(
                        tool = tool,
                        preselected = entry.arguments?.getString("doc"),
                        library = library,
                        quality = prefs.quality,
                        onBack = { nav.popBackStack() },
                        onOpen = { name ->
                            nav.popBackStack()
                            openViewer(name)
                        },
                        onHome = {
                            nav.popBackStack()
                            navigateTab(nav, "home")
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomBar(nav: NavHostController, current: String?) {
    val colors = MaterialTheme.colorScheme
    val line = colors.outlineVariant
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
                label = { Text(tab.label, maxLines = 1) },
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
