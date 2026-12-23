package com.unsa.vicscanner

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.unsa.vicscanner.data.PdfLibrary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Recibe el PDF cuando otra app usa "Abrir con": lo copia a la biblioteca y lo muestra en MainActivity.
 * Va aparte porque el permiso para leer el archivo solo dura mientras esta pantalla sigue abierta.
 */
class OpenPdfActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data
        if (intent.action != Intent.ACTION_VIEW || uri == null) {
            finish()
            return
        }
        setContent {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        lifecycleScope.launch {
            try {
                val (file, isNew) = PdfLibrary(applicationContext).importOrReuse(uri)
                if (isNew) toast("Se guardó una copia en VicScanner")
                startActivity(
                    Intent(this@OpenPdfActivity, MainActivity::class.java)
                        .putExtra(MainActivity.EXTRA_OPEN, file.name)
                        .addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                        )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("No se pudo abrir el PDF: ${e.message}")
            }
            finish()
        }
    }
}
