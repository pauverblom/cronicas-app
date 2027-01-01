package io.github.pauverblom.cronicas.data.sync

import io.github.pauverblom.cronicas.data.Copias
import io.github.pauverblom.cronicas.data.FORMATO_FICHA
import io.github.pauverblom.cronicas.data.FichasLocales
import io.github.pauverblom.cronicas.data.GuardadoTextos
import io.github.pauverblom.cronicas.data.MotivoCopia
import io.github.pauverblom.cronicas.data.PersonajeExportado
import io.github.pauverblom.cronicas.data.campana.FichasSincronizadas
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** El documento de un personaje en la nube. */
class FichaNube(
    val formato: Int,
    /** La ficha en JSON ([PersonajeExportado] sin retrato); vacía si se ha borrado. */
    val datos: String,
    /** Hash del retrato, que va aparte; vacío si no tiene. */
    val retrato: String,
    val borrado: Boolean,
    /** Hora del servidor (microsegundos) de su último cambio; 0 si no se sabe. */
    val hora: Long
)

class RetratoNube(val hash: String, val bytes: ByteArray?)

/** Lo que se escribe en ese documento. */
class EscrituraFicha(
    val datos: String,
    val retrato: String,
    val campana: String?,
    /** El retrato, si ha cambiado aquí. */
    val retratoNuevo: RetratoNube?
)

/** Las fichas en Firestore. */
interface NubeFichas {
    /** Falla si no se ha entrado con ninguna cuenta. */
    fun exigirSesion()
    /** El documento, del servidor; null si no existe. */
    suspend fun leer(codigo: String): FichaNube?
    /** Crea el documento a nombre de la cuenta. No espera: sin conexión, se hace al volver. */
    suspend fun crear(codigo: String, e: EscrituraFicha)
    /**
     * Lee el documento del servidor y lo sustituye por lo que dé [f] (null: no lo toca), sin que se cuele en medio un
     * cambio de otro dispositivo: si pasa, repite [f] con lo nuevo. Vuelve cuando el servidor lo ha guardado; falla sin conexión.
     */
    suspend fun modificar(codigo: String, f: (FichaNube?) -> EscrituraFicha?)
    /** Espera a que el servidor tenga lo que se ha creado. */
    suspend fun esperarEnvios()
    /** Avisa de cada versión confirmada por el servidor. Devuelve cómo dejar de escuchar. */
    fun escuchar(codigo: String, alCambiar: (FichaNube) -> Unit): () -> Unit
    suspend fun leerRetrato(codigo: String): RetratoNube?
}

/** Qué personajes se sincronizan: id local → código. */
interface GuardadoVinculos {
    fun leer(): Map<Long, String>
    fun escribir(v: Map<Long, String>)
}

/**
 * Sincroniza las fichas de este dispositivo con la nube, en Android y en la web. Nunca se sustituye una ficha por otra sin más: de
 * cada personaje se recuerda la última versión que estaba igual aquí y en la nube ([Base]), así que se sabe qué ha
 * cambiado cada lado y se juntan los cambios ([Fusion]). Al subir, eso se hace en una transacción: lo escrito sin
 * conexión no pisa lo que se haya hecho mientras en otro dispositivo. Lo que no se ha podido subir se reintenta, también
 * si la app se cierra antes: se nota porque la ficha no es igual que su [Base].
 *
 * Qué personajes se sincronizan lo decide data/cuenta/Cuenta.kt, con [seguir].
 */
open class SincronizadorFichas(
    private val locales: FichasLocales,
    private val nube: NubeFichas,
    private val guardadoVinculos: GuardadoVinculos,
    private val guardado: GuardadoTextos,
    private val copias: Copias,
    private val adjuntos: SincronizadorImagenes,
    private val scope: CoroutineScope,
    private val sha256: (ByteArray) -> String,
    private val azar: (Int) -> Int,
    private val reloj: () -> Long
) : FichasSincronizadas {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _vinculos = MutableStateFlow(guardadoVinculos.leer())
    override val vinculos: StateFlow<Map<Long, String>> = _vinculos.asStateFlow()

    /** La última versión igual aquí y en la nube. */
    @Serializable
    private class Base(
        val codigo: String,
        val ficha: PersonajeExportado,
        /** Lo que llega de la nube con una hora anterior ya está en [ficha]. */
        val hora: Long,
        /** Hash del retrato que estaba igual en los dos. */
        val retrato: String,
        /** Es de antes de que se guardaran: se supone que lo que había aquí estaba subido. */
        val supuesta: Boolean = false
    ) {
        fun con(hora: Long = this.hora, retrato: String = this.retrato) = Base(codigo, ficha, hora, retrato, supuesta)
    }

    private val bases = HashMap<Long, Base>()
    private val escuchas = HashMap<Long, () -> Unit>()
    /** Hora de la última copia de cada personaje por un cambio de fuera. */
    private val ultimaCopia = HashMap<Long, Long>()

    /** Guarda lo de arriba y cada cambio de fuera en una ficha. No se espera a la red con él cogido, menos al bajar un retrato. */
    private val mutex = Mutex()
    /** Solo una subida a la vez. Se coge antes que [mutex]. */
    private val envios = Mutex()

    /** El personaje que se está subiendo. Lo que llegue de él espera en [aplazada]: aún no se sabe si ya lleva lo que se sube. */
    private var enviando: Long? = null
    private var aplazada: FichaNube? = null

    // Con MutableStateFlow lo que escribe un hilo lo ven los demás: @Volatile no vale para el código que comparte la web
    private val seguidos = MutableStateFlow(emptySet<String>())
    private val avisos = MutableSharedFlow<Unit>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Se llama una vez, al iniciar la app. No sincroniza nada hasta que se llama a [seguir]. */
    @OptIn(FlowPreview::class)
    protected fun empezar() {
        scope.launch {
            merge(locales.cambios, avisos).debounce(400).collectLatest {
                insistir("Fichas sin subir", ESPERA_MAXIMA) {
                    // Aparte: si llega otro cambio, la subida que esté a medias termina
                    val fallos = scope.async {
                        _vinculos.value.count { (pid, codigo) -> codigo in seguidos.value && !intentar("Subida de $pid") { enviar(pid, codigo) } }
                    }.await()
                    check(fallos == 0) { "$fallos sin subir" }
                }
            }
        }
    }

    override suspend fun seguir(codigos: Set<String>) {
        mutex.withLock {
            for ((pid, codigo) in _vinculos.value) {
                if (codigo !in codigos) {
                    escuchas.remove(pid)?.invoke()
                } else if (pid !in escuchas) {
                    val e = locales.leer(pid) ?: continue
                    if (base(pid, codigo) == null) ponerBase(pid, Base(codigo, e, 0, retratoLocal(pid).hash, supuesta = true))
                    adjuntos.revisar(codigo, e.notas)
                    escuchar(pid, codigo)
                }
            }
            seguidos.value = codigos
        }
        // Lo que se quedara sin subir la última vez
        avisos.tryEmit(Unit)
    }

    override suspend fun activar(pid: Long): String {
        _vinculos.value[pid]?.let { return it }
        nube.exigirSesion()
        val codigo = Codigos.nuevo(azar)
        mutex.withLock {
            val e = checkNotNull(locales.leer(pid)) { "El personaje $pid no existe" }
            val retrato = retratoLocal(pid)
            guardarVinculo(pid, codigo)
            nube.crear(codigo, escritura(e, retrato.hash, retrato))
            ponerBase(pid, Base(codigo, e, 0, retrato.hash))
            adjuntos.revisar(codigo, e.notas)
        }
        return codigo
    }

    override suspend fun vincular(codigo: String): Long {
        fun ya() = _vinculos.value.entries.firstOrNull { it.value == codigo }?.key
        ya()?.let { return it }
        val remota = nube.leer(codigo)
        require(remota != null && !remota.borrado) { "Ese personaje ya no existe" }
        val e = leerFicha(remota) ?: error("Ese personaje es de una versión más nueva de la app")
        return mutex.withLock {
            ya() ?: locales.crear(e).also { pid ->
                guardarVinculo(pid, codigo)
                ponerBase(pid, Base(codigo, locales.leer(pid) ?: e, remota.hora, ""))
                adjuntos.revisar(codigo, e.notas)
                traerRetrato(pid, codigo, remota.retrato)
            }
        }
    }

    /**
     * Trae lo último de la nube para [pid] antes de cambiar su ficha sin que nadie la toque (al llegar una imagen de
     * la mesa), para decidir con lo que ya se haya hecho en otro dispositivo.
     */
    override suspend fun ponerAlDia(pid: Long) {
        val codigo = _vinculos.value[pid] ?: return
        envios.withLock {
            val remota = nube.leer(codigo) ?: return
            mutex.withLock { aplicar(pid, codigo, remota) }
        }
    }

    /** Deja de sincronizar [pid] en este dispositivo. La copia en la nube y en los demás dispositivos sigue. */
    override suspend fun desvincular(pid: Long) = mutex.withLock { soltar(pid) }

    private suspend fun soltar(pid: Long) {
        escuchas.remove(pid)?.invoke()
        bases.remove(pid)
        _vinculos.value = _vinculos.value - pid
        guardadoVinculos.escribir(_vinculos.value)
        intentar("Base de $pid") { guardado.borrar(PREFIJO + pid) }
    }

    override suspend fun quitar(pid: Long) = mutex.withLock {
        locales.leer(pid)?.let { copias.guardar(pid, it, MotivoCopia.BORRADO) }
        locales.borrar(pid)
        soltar(pid)
    }

    // ── Subida ──

    override suspend fun subir(pid: Long) {
        _vinculos.value[pid]?.let { enviar(pid, it) }
    }

    override suspend fun terminar() {
        for ((pid, codigo) in _vinculos.value) {
            if (codigo !in seguidos.value) continue
            enviar(pid, codigo)
            locales.leer(pid)?.let { adjuntos.subirTodas(codigo, it.notas) }
        }
    }

    /** Una subida en marcha. Abandonada (por tardar), ya no puede escribir: pisaría lo que se haya subido después. */
    private class Envio(val codigo: String, val base: Base, val local: PersonajeExportado, val retrato: RetratoNube) {
        val abandonado = MutableStateFlow(false)
        val hecho = MutableStateFlow<Hecho?>(null)
    }

    /** Lo que ha quedado en la nube después de subir. */
    private class Hecho(val ficha: PersonajeExportado, val hora: Long, val retrato: String, val otra: PersonajeExportado?)

    /** Sube la ficha y el retrato de [pid] si han cambiado, junto con lo que haya de nuevo en la nube. Falla si no puede. */
    private suspend fun enviar(pid: Long, codigo: String): Unit = envios.withLock {
        val envio = mutex.withLock {
            if (_vinculos.value[pid] != codigo) return
            val local = locales.leer(pid) ?: return soltar(pid)
            val retrato = retratoLocal(pid)
            val base = base(pid, codigo) ?: return
            if (Fusion.iguales(local, base.ficha) && retrato.hash == base.retrato) return adjuntos.revisar(codigo, local.notas)
            enviando = pid
            Envio(codigo, base, local, retrato)
        }
        var bien = false
        try {
            if (!modificar(envio, crear = false)) {
                // Aún no está en la nube. Si se creó sin conexión puede estar en camino; si no, se crea ahora
                nube.esperarEnvios()
                modificar(envio, crear = true)
            }
            bien = true
        } finally {
            envio.abandonado.value = true
            withContext(NonCancellable) {
                mutex.withLock {
                    enviando = null
                    val llegada = aplazada.also { aplazada = null }
                    if (_vinculos.value[pid] == codigo) {
                        if (bien) envio.hecho.value?.let { terminarEnvio(pid, codigo, envio.local, it) }
                        llegada?.let { aplicar(pid, codigo, it) }
                    }
                }
            }
        }
    }

    /** False si no existe y no se ha pedido [crear]. */
    private suspend fun modificar(envio: Envio, crear: Boolean): Boolean {
        var existe = true
        nube.modificar(envio.codigo) { remota ->
            check(!envio.abandonado.value) { "Esta subida ya no vale" }
            // Se puede repetir: solo vale la última vez
            envio.hecho.value = null
            existe = remota != null
            if (remota == null) {
                if (!crear) return@modificar null
                envio.hecho.value = Hecho(envio.local, 0, envio.retrato.hash, null)
                return@modificar escritura(envio.local, envio.retrato.hash, envio.retrato)
            }
            // Borrada (la quita data/cuenta/Cuenta.kt) o de una versión más nueva de la app: no se toca
            val e = leerFicha(remota) ?: return@modificar null
            val r = Fusion.de(envio.base.ficha, envio.local, e)
            val suRetrato = retratoDe(envio.base, envio.retrato, remota)
            envio.hecho.value = Hecho(r.ficha, remota.hora, suRetrato, e.takeIf { r.choque })
            if (Fusion.iguales(r.ficha, e) && suRetrato == remota.retrato) null
            else escritura(r.ficha, suRetrato, envio.retrato.takeIf { it.hash != envio.base.retrato })
        }
        return existe || crear
    }

    /** El retrato que se queda: el de aquí si se ha cambiado aquí. */
    private fun retratoDe(base: Base, local: RetratoNube, remota: FichaNube) = if (local.hash != base.retrato) local.hash else remota.retrato

    /** Trae aquí lo que se haya juntado al subir, sin perder lo que se haya cambiado mientras. Con [mutex] cogido. */
    private suspend fun terminarEnvio(pid: Long, codigo: String, enviada: PersonajeExportado, h: Hecho) {
        h.otra?.let { copias.guardar(pid, it, MotivoCopia.OTRA) }
        if (!Fusion.iguales(h.ficha, enviada)) {
            copias.guardar(pid, locales.leer(pid) ?: return, MotivoCopia.ANTES)
            locales.cambiar(pid) { ahora -> Fusion.de(enviada, ahora, h.ficha).ficha }
        }
        // Lo que había en la nube a esa hora ya está dentro; lo que se ha escrito es posterior
        val previa = bases[pid]?.retrato ?: ""
        val subido = retratoLocal(pid).hash == h.retrato
        asentarBase(pid, codigo, h.ficha, if (h.hora == 0L) 0L else h.hora + 1, if (subido) h.retrato else previa)
        ultimaCopia.remove(pid)
        adjuntos.revisar(codigo, h.ficha.notas)
    }

    // ── Bajada ──

    private fun escuchar(pid: Long, codigo: String) {
        escuchas.remove(pid)?.invoke()
        escuchas[pid] = nube.escuchar(codigo) { f -> scope.launch { mutex.withLock { intentar("Cambio de $codigo") { aplicar(pid, codigo, f) } } } }
    }

    /** Junta lo que llega de la nube con lo de aquí. Con [mutex] cogido. */
    private suspend fun aplicar(pid: Long, codigo: String, remota: FichaNube) {
        if (_vinculos.value[pid] != codigo) return
        if (enviando == pid) {
            if (remota.hora == 0L || remota.hora >= (aplazada?.hora ?: 0)) aplazada = remota
            return
        }
        val base = base(pid, codigo) ?: return
        if (remota.hora < base.hora) return
        val e = leerFicha(remota) ?: return
        val antes = locales.leer(pid) ?: return
        if (!Fusion.iguales(e, base.ficha) && !Fusion.iguales(e, antes)) {
            val choque = Fusion.de(base.ficha, antes, e).choque
            if (choque) copias.guardar(pid, e, MotivoCopia.OTRA)
            // Mientras otro dispositivo cambia la ficha a cada rato, no hace falta una copia de cada paso
            val hace = reloj() - (ultimaCopia[pid] ?: 0)
            if (choque || base.supuesta || hace !in 0 until ENTRE_COPIAS) {
                copias.guardar(pid, antes, MotivoCopia.ANTES)
                ultimaCopia[pid] = reloj()
            }
            locales.cambiar(pid) { ahora -> Fusion.de(base.ficha, ahora, e).ficha }
        }
        asentarBase(pid, codigo, e, remota.hora, base.retrato)
        adjuntos.revisar(codigo, e.notas)
        traerRetrato(pid, codigo, remota.retrato)
    }

    /**
     * Recuerda que [ficha] es lo que hay en la nube. Si es también lo que hay aquí, se guarda tal como se lee de aquí: así
     * el orden de las filas no parece un cambio. Si aquí hay algo más, se subirá. Con [mutex] cogido.
     */
    private suspend fun asentarBase(pid: Long, codigo: String, ficha: PersonajeExportado, hora: Long, retrato: String) {
        val aqui = locales.leer(pid) ?: return
        val igual = Fusion.iguales(aqui, ficha)
        // Primero lo de aquí: con la base guardada y la ficha no, parecería que se han deshecho los cambios
        ponerBase(pid, Base(codigo, if (igual) aqui else ficha, hora, retrato), guardar = locales.asentar())
        if (!igual || retratoLocal(pid).hash != retrato) avisos.tryEmit(Unit)
    }

    /**
     * Pone aquí el retrato de la nube ([hash]) si el de aquí no se ha cambiado. Si no se puede descargar, se reintenta
     * con el siguiente cambio que llegue. Con [mutex] cogido.
     */
    private suspend fun traerRetrato(pid: Long, codigo: String, hash: String) {
        val base = bases[pid] ?: return
        val aqui = retratoLocal(pid).hash
        if (hash != aqui) {
            if (aqui != base.retrato) return
            val bytes = if (hash.isEmpty()) null else {
                var r: RetratoNube? = null
                intentar("Retrato de $codigo") { r = nube.leerRetrato(codigo) }
                r?.bytes?.takeIf { sha256(it) == hash } ?: return
            }
            // Mientras se bajaba se ha podido poner otro
            if (retratoLocal(pid).hash != aqui) return
            locales.ponerRetrato(pid, bytes)
        }
        if (hash != base.retrato) ponerBase(pid, base.con(retrato = hash), guardar = locales.asentar())
    }

    // ── Utilidades ──

    private fun escritura(e: PersonajeExportado, retrato: String, nuevo: RetratoNube?) =
        EscrituraFicha(json.encodeToString(PersonajeExportado.serializer(), e), retrato, e.personaje.mesa, nuevo)

    private fun leerFicha(f: FichaNube): PersonajeExportado? {
        if (f.borrado || f.formato == 0 || f.formato > FORMATO_FICHA || f.datos.isEmpty()) return null
        return runCatching { json.decodeFromString(PersonajeExportado.serializer(), f.datos) }
            .onFailure { println("Ficha remota ilegible: $it") }
            .getOrNull()
    }

    private suspend fun retratoLocal(pid: Long): RetratoNube = locales.retrato(pid).let { RetratoNube(it?.let(sha256).orEmpty(), it) }

    private suspend fun base(pid: Long, codigo: String): Base? {
        bases[pid]?.let { return it }
        var texto: String? = null
        intentar("Base de $pid") { texto = guardado.leer(PREFIJO + pid) }
        return texto?.let { t -> runCatching { json.decodeFromString(Base.serializer(), t) }.getOrNull() }
            ?.takeIf { it.codigo == codigo }?.also { bases[pid] = it }
    }

    private suspend fun ponerBase(pid: Long, b: Base, guardar: Boolean = true) {
        bases[pid] = b
        // Con una más antigua guardada no se pierde nada: lo que falte se vuelve a juntar
        if (guardar) intentar("Base de $pid") { guardado.escribir(PREFIJO + pid, json.encodeToString(Base.serializer(), b)) }
    }

    private fun guardarVinculo(pid: Long, codigo: String) {
        _vinculos.value = _vinculos.value + (pid to codigo)
        guardadoVinculos.escribir(_vinculos.value)
    }

    private companion object {
        const val PREFIJO = "base-"
        const val ESPERA_MAXIMA = 60_000L
        const val ENTRE_COPIAS = 10 * 60_000L
    }
}
