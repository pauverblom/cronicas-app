package io.github.pauverblom.cronicas.data

import io.github.pauverblom.cronicas.data.sync.Canonica
import io.github.pauverblom.cronicas.data.sync.intentar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/*
 * Copias de seguridad de las fichas, en este dispositivo. Cada una es la ficha entera sin el retrato. Se hacen solas
 * mientras se juega y antes de que algo de fuera cambie la ficha. Lo comparten Android y la web.
 */

/** Textos por clave en este dispositivo: archivos en Android, IndexedDB en la web. */
interface GuardadoTextos {
    suspend fun leer(clave: String): String?
    suspend fun escribir(clave: String, texto: String)
    suspend fun borrar(clave: String)
    suspend fun claves(): Set<String>
}

/** Las fichas de este dispositivo: la base de datos en Android y [Almacen] en la web. */
interface FichasLocales {
    /** Avisa de cada cambio en cualquier ficha. */
    val cambios: Flow<Unit>
    suspend fun ids(): List<Long>
    /** La ficha sin su retrato; null si no está. */
    suspend fun leer(pid: Long): PersonajeExportado?
    /** Sustituye la ficha por lo que dé [f] (null: la deja), sin que se cuele otro cambio en medio. Conserva el retrato. */
    suspend fun cambiar(pid: Long, f: (PersonajeExportado) -> PersonajeExportado?)
    /** La añade como personaje nuevo. Devuelve su id. */
    suspend fun crear(e: PersonajeExportado): Long
    suspend fun borrar(pid: Long)
    /** Deja guardado lo que se haya cambiado. False si no cabe. */
    suspend fun asentar(): Boolean
    suspend fun retrato(pid: Long): ByteArray?
    suspend fun ponerRetrato(pid: Long, bytes: ByteArray?)
}

enum class MotivoCopia(val texto: String) {
    AUTOMATICA("Copia automática"),
    ANTES("Antes de recibir cambios de otro dispositivo"),
    OTRA("Lo que llegó de otro dispositivo y no coincidía con lo de aquí"),
    RECUPERAR("Antes de recuperar otra copia"),
    BORRADO("Antes de eliminarse")
}

@Serializable
data class Copia(
    val id: String,
    val pid: Long,
    val nombre: String,
    val nivel: Int,
    val pg: Int,
    val pgMaximos: Int,
    val objetos: Int,
    val notas: Int,
    val hora: Long,
    val motivo: MotivoCopia,
    /** Las imágenes de sus notas, para no borrarlas mientras haya una copia que las use. */
    val imagenes: Set<String>,
    /** Para no guardar dos veces lo mismo. */
    val huella: String
)

class Copias(
    private val guardado: GuardadoTextos,
    private val locales: FichasLocales,
    private val scope: CoroutineScope,
    private val reloj: () -> Long
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    private var leidas = false

    private val _todas = MutableStateFlow<List<Copia>>(emptyList())
    /** De la más nueva a la más antigua. */
    val todas: StateFlow<List<Copia>> = _todas.asStateFlow()

    /** Los personajes que no son de quien usa este dispositivo: de esos no se guarda nada. */
    var ajeno: (pid: Long) -> Boolean = { false }

    /** Se llama una vez, al iniciar la app. */
    @OptIn(FlowPreview::class)
    fun iniciar() {
        scope.launch {
            intentar("Copias de seguridad") { mutex.withLock { leer() } }
            locales.cambios.onStart { emit(Unit) }.debounce(ESPERA).collectLatest {
                intentar("Copias de seguridad") { locales.ids().forEach { automatica(it) } }
            }
        }
    }

    private suspend fun automatica(pid: Long) {
        val ultima = con { l -> l.firstOrNull { it.pid == pid } }
        if (ultima != null && reloj() - ultima.hora in 0 until CADA) return
        guardar(pid, locales.leer(pid) ?: return, MotivoCopia.AUTOMATICA)
    }

    suspend fun antesDeBorrar(pid: Long) {
        locales.leer(pid)?.let { guardar(pid, it, MotivoCopia.BORRADO) }
    }

    /** Guarda [e] como copia de [pid], si no es igual que la última. No falla: sin copia, lo demás sigue igual. */
    suspend fun guardar(pid: Long, e: PersonajeExportado, motivo: MotivoCopia) {
        if (ajeno(pid)) return
        intentar("Copia de seguridad") {
            mutex.withLock {
                leer()
                val huella = Canonica.de(e).let { "${it.length}-${it.hashCode()}" }
                val suyas = _todas.value.filter { it.pid == pid }
                if (suyas.firstOrNull()?.huella == huella) return@withLock
                // Dos en el mismo milisegundo tampoco se pisan
                val hora = maxOf(reloj(), (suyas.firstOrNull()?.hora ?: 0) + 1)
                val c = Copia(
                    "$pid-$hora", pid, e.personaje.nombre, e.personaje.nivel, e.estado?.pgActuales ?: 0, e.estado?.pgMaximos ?: 0,
                    e.objetos.size, e.notas.count { !it.esCarpeta }, hora, motivo, e.notas.flatMap { it.listaImagenes }.map { it.hash }.toSet(), huella
                )
                guardado.escribir(PREFIJO + c.id, json.encodeToString(PersonajeExportado.serializer(), e))
                val sobran = sobran(listOf(c) + suyas, hora)
                poner((_todas.value + c).filter { it.id !in sobran })
                sobran.forEach { guardado.borrar(PREFIJO + it) }
            }
        }
    }

    /**
     * Deja el personaje como estaba en la copia, guardando antes cómo está ahora. Si ya no existe, lo crea de nuevo, sin
     * campaña ni retrato. Devuelve su id. Sigue en la campaña en la que esté ahora: la copia no lo mete en otra.
     */
    suspend fun recuperar(c: Copia): Long {
        val texto = checkNotNull(guardado.leer(PREFIJO + c.id)) { "La copia ya no está" }
        val e = json.decodeFromString(PersonajeExportado.serializer(), texto)
        val ahora = locales.leer(c.pid) ?: return locales.crear(e.copy(personaje = e.personaje.copy(mesa = null, mesaHasta = 0)))
        guardar(c.pid, ahora, MotivoCopia.RECUPERAR)
        locales.cambiar(c.pid) { e.copy(personaje = e.personaje.copy(mesa = it.personaje.mesa, mesaHasta = it.personaje.mesaHasta)) }
        return c.pid
    }

    /** Hashes de las imágenes de las notas que hay en las copias. */
    suspend fun imagenesEnUso(): Set<String> = con { l -> l.flatMap { it.imagenes }.toSet() }

    /** Al salir de la cuenta no queda nada suyo en el dispositivo. */
    suspend fun vaciar() = mutex.withLock {
        guardado.claves().filter { it == INDICE || it.startsWith(PREFIJO) }.forEach { guardado.borrar(it) }
        _todas.value = emptyList()
        leidas = true
    }

    private suspend fun <T> con(f: (List<Copia>) -> T): T = mutex.withLock {
        leer()
        f(_todas.value)
    }

    private suspend fun leer() {
        if (leidas) return
        val lista = guardado.leer(INDICE)?.let { t -> runCatching { json.decodeFromString(ListSerializer(Copia.serializer()), t) }.getOrNull() }.orEmpty()
        _todas.value = lista.sortedByDescending { it.hora }
        leidas = true
    }

    private suspend fun poner(l: List<Copia>) {
        val orden = l.sortedByDescending { it.hora }
        guardado.escribir(INDICE, json.encodeToString(ListSerializer(Copia.serializer()), orden))
        _todas.value = orden
    }

    companion object {
        private const val INDICE = "copias"
        private const val PREFIJO = "copia-"
        private const val ESPERA = 3_000L
        private const val CADA = 60 * 60_000L
        private const val DIA = 24 * 60 * 60_000L
        private const val SEGUIDAS = 12
        private const val DIAS = 14

        /**
         * Las que se pueden borrar de las copias de un personaje: se quedan las últimas [SEGUIDAS] y la última de cada uno
         * de los [DIAS] días anteriores. Las automáticas y las demás se cuentan aparte, para que unas no echen a las otras.
         * La más nueva de todas se queda siempre.
         */
        internal fun sobran(copias: List<Copia>, ahora: Long): Set<String> = copias.groupBy { it.motivo == MotivoCopia.AUTOMATICA }.values.flatMap { l ->
            val orden = l.sortedByDescending { it.hora }
            val recientes = orden.filter { ahora - it.hora < DIAS * DIA }
            val diarias = recientes.distinctBy { it.hora / DIA }
            orden - (recientes.take(SEGUIDAS) + diarias).toSet()
        }.map { it.id }.toSet() - setOfNotNull(copias.maxByOrNull { it.hora }?.id)
    }
}
