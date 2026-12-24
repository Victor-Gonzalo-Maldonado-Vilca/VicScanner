package com.unsa.vicscanner

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val MIN_ROWS = 3

/** Calcula cuántas filas caben en la pantalla debajo de la cabecera, dejando sitio para "Ver más". */
class ShortList(private val rowPx: Float, private val restPx: Float) {
    private var listPx by mutableIntStateOf(0)
    private var headerPx by mutableIntStateOf(0)

    val list = Modifier.onSizeChanged { listPx = it.height }
    val header = Modifier.onSizeChanged { headerPx = it.height }

    /** Filas que se muestran de un total. Si solo quedara una fuera, se muestra también: ocupa lo mismo que el botón. */
    fun visible(total: Int): Int {
        val fit = if (listPx == 0 || headerPx == 0) MIN_ROWS
        else ((listPx - headerPx - restPx) / rowPx).toInt().coerceAtLeast(MIN_ROWS)
        return if (total <= fit + 1) total else fit
    }
}

/** `row` es el alto de una fila con su separación, con el tamaño de letra normal. */
@Composable
fun rememberShortList(row: Dp): ShortList {
    val density = LocalDensity.current
    return remember(density) {
        with(density) { ShortList(row.toPx() * fontScale.coerceAtLeast(1f), 94.dp.toPx()) }
    }
}

/** Cuántos hay y, si se ven todos porque se pidió, la forma de volver a la lista corta. */
@Composable
fun ListCount(text: String, showLess: Boolean, onLess: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (showLess) TextButton(onClick = onLess) { Text("Ver menos") }
    }
}

@Composable
fun MoreButton(hidden: Int, onClick: () -> Unit) = SecondaryButton(
    "Ver más ($hidden)",
    Icons.Outlined.ExpandMore,
    onClick,
    Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("ver_mas"),
)
