package io.github.pauverblom.cronicas.data.campana

import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.ImagenLista
import io.github.pauverblom.cronicas.data.ImagenNota
import io.github.pauverblom.cronicas.data.Nota
import io.github.pauverblom.cronicas.data.Objeto
import io.github.pauverblom.cronicas.data.Repository
import io.github.pauverblom.cronicas.data.nuevoUidNota
import io.github.pauverblom.cronicas.data.sync.escucharSiempre
import io.github.pauverblom.cronicas.data.sync.intentar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/*
 * Los susurros: lo que se dicen en secreto quien dirige y un personaje. Cada uno es un documento de
 * `personajes/{código}/susurros/{id}`, que solo leen el dueño de la ficha y quien dirige su campaña (firestore.rules). El que
 * va a varios personajes son varios susurros sueltos: en ninguno se ve que hubo más. Lo comparten Android y la web.
 */

/** Un susurro. Las horas, en microsegundos del servidor. */
@Serializable
data class Susurro(
    val id: String,
    /** La campaña en la que se dijo: en otra no se ve. */
    val campana: String,
    /** Lo dice quien dirige; si no, el jugador. */
    val deDm: Boolean,
    val texto: String = "",
    /** Un [Objeto] en JSON: ver [objetoDado]. */
    val objeto: String? = null,
    /** En base64: ver [imagenBytes]. */
    val imagen: String? = null,
    val ancho: Int = 0,
    val alto: Int = 0,
    val creado: Long = 0,
    val leido: Long? = null,
    val cogido: Long? = null,
    /** La marca del dispositivo que cogió el objeto. */
    val cogidoPor: String? = null,
    /** Aún no ha llegado al servidor. */
    val pendiente: Boolean = false
) {
    /** Null si no lleva ninguno, o si es de una versión de la app que esta no entiende. */
    val objetoDado: Objeto? get() = objeto?.let { runCatching { json.decodeFromString(Objeto.serializer(), it) }.getOrNull() }

    @OptIn(ExperimentalEncodingApi::class)
    val imagenBytes: ByteArray? get() = imagen?.let { runCatching { Base64.decode(it) }.getOrNull() }

    companion object {
        const val TEXTO_MAXIMO = 2000
        private const val NOTAS_MAXIMO = 4000
        private val json = Json { ignoreUnknownKeys = true }

        /** El objeto tal como viaja: sin nada que dependa de la ficha o del dispositivo de quien lo manda. */
        internal fun escribir(o: Objeto): String = json.encodeToString(
            Objeto.serializer(),
            o.copy(
                id = 0, personajeId = 0, nombre = o.nombre.take(200), notas = o.notas.take(NOTAS_MAXIMO),
                equipado = false, contenedorId = null, companiaId = null, conjuroId = null
            )
        )
    }
}

/** Lo que falta por leer a quien juega. */
val List<Susurro>.sinLeerDelDm: List<Susurro> get() = filter { it.deDm && it.leido == null }

/** Lo que falta por leer a quien dirige. */
val List<Susurro>.sinLeerDelJugador: List<Susurro> get() = filter { !it.deDm && it.leido == null }

class Susurros internal constructor(
    private val repo: Repository,
    private val almacen: AlmacenImagenes,
    private val nube: NubeCampanas,
    private val fichas: FichasSincronizadas,
    private val campanas: Campanas,
    private val scope: CoroutineScope
) {
    private val mutexCoger = Mutex()

    private fun seguir(personaje: String, campana: String): Flow<List<Susurro>> = channelFlow {
        escucharSiempre("Susurros") { alRecibir ->
            nube.sesion()
            nube.susurros(personaje, campana).collect { l ->
                alRecibir()
                send(l.sortedWith(compareBy({ it.creado }, { it.id })))
            }
        }
    }.onStart { emit(emptyList()) }

    // ── Quien juega ──

    /** La conversación del personaje propio [pid] con quien dirige su campaña; vacía si no tiene o si es la copia de otro. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun de(pid: Long): Flow<List<Susurro>> = combine(repo.personaje(pid), fichas.vinculos, campanas.estado) { p, v, e ->
        val codigo = v[pid]?.takeIf { it in e.propios }
        val campana = p?.mesa
        if (codigo != null && campana != null) codigo to campana else null
    }.distinctUntilChanged().flatMapLatest { quien ->
        if (quien == null) flowOf(emptyList()) else seguir(quien.first, quien.second).onEach { terminarDeCoger(pid, it) }
    }

    suspend fun responder(pid: Long, texto: String): Boolean {
        val campana = repo.getPersonaje(pid)?.mesa ?: return false
        return mandar(pid, Susurro(nuevoUidNota(), campana, deDm = false, texto = texto.trim().take(Susurro.TEXTO_MAXIMO)))
    }

    /**
     * Pasa el objeto de [s] al equipo de [pid]. Falso si ya se había cogido, desde este dispositivo o desde otro: el servidor
     * solo deja hacerlo una vez. Falla sin conexión, y entonces no se ha cogido.
     */
    suspend fun coger(pid: Long, s: Susurro): Boolean = scope.async {
        mutexCoger.withLock {
            checkNotNull(s.objetoDado) { "Este objeto no se entiende" }
            val personaje = fichas.vinculos.value.getValue(pid)
            nube.sesion()
            // La marca se apunta antes: si se corta después de cogerlo en la nube, al volver se sabe que fue este dispositivo
            val marca = campanas.estado.value.cogiendo[s.id] ?: nuevoUidNota()
            campanas.cambiar { it.copy(cogiendo = it.cogiendo + (s.id to marca)) }
            val aqui = withTimeout(20_000) { nube.coger(personaje, s.id, marca) }
            if (aqui) meter(pid, s)
            campanas.cambiar { it.copy(cogiendo = it.cogiendo - s.id) }
            aqui
        }
    }.await()

    /** Mete en el equipo lo que este dispositivo cogió en la nube sin llegar a guardarlo aquí. */
    private fun terminarDeCoger(pid: Long, lista: List<Susurro>) {
        fun falta(s: Susurro) = s.cogidoPor != null && campanas.estado.value.cogiendo[s.id] == s.cogidoPor
        if (lista.none(::falta)) return
        scope.launch {
            mutexCoger.withLock {
                for (s in lista.filter(::falta)) {
                    meter(pid, s)
                    campanas.cambiar { it.copy(cogiendo = it.cogiendo - s.id) }
                }
            }
        }
    }

    private suspend fun meter(pid: Long, s: Susurro) {
        val o = s.objetoDado ?: return
        // Sobre lo último del equipo: si no, un cambio de otro dispositivo podría llegar después y taparlo
        intentar("Ficha al día") { fichas.ponerAlDia(pid) }
        repo.insertObjeto(o.copy(id = 0, personajeId = pid))
    }

    /** El uid de la nota en la que se guarda la imagen de [s]: con él no se guarda dos veces. */
    fun uidNota(s: Susurro): String = "susurro-${s.id}"

    /** Guarda la imagen de [s] en las notas de [pid]. */
    suspend fun guardarEnNotas(pid: Long, s: Susurro) {
        val uid = uidNota(s)
        val bytes = checkNotNull(s.imagenBytes) { "No lleva imagen" }
        if (repo.notas(pid).first().any { it.uid == uid }) return
        val imagen = ImagenNota(almacen.guardar(bytes), s.ancho, s.alto)
        repo.insertNota(
            Nota(
                personajeId = pid, uid = uid, titulo = s.texto.lineSequence().first().take(80).ifBlank { "Imagen" },
                timestamp = s.creado / 1000, imagenes = ImagenNota.escribir(listOf(imagen))
            )
        )
    }

    // ── Quien dirige ──

    /** La conversación con cada personaje de la campaña, por su id en este dispositivo. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun deCampana(campana: String): Flow<Map<Long, List<Susurro>>> = combine(repo.resumenes(), fichas.vinculos) { l, v ->
        l.filter { it.personaje.mesa == campana }.mapNotNull { r -> v[r.personaje.id]?.let { r.personaje.id to it } }.toMap()
    }.distinctUntilChanged().flatMapLatest { personajes ->
        if (personajes.isEmpty()) flowOf(emptyMap())
        else combine(personajes.map { (pid, codigo) -> seguir(codigo, campana).map { pid to it } }) { it.toMap() }
    }

    /** Susurra lo mismo a cada uno de [pids], por separado. Devuelve a quiénes no se ha podido. */
    @OptIn(ExperimentalEncodingApi::class)
    suspend fun enviar(campana: String, pids: Collection<Long>, texto: String, objeto: Objeto?, imagen: ImagenLista?): Set<Long> = coroutineScope {
        val comun = Susurro(
            "", campana, deDm = true, texto = texto.trim().take(Susurro.TEXTO_MAXIMO), objeto = objeto?.let(Susurro::escribir),
            imagen = imagen?.let { Base64.encode(it.bytes) }, ancho = imagen?.ancho ?: 0, alto = imagen?.alto ?: 0
        )
        pids.distinct().map { pid -> async { pid.takeIf { !mandar(pid, comun.copy(id = nuevoUidNota())) } } }.awaitAll().filterNotNull().toSet()
    }

    // ── Los dos ──

    /** Anota que se han leído. No espera: sin conexión se hace al volver. */
    fun leer(pid: Long, lista: List<Susurro>) {
        val personaje = fichas.vinculos.value[pid] ?: return
        for (s in lista) scope.launch { intentar("Susurro leído") { withTimeout(20_000) { nube.susurroLeido(personaje, s.id) } } }
    }

    /** Falso si el servidor lo rechaza. Sin conexión queda en cola, y se ve como pendiente: eso no es un fallo. */
    private suspend fun mandar(pid: Long, s: Susurro): Boolean = try {
        withTimeout(20_000) { nube.susurrar(fichas.vinculos.value.getValue(pid), s) }
        true
    } catch (_: TimeoutCancellationException) {
        true
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Throwable) {
        println("Susurro: $e")
        false
    }
}
