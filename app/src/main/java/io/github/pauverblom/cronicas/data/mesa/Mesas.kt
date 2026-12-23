package io.github.pauverblom.cronicas.data.mesa

import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.ImagenLista
import io.github.pauverblom.cronicas.data.ImagenNota
import io.github.pauverblom.cronicas.data.Nota
import io.github.pauverblom.cronicas.data.Repository
import io.github.pauverblom.cronicas.data.sync.Codigos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/*
 * Mesas de juego: quien dirige crea una y envía imágenes; cada jugador une su personaje con el código de la mesa y las
 * recibe en sus notas. En Firestore, `mesas/{codigo}` y `mesas/{codigo}/imagenes/{id}`. Lo comparten Android y la web.
 */

/** Una mesa creada en este dispositivo. Solo él puede enviar imágenes a ella. */
@Serializable
data class MesaPropia(val codigo: String, val nombre: String)

/** Una imagen de una mesa. [creado]: cuándo llegó al servidor, en microsegundos (0 si aún no ha llegado). */
class ImagenMesa(val id: String, val titulo: String, val bytes: ByteArray, val ancho: Int, val alto: Int, val creado: Long)

/** Imagen recién llegada, para enseñarla a pantalla completa. */
class ImagenRecibida(val pid: Long, val personaje: String, val titulo: String, val bytes: ByteArray, val otras: Int)

/** Firestore, para las mesas. */
interface NubeMesas {
    val disponible: Boolean
    suspend fun sesion()
    suspend fun crear(codigo: String, nombre: String)
    /** Nombre de la mesa, o null si no existe. */
    suspend fun nombre(codigo: String): String?
    /** Vuelve cuando el servidor la ha guardado. */
    suspend fun enviar(codigo: String, titulo: String, imagen: ImagenLista)
    suspend fun borrar(codigo: String, id: String)
    /** Las imágenes enviadas después de [desde], de la más antigua a la más nueva, cada vez que cambian. */
    fun imagenes(codigo: String, desde: Long): Flow<List<ImagenMesa>>
}

/** Dónde se guarda qué mesas se han creado en este dispositivo. */
interface GuardadoMesasPropias {
    fun leer(): List<MesaPropia>
    fun escribir(mesas: List<MesaPropia>)
}

class Mesas(
    private val repo: Repository,
    private val almacen: AlmacenImagenes,
    private val nube: NubeMesas,
    private val guardado: GuardadoMesasPropias,
    private val ponerAlDia: suspend (pid: Long) -> Unit,
    private val scope: CoroutineScope
) {
    val disponible: Boolean get() = nube.disponible

    private val _propias = MutableStateFlow(guardado.leer())
    val propias: StateFlow<List<MesaPropia>> = _propias.asStateFlow()

    private val _recibida = MutableStateFlow<ImagenRecibida?>(null)

    /** La última imagen que ha llegado y aún no se ha cerrado. */
    val recibida: StateFlow<ImagenRecibida?> = _recibida.asStateFlow()

    private val escuchas = mutableMapOf<Pair<Long, String>, Job>()
    private val mutex = Mutex()

    /** Empieza a recibir las imágenes de las mesas de los personajes. Se llama una vez, al iniciar la app. */
    fun iniciar() {
        scope.launch {
            // Aún no se está recibiendo nada: ninguna imagen puede estar guardada y sin su nota
            runCatching { almacen.limpiar(repo.imagenesEnUso()) }
            if (!disponible) return@launch
            repo.resumenes()
                .map { lista -> lista.mapNotNull { r -> r.personaje.mesa?.let { r.personaje.id to it } }.toSet() }
                .distinctUntilChanged()
                .collect { unidos ->
                    (escuchas.keys - unidos).forEach { escuchas.remove(it)?.cancel() }
                    (unidos - escuchas.keys).forEach { (pid, mesa) -> escuchas[pid to mesa] = scope.launch { recibir(pid, mesa) } }
                }
        }
    }

    // ── Jugadores ──

    /** Une el personaje [pid] a la mesa [codigo]. Devuelve el nombre de la mesa. */
    suspend fun unir(pid: Long, codigo: String): String {
        val c = Codigos.normalizar(codigo)
        require(c.length == Codigos.LARGO) { "El código tiene ${Codigos.LARGO} letras y números" }
        nube.sesion()
        val nombre = requireNotNull(nube.nombre(c)) { "No hay ninguna mesa con ese código" }
        repo.setMesa(pid, c)
        return nombre
    }

    /** Deja la mesa. Las notas con las imágenes recibidas se quedan. */
    suspend fun salir(pid: Long) = repo.setMesa(pid, null)

    fun cerrarRecibida() {
        _recibida.value = null
    }

    private suspend fun recibir(pid: Long, mesa: String) {
        var espera = 5_000L
        while (scope.isActive) {
            try {
                nube.sesion()
                val desde = repo.getPersonaje(pid)?.mesaHasta ?: return
                nube.imagenes(mesa, desde).collect { lista ->
                    guardar(pid, mesa, lista)
                    espera = 5_000L
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                println("Mesa $mesa: sin respuesta")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                println("Mesa $mesa: $e")
            }
            // Sin conexión, o un error: se vuelve a escuchar desde la última imagen guardada
            delay(espera)
            espera = (espera * 2).coerceAtMost(5 * 60_000L)
        }
    }

    /** Guarda en las notas de [pid] las imágenes de [lista] que no tenga y enseña la última. */
    private suspend fun guardar(pid: Long, mesa: String, lista: List<ImagenMesa>) = mutex.withLock {
        val hasta = repo.getPersonaje(pid)?.mesaHasta ?: return@withLock
        if (lista.none { it.creado > hasta }) return@withLock
        ponerAlDia(pid)
        val p = repo.getPersonaje(pid) ?: return@withLock
        val nuevas = lista.filter { it.creado > p.mesaHasta }.sortedBy { it.creado }.filter { i ->
            val hash = almacen.guardar(i.bytes)
            // Todo sale de la imagen, nada de este dispositivo: si el personaje está en dos, los dos hacen la misma nota
            val nota = Nota(
                personajeId = pid,
                titulo = i.titulo,
                timestamp = i.creado / 1000,
                uid = "mesa-${i.id}",
                imagenes = ImagenNota.escribir(listOf(ImagenNota(hash, i.ancho, i.alto)))
            )
            repo.recibirDeMesa(nota, mesa, i.creado)
        }
        val ultima = nuevas.lastOrNull() ?: return@withLock
        _recibida.value = ImagenRecibida(pid, p.nombre, ultima.titulo, ultima.bytes, nuevas.size - 1)
    }

    // ── Quien dirige ──

    suspend fun crear(nombre: String, codigo: String): MesaPropia {
        nube.sesion()
        val m = MesaPropia(codigo, nombre.trim())
        nube.crear(m.codigo, m.nombre)
        _propias.update { it + m }
        guardado.escribir(_propias.value)
        return m
    }

    /** Quita la mesa de este dispositivo y borra sus imágenes de la nube. Lo que ya tienen los jugadores se queda. */
    suspend fun cerrar(mesa: MesaPropia, imagenes: List<ImagenMesa>) {
        nube.sesion()
        imagenes.forEach { nube.borrar(mesa.codigo, it.id) }
        _propias.update { l -> l.filter { it.codigo != mesa.codigo } }
        guardado.escribir(_propias.value)
    }

    suspend fun enviar(mesa: MesaPropia, titulo: String, imagen: ImagenLista) {
        nube.sesion()
        nube.enviar(mesa.codigo, titulo.trim(), imagen)
    }

    suspend fun borrar(mesa: MesaPropia, imagen: ImagenMesa) = nube.borrar(mesa.codigo, imagen.id)

    fun enviadas(mesa: MesaPropia): Flow<List<ImagenMesa>> = nube.imagenes(mesa.codigo, 0)
}
