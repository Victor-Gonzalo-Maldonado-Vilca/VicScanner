package com.unsa.vicscanner

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unsa.vicscanner.data.PdfLibrary
import com.unsa.vicscanner.data.Prefs
import com.unsa.vicscanner.data.ScanQuality
import com.unsa.vicscanner.data.ThemeMode

@Composable
fun SettingsScreen(padding: PaddingValues, prefs: Prefs, library: PdfLibrary) {
    var showChangelog by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
    ) {
        Text("Ajustes", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(vertical = 16.dp))

        Section("Tema")
        ThemeMode.entries.forEach { mode ->
            Option(mode.label, prefs.theme == mode) { prefs.updateTheme(mode) }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        Section("Calidad de las fotos en el PDF")
        ScanQuality.entries.forEach { q ->
            Option(q.label, prefs.quality == q) { prefs.updateQuality(q) }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        Section("Almacenamiento")
        val total = library.docs.sumOf { it.sizeBytes }
        Text(
            "${library.docs.size} documento(s) · ${total / 1024} KB. Se guardan solo en este dispositivo, dentro de la app.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        Section("Acerca de")
        Text("VicScanner ${BuildConfig.VERSION_NAME} · gratis y sin anuncios", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            Modifier.fillMaxWidth().clickable { showChangelog = true }.padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text("Novedades")
                Text(
                    "Lo que cambia en cada versión",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (showChangelog) ChangelogSheet(onDismiss = { showChangelog = false })
}

@Composable
private fun Section(title: String) {
    Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
}

@Composable
private fun Option(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label)
    }
}
