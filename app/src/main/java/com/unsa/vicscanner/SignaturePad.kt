package com.unsa.vicscanner

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

private const val STROKE = 7f
private val INK = Color(0xFF10233F)

/** Recuadro para dibujar la firma con el dedo. Cada trazo es una lista de puntos. */
@Composable
fun SignaturePad(strokes: SnapshotStateList<List<Offset>>, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(CardShape)
            .background(Color.White)
            .border(1.dp, MaterialTheme.colorScheme.outline, CardShape)
            .testTag("firma")
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { start -> strokes.add(listOf(start)) },
                    onDrag = { change, _ ->
                        change.consume()
                        if (strokes.isNotEmpty()) strokes[strokes.lastIndex] = strokes.last() + change.position
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (strokes.isEmpty()) Text("Dibuja tu firma aquí", color = Color(0xFF55637A))
        Canvas(Modifier.fillMaxSize()) {
            strokes.forEach { points ->
                if (points.size > 1) {
                    val path = Path().apply {
                        moveTo(points[0].x, points[0].y)
                        for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
                    }
                    drawPath(path, INK, style = Stroke(STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

/** Convierte los trazos en una imagen con fondo transparente, recortada a la firma. */
fun strokesToBitmap(strokes: List<List<Offset>>): Bitmap? {
    val points = strokes.filter { it.size > 1 }.flatten()
    if (points.isEmpty()) return null
    val pad = STROKE * 2
    val minX = points.minOf { it.x } - pad
    val minY = points.minOf { it.y } - pad
    val w = (points.maxOf { it.x } + pad - minX).toInt().coerceAtLeast(8)
    val h = (points.maxOf { it.y } + pad - minY).toInt().coerceAtLeast(8)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(16, 35, 63)
        style = Paint.Style.STROKE
        strokeWidth = STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val canvas = AndroidCanvas(bmp)
    strokes.filter { it.size > 1 }.forEach { s ->
        val path = AndroidPath().apply {
            moveTo(s[0].x - minX, s[0].y - minY)
            for (i in 1 until s.size) lineTo(s[i].x - minX, s[i].y - minY)
        }
        canvas.drawPath(path, paint)
    }
    return bmp
}
