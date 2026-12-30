package io.github.pauverblom.cronicas.data.cronica

import io.github.pauverblom.cronicas.data.cuenta.Sesion
import io.github.pauverblom.cronicas.data.sync.escucharSiempre
import io.github.pauverblom.cronicas.data.sync.intentar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

/** Dónde se guarda en este dispositivo lo que aún no está en la nube (o todo, si no hay nube). */
interface GuardadoCronica {
    fun leer(): String?
    fun escribir(json: String)
}

/** El diario de la nube. [borrados]: las historias que alguien ha borrado. [confirmada]: es lo que tiene el servidor. */
data class FotoCronica(val diario: Diario, val borrados: Set<String>, val confirmada: Boolean)

/** El diario en Firestore: uno para todo el mundo, que cualquiera con cuenta lee y cambia. */
interface NubeCronica {
    val disponible: Boolean
    fun diario(): Flow<FotoCronica>
    /** Añade lo de [d], o lo sustituye. Acaba cuando lo tiene el servidor: sin conexión, al volver. */
    suspend fun subir(d: Diario)
    /** La marca como borrada; se puede recuperar desde la consola de Firebase o importando una copia que la tenga. */
    suspend fun borrar(id: String)
}

/**
 * El diario del grupo. Lo que se escribe se apunta en el dispositivo hasta que lo tiene el servidor, así que se ve al
 * momento y no se pierde si la nube lo rechaza. Lo comparten Android y la web.
 */
class Cronica(
    private val guardado: GuardadoCronica,
    private val nube: NubeCronica,
    private val sesion: StateFlow<Sesion>,
    private val scope: CoroutineScope
) {
    private var pendiente = guardado.leer()?.let { runCatching { Diario.deJson(it) }.getOrNull() } ?: Diario()
    private var foto: FotoCronica? = null

    private val _diario = MutableStateFlow(pendiente)
    val diario: StateFlow<Diario> = _diario.asStateFlow()

    /** Aún no ha llegado nada de la nube. */
    private val _cargando = MutableStateFlow(nube.disponible)
    val cargando: StateFlow<Boolean> = _cargando.asStateFlow()

    private val _fallos = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** Lo que la nube no ha aceptado, para contarlo. */
    val fallos: SharedFlow<String> = _fallos.asSharedFlow()

    fun iniciar() {
        if (!nube.disponible) return
        scope.launch {
            sesion.distinctUntilChangedBy { (it as? Sesion.Dentro)?.usuario?.uid }.collectLatest { s ->
                if (s !is Sesion.Dentro) return@collectLatest
                var subido = false
                escucharSiempre("Crónica") { alRecibir ->
                    nube.diario().collect { f ->
                        alRecibir()
                        foto = f
                        _cargando.value = false
                        if (f.confirmada && !subido) {
                            subido = true
                            subirLoDeAntes(f)
                        }
                        publicar()
                    }
                }
            }
        }
    }

    /**
     * Lo que se quedó sin subir la última vez. Si la historia ya está en la nube, o la han borrado, vale lo de la nube:
     * otra persona puede haberla cambiado desde entonces.
     */
    private fun subirLoDeAntes(f: FotoCronica) {
        val falta = Diario(
            pendiente.campanas - f.diario.campanas.keys,
            pendiente.relatos.filter { it.id !in f.borrados && f.diario.relato(it.id) == null },
            pendiente.correcciones - f.diario.correcciones.keys
        )
        apuntar(falta)
        if (falta.tieneAlgo) enviar(falta)
    }

    private fun apuntar(d: Diario) {
        pendiente = d
        guardado.escribir(d.aJson())
    }

    private fun publicar() {
        _diario.value = foto?.diario?.mezclar(pendiente) ?: pendiente
    }

    private fun enviar(d: Diario) = scope.launch {
        if (!intentar("Subir a la crónica") { nube.subir(d) }) {
            _fallos.tryEmit("No se pudo compartir con los demás. Se queda en este dispositivo y se volverá a intentar al abrir la app.")
            return@launch
        }
        // Lo que se haya vuelto a cambiar mientras tanto sigue pendiente
        apuntar(Diario(
            pendiente.campanas.filter { (n, c) -> d.campanas[n] != c },
            pendiente.relatos.filter { it !in d.relatos },
            pendiente.correcciones.filter { (n, h) -> d.correcciones[n] != h }
        ))
        publicar()
    }

    /** Añade lo de [d] al diario, o lo sustituye. */
    fun poner(d: Diario) {
        apuntar(pendiente.mezclar(d))
        publicar()
        if (nube.disponible) enviar(d)
    }

    fun guardar(r: Relato) = poner(Diario(relatos = listOf(r)))
    fun ponerCampana(nombre: String, color: Int) = poner(Diario(campanas = mapOf(nombre to color)))
    fun recolocar(l: Lugar, h: Hex) = poner(Diario(correcciones = mapOf(l.nombre to h)))

    fun borrar(id: String) {
        apuntar(pendiente.copy(relatos = pendiente.relatos.filter { it.id != id }))
        publicar()
        if (nube.disponible && foto?.diario?.relato(id) != null) scope.launch {
            if (!intentar("Borrar de la crónica") { nube.borrar(id) }) _fallos.tryEmit("No se pudo borrar la historia.")
        }
    }
}
