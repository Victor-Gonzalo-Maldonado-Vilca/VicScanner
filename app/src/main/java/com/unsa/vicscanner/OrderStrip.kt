package com.unsa.vicscanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.flow.collectLatest

/** Arrastre horizontal de una ficha dentro de la tira. */
private class StripDrag(val names: SnapshotStateList<String>, val row: LazyListState) {
    var dragging by mutableStateOf<String?>(null)
        private set
    private var finger by mutableFloatStateOf(0f)
    private var grab = 0f

    private fun itemAt(x: Float) = row.layoutInfo.visibleItemsInfo.firstOrNull { x >= it.offset && x < it.offset + it.size }

    fun start(x: Float): Boolean {
        finger = x + row.layoutInfo.viewportStartOffset
        val item = itemAt(finger) ?: return false
        grab = finger - item.offset
        dragging = item.key as String
        return true
    }

    fun drag(x: Float) {
        finger = x + row.layoutInfo.viewportStartOffset
        place()
    }

    fun stop() {
        dragging = null
    }

    fun place() {
        val name = dragging ?: return
        val target = itemAt(finger)?.key as? String ?: return
        if (target != name) move(name, names.indexOf(target))
    }

    fun move(name: String, to: Int) {
        val from = names.indexOf(name)
        if (from < 0 || from == to || to !in names.indices) return
        row.requestScrollToItem(row.firstVisibleItemIndex, row.firstVisibleItemScrollOffset)
        names.add(to, names.removeAt(from))
    }

    fun shift(name: String): Float {
        val item = row.layoutInfo.visibleItemsInfo.firstOrNull { it.key == name } ?: return 0f
        return finger - grab - item.offset
    }

    fun edgeScroll(edge: Float, speed: Float): Float {
        val start = row.layoutInfo.viewportStartOffset + edge
        val end = row.layoutInfo.viewportEndOffset - edge
        return when {
            finger < start -> speed * ((finger - start) / edge).coerceAtLeast(-1f)
            finger > end -> speed * ((finger - end) / edge).coerceAtMost(1f)
            else -> 0f
        }
    }
}

/**
 * Los documentos elegidos, en orden. Se cambian de lugar arrastrándolos (toque largo)
 * o tocando uno y usando sus flechas.
 */
@Composable
fun OrderStrip(
    names: SnapshotStateList<String>,
    enabled: Boolean,
    label: (String) -> String = { it },
    thumb: (@Composable (String) -> Unit)? = null,
) {
    val row = rememberLazyListState()
    val state = remember(names, row) { StripDrag(names, row) }
    val haptics = LocalHapticFeedback.current
    var active by remember { mutableStateOf<String?>(null) }

    val edge = with(LocalDensity.current) { 48.dp.toPx() }
    val speed = with(LocalDensity.current) { 500.dp.toPx() } // por segundo
    val isDragging = state.dragging != null
    LaunchedEffect(isDragging) {
        if (!isDragging) return@LaunchedEffect
        snapshotFlow { state.edgeScroll(edge, speed) }.collectLatest { now ->
            var last = 0L
            while (now != 0f) {
                val time = withFrameNanos { it }
                val seconds = if (last == 0L) 0.016f else ((time - last) / 1e9f).coerceAtMost(0.1f)
                last = time
                if (row.scrollBy(now * seconds) == 0f) break
                state.place()
            }
        }
    }
    // El último añadido y la ficha que se mueve con flechas quedan a la vista
    LaunchedEffect(names.size) { if (names.isNotEmpty()) row.animateScrollToItem(names.lastIndex) }
    val activeIndex = names.indexOf(active)
    LaunchedEffect(activeIndex) {
        val info = row.layoutInfo
        val shown = info.visibleItemsInfo.any {
            it.index == activeIndex && it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset
        }
        if (activeIndex >= 0 && !shown && !isDragging) row.animateScrollToItem(activeIndex)
    }

    LazyRow(
        state = row,
        userScrollEnabled = !isDragging,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tira_orden")
            .pointerInput(state, enabled) {
                if (!enabled) return@pointerInput
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        if (state.start(it.x)) {
                            active = null
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    },
                    onDrag = { change, _ -> change.consume(); state.drag(change.position.x) },
                    onDragEnd = state::stop,
                    onDragCancel = state::stop,
                )
            },
    ) {
        itemsIndexed(names, key = { _, name -> name }) { index, name ->
            val dragged = state.dragging == name
            Chip(
                name = label(name),
                thumb = thumb?.let { { it(name) } },
                position = index + 1,
                total = names.size,
                active = active == name,
                enabled = enabled,
                onClick = { active = if (active == name) null else name },
                onMove = { state.move(name, index + it) },
                modifier = if (dragged) {
                    Modifier.zIndex(1f).graphicsLayer {
                        translationX = state.shift(name)
                        scaleX = 1.05f
                        scaleY = 1.05f
                    }
                } else Modifier.animateItem(),
            )
        }
    }
}

/** Todas miden lo mismo para que al arrastrar no cambien de lugar varias veces seguidas. */
@Composable
private fun Chip(
    name: String,
    thumb: (@Composable () -> Unit)?,
    position: Int,
    total: Int,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onMove: (Int) -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Surface(
        shape = shape,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        border = BorderStroke(if (active) 1.5.dp else 1.dp, if (active) colors.primary else colors.outlineVariant),
        modifier = modifier
            .width(136.dp)
            .height(48.dp)
            .clip(shape)
            .clickable(enabled = enabled, onClickLabel = if (active) "Ocultar flechas" else "Cambiar de lugar", onClick = onClick)
            .semantics { contentDescription = "Lugar $position de $total: $name" }
            .testTag("ficha_$position"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (active) Arrangement.SpaceBetween else Arrangement.Start,
        ) {
            if (active) {
                IconButton(onClick = { onMove(-1) }, enabled = enabled && position > 1) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Mover antes", Modifier.size(20.dp))
                }
                Number(position)
                IconButton(onClick = { onMove(1) }, enabled = enabled && position < total) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, "Mover después", Modifier.size(20.dp))
                }
            } else {
                Spacer(Modifier.width(8.dp))
                Number(position)
                if (thumb != null) Box(Modifier.padding(start = 8.dp).size(width = 28.dp, height = 36.dp)) { thumb() }
                Text(
                    name,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp).clearAndSetSemantics { },
                )
            }
        }
    }
}

@Composable
private fun Number(position: Int) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.size(24.dp).clearAndSetSemantics { },
    ) {
        Box(contentAlignment = Alignment.Center) { Text("$position", fontSize = 12.sp) }
    }
}
