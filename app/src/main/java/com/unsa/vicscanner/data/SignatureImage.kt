package com.unsa.vicscanner.data

import android.graphics.Bitmap

/** Convierte la foto de una firma en papel en una imagen que se puede estampar. */
object SignatureImage {
    /** Contraste con el papel (0..1): por debajo de LOW es papel; por encima de HIGH, tinta. */
    private const val LOW = 0.15f
    private const val HIGH = 0.40f

    /**
     * Quita el papel (también si la luz es desigual) y recorta a la firma. Devuelve null si no hay tinta.
     * Las imágenes que ya traen transparencia, como un PNG, solo se recortan.
     */
    fun removePaper(src: Bitmap): Bitmap? {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        if (!src.hasAlpha() || px.none { it ushr 24 < 250 }) clearBackground(px, w, h)
        return crop(px, w, h)
    }

    private fun luma(c: Int): Float = 0.299f * (c shr 16 and 255) + 0.587f * (c shr 8 and 255) + 0.114f * (c and 255)

    private fun clearBackground(px: IntArray, w: Int, h: Int) {
        // Color del papel por zonas: lo más claro de cada bloque. Así una sombra no se toma por tinta.
        val block = (maxOf(w, h) / 24).coerceAtLeast(8)
        val bw = (w + block - 1) / block
        val bh = (h + block - 1) / block
        val paper = FloatArray(bw * bh)
        for (y in 0 until h) for (x in 0 until w) {
            val i = y / block * bw + x / block
            paper[i] = maxOf(paper[i], luma(px[y * w + x]))
        }
        for (y in 0 until h) {
            val fy = ((y + 0.5f) / block - 0.5f).coerceIn(0f, bh - 1f)
            val y0 = fy.toInt()
            val y1 = minOf(y0 + 1, bh - 1)
            for (x in 0 until w) {
                val fx = ((x + 0.5f) / block - 0.5f).coerceIn(0f, bw - 1f)
                val x0 = fx.toInt()
                val x1 = minOf(x0 + 1, bw - 1)
                val top = paper[y0 * bw + x0] + (paper[y0 * bw + x1] - paper[y0 * bw + x0]) * (fx - x0)
                val bottom = paper[y1 * bw + x0] + (paper[y1 * bw + x1] - paper[y1 * bw + x0]) * (fx - x0)
                val light = (top + (bottom - top) * (fy - y0)).coerceAtLeast(1f)
                val c = px[y * w + x]
                val contrast = 1f - luma(c) / light
                val alpha = ((contrast - LOW) / (HIGH - LOW)).coerceIn(0f, 1f)
                px[y * w + x] = ((alpha * 255).toInt() shl 24) or (c and 0xFFFFFF)
            }
        }
    }

    /** Recorta a lo visible; unas pocas motas sueltas no cuentan. */
    private fun crop(px: IntArray, w: Int, h: Int): Bitmap? {
        val rows = IntArray(h)
        val cols = IntArray(w)
        for (y in 0 until h) for (x in 0 until w) if (px[y * w + x] ushr 24 >= 128) {
            rows[y]++
            cols[x]++
        }
        val left = cols.indexOfFirst { it >= 2 }
        val top = rows.indexOfFirst { it >= 2 }
        if (left < 0 || top < 0 || rows.sum() < 60) return null
        val pad = maxOf(w, h) / 100 + 2
        val x0 = (left - pad).coerceAtLeast(0)
        val y0 = (top - pad).coerceAtLeast(0)
        val x1 = (cols.indexOfLast { it >= 2 } + pad).coerceAtMost(w - 1)
        val y1 = (rows.indexOfLast { it >= 2 } + pad).coerceAtMost(h - 1)
        return Bitmap.createBitmap(px, y0 * w + x0, w, x1 - x0 + 1, y1 - y0 + 1, Bitmap.Config.ARGB_8888)
    }
}
