package com.unsa.vicscanner

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.ui.graphics.vector.ImageVector

/** Apartados de la pestaña "Funciones". */
enum class ToolGroup(val label: String) {
    ORGANIZE("Organización"),
    TOOLS("Herramientas"),
    SECURITY("Seguridad"),
}

/** Herramientas de la pestaña "Funciones PDF". */
enum class Tool(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val action: String,
    val summary: String,
    val group: ToolGroup,
) {
    MERGE("unir", "Unir PDF", Icons.Outlined.FileCopy, "Unir", "Junta varios en uno", ToolGroup.ORGANIZE),
    SPLIT("dividir", "Dividir PDF", Icons.Outlined.ContentCut, "Dividir", "Separa por páginas", ToolGroup.ORGANIZE),
    VIEW("ver", "Visualizar PDF", Icons.Outlined.Visibility, "Abrir", "Lee y amplía", ToolGroup.TOOLS),
    OCR("texto", "Reconocer texto", Icons.AutoMirrored.Outlined.TextSnippet, "Reconocer", "Copia lo escaneado", ToolGroup.TOOLS),
    COMPRESS("comprimir", "Comprimir", Icons.Outlined.Compress, "Comprimir", "Reduce el tamaño", ToolGroup.TOOLS),
    IMAGES("imagenes", "Imágenes a PDF", Icons.Outlined.Image, "Crear PDF", "Desde tu galería", ToolGroup.TOOLS),
    SIGN("firmar", "Firmar PDF", Icons.Outlined.Draw, "Firmar", "Dibujo o foto", ToolGroup.SECURITY),
    ROTATE("rotar", "Rotar páginas", Icons.AutoMirrored.Outlined.RotateRight, "Rotar", "Gira el documento", ToolGroup.TOOLS),
    PROTECT("proteger", "Proteger PDF", Icons.Outlined.Lock, "Proteger", "Ponle contraseña", ToolGroup.SECURITY);

    companion object {
        fun byId(id: String?): Tool? = entries.firstOrNull { it.id == id }
    }
}
