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
import io.github.pauverblom.cronicas.data.ALTO_PAGINA
import io.github.pauverblom.cronicas.data.Hoja
import io.github.pauverblom.cronicas.data.Notita
import io.github.pauverblom.cronicas.data.PaginaPdf
import io.github.pauverblom.cronicas.data.juntar
import io.github.pauverblom.cronicas.data.nuevoUidNota
import io.github.pauverblom.cronicas.data.paginar
import io.github.pauverblom.cronicas.data.documento.CambiosDocumento
import io.github.pauverblom.cronicas.data.documento.ContenidoHoja
import io.github.pauverblom.cronicas.data.documento.HojaIndice
import io.github.pauverblom.cronicas.data.documento.paginaPdf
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
    FOTO("Fotos", null),
    NOTITA("Notitas", null)
}

internal enum class Guardado(val etiqueta: String) {
    FALTA("Sin guardar"), EN_MARCHA("Guardando…"), HECHO("Guardado"), FALLO("No se pudo guardar")
}

/** El tirador de girar una foto; los de 0 a 3 son sus esquinas. */
internal const val GIRAR = 4

/** Una página abierta. No cambia: cada cambio hace otra, y las demás se quedan como estaban (así se deshace). */
internal class HojaAbierta(
    val id: String, val alto: Float, val pdf: PaginaPdf? = null, val trazos: List<TrazoPintado> = emptyList(),
    val imagenes: List<ImagenNota> = emptyList(), val notitas: List<Notita> = emptyList(), guardada: ContenidoHoja? = null
) {
    fun con(trazos: List<TrazoPintado> = this.trazos, imagenes: List<ImagenNota> = this.imagenes, notitas: List<Notita> = this.notitas) =
        HojaAbierta(id, alto, pdf, trazos, imagenes, notitas)

    val vacia: Boolean get() = trazos.isEmpty() && imagenes.isEmpty() && notitas.isEmpty()

    fun hoja() = Hoja(alto, trazos.map { it.trazo }, imagenes, notitas)

    /** En los documentos, cada página se guarda por separado; una que no se ha tocado, tal como estaba. */
    val contenido: ContenidoHoja by lazy {
        guardada ?: ContenidoHoja(Tinta(trazos = trazos.map { it.trazo }, notitas = notitas).codificar(), ImagenNota.escribir(imagenes))
    }

    companion object {
        /** Una página de un documento. */
        fun de(h: HojaIndice, c: ContenidoHoja?): HojaAbierta {
            val tinta = Tinta.leer(c?.trazos.orEmpty()) ?: Tinta()
            return HojaAbierta(
                h.id, h.alto, h.paginaPdf, tinta.trazos.map(::TrazoPintado), ImagenNota.leer(c?.imagenes.orEmpty()), tinta.notitas, c ?: ContenidoHoja()
            )
        }

        fun de(h: Hoja) = HojaAbierta(nuevoUidNota(), h.alto, null, h.trazos.map(::TrazoPintado), h.imagenes, h.notitas)
    }
}

/** Separación entre páginas en la pantalla, en unidades de página. */
internal const val ENTRE_PAGINAS = 28f

/**
 * Una nota abierta en el lienzo. Vive en el ViewModel de la ficha: girar la pantalla no pierde nada.
 * Las posiciones se guardan en unidades de página, desde la esquina de cada una. En la pantalla las páginas van en una
 * columna, la «mesa», o de dos en dos como en un libro ([doble]); [escala] y [desplazamiento] dicen dónde cae la mesa.
 *
 * También abre un documento de una campaña ([documento] no es null): las páginas de un PDF son páginas como las demás.
 */
class EditorTinta internal constructor(nota: Nota, private val otrasNotas: Int, documento: List<HojaAbierta>?, papelDocumento: Papel) {
    constructor(nota: Nota, otrasNotas: Int) : this(nota, otrasNotas, null, Papel.RAYAS)

    val esDocumento = documento != null
    var nota by mutableStateOf(nota)
        private set
    private val textoImagenes = nota.imagenes
    private val imagenesIniciales = nota.listaImagenes.colocadas()

    private val inicial = Tinta.leer(nota.trazos)
    /** Escrita con una versión más nueva de la app: se puede leer su texto, pero no se toca. */
    val ilegible = inicial == null

    var papel by mutableStateOf(if (documento != null) papelDocumento else (inicial ?: Tinta()).papel)
        private set
    internal var hojas by mutableStateOf(documento ?: paginar(inicial ?: Tinta(), nota.listaImagenes).map(HojaAbierta::de))
        private set
    /** Las páginas de la última vez que se guardó, y las de la última que salió bien. */
    private var guardadas = hojas
    private var confirmadas = hojas

    /** Los hashes de los PDF de sus páginas. */
    val pdfs: Set<String> get() = hojas.mapNotNull { it.pdf?.hash }.toSet()

    /** Las fotos de todas las páginas, seguidas; en cada una, de abajo arriba. */
    val imagenes: List<ImagenNota> get() = hojas.flatMap { it.imagenes }
    internal val trazos: List<TrazoPintado> get() = hojas.flatMap { it.trazos }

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
            confirmadas = guardadas
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Sigue sin guardar: se puede volver a intentar
            fallo = true
            guardada = -1
            guardadas = confirmadas
        } finally {
            escribiendo--
        }
    }

    /** Ya no cabe más tinta en las notas de este personaje (ver [TINTA_MAXIMA]). */
    var lleno by mutableStateOf(false)
        private set

    // ── Deshacer ──

    private var pasado by mutableStateOf(emptyList<List<HojaAbierta>>())
    private var futuro by mutableStateOf(emptyList<List<HojaAbierta>>())
    val puedeDeshacer: Boolean get() = pasado.isNotEmpty()
    val puedeRehacer: Boolean get() = futuro.isNotEmpty()

    private fun cambiar(nuevas: List<HojaAbierta>, antes: List<HojaAbierta> = hojas) {
        pasado = (pasado + listOf(antes)).takeLast(200)
        futuro = emptyList()
        hojas = nuevas
        revision++
    }

    private fun con(i: Int, h: HojaAbierta): List<HojaAbierta> = hojas.toMutableList().also { it[i] = h }

    private fun volverA(p: List<HojaAbierta>) {
        saltos++
        if (p.flatMap { it.imagenes } != imagenes) elegida = null
        hojas = p
        revision++
        desplazamiento = limitar(desplazamiento)
    }

    fun deshacer() {
        val antes = pasado.lastOrNull() ?: return
        futuro = futuro + listOf(hojas)
        pasado = pasado.dropLast(1)
        volverA(antes)
    }

    fun rehacer() {
        val despues = futuro.lastOrNull() ?: return
        pasado = pasado + listOf(hojas)
        futuro = futuro.dropLast(1)
        volverA(despues)
    }

    /** Borra lo escrito en la página que se ve. */
    fun vaciar() {
        val i = actual
        if (hojas[i].trazos.isNotEmpty()) cambiar(con(i, hojas[i].con(trazos = emptyList())))
    }

    // ── Páginas ──

    /** Una página en blanco detrás de la [i], del mismo tamaño si es la de un PDF. */
    fun anadirHoja(i: Int) {
        if (ilegible) return
        elegida = null
        val alto = hojas[i].takeIf { it.pdf != null }?.alto ?: ALTO_PAGINA
        cambiar(hojas.toMutableList().apply { add(i + 1, HojaAbierta(nuevoUidNota(), alto)) })
    }

    fun duplicarHoja(i: Int) {
        if (ilegible) return
        elegida = null
        val h = hojas[i]
        cambiar(hojas.toMutableList().apply { add(i + 1, HojaAbierta(nuevoUidNota(), h.alto, h.pdf, h.trazos, h.imagenes, h.notitas, h.contenido)) })
    }

    /** Siempre queda al menos una. */
    fun quitarHoja(i: Int) {
        if (ilegible) return
        elegida = null
        cambiar(hojas.filterIndexed { k, _ -> k != i }.ifEmpty { listOf(HojaAbierta(nuevoUidNota(), ALTO_PAGINA)) })
        saltos++
        desplazamiento = limitar(desplazamiento)
    }

    /** Deja las páginas en el orden de [ids]. */
    fun ordenarHojas(ids: List<String>) {
        if (ilegible) return
        val nuevas = ids.mapNotNull { id -> hojas.firstOrNull { it.id == id } }
        if (nuevas.size != hojas.size || nuevas == hojas) return
        elegida = null
        cambiar(nuevas)
    }

    /** Las páginas que ocupan el centro de la pantalla: una, o las dos de la fila. */
    val actuales: IntRange get() {
        if (escala == 0f) return alAbrir.coerceIn(hojas.indices).let { it..it }
        val y = (lienzo.height / 2 - desplazamiento.y) / escala
        return primeraEn(y)..hojaEn(y)
    }

    /** La página en la que se está: de las dos de una fila, la última en la que se ha escrito. */
    val actual: Int get() = actuales.let { if (hojaViva in it) hojaViva else it.first }

    fun irAHoja(i: Int) {
        saltos++
        // Antes de medir el lienzo todavía no se sabe dónde cae: se va al medirlo
        if (escala == 0f) alAbrir = i
        else desplazamiento = limitar(Offset(desplazamiento.x, -arriba(i.coerceIn(hojas.indices)) * escala))
    }
    private var alAbrir = 0

    fun ponerPapel(p: Papel) { if (p != papel) { papel = p; revision++ } }

    fun ponerTexto(titulo: String, contenido: String) {
        nota = nota.copy(titulo = titulo, contenido = contenido)
        revision++
    }

    /** La nota con lo escrito, para guardarla. */
    fun paraGuardar(ahora: Long): Nota {
        val (tinta, todas) = juntar(papel, hojas.map { it.hoja() })
        val codigo = if (ilegible) nota.trazos else tinta.codificar()
        lleno = otrasNotas + codigo.length > TINTA_MAXIMA
        guardada = revision
        // Sin moverlas, se quedan como estaban: así dos dispositivos que reciben la misma imagen tienen la misma nota
        val fotos = if (todas == imagenesIniciales) textoImagenes else ImagenNota.escribir(todas)
        nota = nota.copy(trazos = codigo, imagenes = fotos, timestamp = ahora)
        return nota
    }

    /** Lo que ha cambiado en un documento desde la última vez que se guardó. */
    internal fun cambiosDocumento(): CambiosDocumento {
        val antes = guardadas.associateBy { it.id }
        val tocadas = hojas.filter { it !== antes[it.id] && it.contenido != antes[it.id]?.contenido.orVacio() }
        lleno = hojas.any { it !== antes[it.id] && it.contenido.trazos.length > TINTA_MAXIMA }
        val indice = hojas.map { HojaIndice(it.id, it.alto, it.pdf?.hash.orEmpty(), it.pdf?.numero ?: 0) }
        val quitadas = antes.keys - hojas.map { it.id }.toSet()
        guardada = revision
        guardadas = hojas
        return CambiosDocumento(nota.titulo, papel, indice, tocadas.associate { it.id to it.contenido }, quitadas)
    }

    private fun ContenidoHoja?.orVacio() = this ?: ContenidoHoja()

    /** Llega el documento cambiado en otro dispositivo. Si aquí hay algo a medias, se queda lo de aquí. */
    internal fun recibir(titulo: String, papel: Papel, nuevas: List<HojaAbierta>) {
        // Solo ha cambiado por dónde se dejó: no se pierde lo que se puede deshacer
        if (titulo == nota.titulo && papel == this.papel && nuevas.size == hojas.size &&
            nuevas.indices.all { nuevas[it].id == hojas[it].id && nuevas[it].contenido == hojas[it].contenido }) return
        if (sucio || escribiendo > 0 || enCurso != null || antesDeMover != null || antesDeNotita != null) return
        nota = nota.copy(titulo = titulo)
        this.papel = papel
        elegida = null
        // Las que no cambian siguen siendo las mismas: no hay que volver a calcular sus trazos
        val antes = hojas.associateBy { it.id }
        hojas = nuevas.map { n -> antes[n.id]?.takeIf { it.contenido == n.contenido && it.alto == n.alto } ?: n }
        guardadas = hojas
        confirmadas = hojas
        pasado = emptyList()
        futuro = emptyList()
        saltos++
        desplazamiento = limitar(desplazamiento)
    }

    /** Una nota nueva en la que no se ha hecho nada no se guarda. */
    val enBlanco: Boolean get() = nota.titulo.isBlank() && nota.contenido.isBlank() && hojas.all { it.vacia } && nota.trazos.isEmpty() && !esDocumento

    // ── Vista ──

    /** Píxeles por unidad de página; 0 hasta que se conoce el tamaño del lienzo. */
    var escala by mutableFloatStateOf(0f)
        private set
    var desplazamiento by mutableStateOf(Offset.Zero)
        private set
    private var lienzo = Size.Zero

    /** Dónde empieza cada página en la mesa. */
    private var arribas = FloatArray(0)
    private var arribasDe: List<HojaAbierta>? = null
    internal fun arriba(i: Int): Float {
        val l = hojas
        if (arribasDe !== l) {
            val a = FloatArray(l.size)
            for (k in 1 until l.size) a[k] = if (fila(k) == fila(k - 1)) a[k - 1] else a[k - 1] + altoFila(k - 1) + ENTRE_PAGINAS
            arribas = a
            arribasDe = l
        }
        return arribas[i]
    }

    /** Las páginas van de dos en dos. La primera va sola, como la portada de un libro: así caen juntas las que van juntas. */
    var doble by mutableStateOf(false)
        private set
    private fun fila(i: Int) = if (doble) (i + 1) / 2 else i
    private fun altoFila(i: Int): Float {
        val otra = if (!doble || i == 0) i else if (i % 2 == 1) i + 1 else i - 1
        return maxOf(hojas[i].alto, hojas.getOrNull(otra)?.alto ?: 0f)
    }
    private val ancho: Float get() = if (doble) 2 * ANCHO_PAGINA + ENTRE_PAGINAS else ANCHO_PAGINA

    /** Dónde empieza cada página a lo ancho de la mesa. */
    internal fun izquierda(i: Int): Float = when {
        !doble -> 0f
        i == 0 -> (ancho - ANCHO_PAGINA) / 2
        i % 2 == 1 -> 0f
        else -> ANCHO_PAGINA + ENTRE_PAGINAS
    }
    private fun esquina(i: Int) = Offset(izquierda(i), arriba(i))

    /** Alto de la mesa, con todas las páginas. */
    internal val alto: Float get() = arriba(hojas.lastIndex) + altoFila(hojas.lastIndex)

    /** La página que hay a la altura [y] de la mesa; entre dos, la de arriba; si son dos en fila, la de la derecha. */
    internal fun hojaEn(y: Float): Int {
        var a = 0
        var b = hojas.lastIndex
        while (a < b) {
            val m = (a + b + 1) / 2
            if (arriba(m) <= y) a = m else b = m - 1
        }
        return a
    }

    private fun primeraEn(y: Float): Int = hojaEn(y).let { if (it > 0 && fila(it - 1) == fila(it)) it - 1 else it }

    /** La página que hay en el punto [p] de la mesa, o la más cercana de su fila. */
    private fun hojaEn(p: Offset): Int {
        val b = hojaEn(p.y)
        val a = primeraEn(p.y)
        return if (a != b && p.x < izquierda(b) - ENTRE_PAGINAS / 2) a else b
    }

    /** Las páginas que se ven, aunque sea un trozo. */
    internal val aLaVista: IntRange get() = if (escala == 0f) 0..0 else visible.let { primeraEn(it.top)..hojaEn(it.bottom) }

    /** Lo que tapa la barra que flota sobre la página, en píxeles: la última página se puede subir por encima. */
    internal var margenAbajo = 0f

    /** [aDos]: hay sitio para ver las páginas de dos en dos. */
    fun medir(s: Size, aDos: Boolean = false) {
        if (s.width <= 0f || s.height <= 0f) return
        val cambia = aDos != doble
        if (s == lienzo && !cambia) return
        saltos++
        if (cambia) {
            val pagina = actual
            val abierta = escala != 0f
            doble = aDos
            arribasDe = null
            lienzo = s
            if (abierta) {
                escala = escalaAlAbrir()
                desplazamiento = Offset.Zero
                irAHoja(pagina)
                return
            }
        }
        // Al girar la pantalla se conserva lo ampliado respecto a como se abre
        val ampliada = if (escala == 0f) 1f else escala / escalaAlAbrir()
        val arriba = if (escala == 0f) 0f else -desplazamiento.y / escala
        lienzo = s
        escala = dentro(escalaAlAbrir() * ampliada)
        desplazamiento = limitar(Offset(desplazamiento.x, -arriba * escala))
        if (alAbrir > 0) { irAHoja(alAbrir); alAbrir = 0 }
    }

    private fun escalaBase(): Float = lienzo.width / ancho
    private fun dentro(e: Float) = e.coerceIn(escalaBase() * 0.4f, escalaBase() * 12f)
    /** De ancho entera; en una pantalla apaisada, algo menos, para que se vea buena parte de la página. */
    private fun escalaAlAbrir(): Float = if (doble) minOf(lienzo.width / ancho, (lienzo.height - margenAbajo) / altoFila(minOf(1, hojas.lastIndex)))
        .coerceAtLeast(escalaBase() * 0.4f) else minOf(lienzo.width, maxOf(lienzo.height * 1.15f, lienzo.width * 0.4f)) / ANCHO_PAGINA

    fun mover(d: Offset) {
        // Lo estirado se recoge antes de volver a subir
        val recogido = if (d.y > 0f) minOf(estirado, d.y) else 0f
        val pedido = desplazamiento + d.copy(y = d.y - recogido)
        desplazamiento = limitar(pedido)
        if (!sinTirar) estirado = (estirado - recogido + (desplazamiento.y - pedido.y).coerceAtLeast(0f)).coerceIn(0f, tiron * 1.4f)
    }

    /** Cuánto se ha tirado hacia arriba con la última página ya al final, en píxeles. A partir de [tiron], se añade otra. */
    internal var estirado by mutableFloatStateOf(0f)
        private set
    internal var tiron by mutableFloatStateOf(300f)
    internal val anadira: Boolean get() = estirado >= tiron && !ilegible

    /** Empieza a girar la rueda. Con ella no se nota el final: solo se tira si ya se estaba en él, y si la última no está en blanco. */
    internal fun empezarRueda() {
        val ultima = hojas.last()
        val alFinal = escala > 0f && desplazamiento.y <= abajoDelTodo(escala) + 1f
        sinTirar = !alFinal || (ultima.vacia && ultima.pdf == null)
    }
    private var sinTirar = false

    /** Se acaba el gesto: si se ha tirado bastante, hay una página más, y se va a ella. */
    internal fun soltar() {
        val nueva = anadira
        estirado = 0f
        sinTirar = false
        if (!nueva) return
        anadirHoja(hojas.lastIndex)
        irAHoja(hojas.lastIndex)
    }

    /** Amplía [factor] veces dejando quieto el punto [centro] de la pantalla. */
    fun ampliar(factor: Float, centro: Offset) {
        val nueva = dentro(escala * factor)
        colocar(nueva, alAmpliar(nueva, centro))
    }

    /** Dónde queda la mesa al ampliar hasta [nueva] desde el punto [centro]. */
    internal fun alAmpliar(nueva: Float, centro: Offset): Offset = limitar(centro - (centro - desplazamiento) * (nueva / escala), nueva)

    /**
     * Un pellizco: lo que había entre los dedos, en [centro], sigue entre ellos después de moverse [pan] y abrirse [factor]
     * veces. Mientras dura, la página puede salirse de su sitio; al soltarla vuelve (ver [reposo]).
     */
    internal fun pellizcar(centro: Offset, pan: Offset, factor: Float) {
        if (escala == 0f) return
        // Lo que se había estirado al final pasa a ser parte del sitio: no da un tirón ni añade una página
        val d = desplazamiento - Offset(0f, estirado * 0.5f)
        estirado = 0f
        val nueva = dentro(escala * factor)
        val libre = centro + pan - (centro - d) * (nueva / escala)
        // Que siempre quede un buen trozo a la vista
        val x = lienzo.width * 0.25f
        val y = lienzo.height * 0.25f
        desplazamiento = Offset(libre.x.coerceIn(minOf(x, lienzo.width - x - ancho * nueva), maxOf(lienzo.width - x, x - ancho * nueva)),
            libre.y.coerceIn(y - alto * nueva, lienzo.height - y))
        escala = nueva
    }

    /** Dónde tiene que quedar la mesa tal como está ahora. */
    internal fun reposo(): Offset = limitar(desplazamiento)
    internal val escalaDeAncho: Float get() = escalaBase()
    internal fun colocar(e: Float, d: Offset) { escala = e; desplazamiento = d }

    /** La mueve el impulso: se para en los bordes, sin estirar. Falso si ya no puede seguir. */
    internal fun deslizar(d: Offset): Boolean {
        val antes = desplazamiento
        desplazamiento = limitar(antes + d)
        return d == Offset.Zero || (desplazamiento - antes).getDistance() > 0.01f || d.getDistance() < 0.05f
    }

    /** Cambia cuando algo que no es el dedo lleva la página a otro sitio: lo que la estuviera moviendo sola lo deja. */
    internal var saltos = 0
        private set

    private fun limitar(d: Offset, e: Float = escala): Offset {
        val ancho = ancho * e
        val x = if (ancho <= lienzo.width) (lienzo.width - ancho) / 2 else d.x.coerceIn(lienzo.width - ancho, 0f)
        return Offset(x, d.y.coerceIn(abajoDelTodo(e), 0f))
    }

    private fun abajoDelTodo(e: Float) = minOf(0f, lienzo.height - margenAbajo - alto * e)

    val visible: Rect
        get() = if (escala == 0f) Rect.Zero else
            Rect(-desplazamiento.x / escala, -desplazamiento.y / escala, (lienzo.width - desplazamiento.x) / escala, (lienzo.height - desplazamiento.y) / escala)

    private fun aMesa(p: Offset): Offset = (p - desplazamiento) / escala
    /** Desde la esquina de la página [i]. */
    private fun aPagina(p: Offset, i: Int): Offset = aMesa(p) - esquina(i)
    private fun aPantalla(x: Float, y: Float, i: Int): Offset = (Offset(x, y) + esquina(i)) * escala + desplazamiento

    // ── Fotos ──

    /** La foto que se está colocando, por su puesto en [imagenes]. */
    var elegida by mutableStateOf<Int?>(null)
        private set
    /** Cómo estaban al empezar el gesto, y la elegida tal como la dejan los dedos, antes de enderezarla. */
    private var antesDeMover: List<HojaAbierta>? = null
    private var cruda: ImagenNota? = null
    private var agarre = Offset.Zero
    private var giroAgarre = 0f

    /** La página de la foto [i] de todas y su puesto en ella. */
    private fun ubicar(i: Int?): Pair<Int, Int>? {
        var k = i ?: return null
        hojas.forEachIndexed { h, hoja -> if (k in hoja.imagenes.indices) return h to k else k -= hoja.imagenes.size }
        return null
    }

    private fun puesto(hoja: Int, i: Int): Int = (0 until hoja).sumOf { hojas[it].imagenes.size } + i

    /** Que el centro no se salga de su página: al juntarlas para guardarlas, parecería de otra. */
    private fun ImagenNota.dentroDe(hoja: Int): ImagenNota =
        sitio?.let { copy(sitio = it.copy(y = it.y.coerceIn(0f, hojas[hoja].alto - 1f))) } ?: this

    fun elegirFoto(i: Int?) { elegida = i }

    /** Pone una foto nueva en medio de lo que se ve, y la deja elegida. */
    fun insertarFoto(foto: ImagenNota) {
        if (ilegible) return
        val h = actual
        val hoja = hojas[h]
        val pagina = Rect(0f, 0f, ANCHO_PAGINA, hoja.alto)
        val v = if (escala == 0f) Rect(0f, 0f, ANCHO_PAGINA, minOf(ANCHO_PAGINA, hoja.alto)) else visible.translate(-esquina(h)).intersect(pagina)
        val ancho = minOf(v.width * 0.6f, v.height * 0.6f * foto.ancho / foto.alto)
        cambiar(con(h, hoja.con(imagenes = hoja.imagenes + foto.en(v.center.x, v.center.y, ancho, 0f).dentroDe(h))))
        elegida = puesto(h, hoja.imagenes.size)
    }

    /** Cambia las fotos de la página de la elegida: [f] recibe las que hay y el puesto de la elegida. */
    private fun conElegida(f: (List<ImagenNota>, Int) -> List<ImagenNota>) {
        val (h, i) = ubicar(elegida) ?: return
        val nuevas = f(hojas[h].imagenes, i)
        if (nuevas != hojas[h].imagenes) cambiar(con(h, hojas[h].con(imagenes = nuevas)))
    }

    fun quitarFoto() {
        conElegida { l, i -> l.filterIndexed { k, _ -> k != i } }
        elegida = null
    }

    fun girarFoto() = conElegida { l, i ->
        val s = l[i].sitio!!
        // Al siguiente cuarto de vuelta: si estaba torcida, también la endereza
        l.toMutableList().also { it[i] = l[i].en(s.x, s.y, s.ancho, ((s.giro / 90 + 0.01f).toInt() + 1) * 90f) }
    }

    /** Por encima o por debajo de las demás fotos de su página; lo escrito va siempre encima de todas. */
    fun ordenarFoto(delante: Boolean) {
        val (h, i) = ubicar(elegida) ?: return
        val a = if (delante) hojas[h].imagenes.lastIndex else 0
        conElegida { l, _ -> l.toMutableList().apply { add(a, removeAt(i)) } }
        elegida = puesto(h, a)
    }

    /** La foto que hay en el punto [p] de la pantalla: la elegida si está ahí; si no, la de más arriba. */
    fun fotoEn(p: Offset): Int? {
        if (escala == 0f) return null
        val h = hojaEn(aMesa(p))
        val q = aPagina(p, h)
        val l = hojas[h].imagenes
        ubicar(elegida)?.let { (k, i) -> if (k == h && l[i].contiene(q.x, q.y)) return elegida }
        return l.indices.lastOrNull { l[it].contiene(q.x, q.y) }?.let { puesto(h, it) }
    }

    /** Las cuatro esquinas de la foto elegida en la pantalla y, la quinta, el tirador de girar, a [distancia] de su base. */
    fun tiradores(distancia: Float): List<Offset> {
        val (h, i) = ubicar(elegida) ?: return emptyList()
        val e = hojas[h].imagenes[i].esquinas
        val l = List(4) { aPantalla(e[it * 2], e[it * 2 + 1], h) }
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
        val (h, i) = ubicar(elegida) ?: return
        val foto = hojas[h].imagenes[i]
        antesDeMover = hojas
        cruda = foto
        val q = aPagina(p, h)
        if (tirador == GIRAR) giroAgarre = foto.sitio!!.giro - anguloDesde(foto, q)
        else if (tirador != null) agarre = Offset(foto.esquinas[tirador * 2], foto.esquinas[tirador * 2 + 1]) - q
    }

    private fun anguloDesde(foto: ImagenNota, q: Offset): Float = atan2(q.y - foto.sitio!!.y, q.x - foto.sitio.x) * 180 / PI.toFloat()

    fun transformarFoto(pan: Offset, zoom: Float, grados: Float, centro: Offset) {
        val c = aPagina(centro, ubicar(elegida)?.first ?: return)
        ponerFoto((cruda ?: return).transformada(pan.x / escala, pan.y / escala, zoom, grados, c.x, c.y), grados != 0f)
    }

    fun tirarDeFoto(tirador: Int, p: Offset) {
        val foto = cruda ?: return
        val (h, i) = ubicar(elegida) ?: return
        val q = aPagina(p, h)
        if (tirador == GIRAR) {
            val s = foto.sitio!!
            ponerFoto(foto.en(s.x, s.y, s.ancho, anguloDesde(foto, q) + giroAgarre), true)
        } else {
            // Siempre desde como estaba al empezar: así no se acumulan errores
            val inicio = antesDeMover?.get(h)?.imagenes?.get(i) ?: return
            ponerFoto(inicio.estirada(tirador, q.x + agarre.x, q.y + agarre.y), false)
        }
    }

    private var girando = false
    private fun ponerFoto(foto: ImagenNota, gira: Boolean) {
        val (h, i) = ubicar(elegida) ?: return
        cruda = foto
        if (gira) girando = true
        val vista = if (girando) foto.enderezada() else foto
        hojas = con(h, hojas[h].con(imagenes = hojas[h].imagenes.toMutableList().also { it[i] = vista.dentroDe(h) }))
    }

    fun terminarFoto() {
        val antes = antesDeMover ?: return
        antesDeMover = null
        cruda = null
        girando = false
        if (antes.flatMap { it.imagenes } != imagenes) cambiar(hojas, antes)
    }

    // ── Notitas ──

    /** Una notita: la página en la que está y su puesto en ella. */
    data class SitioNotita(val hoja: Int, val i: Int)

    /** La que se toca en [p], con [radio] píxeles de margen. */
    fun notitaEn(p: Offset, radio: Float): SitioNotita? {
        if (escala == 0f) return null
        val h = hojaEn(aMesa(p))
        return hojas[h].notitas.indices.reversed()
            .map { it to (aPantalla(hojas[h].notitas[it].x, hojas[h].notitas[it].y, h) - p).getDistance() }
            .filter { it.second <= radio }.minByOrNull { it.second }?.let { SitioNotita(h, it.first) }
    }

    /** Dónde caen en la pantalla las de las páginas que se ven. */
    internal fun marcasNotitas(): List<Offset> =
        if (escala == 0f) emptyList() else aLaVista.flatMap { h -> hojas[h].notitas.map { aPantalla(it.x, it.y, h) } }

    fun textoNotita(s: SitioNotita): String = hojas.getOrNull(s.hoja)?.notitas?.getOrNull(s.i)?.texto.orEmpty()

    /** Dónde iría una notita nueva puesta en [p]; null fuera de las páginas. */
    fun sitioNotita(p: Offset): Pair<Int, Offset>? {
        if (escala == 0f || ilegible) return null
        val h = hojaEn(aMesa(p))
        val q = aPagina(p, h)
        return if (q.x in 0f..ANCHO_PAGINA && q.y in 0f..hojas[h].alto - 1f) h to q else null
    }

    fun ponerNotita(hoja: Int, donde: Offset, texto: String) {
        val h = hojas.getOrNull(hoja) ?: return
        if (texto.isNotBlank()) cambiar(con(hoja, h.con(notitas = h.notitas + Notita(donde.x, donde.y, texto.trim()))))
    }

    /** Cambia el texto; vacío, la quita. */
    fun cambiarNotita(s: SitioNotita, texto: String) {
        val h = hojas.getOrNull(s.hoja) ?: return
        val antes = h.notitas.getOrNull(s.i) ?: return
        if (texto.trim() == antes.texto) return
        cambiar(con(s.hoja, h.con(notitas = if (texto.isBlank()) h.notitas - antes else h.notitas.map { if (it === antes) it.copy(texto = texto.trim()) else it })))
    }

    private var antesDeNotita: List<HojaAbierta>? = null

    /** Lleva la notita al punto [p], sin sacarla de su página. Un arrastre entero, hasta [soltarNotita], es un solo paso. */
    fun llevarNotita(s: SitioNotita, p: Offset) {
        val h = hojas.getOrNull(s.hoja) ?: return
        val n = h.notitas.getOrNull(s.i) ?: return
        if (antesDeNotita == null) antesDeNotita = hojas
        val q = aPagina(p, s.hoja)
        val nueva = n.copy(x = q.x.coerceIn(0f, ANCHO_PAGINA), y = q.y.coerceIn(0f, h.alto - 1f))
        hojas = con(s.hoja, h.con(notitas = h.notitas.toMutableList().also { it[s.i] = nueva }))
    }

    fun soltarNotita() {
        val antes = antesDeNotita ?: return
        antesDeNotita = null
        cambiar(hojas, antes)
    }

    // ── Trazo en curso ──

    /** La página en la que se está escribiendo; el trazo no sale de ella. */
    internal var hojaViva = 0
        private set
    /** La punta se ha salido por arriba o por abajo de la página. */
    private var fuera = false

    private val vivos = ArrayList<Float>()
    /** Cambia con cada punto nuevo, para volver a pintar solo el trazo en curso. */
    internal var pulsoVivo by mutableIntStateOf(0)
        private set
    internal var enCurso: Herramienta? = null
        private set
    private var antesDeBorrar: List<HojaAbierta>? = null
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
        hojaViva = hojaEn(aMesa(p))
        fuera = false
        // La goma va por la mesa y borra en todas las páginas; lo demás, en la suya
        val q = if (h == Herramienta.GOMA) aMesa(p) else enHoja(aPagina(p, hojaViva))
        ultimoCrudo = q
        ultimoMs = ms
        vivos.add(q.x); vivos.add(q.y); vivos.add(presion ?: 0.45f)
        grafitoVivo = if (h == Herramienta.LAPIZ) Grafito(Estuche.grosor(h), Estuche.color(h)).apply { seguir(q.x, q.y, vivos[2]) } else null
        if (h == Herramienta.GOMA) {
            antesDeBorrar = hojas
            borrar(q, q)
        }
        pulsoVivo++
    }

    /** Un margen de nada por abajo: justo en el borde, al guardarlo parecería de la página siguiente. */
    private fun enHoja(q: Offset) = q.copy(y = q.y.coerceIn(0f, hojas[hojaViva].alto - 0.5f))

    fun seguir(p: Offset, ms: Long, presion: Float?) {
        val h = enCurso ?: return
        val libre = if (h == Herramienta.GOMA) aMesa(p) else aPagina(p, hojaViva)
        val q = if (h == Herramienta.GOMA) libre else enHoja(libre)
        // Al salirse, el trazo llega hasta el borde y espera ahí a que la punta vuelva
        val sale = q != libre
        if (sale && fuera) return
        fuera = sale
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
            if (antes != null && antes !== hojas) cambiar(hojas, antes)
        } else {
            // El filtro va un poco por detrás: el trazo acaba donde se levantó
            vivos.add(ultimoCrudo.x); vivos.add(ultimoCrudo.y); vivos.add(vivos[vivos.size - 3])
            // Tolerancia de algo menos de un píxel en la pantalla: al soltar no se nota el cambio. El lápiz no se alisa:
            // sus curvas solo guardan por dónde ha pasado la punta, con el pulso de la mano
            val tolerancia = if (h == Herramienta.LAPIZ) (0.3f / escala).coerceIn(0.05f, 0.4f) else (0.8f / escala).coerceIn(0.15f, 1.2f)
            val t = AjusteCurvas.trazo(h.util!!, Estuche.tinta(h), Estuche.grosor(h), puntosVivos, tolerancia)
            val hoja = hojas[hojaViva]
            cambiar(con(hojaViva, hoja.con(trazos = hoja.trazos + TrazoPintado(t))))
        }
        vivos.clear()
        grafitoVivo = null
        pulsoVivo++
    }

    /** Descarta el trazo: era el principio de un gesto con dos dedos, o la palma. */
    fun cancelar() {
        antesDeBorrar?.let { hojas = it }
        antesDeBorrar = null
        enCurso = null
        vivos.clear()
        grafitoVivo = null
        pulsoVivo++
    }

    private fun borrar(a: Offset, b: Offset) {
        val r = Estuche.grosor(Herramienta.GOMA) / 2
        for (i in primeraEn(minOf(a.y, b.y) - r)..hojaEn(maxOf(a.y, b.y) + r)) {
            val (x, y) = esquina(i)
            val quedan = hojas[i].trazos.filterNot { it.trazo.toca(a.x - x, a.y - y, b.x - x, b.y - y, r) }
            if (quedan.size != hojas[i].trazos.size) hojas = con(i, hojas[i].con(trazos = quedan))
        }
    }
}
