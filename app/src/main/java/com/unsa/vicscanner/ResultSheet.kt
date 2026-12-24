package com.unsa.vicscanner

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unsa.vicscanner.data.PdfLibrary

/** Panel que sale al terminar: abrir, compartir o ver en Inicio el PDF creado. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultSheet(
    title: String,
    done: Done,
    library: PdfLibrary,
    onOpen: (String) -> Unit,
    onHome: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Outlined.CheckCircle, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(10.dp))
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(done.name, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            Text(done.detail, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(18.dp))
            PrimaryButton(
                "Abrir PDF",
                onClick = { onOpen(done.name) },
                icon = Icons.Outlined.Visibility,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Row {
                SecondaryButton(
                    "Compartir",
                    Icons.Outlined.Share,
                    { library.docs.firstOrNull { it.name == done.name }?.let { context.sharePdf(it.file) } },
                    Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                SecondaryButton("Ver en Inicio", Icons.Outlined.Home, onHome, Modifier.weight(1f))
            }
        }
    }
}
