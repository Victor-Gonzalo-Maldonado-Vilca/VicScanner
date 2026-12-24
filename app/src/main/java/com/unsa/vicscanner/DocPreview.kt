package com.unsa.vicscanner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.unsa.vicscanner.data.PdfDoc

/** Vista previa en grande de un PDF de la lista, con su nombre completo. */
@Composable
fun DocPreview(doc: PdfDoc, chosen: Boolean, onToggle: () -> Unit, onDismiss: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface, modifier = Modifier.testTag("vista_previa")) {
            Column(Modifier.padding(top = 18.dp, bottom = 8.dp)) {
                Text(doc.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 18.dp))
                Text(
                    if (doc.locked) "Protegido con contraseña · ${doc.size} · ${doc.date}"
                    else "${doc.pages} pág. · ${doc.size} · ${doc.date}",
                    fontSize = 13.sp,
                    color = muted,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
                val pager = rememberPagerState { doc.pages.coerceAtLeast(1) }
                HorizontalPager(
                    state = pager,
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    pageSpacing = 12.dp,
                    modifier = Modifier.weight(1f, fill = false).padding(vertical = 12.dp),
                ) { page ->
                    PdfThumb(
                        file = doc.file,
                        page = page,
                        widthPx = 900,
                        locked = doc.locked,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).aspectRatio(0.72f, matchHeightConstraintsFirst = true),
                    )
                }
                if (doc.pages > 1) Text(
                    "${pager.currentPage + 1} de ${doc.pages}",
                    fontSize = 13.sp,
                    color = muted,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cerrar") }
                    TextButton(onClick = { onDismiss(); onToggle() }) { Text(if (chosen) "Quitar" else "Elegir") }
                }
            }
        }
    }
}
