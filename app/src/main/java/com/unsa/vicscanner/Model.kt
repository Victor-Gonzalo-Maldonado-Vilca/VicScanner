package com.unsa.vicscanner

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.ui.graphics.vector.ImageVector

/** Herramientas de la pestaña "Funciones PDF". */
enum class Tool(val id: String, val title: String, val icon: ImageVector, val action: String, val summary: String) {
    MERGE("unir", "Unir PDF", Icons.Outlined.FileCopy, "Unir", "Junta varios en uno"),
    SPLIT("dividir", "Dividir PDF", Icons.Outlined.ContentCut, "Dividir", "Separa por páginas"),
    VIEW("ver", "Visualizar PDF", Icons.Outlined.Visibility, "Abrir", "Lee y amplía"),
    COMPRESS("comprimir", "Comprimir", Icons.Outlined.Compress, "Comprimir", "Reduce el tamaño"),
    IMAGES("imagenes", "Imágenes a PDF", Icons.Outlined.Image, "Crear PDF", "Desde tu galería"),
    SIGN("firmar", "Firmar PDF", Icons.Outlined.Draw, "Firmar", "Dibuja tu firma"),
    ROTATE("rotar", "Rotar páginas", Icons.AutoMirrored.Outlined.RotateRight, "Rotar", "Gira el documento"),
    PROTECT("proteger", "Proteger PDF", Icons.Outlined.Lock, "Proteger", "Ponle contraseña");

    companion object {
        fun byId(id: String?): Tool? = entries.firstOrNull { it.id == id }
    }
}
