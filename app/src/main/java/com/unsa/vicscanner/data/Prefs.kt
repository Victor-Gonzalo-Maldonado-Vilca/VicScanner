package com.unsa.vicscanner.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class ThemeMode(val label: String) { AUTO("Automático (sigue al sistema)"), LIGHT("Claro"), DARK("Oscuro") }

/** Calidad con la que se guardan las fotos dentro del PDF. */
enum class ScanQuality(val label: String, val maxDim: Int, val jpeg: Float) {
    HIGH("Alta", 2600, 0.92f),
    MEDIUM("Media", 2000, 0.82f),
    LOW("Baja (archivos más ligeros)", 1400, 0.65f),
}

/** Ajustes guardados en el dispositivo. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    var theme by mutableStateOf(
        runCatching { ThemeMode.valueOf(sp.getString("theme", null) ?: "AUTO") }.getOrDefault(ThemeMode.AUTO)
    )
        private set

    var quality by mutableStateOf(
        runCatching { ScanQuality.valueOf(sp.getString("quality", null) ?: "MEDIUM") }.getOrDefault(ScanQuality.MEDIUM)
    )
        private set

    fun updateTheme(value: ThemeMode) {
        theme = value
        sp.edit().putString("theme", value.name).apply()
    }

    fun updateQuality(value: ScanQuality) {
        quality = value
        sp.edit().putString("quality", value.name).apply()
    }
}
