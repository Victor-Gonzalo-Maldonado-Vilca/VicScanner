package com.unsa.vicscanner

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.unsa.vicscanner.ui.theme.VicScannerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VicScannerTheme {
                VicScannerApp()
            }
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Inicio", Icons.Outlined.Home),
    Tab("camera", "Cámara", Icons.Outlined.CameraAlt),
    Tab("tools", "Funciones PDF", Icons.Outlined.PictureAsPdf),
    Tab("settings", "Ajustes", Icons.Outlined.Settings),
)

@Composable
fun VicScannerApp() {
    val nav = rememberNavController()
    val context = LocalContext.current
    val docs = remember { mutableStateListOf(*sampleDocs.toTypedArray()) }
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val showBars = route in tabs.map { it.route }

    val soon: (String) -> Unit = { name ->
        Toast.makeText(context, "$name: próximamente", Toast.LENGTH_SHORT).show()
    }
    val share: (PdfDoc) -> Unit = { doc ->
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Documento: ${doc.name}")
        }
        context.startActivity(Intent.createChooser(send, "Compartir PDF"))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { if (showBars) BottomBar(nav, route) },
        floatingActionButton = {
            if (route == "home") {
                FloatingActionButton(onClick = { navigateTab(nav, "camera") }) {
                    Icon(Icons.Outlined.CameraAlt, "Escanear")
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = "home") {
            composable("home") {
                HomeScreen(
                    docs = docs,
                    padding = padding,
                    onOpen = { nav.navigate("viewer/${it.id}") },
                    onRename = { doc, newName ->
                        val i = docs.indexOfFirst { it.id == doc.id }
                        if (i >= 0) docs[i] = doc.copy(name = newName)
                    },
                    onDelete = { doc -> docs.removeAll { it.id == doc.id } },
                    onTakePhoto = { navigateTab(nav, "camera") },
                    onSoon = soon,
                )
            }
            composable("camera") { CameraScreen(padding, soon) }
            composable("tools") {
                ToolsScreen(padding) { title ->
                    if (title == "Visualizar PDF") navigateTab(nav, "home") else soon(title)
                }
            }
            composable("settings") { SettingsScreen(padding) }
            composable(
                "viewer/{id}",
                arguments = listOf(navArgument("id") { type = NavType.IntType }),
            ) { entry ->
                val id = entry.arguments?.getInt("id")
                val doc = docs.firstOrNull { it.id == id }
                if (doc == null) {
                    LaunchedEffect(Unit) { nav.popBackStack() }
                } else {
                    ViewerScreen(doc, onBack = { nav.popBackStack() }, onShare = { share(doc) }, onSoon = soon)
                }
            }
        }
    }
}

@Composable
private fun BottomBar(nav: NavHostController, current: String?) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        tabs.forEach { tab ->
            NavigationBarItem(
                selected = current == tab.route,
                onClick = { navigateTab(nav, tab.route) },
                icon = { Icon(tab.icon, tab.label) },
                label = { Text(tab.label, maxLines = 1) },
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
