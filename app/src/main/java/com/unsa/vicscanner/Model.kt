package com.unsa.vicscanner

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.Visibility

data class PdfDoc(
    val id: Int,
    val name: String,
    val date: String,
    val size: String,
    val pages: Int,
)

data class PdfTool(val title: String, val icon: ImageVector)

// Datos de ejemplo (luego se reemplazan por archivos reales del dispositivo)
val sampleDocs = listOf(
    PdfDoc(1, "Apuntes_Clase_01.pdf", "28 ago 2025", "3.9 MB", 12),
    PdfDoc(2, "Factura_Noviembre.pdf", "26 ago 2025", "1.2 MB", 2),
    PdfDoc(3, "Contrato_Final.pdf", "27 ago 2025", "3.3 MB", 5),
    PdfDoc(4, "Informe_Auditoria.pdf", "23 ago 2025", "1.4 MB", 8),
    PdfDoc(5, "Factura_Octubre.pdf", "23 ago 2025", "1.5 MB", 1),
)

val pdfTools = listOf(
    PdfTool("Unir PDF", Icons.Outlined.FileCopy),
    PdfTool("Dividir PDF", Icons.Outlined.ContentCut),
    PdfTool("Visualizar PDF", Icons.Outlined.Visibility),
    PdfTool("Comprimir", Icons.Outlined.Compress),
    PdfTool("Imágenes a PDF", Icons.Outlined.Image),
    PdfTool("Firmar PDF", Icons.Outlined.Draw),
    PdfTool("Rotar páginas", Icons.AutoMirrored.Outlined.RotateRight),
    PdfTool("Proteger PDF", Icons.Outlined.Lock),
)
