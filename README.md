# VicScanner

App Android para escanear documentos y trabajar con PDF desde el teléfono. Gratis y sin anuncios.

<p>
  <img src="docs/capturas/inicio.png" width="240" alt="Inicio con los archivos recientes">
  <img src="docs/capturas/funciones.png" width="240" alt="Herramientas PDF">
  <img src="docs/capturas/visor.png" width="240" alt="Visor de un PDF de cuatro páginas">
</p>
<p>
  <img src="docs/capturas/firmar.png" width="240" alt="Firmar un PDF dibujando con el dedo">
  <img src="docs/capturas/camara.png" width="240" alt="Cámara para fotografiar documentos">
  <img src="docs/capturas/oscuro.png" width="240" alt="Inicio con el tema oscuro">
</p>

## Funciones

**Crear PDF**
- Escanear con detección de bordes, recorte y filtros (escáner de documentos de Google)
- Tomar fotos con la cámara de la app: cada foto es una página
- Convertir imágenes de la galería

**Herramientas**
- Unir varios PDF en el orden que elijas
- Dividir por rangos (`1-3, 4-6, 7`) o en páginas sueltas
- Comprimir (las páginas pasan a ser imágenes, así que el texto deja de ser seleccionable)
- Firmar dibujando con el dedo
- Rotar páginas
- Proteger con contraseña

**Organizar y editar**
- Buscar, renombrar, eliminar, compartir y guardar una copia fuera de la app
- Ver cada página a pantalla completa, con zoom de dos dedos o doble toque
- Rotar o eliminar páginas sueltas y añadir notas de texto desde el visor
- Tema claro, oscuro o automático, y tres calidades para las fotos

## Requisitos

- Android 8.0 (API 26) o superior
- Google Play Services para "Escanear PDF". La primera vez necesita Internet para descargar el escáner. La pestaña Cámara funciona sin él.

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

## Pruebas

Hay 35 pruebas instrumentadas que manejan la interfaz y comprueban los PDF generados. Necesitan un emulador:

```
.\gradlew.bat connectedDebugAndroidTest
```

> **Cuidado:** las pruebas borran los documentos guardados en la app. No las ejecutes en un teléfono con escaneos que quieras conservar.

## Tecnologías

| Uso | Biblioteca |
| --- | --- |
| Interfaz | Kotlin, Jetpack Compose, Material 3, Navigation |
| Operaciones con PDF | PdfBox-Android |
| Mostrar páginas | `PdfRenderer` de Android |
| Escáner | ML Kit Document Scanner |
| Cámara | CameraX |

## Estructura

```
app/src/main/java/com/unsa/vicscanner/
├── MainActivity.kt      navegación y escáner de Google
├── HomeScreen.kt        archivos recientes y búsqueda
├── CameraScreen.kt      cámara
├── ToolScreens.kt       herramientas PDF
├── ViewerScreen.kt      visor, edición y notas
├── PageViewer.kt        página completa con zoom
├── SettingsScreen.kt    ajustes
└── data/                biblioteca, operaciones PDF y preferencias
```
