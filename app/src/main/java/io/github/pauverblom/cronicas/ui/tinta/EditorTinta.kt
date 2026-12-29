package io.github.pauverblom.cronicas.ui.tinta

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import io.github.pauverblom.cronicas.data.ANCHO_PAGINA
import io.github.pauverblom.cronicas.data.AjusteCurvas
import io.github.pauverblom.cronicas.data.ImagenNota
import io.github.pauverblom.cronicas.data.Nota
import io.github.pauverblom.cronicas.data.Papel
import io.github.pauverblom.cronicas.data.TINTA_MAXIMA
import io.github.pauverblom.cronicas.data.Tinta
import io.github.pauverblom.cronicas.data.Util
import io.github.pauverblom.cronicas.data.colocadas
import io.github.pauverblom.cronicas.data.listaImagenes
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.sqrt

enum class Herramienta(val etiqueta: String, val util: Util?) {
    MANO("Mover la página", null),
    PLUMA("Pluma", Util.PLUMA),
    LAPIZ("Lápiz", Util.LAPIZ),
    SUBRAYADOR("Subrayador", Util.SUBRAYADOR),
    GOMA("Goma", null),
    FOTO("Fotos", null)
}

internal enum class Guardado(val etiqueta: String) {
    FALTA("Sin guardar"), EN_MARCHA("Guardando…"), HECHO("Guardado"), FALLO("No se pudo guardar")
}

/** El tirador de girar una foto; los de 0 a 3 son sus esquinas. */
internal const val GIRAR = 4

/**
 * Una nota abierta en el lienzo. Vive en el ViewModel de la ficha: girar la pantalla no pierde nada.
 * Las posiciones se guardan en unidades de página; [escala] y [desplazamiento] dicen dónde cae la página en la pantalla.
 */
class EditorTinta(nota: Nota, private val otrasNotas: Int) {
    var nota by mutableStateOf(nota)
        private set
    private val textoImagenes = nota.imagenes
    private val imagenesIniciales = nota.listaImagenes.colocadas()
    /** De abajo arriba. */
    var imagenes by mutableStateOf(imagenesIniciales)
        private set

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
    private var guardada by mutableIntStateOf(0)
    val sucio: Boolean get() = revision != guardada
    /** La nota ya existe fuera del lienzo: aunque se quede vacía hay que guardarla. */
    private var existe = nota.id != 0L
    val porGuardar: Boolean get() = sucio && (existe || !enBlanco)
    private var escribiendo by mutableIntStateOf(0)
    private var fallo by mutableStateOf(false)
    internal val guardado: Guardado
        get() = when {
            escribiendo > 0 -> Guardado.EN_MARCHA
            fallo -> Guardado.FALLO
            porGuardar || (enBlanco && !existe) -> Guardado.FALTA
            else -> Guardado.HECHO
        }

    /** Hace con [escribir] lo que haga falta para dejar guardado lo último de [paraGuardar], y cuenta cómo va. */
    suspend fun alGuardar(escribir: suspend () -> Unit) {
        escribiendo++
        try {
            escribir()
            existe = true
            fallo = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Sigue sin guardar: se puede volver a intentar
            fallo = true
            guardada = -1
        } finally {
            escribiendo--
        }
    }

    /** Ya no cabe más tinta en las notas de este personaje (ver [TINTA_MAXIMA]). */
    var lleno by mutableStateOf(false)
        private set

    // ── Deshacer ──

    private class Paso(val trazos: List<TrazoPintado>, val imagenes: List<ImagenNota>)

    private var pasado by mutableStateOf(emptyList<Paso>())
    private var futuro by mutableStateOf(emptyList<Paso>())
    val puedeDeshacer: Boolean get() = pasado.isNotEmpty()
    val puedeRehacer: Boolean get() = futuro.isNotEmpty()

    private fun cambiar(nuevos: List<TrazoPintado>, antes: List<TrazoPintado> = trazos) {
        apuntar(Paso(antes, imagenes))
        trazos = nuevos
    }

    private fun cambiarImagenes(nuevas: List<ImagenNota>, antes: List<ImagenNota> = imagenes) {
        apuntar(Paso(trazos, antes))
        imagenes = nuevas
    }

    private fun apuntar(antes: Paso) {
        pasado = (pasado + antes).takeLast(200)
        futuro = emptyList()
        revision++
    }

    private fun volverA(p: Paso) {
        trazos = p.trazos
        if (p.imagenes != imagenes) { imagenes = p.imagenes; elegida = null }
        revision++
    }

    fun deshacer() {
        val antes = pasado.lastOrNull() ?: return
        futuro = futuro + Paso(trazos, imagenes)
        pasado = pasado.dropLast(1)
        volverA(antes)
    }

    fun rehacer() {
        val despues = futuro.lastOrNull() ?: return
        pasado = pasado + Paso(trazos, imagenes)
        futuro = futuro.dropLast(1)
        volverA(despues)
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
        // Sin moverlas, se quedan como estaban: así dos dispositivos que reciben la misma imagen tienen la misma nota
        val fotos = if (imagenes == imagenesIniciales) textoImagenes else ImagenNota.escribir(imagenes)
        nota = nota.copy(trazos = codigo, imagenes = fotos, timestamp = ahora)
        return nota
    }

    /** Una nota nueva en la que no se ha hecho nada no se guarda. */
    val enBlanco: Boolean get() = nota.titulo.isBlank() && nota.contenido.isBlank() && trazos.isEmpty() && imagenes.isEmpty() && nota.trazos.isEmpty()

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
        (imagenes.maxOfOrNull { it.limites[3] } ?: 0f) + 500f,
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
    private fun aPantalla(x: Float, y: Float): Offset = Offset(x, y) * escala + desplazamiento

    // ── Fotos ──

    /** La foto que se está colocando, por su puesto en [imagenes]. */
    var elegida by mutableStateOf<Int?>(null)
        private set
    /** Cómo estaban al empezar el gesto, y la elegida tal como la dejan los dedos, antes de enderezarla. */
    private var antesDeMover: List<ImagenNota>? = null
    private var cruda: ImagenNota? = null
    private var agarre = Offset.Zero
    private var giroAgarre = 0f

    fun elegirFoto(i: Int?) { elegida = i }

    /** Pone una foto nueva en medio de lo que se ve, y la deja elegida. */
    fun insertarFoto(foto: ImagenNota) {
        if (ilegible) return
        val v = if (escala == 0f) Rect(0f, 0f, ANCHO_PAGINA, ANCHO_PAGINA) else visible.intersect(Rect(0f, 0f, ANCHO_PAGINA, alto))
        val ancho = minOf(v.width * 0.6f, v.height * 0.6f * foto.ancho / foto.alto)
        cambiarImagenes(imagenes + foto.en(v.center.x, v.center.y, ancho, 0f))
        elegida = imagenes.lastIndex
    }

    private fun conElegida(f: (List<ImagenNota>, Int) -> Unit) { elegida?.takeIf { it in imagenes.indices }?.let { f(imagenes, it) } }

    fun quitarFoto() = conElegida { l, i -> cambiarImagenes(l.filterIndexed { k, _ -> k != i }); elegida = null }

    fun girarFoto() = conElegida { l, i ->
        val s = l[i].sitio!!
        // Al siguiente cuarto de vuelta: si estaba torcida, también la endereza
        cambiarImagenes(l.toMutableList().also { it[i] = l[i].en(s.x, s.y, s.ancho, ((s.giro / 90 + 0.01f).toInt() + 1) * 90f) })
    }

    /** Por encima o por debajo de las demás fotos; lo escrito va siempre encima de todas. */
    fun ordenarFoto(delante: Boolean) = conElegida { l, i ->
        val a = if (delante) l.lastIndex else 0
        if (a != i) { cambiarImagenes(l.toMutableList().apply { add(a, removeAt(i)) }); elegida = a }
    }

    /** La foto que hay en el punto [p] de la pantalla: la elegida si está ahí; si no, la de más arriba. */
    fun fotoEn(p: Offset): Int? {
        if (escala == 0f) return null
        val q = aPagina(p)
        elegida?.let { if (imagenes.getOrNull(it)?.contiene(q.x, q.y) == true) return it }
        return imagenes.indices.lastOrNull { imagenes[it].contiene(q.x, q.y) }
    }

    /** Las cuatro esquinas de la foto elegida en la pantalla y, la quinta, el tirador de girar, a [distancia] de su base. */
    fun tiradores(distancia: Float): List<Offset> {
        val e = elegida?.let(imagenes::getOrNull)?.esquinas ?: return emptyList()
        val l = List(4) { aPantalla(e[it * 2], e[it * 2 + 1]) }
        val lado = l[3] - l[0]
        return l + ((l[2] + l[3]) / 2f + lado / lado.getDistance().coerceAtLeast(0.01f) * distancia)
    }

    /** El tirador que se toca en [p] (0..3 las esquinas, [GIRAR] el de girar), o null. */
    fun tiradorEn(p: Offset, distancia: Float, radio: Float): Int? {
        val l = tiradores(distancia)
        if (l.isEmpty()) return null
        if ((l[GIRAR] - p).getDistance() <= radio) return GIRAR
        // En una foto pequeña los tiradores no se comen todo el sitio de moverla
        val r = minOf(radio, maxOf(12f, minOf((l[1] - l[0]).getDistance(), (l[3] - l[0]).getDistance()) * 0.35f))
        return (0..3).minByOrNull { (l[it] - p).getDistance() }?.takeIf { (l[it] - p).getDistance() <= r }
    }

    /** Empieza a colocar la elegida, tocando en [p] su [tirador] (o la foto misma si es null). */
    fun empezarFoto(p: Offset, tirador: Int?) {
        val foto = elegida?.let(imagenes::getOrNull) ?: return
        antesDeMover = imagenes
        cruda = foto
        val q = aPagina(p)
        if (tirador == GIRAR) giroAgarre = foto.sitio!!.giro - anguloDesde(foto, q)
        else if (tirador != null) agarre = Offset(foto.esquinas[tirador * 2], foto.esquinas[tirador * 2 + 1]) - q
    }

    private fun anguloDesde(foto: ImagenNota, q: Offset): Float = atan2(q.y - foto.sitio!!.y, q.x - foto.sitio.x) * 180 / PI.toFloat()

    fun transformarFoto(pan: Offset, zoom: Float, grados: Float, centro: Offset) {
        val c = aPagina(centro)
        ponerFoto((cruda ?: return).transformada(pan.x / escala, pan.y / escala, zoom, grados, c.x, c.y), grados != 0f)
    }

    fun tirarDeFoto(tirador: Int, p: Offset) {
        val foto = cruda ?: return
        val q = aPagina(p)
        if (tirador == GIRAR) {
            val s = foto.sitio!!
            ponerFoto(foto.en(s.x, s.y, s.ancho, anguloDesde(foto, q) + giroAgarre), true)
        } else {
            // Siempre desde como estaba al empezar: así no se acumulan errores
            val inicio = antesDeMover?.getOrNull(elegida ?: return) ?: return
            ponerFoto(inicio.estirada(tirador, q.x + agarre.x, q.y + agarre.y), false)
        }
    }

    private var girando = false
    private fun ponerFoto(foto: ImagenNota, gira: Boolean) {
        val i = elegida ?: return
        cruda = foto
        if (gira) girando = true
        val vista = if (girando) foto.enderezada() else foto
        imagenes = imagenes.toMutableList().also { it[i] = vista }
    }

    fun terminarFoto() {
        val antes = antesDeMover ?: return
        antesDeMover = null
        cruda = null
        girando = false
        if (antes != imagenes) cambiarImagenes(imagenes, antes)
    }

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
    /** El trazo en curso, si es de lápiz: crece con cada punto. */
    internal var grafitoVivo: Grafito? = null
        private set

    fun empezar(h: Herramienta, p: Offset, ms: Long, presion: Float?) {
        if (ilegible || escala == 0f || (lleno && h != Herramienta.GOMA)) return
        vivos.clear()
        enCurso = h
        val q = aPagina(p)
        ultimoCrudo = q
        ultimoMs = ms
        vivos.add(q.x); vivos.add(q.y); vivos.add(presion ?: 0.45f)
        grafitoVivo = if (h == Herramienta.LAPIZ) Grafito(Estuche.grosor(h), Estuche.color(h)).apply { seguir(q.x, q.y, vivos[2]) } else null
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
        // Un filtro suave quita el temblor; con lápiz de verdad, menos, y al dibujar con el de grafito casi nada
        val f = if (h == Herramienta.LAPIZ) 0.9f else if (presion != null) 0.8f else 0.65f
        vivos.add(vivos[n - 3] + (q.x - vivos[n - 3]) * f)
        vivos.add(vivos[n - 2] + (q.y - vivos[n - 2]) * f)
        vivos.add(vivos[n - 1] + (fuerza - vivos[n - 1]) * 0.35f)
        grafitoVivo?.seguir(vivos[n], vivos[n + 1], vivos[n + 2])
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
            // Tolerancia de algo menos de un píxel en la pantalla: al soltar no se nota el cambio. El lápiz no se alisa:
            // sus curvas solo guardan por dónde ha pasado la punta, con el pulso de la mano
            val tolerancia = if (h == Herramienta.LAPIZ) (0.3f / escala).coerceIn(0.05f, 0.4f) else (0.8f / escala).coerceIn(0.15f, 1.2f)
            val t = AjusteCurvas.trazo(h.util!!, Estuche.color(h), Estuche.grosor(h), puntosVivos, tolerancia)
            cambiar(trazos + TrazoPintado(t))
        }
        vivos.clear()
        grafitoVivo = null
        pulsoVivo++
    }

    /** Descarta el trazo: era el principio de un gesto con dos dedos, o la palma. */
    fun cancelar() {
        antesDeBorrar?.let { trazos = it }
        antesDeBorrar = null
        enCurso = null
        vivos.clear()
        grafitoVivo = null
        pulsoVivo++
    }

    private fun borrar(a: Offset, b: Offset) {
        val r = Estuche.grosor(Herramienta.GOMA) / 2
        val quedan = trazos.filterNot { it.trazo.toca(a.x, a.y, b.x, b.y, r) }
        if (quedan.size != trazos.size) trazos = quedan
    }
}
