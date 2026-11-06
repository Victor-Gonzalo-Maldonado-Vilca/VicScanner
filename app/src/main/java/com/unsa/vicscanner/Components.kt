package com.unsa.vicscanner

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Miniatura de página (dibujada) mientras no hay PDFs reales. */
@Composable
fun PagePlaceholder(
    seed: Int,
    modifier: Modifier = Modifier,
    corner: Dp = 6.dp,
    inset: Dp = 8.dp,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(corner),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Canvas(Modifier.fillMaxSize().padding(inset)) {
            val lineH = size.width / 14f
            var y = 0f
            var i = 0
            while (y + lineH < size.height) {
                val w = when {
                    i == 0 -> size.width * 0.6f
                    (i + seed) % 5 == 0 -> size.width * 0.45f
                    else -> size.width * (0.75f + ((i * 7 + seed * 3) % 4) * 0.08f)
                }
                drawRoundRect(
                    color = Color(0xFFB9C4CF),
                    topLeft = Offset(0f, y),
                    size = Size(w, lineH * 0.55f),
                    cornerRadius = CornerRadius(2f, 2f),
                )
                y += lineH * 1.5f
                i++
            }
        }
    }
}
