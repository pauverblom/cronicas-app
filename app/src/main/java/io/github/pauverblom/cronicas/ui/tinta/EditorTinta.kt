package io.github.pauverblom.cronicas.ui.tinta

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import io.github.pauverblom.cronicas.data.ANCHO_PAGINA
import io.github.pauverblom.cronicas.data.AjusteCurvas
import io.github.pauverblom.cronicas.data.Nota
import io.github.pauverblom.cronicas.data.Papel
import io.github.pauverblom.cronicas.data.TINTA_MAXIMA
import io.github.pauverblom.cronicas.data.Tinta
import io.github.pauverblom.cronicas.data.Util
import io.github.pauverblom.cronicas.data.esLienzo
import io.github.pauverblom.cronicas.data.listaImagenes
import kotlin.math.sqrt

enum class Herramienta(val etiqueta: String, val util: Util?) {
    MANO("Mover la página", null),
    PLUMA("Pluma", Util.PLUMA),
    LAPIZ("Lápiz", Util.LAPIZ),
    SUBRAYADOR("Subrayador", Util.SUBRAYADOR),
    GOMA("Goma", null)
}

/** Lo elegido en la barra; se recuerda de una nota a otra mientras la app siga abierta. */
object Estuche {
    var herramienta by mutableStateOf(Herramienta.PLUMA)
    /** Con la que dibuja el lápiz aunque esté elegida la mano. */
    var ultima by mutableStateOf(Herramienta.PLUMA)
    /** Si un dedo dibuja o mueve la página. Al usar un lápiz por primera vez, los dedos pasan a mover. */
    var dedoDibuja by mutableStateOf(true)
    private var lapizVisto = false

    private val colores = mutableStateMapOf(
        Herramienta.PLUMA to COLORES_TINTA[0], Herramienta.LAPIZ to 0xFF3D3A38.toInt(), Herramienta.SUBRAYADOR to COLORES_SUBRAYADOR[0]
    )
    private val grosores = mutableStateMapOf(Herramienta.PLUMA to 1, Herramienta.LAPIZ to 1, Herramienta.SUBRAYADOR to 1, Herramienta.GOMA to 1)

    fun elegir(h: Herramienta) {
        herramienta = h
        if (h != Herramienta.MANO) ultima = h
    }

    fun color(h: Herramienta): Int = colores[h] ?: COLORES_TINTA[0]
    fun ponerColor(h: Herramienta, argb: Int) { colores[h] = argb }
    fun nivelGrosor(h: Herramienta): Int = grosores[h] ?: 1
    fun ponerGrosor(h: Herramienta, nivel: Int) { grosores[h] = nivel }

    /** Grosor en unidades de página; en la goma, su radio. */
    fun grosor(h: Herramienta, nivel: Int = nivelGrosor(h)): Float = when (h) {
        Herramienta.PLUMA -> floatArrayOf(2.5f, 4.5f, 8f)[nivel]
        Herramienta.LAPIZ -> floatArrayOf(2.5f, 4f, 9f)[nivel]
        Herramienta.SUBRAYADOR -> floatArrayOf(16f, 28f, 44f)[nivel]
        else -> floatArrayOf(6f, 14f, 32f)[nivel]
    }

    fun usarLapiz() {
        if (!lapizVisto) { lapizVisto = true; dedoDibuja = false }
    }
}

internal val COLORES_TINTA = listOf(0xFF2B2118, 0xFF7A1F17, 0xFF2848A8, 0xFF2E7D5B, 0xFF6A3FA0, 0xFFB5651D, 0xFF7B7369).map { it.toInt() }
internal val COLORES_SUBRAYADOR = listOf(0xFFFFC93C, 0xFF7FCB7A, 0xFF6FB7F2, 0xFFF58FB0, 0xFFF39A4A).map { it.toInt() }

/**
 * Una nota abierta en el lienzo. Vive en el ViewModel de la ficha: girar la pantalla no pierde nada.
 * Las posiciones se guardan en unidades de página; [escala] y [desplazamiento] dicen dónde cae la página en la pantalla.
 */
class EditorTinta(nota: Nota, private val otrasNotas: Int) {
    var nota by mutableStateOf(nota)
        private set
    val imagenes = nota.listaImagenes
    private val altoImagenes = altoImagenes(imagenes)

    private val inicial = Tinta.leer(nota.trazos)
    /** Escrita con una versión más nueva de la app: se puede leer su texto, pero no se toca. */
    val ilegible = inicial == null

    var papel by mutableStateOf((inicial ?: Tinta()).papel)
        private set
    internal var trazos by mutableStateOf((inicial ?: Tinta()).trazos.map(::TrazoPintado))
        private set

    /** Cambia con cada cambio por guardar. */
    var revision by mutableIntStateOf(0)
        private set
    private var guardada = 0
    val sucio: Boolean get() = revision != guardada

    /** Ya no cabe más tinta en las notas de este personaje (ver [TINTA_MAXIMA]). */
    var lleno by mutableStateOf(false)
        private set

    // ── Deshacer ──

    private var pasado by mutableStateOf(emptyList<List<TrazoPintado>>())
    private var futuro by mutableStateOf(emptyList<List<TrazoPintado>>())
    val puedeDeshacer: Boolean get() = pasado.isNotEmpty()
    val puedeRehacer: Boolean get() = futuro.isNotEmpty()

    private fun cambiar(nuevos: List<TrazoPintado>, antes: List<TrazoPintado> = trazos) {
        pasado = (pasado + listOf(antes)).takeLast(200)
        futuro = emptyList()
        trazos = nuevos
        revision++
    }

    fun deshacer() {
        val antes = pasado.lastOrNull() ?: return
        futuro = futuro + listOf(trazos)
        pasado = pasado.dropLast(1)
        trazos = antes
        revision++
    }

    fun rehacer() {
        val despues = futuro.lastOrNull() ?: return
        pasado = pasado + listOf(trazos)
        futuro = futuro.dropLast(1)
        trazos = despues
        revision++
    }

    fun vaciar() { if (trazos.isNotEmpty()) cambiar(emptyList()) }

    fun ponerPapel(p: Papel) { if (p != papel) { papel = p; revision++ } }

    fun ponerTexto(titulo: String, contenido: String) {
        nota = nota.copy(titulo = titulo, contenido = contenido)
        revision++
    }

    /** La nota con lo escrito, para guardarla. */
    fun paraGuardar(ahora: Long): Nota {
        val codigo = if (ilegible) nota.trazos else Tinta(papel, trazos.map { it.trazo }).codificar()
        lleno = otrasNotas + codigo.length > TINTA_MAXIMA
        guardada = revision
        nota = nota.copy(trazos = codigo, timestamp = ahora)
        return nota
    }

    /** Una nota nueva en la que no se ha hecho nada no se guarda. */
    val enBlanco: Boolean get() = nota.titulo.isBlank() && nota.contenido.isBlank() && trazos.isEmpty() && !nota.esLienzo

    // ── Vista ──

    /** Píxeles por unidad de página; 0 hasta que se conoce el tamaño del lienzo. */
    var escala by mutableFloatStateOf(0f)
        private set
    var desplazamiento by mutableStateOf(Offset.Zero)
        private set
    private var lienzo = Size.Zero

    /** Alto de la página: siempre queda sitio para seguir escribiendo debajo. */
    val alto: Float get() = maxOf(
        // Al menos toda la pantalla
        if (escala == 0f) 1500f else lienzo.height / escalaBase(),
        altoImagenes + 500f,
        (trazos.maxOfOrNull { it.trazo.limites[3] } ?: 0f) + 900f
    )

    fun medir(s: Size) {
        if (s == lienzo || s.width <= 0f || s.height <= 0f) return
        // Al girar la pantalla se conserva lo ampliado respecto a ver la página entera de ancho
        val ampliada = if (escala == 0f) 1f else escala / escalaBase()
        val arriba = if (escala == 0f) 0f else -desplazamiento.y / escala
        lienzo = s
        escala = escalaBase() * ampliada
        desplazamiento = limitar(Offset(desplazamiento.x, -arriba * escala))
    }

    private fun escalaBase(): Float = lienzo.width / ANCHO_PAGINA

    fun mover(d: Offset) { desplazamiento = limitar(desplazamiento + d) }

    /** Amplía [factor] veces dejando quieto el punto [centro] de la pantalla. */
    fun ampliar(factor: Float, centro: Offset) {
        val nueva = (escala * factor).coerceIn(escalaBase() * 0.4f, escalaBase() * 12f)
        desplazamiento = limitar(centro - (centro - desplazamiento) * (nueva / escala), nueva)
        escala = nueva
    }

    private fun limitar(d: Offset, e: Float = escala): Offset {
        val ancho = ANCHO_PAGINA * e
        val x = if (ancho <= lienzo.width) (lienzo.width - ancho) / 2 else d.x.coerceIn(lienzo.width - ancho, 0f)
        return Offset(x, d.y.coerceIn(minOf(0f, lienzo.height - alto * e), 0f))
    }

    val visible: Rect
        get() = if (escala == 0f) Rect.Zero else
            Rect(-desplazamiento.x / escala, -desplazamiento.y / escala, (lienzo.width - desplazamiento.x) / escala, (lienzo.height - desplazamiento.y) / escala)

    private fun aPagina(p: Offset): Offset = (p - desplazamiento) / escala

    // ── Trazo en curso ──

    private val vivos = ArrayList<Float>()
    /** Cambia con cada punto nuevo, para volver a pintar solo el trazo en curso. */
    internal var pulsoVivo by mutableIntStateOf(0)
        private set
    internal var enCurso: Herramienta? = null
        private set
    private var antesDeBorrar: List<TrazoPintado>? = null
    private var ultimoMs = 0L
    private var ultimoCrudo = Offset.Zero

    internal val puntosVivos: FloatArray get() = vivos.toFloatArray()

    fun empezar(h: Herramienta, p: Offset, ms: Long, presion: Float?) {
        if (ilegible || escala == 0f || (lleno && h != Herramienta.GOMA)) return
        vivos.clear()
        enCurso = h
        val q = aPagina(p)
        ultimoCrudo = q
        ultimoMs = ms
        vivos.add(q.x); vivos.add(q.y); vivos.add(presion ?: 0.45f)
        if (h == Herramienta.GOMA) {
            antesDeBorrar = trazos
            borrar(q, q)
        }
        pulsoVivo++
    }

    fun seguir(p: Offset, ms: Long, presion: Float?) {
        val h = enCurso ?: return
        val q = aPagina(p)
        if (h == Herramienta.GOMA) {
            borrar(ultimoCrudo, q)
            ultimoCrudo = q
            vivos.clear()
            vivos.add(q.x); vivos.add(q.y); vivos.add(1f)
            pulsoVivo++
            return
        }
        val n = vivos.size
        val d = q - ultimoCrudo
        val largo = sqrt(d.x * d.x + d.y * d.y)
        // Menos de medio píxel no aporta nada
        if (largo * escala < 0.5f) return
        // Sin presión de verdad, se imita: rápido, fino; despacio, grueso
        val fuerza = presion ?: (0.62f - largo * escala / (ms - ultimoMs).coerceAtLeast(1) * 0.09f).coerceIn(0.2f, 0.62f)
        // Un filtro suave quita el temblor; con lápiz, menos
        val f = if (presion != null) 0.8f else 0.65f
        vivos.add(vivos[n - 3] + (q.x - vivos[n - 3]) * f)
        vivos.add(vivos[n - 2] + (q.y - vivos[n - 2]) * f)
        vivos.add(vivos[n - 1] + (fuerza - vivos[n - 1]) * 0.35f)
        ultimoCrudo = q
        ultimoMs = ms
        pulsoVivo++
    }

    /** Levantar el lápiz: los puntos se convierten en curvas de Bézier. */
    fun terminar() {
        val h = enCurso ?: return
        enCurso = null
        if (h == Herramienta.GOMA) {
            val antes = antesDeBorrar
            antesDeBorrar = null
            if (antes != null && antes.size != trazos.size) cambiar(trazos, antes)
        } else {
            // El filtro va un poco por detrás: el trazo acaba donde se levantó
            vivos.add(ultimoCrudo.x); vivos.add(ultimoCrudo.y); vivos.add(vivos[vivos.size - 3])
            // Tolerancia de algo menos de un píxel en la pantalla: al soltar no se nota el cambio
            val t = AjusteCurvas.trazo(h.util!!, Estuche.color(h), Estuche.grosor(h), puntosVivos, (0.8f / escala).coerceIn(0.15f, 1.2f))
            cambiar(trazos + TrazoPintado(t))
        }
        vivos.clear()
        pulsoVivo++
    }

    /** Descarta el trazo: era el principio de un gesto con dos dedos, o la palma. */
    fun cancelar() {
        antesDeBorrar?.let { trazos = it }
        antesDeBorrar = null
        enCurso = null
        vivos.clear()
        pulsoVivo++
    }

    private fun borrar(a: Offset, b: Offset) {
        val r = Estuche.grosor(Herramienta.GOMA)
        val quedan = trazos.filterNot { it.trazo.toca(a.x, a.y, b.x, b.y, r) }
        if (quedan.size != trazos.size) trazos = quedan
    }
}
