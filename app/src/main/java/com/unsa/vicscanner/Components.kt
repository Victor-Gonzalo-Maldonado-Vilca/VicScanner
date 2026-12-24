package com.unsa.vicscanner

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.system.ErrnoException
import android.system.OsConstants
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.unsa.vicscanner.data.PdfRender
import com.unsa.vicscanner.data.UserException
import java.io.File
import java.io.FileNotFoundException

/** Miniatura real de una página del PDF. */
@Composable
fun PdfThumb(
    file: File,
    page: Int,
    widthPx: Int,
    modifier: Modifier = Modifier,
    locked: Boolean = false,
    corner: Dp = 6.dp,
) {
    val version = file.lastModified() + file.length()
    val bitmap by produceState<Bitmap?>(null, file.absolutePath, version, page, widthPx, locked) {
        value = if (locked) null else PdfRender.page(file, page, widthPx)
    }
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(corner),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val bmp = bitmap
            when {
                locked -> Icon(Icons.Outlined.Lock, "Protegido", tint = Color(0xFF55637A), modifier = Modifier.size(22.dp))
                bmp != null -> Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** Título de las pantallas principales, con una línea que las explica. */
@Composable
fun ScreenTitle(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            title,
            fontSize = 26.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
        Text(subtitle, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Título de un apartado dentro de una pantalla. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.semantics { heading() },
    )
}

/** Título de las hojas que suben desde abajo y de las ventanas emergentes. */
@Composable
fun SheetTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.semantics { heading() },
    )
}

/** Ventana emergente con las dos respuestas abajo. Con [danger], la de confirmar va en rojo. */
@Composable
fun AppDialog(
    title: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    enabled: Boolean = true,
    danger: Boolean = false,
    dismiss: String? = "Cancelar",
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { SheetTitle(title) },
        text = content,
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = enabled,
                colors = ButtonDefaults.textButtonColors(contentColor = if (danger) colors.error else colors.primary),
            ) { Text(confirm) }
        },
        dismissButton = dismiss?.let { { TextButton(onClick = onDismiss) { Text(it) } } },
    )
}

/** Pregunta antes de perder algo. */
@Composable
fun DangerDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismiss: String = "Cancelar",
) = AppDialog(title, confirm, onConfirm, onDismiss, danger = true, dismiss = dismiss) { Text(text) }

/** Aviso centrado cuando no hay nada que mostrar. */
@Composable
fun EmptyMessage(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(48.dp), tint = muted)
        Spacer(Modifier.height(12.dp))
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(text, fontSize = 14.sp, color = muted, textAlign = TextAlign.Center)
    }
}

/** Círculo azul con un número (o una marca). */
@Composable
fun NumberBadge(text: String, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = modifier.size(24.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
    }
}

/** Si una fila está elegida: su lugar o una marca; si no, un círculo vacío. */
@Composable
fun SelectMark(order: Int, showOrder: Boolean) {
    if (order > 0) NumberBadge(if (showOrder) "$order" else "✓")
    else Box(Modifier.size(24.dp).padding(1.dp).border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape))
}

/** "1 página", "3 páginas". */
fun countOf(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"

/** Aviso de que algo falló, con el motivo solo si le sirve al usuario (nunca el texto técnico). */
fun failure(what: String, e: Throwable): String {
    val causes = generateSequence(e) { it.cause }.take(5).toList()
    val reason = when {
        e is UserException -> e.message
        causes.any { it is ErrnoException && it.errno == OsConstants.ENOSPC } -> "no queda espacio en el teléfono"
        causes.any { it is InvalidPasswordException } -> "el PDF tiene contraseña"
        causes.any { it is FileNotFoundException } -> "el archivo ya no está disponible"
        causes.any { it is SecurityException } -> "no hay permiso para abrir ese archivo"
        else -> null
    }
    return if (reason != null) "$what: $reason" else "$what. Inténtalo de nuevo"
}

/** Muestra un aviso; se puede llamar desde cualquier hilo. */
fun Context.toast(message: String) {
    val app = applicationContext
    Handler(Looper.getMainLooper()).post { Toast.makeText(app, message, Toast.LENGTH_LONG).show() }
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Comparte uno o varios PDF. */
fun Context.sharePdfs(files: List<File>) {
    if (files.size == 1) return sharePdf(files[0])
    val uris = files.map { FileProvider.getUriForFile(this, "$packageName.fileprovider", it) }
    val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "application/pdf"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(send, "Compartir ${files.size} PDF"))
}

/** Abre el menú del sistema para compartir el archivo PDF. */
fun Context.sharePdf(file: File) = shareFile(file, "application/pdf", "Compartir PDF")

fun Context.shareFile(file: File, mime: String, title: String = "Compartir archivo") {
    val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(send, title))
}
