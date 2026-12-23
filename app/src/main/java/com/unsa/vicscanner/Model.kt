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
enum class Tool(val id: String, val title: String, val icon: ImageVector, val action: String) {
    MERGE("unir", "Unir PDF", Icons.Outlined.FileCopy, "Unir"),
    SPLIT("dividir", "Dividir PDF", Icons.Outlined.ContentCut, "Dividir"),
    VIEW("ver", "Visualizar PDF", Icons.Outlined.Visibility, "Abrir"),
    COMPRESS("comprimir", "Comprimir", Icons.Outlined.Compress, "Comprimir"),
    IMAGES("imagenes", "Imágenes a PDF", Icons.Outlined.Image, "Crear PDF"),
    SIGN("firmar", "Firmar PDF", Icons.Outlined.Draw, "Firmar"),
    ROTATE("rotar", "Rotar páginas", Icons.AutoMirrored.Outlined.RotateRight, "Rotar"),
    PROTECT("proteger", "Proteger PDF", Icons.Outlined.Lock, "Proteger");

    companion object {
        fun byId(id: String?): Tool? = entries.firstOrNull { it.id == id }
    }
}
