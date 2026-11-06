package com.unsa.vicscanner

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unsa.vicscanner.ui.theme.Night
import com.unsa.vicscanner.ui.theme.Sky

/* ---------- Funciones PDF ---------- */
@Composable
fun ToolsScreen(padding: PaddingValues, onTool: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
        Text(
            "Herramientas PDF",
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(top = 16.dp, bottom = 16.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            items(pdfTools) { tool ->
                Card(
                    onClick = { onTool(tool.title) },
                    modifier = Modifier.fillMaxWidth().aspectRatio(1.05f),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                ) {
                    Column(
                        Modifier.fillMaxSize().padding(8.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(tool.icon, null, Modifier.size(52.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(tool.title, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

/* ---------- Cámara ---------- */
@Composable
fun CameraScreen(padding: PaddingValues, onSoon: (String) -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xFF1B242D)).padding(padding)) {
        Text(
            "Apunta al documento",
            color = Color.White,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 24.dp),
        )
        // Guía de encuadre del documento
        Canvas(Modifier.align(Alignment.Center).fillMaxWidth(0.78f).aspectRatio(0.72f)) {
            drawRoundRect(
                color = Sky,
                topLeft = Offset.Zero,
                size = Size(size.width, size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(24f, 24f),
                style = Stroke(width = 6f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(28f, 18f))),
            )
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 28.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { onSoon("Galería") }) {
                Icon(Icons.Outlined.PhotoLibrary, "Galería", tint = Color.White, modifier = Modifier.size(32.dp))
            }
            Box(
                Modifier.size(76.dp)
                    .border(4.dp, Color.White, CircleShape)
                    .padding(6.dp)
                    .background(Sky, CircleShape)
                    .clickable { onSoon("Tomar foto") },
            )
            IconButton(onClick = { onSoon("Flash") }) {
                Icon(Icons.Outlined.FlashOn, "Flash", tint = Color.White, modifier = Modifier.size(32.dp))
            }
        }
    }
}

/* ---------- Ajustes ---------- */
@Composable
fun SettingsScreen(padding: PaddingValues) {
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 8.dp)) {
        Text(
            "Ajustes",
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 8.dp),
        )
        ListItem(headlineContent = { Text("Tema") }, supportingContent = { Text("Automático (sigue al sistema)") })
        HorizontalDivider()
        ListItem(headlineContent = { Text("Calidad de escaneo") }, supportingContent = { Text("Alta") })
        HorizontalDivider()
        ListItem(headlineContent = { Text("Acerca de VicScanner") }, supportingContent = { Text("Versión 1.0") })
    }
}

/* ---------- Visor de PDF ---------- */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(doc: PdfDoc, onBack: () -> Unit, onShare: () -> Unit, onSoon: (String) -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        topBar = {
            TopAppBar(
                title = { Text(doc.name, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Atrás") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Night,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                ),
            )
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    listOf("Editar", "Firmar", "Anotar").forEach { label ->
                        FilledTonalButton(onClick = { onSoon(label) }) { Text(label) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onShare,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Outlined.Share, null)
                    Spacer(Modifier.size(8.dp))
                    Text("Compartir PDF", fontWeight = FontWeight.SemiBold)
                }
            }
        },
    ) { inner ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(List(doc.pages) { it }) { index, _ ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PagePlaceholder(seed = doc.id * 10 + index, modifier = Modifier.fillMaxWidth().aspectRatio(0.72f))
                    Text(
                        "${index + 1} de ${doc.pages}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}
