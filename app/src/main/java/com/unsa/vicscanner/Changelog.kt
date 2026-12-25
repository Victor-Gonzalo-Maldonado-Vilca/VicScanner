package com.unsa.vicscanner

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Una versión de VicScanner: número, título corto y lo que cambió. */
class Release(val version: String, val title: String, val changes: List<String>)

/**
 * Historial de actualizaciones, de la más nueva a la más antigua.
 *
 * Al cambiar algo en la app: subir `versionName` en build.gradle.kts (actualización grande: primer número, 1.4 → 2.0;
 * pequeña: segundo número, 1.4 → 1.5), sumar 1 a `versionCode` y agregar aquí su entrada arriba del todo.
 */
val releases = listOf(
    Release("4.2", "Pásala a quien quieras", listOf(
        "Nuevo botón Compartir VicScanner en Ajustes: envía la app por WhatsApp, Drive, Quick Share o la que prefieras.",
        "Solo se envía la app. Tus documentos se quedan en tu teléfono.",
    )),
    Release("4.1", "Tus documentos a salvo", listOf(
        "Nueva copia de seguridad en Ajustes: todos los documentos de Inicio en un solo archivo.",
        "Elige dónde guardarla: en el teléfono, en Drive o donde quieras. La app comprueba que esté completa.",
        "Recupérala en otro teléfono o después de reinstalar. Los documentos que ya tienes no se repiten.",
    )),
    Release("4.0", "Del papel al texto", listOf(
        "Nueva función Reconocer texto: lee tus escaneos y fotos para copiar lo que dicen.",
        "Copia, comparte o descarga el texto como .txt, entero o solo una parte.",
        "Crea un PDF con texto: se ve igual, pero puedes buscar y seleccionar palabras en él.",
        "Todo se lee en tu teléfono, sin Internet.",
        "También en Archivos, desde Usar en una función.",
    )),
    Release("3.1", "Listas más cortas", listOf(
        "Inicio y Archivos muestran solo los documentos que caben en la pantalla.",
        "Ver más enseña el resto y Ver menos vuelve a la lista corta.",
        "Al buscar por nombre se ven todas las coincidencias.",
    )),
    Release("3.0", "Todos tus documentos en un lugar", listOf(
        "Nueva pestaña Archivos: los PDF, Word, Excel, PowerPoint y textos de todo el teléfono.",
        "Búscalos por nombre, filtra por tipo o carpeta y ordénalos por fecha, nombre o tamaño.",
        "Abre un PDF sin importarlo y úsalo en cualquier función: el original no cambia.",
        "Comparte, renombra, elimina o mira los detalles de cada archivo.",
        "El acceso a los archivos es opcional y solo se pide en esa pestaña.",
        "La cámara ya no se queda de fondo un momento al pasar a otra pestaña.",
    )),
    Release("2.4", "Revisa lo que escaneas", listOf(
        "La cámara y Escanear documento muestran el PDF antes de guardarlo, como las demás herramientas.",
        "Si descartas el PDF de la cámara, las fotos siguen ahí para cambiar algo y repetir.",
        "Un escaneo sin guardar no se pierde: si la app se cierra, aparece al volver a abrirla.",
        "Corregido un cierre poco frecuente al actualizar la lista de documentos.",
    )),
    Release("2.3", "Un mismo diseño en toda la app", listOf(
        "Icono nuevo, con los colores de la app.",
        "La cámara y las fotos a pantalla completa usan el azul noche del tema oscuro.",
        "Ventanas emergentes, menús, campos y botones con la misma forma en todas las pantallas.",
        "Al abrir o unir un PDF protegido ya puedes ver la contraseña que escribes.",
        "Los apartados y avisos se ven igual en Inicio, Funciones y Ajustes.",
    )),
    Release("2.2", "Primero lo ves, luego lo guardas", listOf(
        "Todas las herramientas muestran el resultado antes de guardarlo: revisa las páginas y amplíalas.",
        "Tú decides: guardarlo en la app, descargarlo en el teléfono o compartirlo.",
        "Si no te convence, vuelve atrás: se descarta y lo que elegiste sigue ahí.",
        "Dividir enseña la lista de archivos y los guarda, descarga o comparte juntos.",
        "Nuevo botón Descargar en el visor y en el menú de cada documento.",
    )),
    Release("2.1", "Más clara y ordenada", listOf(
        "Inicio renovado: Escanear documento es la acción principal y explica qué hace.",
        "Tus documentos salen en tarjetas, con páginas, tamaño y fecha en una sola línea.",
        "Eliminar páginas ahora pide confirmación.",
        "Ajustes en apartados, con una explicación de cada opción.",
        "El visor y Ordenar usan la misma barra que las herramientas.",
        "Los avisos de error explican qué pasó, sin textos técnicos.",
        "Los botones se adaptan si usas la letra grande del teléfono.",
    )),
    Release("2.0", "Todas las herramientas renovadas", listOf(
        "Firmar PDF: dibuja la firma o usa una foto; la app le quita el fondo del papel.",
        "Coloca la firma donde quieras: arrástrala sobre la página y cambia su tamaño.",
        "Visualizar, Comprimir, Rotar, Proteger e Imágenes a PDF tienen el diseño de Unir y Dividir.",
        "Comprimir conserva el texto en Alta calidad y Media.",
        "Rotar puede girar solo algunas páginas, y Proteger pide repetir la contraseña.",
        "Imágenes a PDF muestra las fotos: puedes ordenarlas y quitar una sola.",
        "Las firmas y las notas salen derechas también en páginas giradas.",
    )),
    Release("1.9", "Dividir PDF renovado", listOf(
        "Los rangos se revisan mientras escribes y el botón dice cuántos PDF se crearán.",
        "Puedes ponerle un nombre base a las partes y ver antes cómo se llamarán.",
        "Los PDF de una sola página salen atenuados, porque no se pueden dividir.",
        "El PDF que importas sale aparte, ya elegido, y puedes quitarlo. No se guarda suelto en Inicio.",
    )),
    Release("1.8", "Importados aparte al unir", listOf(
        "En Unir PDF, Recientes muestra siempre 5 como mucho.",
        "Lo que importas sale en Añadidos, ya elegido y numerado, con un botón para quitarlo.",
        "Lo importado para unir ya no se guarda suelto en Inicio: solo se guarda el PDF unido.",
        "Si importas varios PDF con contraseña, se piden una por una.",
        "Girar el teléfono o cambiar de tema ya no borra lo elegido al unir.",
    )),
    Release("1.7", "Unir PDF a fondo", listOf(
        "Los elegidos salen en una tira: arrástralos, o toca uno y usa sus flechas, para cambiar el orden.",
        "Mantén pulsado un PDF de la lista para verlo en grande antes de elegirlo.",
        "Si un PDF tiene contraseña, la app avisa y te deja escribirla para unirlo.",
        "Optimizar tamaño reduce las imágenes del PDF unido sin tocar el texto.",
        "Al terminar puedes abrirlo, compartirlo o verlo en Inicio.",
    )),
    Release("1.6", "Aspecto más sobrio y Unir mejorado", listOf(
        "Nuevos colores en claro y oscuro, y Funciones agrupadas por apartados.",
        "Unir PDF: puedes importar PDF y fotos a la vez, y el botón resume cuántos archivos y cuánto pesan.",
        "Los documentos elegidos se marcan con borde azul y su número de orden.",
        "El teclado ya no tapa los campos ni los botones de las herramientas.",
    )),
    Release("1.5", "Fotos a salvo y listas cortas", listOf(
        "Las fotos de la cámara ya no se pierden al cambiar de pestaña ni al cerrar la app.",
        "Las herramientas muestran solo tus 5 PDF más recientes; Ver todos abre la lista completa con buscador.",
    )),
    Release("1.4", "Ordenar páginas y revisar fotos", listOf(
        "En el visor, Ordenar cambia las páginas de lugar: arrástralas o usa los botones Antes y Después.",
        "La cámara muestra las fotos tomadas: toca una para verla en grande y quitar solo esa.",
        "Descartar pide confirmación cuando hay varias fotos.",
    )),
    Release("1.3", "Botones renovados", listOf(
        "Los botones tienen iconos, el mismo tamaño y colores que se leen mejor.",
        "Inicio muestra las tres acciones rápidas completas y Funciones explica para qué sirve cada herramienta.",
        "Los botones de abajo ya no quedan debajo de la barra del sistema.",
    )),
    Release("1.2", "Abrir con VicScanner", listOf(
        "Al tocar un PDF en otra app puedes elegir VicScanner: se guarda una copia y se abre.",
        "Tus documentos ya no entran en la copia de seguridad de Android: se quedan solo en tu teléfono.",
        "Nuevo panel de Novedades en Ajustes, con lo que cambia en cada versión.",
    )),
    Release("1.1", "Zoom en el visor", listOf(
        "Toca una página para verla a pantalla completa y amplíala con dos dedos o doble toque.",
        "Al cerrar un PDF protegido se borra la copia temporal sin contraseña.",
    )),
    Release("1.0", "Primera versión", listOf(
        "Escanea documentos, toma fotos o convierte imágenes en PDF.",
        "Une, divide, comprime, firma, rota y protege tus PDF.",
        "Edita páginas y añade notas desde el visor.",
        "Tema claro, oscuro o automático.",
    )),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangelogSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        SheetTitle("Novedades", Modifier.padding(horizontal = 16.dp))
        LazyColumn(
            Modifier.fillMaxWidth().testTag("novedades"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        ) {
            items(releases, key = { it.version }) { release ->
                Column(Modifier.padding(vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            release.version,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(release.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (release.version == BuildConfig.VERSION_NAME) {
                            Text("Actual", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    release.changes.forEach { change ->
                        Row(Modifier.padding(top = 8.dp)) {
                            Text("•", color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(change, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
