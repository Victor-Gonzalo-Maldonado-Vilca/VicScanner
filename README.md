# VicScanner

App Android para escanear documentos y trabajar con PDF desde el teléfono. Gratis y sin anuncios.

<p>
  <img src="docs/capturas/inicio.png" width="240" alt="Inicio con las acciones principales y mis documentos">
  <img src="docs/capturas/funciones.png" width="240" alt="Funciones PDF">
  <img src="docs/capturas/visor.png" width="240" alt="Visor de un PDF de cuatro páginas">
</p>
<p>
  <img src="docs/capturas/firmar.png" width="240" alt="Colocar la firma sobre la página">
  <img src="docs/capturas/camara.png" width="240" alt="Cámara para fotografiar documentos">
  <img src="docs/capturas/oscuro.png" width="240" alt="Inicio con el tema oscuro">
</p>
<p>
  <img src="docs/capturas/ordenar.png" width="240" alt="Ordenar las páginas arrastrándolas">
  <img src="docs/capturas/unir.png" width="240" alt="Unir PDF con el orden y el tamaño total">
  <img src="docs/capturas/archivos.png" width="240" alt="Documentos de todo el teléfono">
  <img src="docs/capturas/texto.png" width="240" alt="Texto reconocido en una hoja escaneada">
</p>

## Funciones

**Crear PDF**
- Escanear con detección de bordes, recorte y filtros (escáner de documentos de Google)
- Tomar fotos con la cámara de la app: cada foto es una página, y puedes revisarlas y quitar las que salieron mal. Se conservan hasta que guardes el PDF o las descartes
- Convertir imágenes de la galería, ordenándolas antes

**Herramientas**
- Unir varios PDF y fotos: reordenarlos, verlos antes, incluir los que tienen contraseña y reducir el tamaño
- Dividir por rangos (`1-3, 4-6, 7`) o en páginas sueltas, con vista previa de los nombres
- Comprimir en tres niveles: los dos primeros conservan el texto; en el máximo, cada página pasa a ser una imagen
- Firmar con un dibujo o con una foto de tu firma (se le quita el fondo del papel), en el lugar y tamaño que quieras
- Rotar todas las páginas o solo algunas
- Proteger con contraseña
- Reconocer el texto de escaneos y fotos (OCR), sin Internet: copiarlo, compartirlo, descargarlo como `.txt` o crear un PDF que se ve igual y permite buscar palabras. Funciona con alfabeto latino; la letra a mano y las fotos borrosas dan más errores

La cámara, el escáner y cada herramienta muestran primero el resultado: desde ahí se guarda en la app, se descarga o se comparte. Si se vuelve atrás sin guardar, se descarta.

**Organizar y editar**
- Buscar, renombrar, eliminar, compartir y descargar en el teléfono (o guardar en otra carpeta)
- Abrir PDF desde otras apps con "Abrir con" (guarda una copia en VicScanner)
- Ver cada página a pantalla completa, con zoom de dos dedos o doble toque
- Cambiar el orden de las páginas arrastrándolas
- Rotar o eliminar páginas sueltas y añadir notas de texto desde el visor
- Tema claro, oscuro o automático, y tres calidades para las fotos
- Compartir la app desde Ajustes: envía el APK instalado, sin documentos. Quien lo recibe debe permitir instalar apps de origen desconocido

**Archivos del teléfono**
- Pestaña Archivos: PDF, Word, Excel, PowerPoint y textos de Descargas, WhatsApp, la tarjeta SD y otras carpetas
- Buscar por nombre, filtrar por tipo o carpeta y ordenar por fecha, nombre o tamaño
- Ver un PDF sin importarlo y usarlo en cualquier función, siempre sobre una copia
- Compartir, renombrar, eliminar y ver los detalles. Los que no son PDF se abren con la app que tengas instalada

**Privacidad**
- El acceso a todos los archivos es opcional y solo se pide en la pestaña Archivos. Sin él, el resto funciona igual. Google Play solo admite ese permiso en algunos tipos de app: tenlo en cuenta si quieres publicarla.
- Los documentos se guardan solo en el teléfono y no entran en la copia de seguridad de Android. Antes de cambiar de equipo o desinstalar la app, usa **Ajustes → Guardar copia de seguridad**: crea un `.zip` con todos, que luego se recupera desde el mismo sitio. La copia no lleva contraseña.

## Requisitos

- Android 8.0 (API 26) o superior
- Google Play Services para "Escanear documento". La primera vez necesita Internet para descargar el escáner. La pestaña Cámara funciona sin él.

## Compilar

Necesitas el SDK de Android 36 y **JDK 21**. Gradle 8.13 no funciona con Java 25, y el plugin de Android necesita Java 17 como mínimo.

```
git clone https://github.com/Victor-Gonzalo-Maldonado-Vilca/VicScanner.git
```

Abre la carpeta en Android Studio y ejecuta `app`. Desde la terminal de Windows, con `JAVA_HOME` apuntando al JDK 21:

```
.\gradlew.bat assembleDebug
```

El APK queda en `app/build/outputs/apk/debug/`.

### APK firmado

Para instalar la app en otros teléfonos o pasarla a otras personas:

```
powershell -ExecutionPolicy Bypass -File .\firmar.ps1
```

La primera vez crea tu clave en `Documentos\VicScanner-firma` y te pide una contraseña. Después deja ahí mismo el APK de cada versión. Guarda una copia de la clave y de la contraseña fuera de la PC: sin ellas no podrás crear versiones que se instalen encima de la anterior. La clave no se sube al repositorio.

El APK firmado no se instala encima del de desarrollo (`assembleDebug`): hay que desinstalar la app, y eso borra sus documentos. Haz antes una copia de seguridad.

## Pruebas

Hay 89 pruebas instrumentadas que manejan la interfaz y comprueban los PDF generados. Necesitan un emulador:

```
.\gradlew.bat connectedDebugAndroidTest
```

> **Cuidado:** las pruebas borran los documentos guardados en la app. No las ejecutes en un teléfono con escaneos que quieras conservar.

## Versiones

Una actualización grande sube el primer número (1.4 → 2.0) y una pequeña, el segundo (1.4 → 1.5). Cada versión se anota en `Changelog.kt`, que es lo que muestra **Ajustes → Novedades**.

## Tecnologías

| Uso | Biblioteca |
| --- | --- |
| Interfaz | Kotlin, Jetpack Compose, Material 3, Navigation |
| Operaciones con PDF | PdfBox-Android |
| Mostrar páginas | `PdfRenderer` de Android |
| Escáner | ML Kit Document Scanner |
| Reconocer texto | ML Kit Text Recognition (modelo incluido en la app) |
| Cámara | CameraX |

## Estructura

```
app/src/main/java/com/unsa/vicscanner/
├── MainActivity.kt      navegación y escáner de Google
├── HomeScreen.kt        archivos recientes y búsqueda
├── FilesScreen.kt       pestaña Archivos: documentos del teléfono
├── FilesState.kt        búsqueda, filtros y cambios en esos archivos
├── ShortList.kt         listas cortas con "Ver más"
├── CameraScreen.kt      cámara
├── CaptureState.kt      PDF de la cámara y del escáner sin guardar
├── PhotoReview.kt       fotos tomadas: verlas y quitar una
├── MergeScreen.kt       unir PDF y fotos
├── MergeState.kt        recientes, importados y elegidos al unir
├── SplitScreen.kt       dividir un PDF
├── SplitState.kt        documento elegido, rangos y nombres al dividir
├── OrderStrip.kt        tira para cambiar el orden al unir
├── DocPicker.kt         elegir PDF: recientes y lista completa
├── DocPreview.kt        vista previa al mantener pulsado
├── PickScreen.kt        base común: elegir un PDF, importarlo y panel inferior
├── PickState.kt         lo elegido y lo importado en cada herramienta
├── ToolScreen.kt        visualizar, comprimir, rotar y proteger
├── ToolState.kt         opciones de esas cuatro herramientas
├── OcrScreen.kt         reconocer texto y qué hacer con él
├── OcrState.kt          documento elegido y texto leído
├── ImagesScreen.kt      imágenes a PDF
├── SignScreen.kt        firmar: elegir, dibujar o usar foto, y colocar
├── SignState.kt         firma, posición y tamaño
├── ResultScreen.kt      vista previa del resultado: guardar, descargar o compartir
├── ToolScreens.kt       pestaña Funciones
├── ViewerScreen.kt      visor, edición y notas
├── PageSorter.kt        ordenar páginas
├── PageViewer.kt        página completa con zoom
├── OpenPdfActivity.kt   recibe los PDF de "Abrir con"
├── BackupState.kt       guardar y recuperar la copia de seguridad
├── SettingsScreen.kt    ajustes
├── AppShare.kt          compartir la propia app
├── Buttons.kt           botones comunes
├── Fields.kt            campos comunes: buscador, nombre y contraseña
├── Changelog.kt         novedades de cada versión
└── data/                biblioteca, operaciones PDF y preferencias
```
