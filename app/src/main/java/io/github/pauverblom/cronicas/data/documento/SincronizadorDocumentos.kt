package io.github.pauverblom.cronicas.data.documento

import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.cuenta.Sesion
import io.github.pauverblom.cronicas.data.sync.escucharSiempre
import io.github.pauverblom.cronicas.data.sync.insistir
import io.github.pauverblom.cronicas.data.sync.intentar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Lo que es solo de la cuenta con la que se ha entrado, en `cuentas/{uid}`: los textos de los documentos, sus PDF y sus
 * fotos. Todo lo que escribe vuelve cuando el servidor lo tiene. Los PDF van a trozos: en un documento de Firestore cabe 1 MiB.
 */
interface NubeDocumentos {
    val disponible: Boolean
    suspend fun escribir(clave: String, texto: String)
    suspend fun borrar(clave: String)
    /** Los textos cambiados después de [desde] (microsegundos), confirmados por el servidor. */
    fun cambios(desde: Long): Flow<List<CambioNube>>

    /** El tamaño en bytes de cada PDF que hay entero en la cuenta, por su hash. */
    suspend fun pdfs(): Map<String, Long>
    suspend fun subirPdf(hash: String, avance: (Float) -> Unit)
    /** Lo deja guardado aquí. False si no está en la cuenta. */
    suspend fun bajarPdf(hash: String, avance: (Float) -> Unit): Boolean
    suspend fun borrarPdf(hash: String)

    suspend fun subirImagen(hash: String, bytes: ByteArray)
    suspend fun bajarImagen(hash: String): ByteArray?
}

/** El plan gratuito de Firebase guarda 1 GiB entre todos: un PDF y todos los de una cuenta no pueden pasar de esto. */
const val PDF_MAXIMO = 100L * 1024 * 1024
const val PDF_MAXIMO_CUENTA = 250L * 1024 * 1024

/** Lleva los documentos a la cuenta de Google y trae los de otros dispositivos. Sin conexión se trabaja igual, y se sube al volver. */
class SincronizadorDocumentos(
    val documentos: Documentos,
    private val guardado: GuardadoDocumentos,
    private val nube: NubeDocumentos,
    private val imagenes: AlmacenImagenes,
    private val sesion: StateFlow<Sesion>,
    private val scope: CoroutineScope
) {
    private val _avances = MutableStateFlow<Map<String, Float>>(emptyMap())
    /** Los PDF que se están subiendo o bajando, y cuánto llevan (0..1). */
    val avances: StateFlow<Map<String, Float>> = _avances.asStateFlow()

    /** Los PDF que no caben en la cuenta y solo están en este dispositivo. */
    val soloAqui: Flow<Set<String>> = documentos.nube.map { it.soloAqui }.distinctUntilChanged()

    /** Falta algo por llevar a la cuenta. */
    val porSubir: Flow<Boolean> = combine(documentos.nube, documentos.todos) { n, l ->
        nube.disponible && (n.pendientes.isNotEmpty() || l.orEmpty().any { d -> d.hojas.any { it.pdf.isNotEmpty() && it.pdf !in n.subidos && it.pdf !in n.soloAqui } })
    }.distinctUntilChanged()

    private val subiendo = Mutex()
    private val bajando = Mutex()

    /** Se llama una vez, al iniciar la app. */
    fun iniciar() {
        scope.launch {
            intentar("Documentos") { documentos.cargar() }
            if (!nube.disponible) return@launch
            sesion.map { (it as? Sesion.Dentro)?.usuario?.uid }.distinctUntilChanged().collectLatest { uid ->
                if (uid != null) {
                    documentos.cambiarCuenta(uid)
                    trabajar()
                }
            }
        }
    }

    private suspend fun trabajar(): Unit = coroutineScope {
        launch {
            escucharSiempre("Documentos de la cuenta") { alRecibir ->
                // Un minuto de margen: dos dispositivos pueden confirmar sus cambios en otro orden
                nube.cambios((documentos.nube.value.desde - 60_000_000).coerceAtLeast(0)).collect { l ->
                    alRecibir()
                    documentos.recibir(l)
                }
            }
        }
        launch {
            while (true) {
                documentos.nube.first { it.pendientes.isNotEmpty() || it.sobran.isNotEmpty() }
                // Escribiendo se guarda cada poco: se junta lo de unos segundos
                delay(4_000)
                insistir("Documentos sin subir") { subirTextos() }
            }
        }
        launch {
            // Las imágenes preparadas se bajan ya: al enviar una en la mesa no se puede esperar
            documentos.dm.map { l -> l.values.filterIsInstance<ImagenPreparada>().map { it.hash }.toSet() }.distinctUntilChanged()
                .collectLatest { hashes -> insistir("Imágenes preparadas") { bajarImagenes(hashes) } }
        }
        launch {
            combine(documentos.todos, documentos.nube.map { it.subidos + it.soloAqui }.distinctUntilChanged()) { l, hechos ->
                l.orEmpty().flatMap { d -> d.hojas.map { it.pdf } }.filter { it.isNotEmpty() && it !in hechos }.toSet()
            }.distinctUntilChanged().collectLatest { faltan -> if (faltan.isNotEmpty()) insistir("PDF sin subir") { subirPdfs() } }
        }
    }

    private suspend fun subirTextos() = subiendo.withLock {
        // El índice, al final: cuando llega a otro dispositivo, lo escrito en sus páginas ya está
        for (clave in documentos.nube.value.pendientes.sortedBy { it.startsWith(Documentos.DOC) }) {
            val texto = documentos.paraSubir(clave)
            if (!texto.isNullOrEmpty()) subirFotos(documentos.fotosDe(clave, texto))
            if (texto == null) nube.borrar(clave) else nube.escribir(clave, texto)
            documentos.subido(clave, texto)
        }
        for (hash in documentos.nube.value.sobran) {
            if (hash !in documentos.pdfEnUso()) nube.borrarPdf(hash)
            documentos.anotar { it.copy(sobran = it.sobran - hash, subidos = if (hash in it.sobran) it.subidos - hash else it.subidos) }
        }
    }

    private suspend fun subirFotos(hashes: List<String>) {
        for (hash in hashes) {
            if (hash in documentos.nube.value.subidos) continue
            nube.subirImagen(hash, imagenes.leer(hash) ?: continue)
            documentos.anotar { it.copy(subidos = it.subidos + hash) }
        }
    }

    private val subiendoPdf = Mutex()

    private suspend fun subirPdfs() = subiendoPdf.withLock {
        val estado = documentos.nube.value
        val faltan = documentos.pdfEnUso() - estado.subidos - estado.soloAqui
        if (faltan.isEmpty()) return@withLock
        val hay = nube.pdfs().toMutableMap()
        for (hash in faltan) {
            if (hash !in hay) {
                // Es de otro dispositivo que aún lo está subiendo
                val tamano = guardado.tamanoPdf(hash) ?: continue
                if (tamano > PDF_MAXIMO || hay.values.sum() + tamano > PDF_MAXIMO_CUENTA) {
                    documentos.anotar { it.copy(soloAqui = it.soloAqui + hash) }
                    continue
                }
                conAvance(hash) { nube.subirPdf(hash, it) }
                hay[hash] = tamano
            }
            documentos.anotar { it.copy(subidos = it.subidos + hash) }
        }
    }

    private suspend fun <T> conAvance(hash: String, f: suspend ((Float) -> Unit) -> T): T = try {
        _avances.update { it + (hash to 0f) }
        f { a -> _avances.update { it + (hash to a) } }
    } finally {
        _avances.update { it - hash }
    }

    /** Baja lo que falte aquí para ver [d]: sus PDF y sus fotos. False si algún PDF no se puede traer. */
    suspend fun traer(d: Documento): Boolean = bajando.withLock {
        var bien = true
        for (hash in d.hojas.map { it.pdf }.filter { it.isNotEmpty() }.distinct()) {
            if (guardado.tamanoPdf(hash) != null) continue
            var llego = false
            if (nube.disponible) intentar("Bajar un PDF") { llego = conAvance(hash) { nube.bajarPdf(hash, it) } }
            if (!llego) bien = false
        }
        if (nube.disponible) scope.launch { intentar("Fotos de un documento") { bajarFotos(d) } }
        bien
    }

    private suspend fun bajarFotos(d: Documento) {
        bajarImagenes(documentos.contenidos(d).values.flatMap { c -> io.github.pauverblom.cronicas.data.ImagenNota.leer(c.imagenes) }.map { it.hash }.toSet())
    }

    private suspend fun bajarImagenes(hashes: Set<String>) {
        for (hash in hashes) if (imagenes.leer(hash) == null) nube.bajarImagen(hash)?.let { imagenes.guardar(it) }
    }

    /** Hace [f] aunque se cierre la pantalla que lo pide. */
    fun alMargen(f: suspend () -> Unit) = scope.launch { intentar("Guardar al salir") { f() } }

    /** Antes de salir de la cuenta: espera a que esté todo en ella. Falla si no se puede subir. */
    suspend fun subirTodo() {
        if (!nube.disponible) return
        subirTextos()
        subirPdfs()
        check(documentos.nube.value.pendientes.isEmpty()) { "Quedan documentos por subir" }
    }

    /** Al salir de la cuenta. */
    suspend fun vaciar() = documentos.cambiarCuenta(null)
}
