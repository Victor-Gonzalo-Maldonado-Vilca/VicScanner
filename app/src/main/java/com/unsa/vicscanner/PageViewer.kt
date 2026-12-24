package com.unsa.vicscanner

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.unsa.vicscanner.data.PdfRender
import com.unsa.vicscanner.ui.theme.Night
import com.unsa.vicscanner.ui.theme.Veil
import java.io.File
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val MAX_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f

/** Límite de la imagen ampliada (~22 MB en memoria), para no agotar la RAM con páginas muy largas. */
private const val MAX_PIXELS = 5_600_000f

/** Una página a pantalla completa: se amplía con dos dedos o doble toque y se desliza para cambiar de página. */
@Composable
fun PageViewer(file: File, pages: Int, startPage: Int, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    // Aquí el fondo siempre es oscuro: los iconos de la barra de estado pasan a blanco
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val bars = context.findActivity()?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val before = bars?.isAppearanceLightStatusBars
        bars?.isAppearanceLightStatusBars = false
        onDispose { if (before != null) bars.isAppearanceLightStatusBars = before }
    }
    val pager = rememberPagerState(initialPage = startPage) { pages }
    var zoomed by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Night)) {
        HorizontalPager(
            state = pager,
            // Con la página ampliada, el dedo la mueve en vez de pasar a la siguiente
            userScrollEnabled = !zoomed,
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        ) { index ->
            ZoomablePage(file, index, pages, onZoomed = { zoomed = it })
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(8.dp)
                .background(Veil, CircleShape),
        ) {
            Icon(Icons.Outlined.Close, "Cerrar página", tint = Color.White)
        }
        Text(
            "${pager.currentPage + 1} de $pages",
            color = Color.White,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
                .background(Veil, CircleShape)
                .padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun ZoomablePage(file: File, index: Int, pages: Int, onZoomed: (Boolean) -> Unit) {
    var area by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    val base by produceState<Bitmap?>(null, file, index, area.width) {
        if (area.width > 0) value = PdfRender.page(file, index, area.width)
    }
    // Al ampliar se vuelve a dibujar con más detalle para que la letra se vea nítida
    val wantsDetail = scale > 1.3f
    val detail by produceState<Bitmap?>(null, file, index, wantsDetail, base) {
        val b = base
        value = if (wantsDetail && b != null) {
            val width = sqrt(MAX_PIXELS * b.width / b.height).toInt().coerceAtMost(area.width * 3)
            if (width > b.width) PdfRender.page(file, index, width) else null
        } else null
    }

    /** Amplía dejando fijo el punto tocado y sin que la página se salga de la pantalla. */
    fun transform(focus: Offset, pan: Offset, newScale: Float) {
        val b = base ?: return
        val target = newScale.coerceIn(1f, MAX_ZOOM)
        val center = Offset(area.width / 2f, area.height / 2f)
        val moved = focus - center + pan - (focus - center - offset) * (target / scale)
        val fit = minOf(area.width.toFloat() / b.width, area.height.toFloat() / b.height)
        val maxX = ((b.width * fit * target - area.width) / 2f).coerceAtLeast(0f)
        val maxY = ((b.height * fit * target - area.height) / 2f).coerceAtLeast(0f)
        scale = target
        offset = Offset(moved.x.coerceIn(-maxX, maxX), moved.y.coerceIn(-maxY, maxY))
        onZoomed(target > 1f)
    }

    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { area = it }
            .testTag("pagina_completa_${index + 1}")
            .semantics {
                contentDescription = "Página ${index + 1} de $pages"
                stateDescription = "Zoom ${(scale * 100).roundToInt()} %"
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { point ->
                    transform(point, Offset.Zero, if (scale > 1f) 1f else DOUBLE_TAP_ZOOM)
                })
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        // Un solo dedo sin ampliar se deja al paginador
                        if (fingers > 1 || (fingers == 1 && scale > 1f)) {
                            val focus = event.calculateCentroid(useCurrent = false)
                            if (focus != Offset.Unspecified) {
                                transform(focus, event.calculatePan(), scale * event.calculateZoom())
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = detail ?: base
        if (bitmap == null) {
            CircularProgressIndicator(color = Color.White)
        } else {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
            )
        }
    }
}
