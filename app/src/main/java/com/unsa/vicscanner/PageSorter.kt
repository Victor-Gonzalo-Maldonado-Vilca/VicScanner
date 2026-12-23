package com.unsa.vicscanner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.zIndex
import com.unsa.vicscanner.ui.theme.Night
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File

/** Orden de las páginas (cada número es la página original, desde 0) y la que se está arrastrando. */
private class SortState(pages: Int, val grid: LazyGridState) {
    val order = mutableStateListOf<Int>().apply { addAll(0 until pages) }
    var selected by mutableStateOf<Int?>(null)
    var dragging by mutableStateOf<Int?>(null)
        private set
    private var finger by mutableStateOf(Offset.Zero)
    private var grab = Offset.Zero

    val changed get() = order.withIndex().any { (i, page) -> i != page }

    private fun itemAt(point: Offset) = grid.layoutInfo.visibleItemsInfo.firstOrNull {
        point.x >= it.offset.x && point.x < it.offset.x + it.size.width &&
            point.y >= it.offset.y && point.y < it.offset.y + it.size.height
    }

    /** Las posiciones de la cuadrícula no cuentan el margen superior; las del dedo, sí. */
    private fun toGrid(point: Offset) = Offset(point.x, point.y + grid.layoutInfo.viewportStartOffset)

    fun start(point: Offset): Boolean {
        finger = toGrid(point)
        val item = itemAt(finger) ?: return false
        grab = finger - item.offset.toOffset()
        dragging = item.key as Int
        selected = dragging
        return true
    }

    fun drag(point: Offset) {
        finger = toGrid(point)
        place()
    }

    fun stop() {
        dragging = null
    }

    /** Pone la página arrastrada en el lugar que hay bajo el dedo. */
    fun place() {
        val page = dragging ?: return
        val target = itemAt(finger)?.key as? Int ?: return
        if (target != page) move(page, order.indexOf(target))
    }

    fun move(page: Int, to: Int) {
        val from = order.indexOf(page)
        if (from == to || to !in order.indices) return
        // Sin esto, la lista seguiría a la primera página visible y daría un salto
        grid.requestScrollToItem(grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset)
        order.add(to, order.removeAt(from))
    }

    fun shift(page: Int): Offset {
        val item = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == page } ?: return Offset.Zero
        return finger - grab - item.offset.toOffset()
    }

    /** Cuánto desplazar la lista cuando el dedo está cerca del borde de arriba o de abajo. */
    fun edgeScroll(edge: Float, speed: Float): Float {
        val top = grid.layoutInfo.viewportStartOffset + edge
        val bottom = grid.layoutInfo.viewportEndOffset - edge
        return when {
            finger.y < top -> speed * ((finger.y - top) / edge).coerceAtLeast(-1f)
            finger.y > bottom -> speed * ((finger.y - bottom) / edge).coerceAtMost(1f)
            else -> 0f
        }
    }
}

/**
 * Cambia el orden de las páginas: arrastrándolas o con los botones Antes y Después.
 * Nada se guarda hasta llamar a [onSave], que recibe las páginas originales (desde 0) en su nuevo orden.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageSorter(file: File, pages: Int, working: Boolean, onClose: () -> Unit, onSave: (List<Int>) -> Unit) {
    val grid = rememberLazyGridState()
    val state = remember(file, pages) { SortState(pages, grid) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var confirmExit by remember { mutableStateOf(false) }
    val close = { if (!working) { if (state.changed) confirmExit = true else onClose() } }
    BackHandler(onBack = close)

    val edge = with(LocalDensity.current) { 72.dp.toPx() }
    val speed = with(LocalDensity.current) { 600.dp.toPx() } // por segundo
    val isDragging = state.dragging != null
    LaunchedEffect(isDragging) {
        if (!isDragging) return@LaunchedEffect
        // Solo trabaja con el dedo cerca del borde, y para al llegar al principio o al final
        snapshotFlow { state.edgeScroll(edge, speed) }.collectLatest { speedNow ->
            var last = 0L
            while (speedNow != 0f) {
                val now = withFrameNanos { it }
                val seconds = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
                if (grid.scrollBy(speedNow * seconds) == 0f) break
                state.place()
            }
        }
    }

    fun nudge(step: Int) {
        val page = state.selected ?: return
        val to = state.order.indexOf(page) + step
        state.move(page, to)
        scope.launch {
            withFrameNanos { }
            val info = grid.layoutInfo
            val fullyVisible = info.visibleItemsInfo.any {
                it.index == to && it.offset.y >= 0 && it.offset.y + it.size.height <= info.viewportEndOffset
            }
            if (!fullyVisible) grid.animateScrollToItem(to)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        topBar = {
            TopAppBar(
                title = { Text("Ordenar páginas", fontSize = 18.sp, maxLines = 1) },
                navigationIcon = { IconButton(onClick = close) { Icon(Icons.Outlined.Close, "Salir de ordenar") } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Night,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                ),
            )
        },
        bottomBar = {
            BottomPanel {
                val position = state.selected?.let { state.order.indexOf(it) }
                Text(
                    if (position == null) "Mantén pulsada y arrastra, o toca una página"
                    else "Página elegida: ${position + 1} de $pages",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionTile(
                        "Antes",
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        onClick = { nudge(-1) },
                        enabled = !working && position != null && position > 0,
                        modifier = Modifier.weight(1f),
                    )
                    ActionTile(
                        "Después",
                        Icons.AutoMirrored.Outlined.ArrowForward,
                        onClick = { nudge(1) },
                        enabled = !working && position != null && position < pages - 1,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                PrimaryButton(
                    "Guardar orden",
                    onClick = { onSave(state.order.toList()) },
                    icon = Icons.Outlined.Check,
                    enabled = state.changed && !working,
                    working = working,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) { inner ->
        LazyVerticalGrid(
            state = grid,
            columns = GridCells.Fixed(3),
            userScrollEnabled = !isDragging,
            contentPadding = PaddingValues(vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(horizontal = 16.dp)
                .testTag("ordenar")
                .pointerInput(state, working) {
                    if (working) return@pointerInput
                    detectDragGesturesAfterLongPress(
                        onDragStart = { if (state.start(it)) haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                        onDrag = { change, _ -> change.consume(); state.drag(change.position) },
                        onDragEnd = state::stop,
                        onDragCancel = state::stop,
                    )
                },
        ) {
            itemsIndexed(state.order, key = { _, page -> page }) { index, page ->
                val dragged = state.dragging == page
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = if (dragged) {
                        Modifier.zIndex(1f).graphicsLayer {
                            val shift = state.shift(page)
                            translationX = shift.x
                            translationY = shift.y
                            scaleX = 1.06f
                            scaleY = 1.06f
                        }
                    } else Modifier.animateItem(),
                ) {
                    PdfThumb(
                        file = file,
                        page = page,
                        widthPx = 500,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.72f)
                            .testTag("orden_${page + 1}")
                            .then(
                                if (state.selected == page) Modifier.border(
                                    BorderStroke(3.dp, MaterialTheme.colorScheme.primary),
                                    RoundedCornerShape(6.dp),
                                ) else Modifier
                            )
                            .clickable(enabled = !working, onClickLabel = "Elegir página") { state.selected = page },
                    )
                    Text(
                        if (index == page) "${index + 1}" else "${index + 1} (era ${page + 1})",
                        fontSize = 12.sp,
                        color = if (index == page) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("¿Salir sin guardar?") },
            text = { Text("Las páginas quedarán en el orden que tenían.") },
            confirmButton = { TextButton(onClick = { confirmExit = false; onClose() }) { Text("Salir") } },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("Seguir ordenando") } },
        )
    }
}
