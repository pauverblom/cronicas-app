package io.github.pauverblom.cronicas.ui.plataforma

import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import android.content.res.Configuration
import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import io.github.pauverblom.cronicas.ui.tinta.Malla
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.interaction.MutableInteractionSource
import android.app.Application
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.Dispatchers
import io.github.pauverblom.cronicas.data.documento.ArchivoPdf
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * Lo que depende de Android en la interfaz. La versión web de la app (módulo web) tiene un archivo con las mismas
 * declaraciones; el resto de la interfaz se comparte tal cual.
 */

/** Un archivo elegido por el usuario (para abrir o guardar). */
typealias Archivo = Uri

/** Mensaje breve al usuario (un toast). */
class Aviso(private val mostrar: (String, Boolean) -> Unit) {
    operator fun invoke(texto: String, largo: Boolean = false) = mostrar(texto, largo)
}

@Composable
fun rememberAviso(): Aviso {
    val context = LocalContext.current
    return remember(context) {
        Aviso { texto, largo -> Toast.makeText(context, texto, if (largo) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show() }
    }
}

/** Lee un archivo elegido desde un componente, sin pasar por un ViewModel. */
@Composable
fun rememberLeerArchivo(): suspend (Archivo) -> ByteArray {
    val app = LocalContext.current.applicationContext as Application
    return remember(app) { { archivo -> leerArchivo(app, archivo) } }
}

/** Pide dónde guardar un archivo de tipo [mime]; la función devuelta recibe el nombre sugerido. */
@Composable
fun rememberGuardarArchivo(mime: String, onElegido: (Archivo) -> Unit): (nombre: String) -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
        if (uri != null) onElegido(uri)
    }
    return { nombre -> launcher.launch(nombre) }
}

/** Pide un archivo para abrir, de alguno de los tipos [tipos]. */
@Composable
fun rememberAbrirArchivo(tipos: Array<String>, onElegido: (Archivo) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onElegido(uri)
    }
    return { launcher.launch(tipos) }
}

/** Pide un PDF, que se lee al importarlo. */
@Composable
fun rememberAbrirPdf(onElegido: (ArchivoPdf) -> Unit): () -> Unit = rememberAbrirArchivo(arrayOf("application/pdf"), onElegido)

/** Pide una foto de la galería. */
@Composable
fun rememberAbrirFoto(onElegida: (Archivo) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) onElegida(uri) }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

suspend fun leerArchivo(app: Application, archivo: Archivo): ByteArray = withContext(Dispatchers.IO) {
    app.contentResolver.openInputStream(archivo)!!.use { it.readBytes() }
}

suspend fun escribirArchivo(app: Application, archivo: Archivo, bytes: ByteArray) = withContext(Dispatchers.IO) {
    app.contentResolver.openOutputStream(archivo)!!.use { it.write(bytes) }
}

/** Lo que Coil necesita para mostrar un archivo elegido (p. ej. el retrato antes de recortarlo). */
fun modeloArchivo(archivo: Archivo): Any = archivo

/** Lo que Coil necesita para mostrar el retrato guardado en [path], o null si no hay. */
fun modeloRetrato(path: String?): Any? = path?.let(::File)?.takeIf { it.exists() }

/** Abre el menú de compartir del sistema con un texto. */
@Composable
fun rememberCompartirTexto(): (String) -> Unit {
    val contexto = LocalContext.current
    return { texto ->
        val envio = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, texto)
        contexto.startActivity(android.content.Intent.createChooser(envio, null))
    }
}

private val azar by lazy { java.security.SecureRandom() }

/** Un número aleatorio criptográfico en `0 until n`, para los códigos. */
fun azarSeguro(n: Int): Int = azar.nextInt(n)

fun ahora(): Long = System.currentTimeMillis()

private val formatoFecha = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "ES"))

/** «31/12/2026 18:05». */
fun formatoFechaHora(ms: Long): String = synchronized(formatoFecha) { formatoFecha.format(Date(ms)) }

/** Botón o gesto de atrás del sistema. */
@Composable
fun ManejarAtras(activo: Boolean = true, onAtras: () -> Unit) = BackHandler(enabled = activo, onBack = onAtras)

/** Falso si el usuario ha quitado las animaciones del sistema (escala de animación 0). */
@Composable
fun animacionesDelSistema(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
}

/** Si el sistema da los colores del fondo de pantalla (Material You, Android 12+). */
fun materialYouDisponible(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Colores del fondo de pantalla (Material You, Android 12+), o null si el sistema no los da. */
@Composable
fun esquemaDinamico(oscuro: Boolean): ColorScheme? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val context = LocalContext.current
    return remember(oscuro) { if (oscuro) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context) }
}

/** Ancho de la ventana en dp (para elegir entre una y dos columnas). */
@Composable
fun anchoVentanaDp(): Int = LocalConfiguration.current.screenWidthDp

/** Color de la franja de la barra de estado (solo en la web; en Android lo hace MainActivity). */
@Suppress("UNUSED_PARAMETER")
fun pintarBarraSistema(argb: Int) {}

/** Si un campo puede enfocarse solo al abrirse (y sacar el teclado) sin que se toque. */
fun enfocarSinToqueDisponible(): Boolean = true

/**
 * Qué toca la pantalla y con qué fuerza (0..1, o null si no se sabe: un dedo o un ratón no lo dicen).
 * [goma]: la punta de goma de un lápiz, o el lápiz con su botón pulsado.
 */
class LecturaPuntero(val lapiz: Boolean, val raton: Boolean, val goma: Boolean, val presion: Float?)

fun leerPuntero(evento: PointerEvent, p: PointerInputChange): LecturaPuntero {
    val lapiz = p.type == PointerType.Stylus || p.type == PointerType.Eraser
    val goma = p.type == PointerType.Eraser || (lapiz && evento.buttons.isSecondaryPressed)
    return LecturaPuntero(lapiz, p.type == PointerType.Mouse, goma, p.pressure.takeIf { lapiz })
}

/** Ventana de los diálogos: ocupa la pantalla para poder apartarse del teclado. */
/** Llama a [f] cuando el sistema se queda sin memoria, o cuando la app deja de verse. */
@Composable
fun AlFaltarMemoria(f: () -> Unit) {
    val contexto = LocalContext.current.applicationContext
    val hacer by rememberUpdatedState(f)
    DisposableEffect(contexto) {
        val aviso = object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) = hacer()
            override fun onConfigurationChanged(c: Configuration) = Unit
            @Deprecated("Deprecated in Java")
            override fun onLowMemory() = hacer()
        }
        contexto.registerComponentCallbacks(aviso)
        onDispose { contexto.unregisterComponentCallbacks(aviso) }
    }
}

/** Lo que mide una unidad de la rueda del ratón, en píxeles independientes: en Android viene en muescas. */
const val PUNTOS_POR_RUEDA = 64f

fun propiedadesDialogo() = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)

/**
 * Dentro de un diálogo a pantalla completa: su ventana ocupa también el sitio de las barras del sistema y el de la
 * cámara. Compose le da el tamaño de la pantalla, pero el sistema la encaja entre las barras (desde Android 11) y debajo
 * del agujero de la cámara, y el contenido se corta por abajo.
 */
@Composable
fun VentanaCompleta() {
    val ventana = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    SideEffect {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ventana.attributes = ventana.attributes.apply {
            fitInsetsTypes = 0
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
    }
}

/**
 * Escritura nativa sobre los campos: solo hace falta en la web en pantallas táctiles (ver la versión web).
 * En Android los campos de Compose ya usan el teclado del sistema, así que no hay editor.
 */
class EditorNativo private constructor() {
    fun abrir() {}

    @Suppress("UNUSED_PARAMETER")
    @Composable
    fun Texto(
        valor: String,
        onValor: (String) -> Unit,
        estilo: TextStyle,
        unaLinea: Boolean,
        minLineas: Int,
        teclado: KeyboardOptions,
        marcador: String?,
        colorMarcador: Color,
        colorCursor: Color,
        descripcion: String?
    ) {}
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun rememberEditorNativo(interaccion: MutableInteractionSource): EditorNativo? = null

// ── El lápiz ──

/** Si [dibujarMalla] pinta algo: Android no dibuja triángulos con la aceleración gráfica hasta la versión 10. */
val mallasDisponibles: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

/** Pinta los triángulos de [m]: el color de cada vértice por la textura de [pintura]. */
fun Canvas.dibujarMalla(m: Malla, pintura: Paint) = nativeCanvas.drawVertices(
    android.graphics.Canvas.VertexMode.TRIANGLES, m.posiciones.size, m.posiciones, 0, m.textura, 0, m.colores, 0,
    m.indices, 0, m.indices.size, pintura.asFrameworkPaint()
)

/** Una imagen cuadrada blanca, con la opacidad de cada píxel en [alfa]. */
fun imagenBlanca(lado: Int, alfa: ByteArray): ImageBitmap =
    Bitmap.createBitmap(IntArray(alfa.size) { (alfa[it].toInt() shl 24) or 0xFFFFFF }, lado, lado, Bitmap.Config.ARGB_8888).asImageBitmap()

/** Lee un texto de los que trae la app (assets), por su nombre. */
@Composable
fun rememberLectorTexto(): suspend (String) -> String {
    val assets = LocalContext.current.applicationContext.assets
    return remember(assets) { { nombre -> withContext(Dispatchers.IO) { assets.open(nombre).bufferedReader().use { it.readText() } } } }
}

// ── El mapa de la crónica ──

/** Lee una tesela de assets/mapa por su nombre; null si no está. */
@Composable
fun rememberLectorMapa(): suspend (String) -> ImageBitmap? {
    val assets = LocalContext.current.applicationContext.assets
    return remember(assets) {
        { nombre ->
            withContext(Dispatchers.IO) {
                // Sin transparencia, en la mitad de memoria: hay decenas a la vez
                val opciones = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
                runCatching { assets.open("mapa/$nombre.webp").use { BitmapFactory.decodeStream(it, null, opciones) } }.getOrNull()?.asImageBitmap()
            }
        }
    }
}
