package io.github.pauverblom.cronicas.data.campana

import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.ImagenLista
import io.github.pauverblom.cronicas.data.ImagenNota
import io.github.pauverblom.cronicas.data.Nota
import io.github.pauverblom.cronicas.data.Personaje
import io.github.pauverblom.cronicas.data.Repository
import io.github.pauverblom.cronicas.data.ResumenPersonaje
import io.github.pauverblom.cronicas.data.sync.Codigos
import io.github.pauverblom.cronicas.data.sync.escucharSiempre
import io.github.pauverblom.cronicas.data.sync.insistir
import io.github.pauverblom.cronicas.data.sync.intentar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/*
 * Campañas: quien dirige crea una y pasa su código; cada personaje pertenece a una. En Firestore, `campanas/{codigo}`,
 * con sus personajes en `campanas/{codigo}/personajes/{código del personaje}` y sus imágenes en
 * `campanas/{codigo}/imagenes/{id}`. Lo que se dice en secreto a un personaje va aparte: Susurros.kt. Lo comparten Android
 * y la web.
 *
 * Un personaje sabe su campaña por [Personaje.mesa] (el nombre viene de la versión 0.7, en la que las campañas eran
 * «mesas»), que viaja con la ficha. Quien dirige tiene en sus dispositivos una copia sincronizada de cada uno: así ve y
 * cambia su ficha. De qué cuenta es cada personaje se ocupa data/cuenta/Cuenta.kt.
 */

/** Una campaña que conoce este dispositivo. */
@Serializable
data class Campana(
    val codigo: String,
    val nombre: String,
    /** Id de su icono (ui/campana/EscudoCampana.kt). */
    val icono: String = "",
    val color: Int? = null,
    /** Imagen pequeña en base64, en vez del icono. */
    val imagen: String? = null,
    /** La creó la cuenta de este dispositivo, la única que puede dirigirla. */
    val dirigida: Boolean = false,
    /** Se ha visto en la nube: si deja de estar, es que se ha borrado. */
    val confirmada: Boolean = false,
    /** Id de la ambientación que ha puesto quien la dirige ([Ambiente]); null: ninguna. */
    val ambiente: String? = null
)

/** Una mesa de la versión 0.7 creada en este dispositivo: pasa a ser una campaña con el mismo código. */
@Serializable
data class MesaPropia(val codigo: String, val nombre: String)

/** Lo que se guarda en este dispositivo. */
@Serializable
data class EstadoCampanas(
    val campanas: List<Campana> = emptyList(),
    /** Personajes de los jugadores en el dispositivo de quien dirige: código del personaje → código de la campaña. */
    val copias: Map<String, String> = emptyMap(),
    /** Personajes propios apuntados en la nube: código del personaje → código de la campaña. */
    val inscritos: Map<String, String> = emptyMap(),
    /** Campañas plegadas en la vista de jugador. */
    val plegadas: Set<String> = emptySet(),
    /** La cuenta (uid) de los personajes de este dispositivo; null si aún no se ha entrado con ninguna. */
    val cuenta: String? = null,
    /** Códigos de los personajes que la nube ya sabe que son de [cuenta]. */
    val propios: Set<String> = emptySet(),
    /** Códigos de los personajes borrados aquí: que no los vuelva a traer una lista atrasada. */
    val borrados: Set<String> = emptySet(),
    /** Ya se han descargado los personajes de la cuenta. */
    val cargada: Boolean = false,
    /** Objetos de un susurro que se están cogiendo: id del susurro → la marca con la que lo coge este dispositivo. */
    val cogiendo: Map<String, String> = emptyMap()
) {
    fun campana(codigo: String?): Campana? = campanas.firstOrNull { it.codigo == codigo }

    fun con(c: Campana): EstadoCampanas =
        copy(campanas = if (campana(c.codigo) == null) campanas + c else campanas.map { if (it.codigo == c.codigo) c else it })

    fun sin(codigo: String): EstadoCampanas = copy(campanas = campanas.filter { it.codigo != codigo }, plegadas = plegadas - codigo)
}

/** Una imagen de una campaña. [creado]: cuándo llegó al servidor, en microsegundos (0 si aún no ha llegado). */
class ImagenCampana(val id: String, val titulo: String, val bytes: ByteArray, val ancho: Int, val alto: Int, val creado: Long)

/** Imagen recién llegada, para enseñarla a pantalla completa. */
class ImagenRecibida(val pid: Long, val personaje: String, val titulo: String, val bytes: ByteArray, val otras: Int)

/** Firestore, para las campañas. Las funciones que escriben vuelven cuando el servidor lo ha guardado. */
interface NubeCampanas {
    val disponible: Boolean
    /** Falla si no se ha entrado con una cuenta. */
    suspend fun sesion()
    suspend fun crear(c: Campana)
    /** Cambia el nombre, el icono, el color y la imagen. */
    suspend fun actualizar(c: Campana)
    /** Cambia solo la ambientación: el id de un [Ambiente], o null para quitarla. */
    suspend fun ambientar(codigo: String, ambiente: String?)
    /** Borra la campaña con sus imágenes y su lista de personajes (no los personajes). */
    suspend fun borrar(codigo: String)
    /** La campaña según el servidor, o null si no existe. */
    suspend fun leer(codigo: String): Campana?
    /** La campaña cada vez que cambia; null solo si el servidor confirma que no existe. */
    fun campana(codigo: String): Flow<Campana?>
    /** Las campañas que dirige la cuenta, confirmadas por el servidor. */
    fun dirigidas(): Flow<List<Campana>>

    suspend fun inscribir(codigo: String, personaje: String, nombre: String, jugador: String)
    suspend fun darDeBaja(codigo: String, personaje: String)
    /** Códigos de los personajes de otras cuentas en la campaña, confirmados por el servidor. Solo los lee quien la dirige. */
    fun personajes(codigo: String): Flow<Set<String>>

    suspend fun enviar(codigo: String, titulo: String, imagen: ImagenLista)
    suspend fun borrarImagen(codigo: String, id: String)
    /** Las imágenes enviadas después de [desde], de la más antigua a la más nueva, cada vez que cambian. */
    fun imagenes(codigo: String, desde: Long): Flow<List<ImagenCampana>>

    /** Guarda el susurro [s] en el personaje de código [personaje]. Sin conexión queda en cola y no vuelve hasta que llega. */
    suspend fun susurrar(personaje: String, s: Susurro)
    /** Los susurros del personaje en la campaña [campana], cada vez que cambian. */
    fun susurros(personaje: String, campana: String): Flow<List<Susurro>>
    suspend fun susurroLeido(personaje: String, id: String)
    /** Coge el objeto del susurro [id] con [marca], si no lo ha cogido nadie. Cierto si está cogido con esa marca. */
    suspend fun coger(personaje: String, id: String, marca: String): Boolean
}

/** La sincronización de fichas, que hacen Sincronizador en Android y en la web. */
interface FichasSincronizadas {
    /** Personajes sincronizados: id local → código. */
    val vinculos: StateFlow<Map<Long, String>>
    /** Sincroniza los personajes de estos códigos y ninguno más. */
    suspend fun seguir(codigos: Set<String>)
    /** Crea en la nube el personaje [pid], a nombre de la cuenta. Devuelve su código. */
    suspend fun activar(pid: Long): String
    /** Descarga un personaje de la nube y lo deja sincronizado. Devuelve su id. */
    suspend fun vincular(codigo: String): Long
    suspend fun desvincular(pid: Long)
    /** Borra el personaje de este dispositivo, sin que un cambio que llegue a la vez lo vuelva a crear. */
    suspend fun quitar(pid: Long)
    suspend fun ponerAlDia(pid: Long)
    /** Sube ya los cambios de [pid], y los junta con lo que haya de nuevo en la nube. Falla si no puede: se reintenta solo. */
    suspend fun subir(pid: Long)
    /** Sube todo lo que falte, imágenes incluidas. Falla si no puede. */
    suspend fun terminar()
}

/** Dónde se guarda [EstadoCampanas] en este dispositivo. */
interface GuardadoCampanas {
    fun leer(): EstadoCampanas?
    fun escribir(e: EstadoCampanas)
    fun mesasAntiguas(): List<MesaPropia>
}

@OptIn(FlowPreview::class)
class Campanas(
    private val repo: Repository,
    private val almacen: AlmacenImagenes,
    private val nube: NubeCampanas,
    private val fichas: FichasSincronizadas,
    private val guardado: GuardadoCampanas,
    private val scope: CoroutineScope,
    /** Las que usa algo que no es una nota: tampoco se pueden borrar. */
    private val otrasImagenes: suspend () -> Set<String> = { emptySet() }
) {
    val disponible: Boolean get() = nube.disponible

    val susurros: Susurros by lazy { Susurros(repo, almacen, nube, fichas, this, scope) }

    private val _estado = MutableStateFlow(
        guardado.leer() ?: EstadoCampanas(guardado.mesasAntiguas().map { Campana(it.codigo, it.nombre, dirigida = true) })
    )
    val estado: StateFlow<EstadoCampanas> = _estado.asStateFlow()

    /** Los personajes de quien usa este dispositivo: todos menos las copias de los jugadores que dirige. */
    val propios: Flow<List<ResumenPersonaje>> = combine(repo.resumenes(), fichas.vinculos, _estado) { lista, vinculos, e ->
        lista.filter { vinculos[it.personaje.id] !in e.copias }
    }.distinctUntilChanged()

    private val _recibida = MutableStateFlow<ImagenRecibida?>(null)

    /** La última imagen que ha llegado y aún no se ha cerrado. */
    val recibida: StateFlow<ImagenRecibida?> = _recibida.asStateFlow()

    private val mutexImagenes = Mutex()
    private val mutexEstado = Mutex()

    /**
     * Mientras se crea o se quita la copia de un personaje hay un momento en que no se distingue de uno propio. Con este
     * mutex cogido no pasa.
     */
    private val mutexFichas = Mutex()

    /** Personajes ya apuntados desde que se abrió la app: al abrirla se repasan todos, por si otro dispositivo los dio de baja. */
    private val repasados = mutableSetOf<String>()

    internal suspend fun cambiar(f: (EstadoCampanas) -> EstadoCampanas) = mutexEstado.withLock {
        val nuevo = f(_estado.value)
        if (nuevo != _estado.value) {
            guardado.escribir(nuevo)
            _estado.value = nuevo
        }
    }

    /** El código de cada personaje, el mismo en todos los dispositivos, por su id en este. */
    val codigos: StateFlow<Map<Long, String>> get() = fichas.vinculos

    fun esCopia(pid: Long): Boolean = fichas.vinculos.value[pid]?.let { it in _estado.value.copias } == true

    /** Se llama una vez, al iniciar la app. */
    fun iniciar() {
        // Aún no se está recibiendo nada: ninguna imagen puede estar guardada y sin su nota
        scope.launch { runCatching { almacen.limpiar(repo.imagenesEnUso() + otrasImagenes()) } }
    }

    /** Los personajes propios que la nube ya reconoce como de la cuenta. Antes no se toca nada de ellos. */
    private val reconocidos: Flow<List<ResumenPersonaje>> = combine(propios, fichas.vinculos, _estado) { l, v, e ->
        l.filter { v[it.personaje.id] in e.propios }
    }.distinctUntilChanged()

    /** Mantiene las campañas al día mientras dura la sesión: no termina hasta que se cancela. */
    internal suspend fun trabajar(): Unit = coroutineScope {
        val escuchasImagenes = mutableMapOf<Pair<Long, String>, Job>()
        val escuchasCampanas = mutableMapOf<String, Job>()
        repasados.clear()
        // Las esperas dejan pasar el momento en que una copia aún parece un personaje propio
        launch {
            reconocidos.debounce(300)
                .map { l -> l.mapNotNull { r -> r.personaje.mesa?.let { r.personaje.id to it } }.toSet() }
                .distinctUntilChanged()
                .collect { unidos ->
                    escuchar(escuchasImagenes, unidos) { (pid, codigo) -> recibir(pid, codigo) }
                }
        }
        launch {
            combine(propios.debounce(300), _estado) { l, e -> l.mapNotNull { it.personaje.mesa }.toSet() + e.campanas.map { it.codigo } }
                .distinctUntilChanged()
                .collect { codigos -> escuchar(escuchasCampanas, codigos, ::seguirCampana) }
        }
        launch {
            escucharSiempre("Campañas de la cuenta") { alRecibir ->
                nube.dirigidas().collect { l ->
                    alRecibir()
                    cambiar { e -> l.fold(e) { x, c -> x.con(c.copy(dirigida = true, confirmada = true)) } }
                }
            }
        }
        launch {
            reconocidos.map { l -> l.map { it.personaje.id to it.personaje.mesa } }
                .distinctUntilChanged()
                .debounce(500)
                .collectLatest { insistir("Personajes de las campañas") { inscribirPropios() } }
        }
    }

    /** Deja [escuchas] con una tarea para cada una de [claves]. */
    private fun <K> CoroutineScope.escuchar(escuchas: MutableMap<K, Job>, claves: Set<K>, tarea: suspend (K) -> Unit) {
        (escuchas.keys - claves).forEach { escuchas.remove(it)?.cancel() }
        (claves - escuchas.keys).forEach { k -> escuchas[k] = this@escuchar.launch { tarea(k) } }
    }

    // ── La campaña en la nube ──

    /** Mantiene al día el nombre y el icono de la campaña [codigo], y publica las que vienen de una mesa antigua. */
    private suspend fun seguirCampana(codigo: String) = escucharSiempre("Campaña $codigo") { alRecibir ->
        nube.sesion()
        val local = _estado.value.campana(codigo)
        if (local != null && local.dirigida && !local.confirmada && nube.leer(codigo) == null) nube.crear(local)
        nube.campana(codigo).collect { remota ->
            alRecibir()
            if (remota == null) desaparecida(codigo)
            else cambiar { e -> e.con(remota.copy(confirmada = true)) }
        }
    }

    /** Quien la dirige ha borrado la campaña: sus personajes se quedan, sin campaña. */
    private suspend fun desaparecida(codigo: String) {
        // Una que nunca se ha visto puede ser de una mesa cuyo dispositivo aún no se ha actualizado
        if (_estado.value.campana(codigo)?.confirmada != true) return
        olvidar(codigo)
    }

    /** Quita la campaña de este dispositivo. Los personajes propios que tenga quedan sin campaña. */
    suspend fun olvidar(codigo: String) {
        conFichas {
            propios.first().filter { it.personaje.mesa == codigo }.forEach { repo.setMesa(it.personaje.id, null) }
            _estado.value.copias.filterValues { it == codigo }.keys.forEach { quitar(it) }
        }
        cambiar { it.sin(codigo) }
    }

    // ── Jugadores ──

    /** Añade a este dispositivo la campaña de [codigo], para poder elegirla en los personajes. */
    suspend fun unirse(codigo: String): Campana {
        val c = Codigos.normalizar(codigo)
        require(c.length == Codigos.LARGO) { "El código tiene ${Codigos.LARGO} letras y números" }
        nube.sesion()
        val remota = requireNotNull(nube.leer(c)) { "No hay ninguna campaña con ese código" }
        cambiar { e -> e.con(remota.copy(confirmada = true)) }
        return _estado.value.campana(c)!!
    }

    /** Pasa el personaje [pid] a la campaña [codigo]. Sus notas se quedan. */
    suspend fun asignar(pid: Long, codigo: String) {
        if (repo.getPersonaje(pid)?.mesa != codigo) repo.setMesa(pid, codigo)
    }

    suspend fun plegar(codigo: String, plegada: Boolean) = cambiar { it.copy(plegadas = if (plegada) it.plegadas + codigo else it.plegadas - codigo) }

    /** En la tarea de la app y no en la de la pantalla: a medias quedaría un personaje sin su vínculo. */
    internal suspend fun <T> conFichas(f: suspend () -> T): T = scope.async { mutexFichas.withLock { f() } }.await()

    /** Deja en la nube a cada personaje propio en la lista de su campaña, y solo en la suya. */
    private suspend fun inscribirPropios() {
        val deseados: Map<String, Personaje> = conFichas {
            reconocidos.first().map { it.personaje }.filter { it.mesa != null }.associateBy { fichas.vinculos.value.getValue(it.id) }
        }
        if (_estado.value.inscritos.isEmpty() && deseados.isEmpty()) return
        nube.sesion()
        var fallos = 0
        for ((personaje, codigo) in _estado.value.inscritos) {
            if (deseados[personaje]?.mesa == codigo) continue
            val ok = intentar("Baja de un personaje") {
                nube.darDeBaja(codigo, personaje)
                cambiar { it.copy(inscritos = it.inscritos - personaje) }
            }
            if (!ok) fallos++
        }
        for ((personaje, p) in deseados) {
            val codigo = p.mesa ?: continue
            if (_estado.value.inscritos[personaje] == codigo && personaje in repasados) continue
            val ok = intentar("Alta de un personaje") {
                // La nube solo lo apunta en la campaña que dice su ficha
                fichas.subir(p.id)
                nube.inscribir(codigo, personaje, p.nombre, p.jugador)
                cambiar { it.copy(inscritos = it.inscritos + (personaje to codigo)) }
                repasados += personaje
            }
            if (!ok) fallos++
        }
        check(fallos == 0) { "$fallos personajes sin apuntar" }
    }

    // ── Imágenes que llegan a los jugadores ──

    fun cerrarRecibida() {
        _recibida.value = null
    }

    private suspend fun recibir(pid: Long, codigo: String) = escucharSiempre("Imágenes de $codigo") { alRecibir ->
        nube.sesion()
        val desde = repo.getPersonaje(pid)?.mesaHasta ?: return@escucharSiempre
        nube.imagenes(codigo, desde).collect { lista ->
            guardar(pid, codigo, lista)
            alRecibir()
        }
    }

    /** Guarda en las notas de [pid] las imágenes de [lista] que no tenga y enseña la última. */
    private suspend fun guardar(pid: Long, codigo: String, lista: List<ImagenCampana>) = mutexImagenes.withLock {
        val hasta = repo.getPersonaje(pid)?.mesaHasta ?: return@withLock
        if (lista.none { it.creado > hasta }) return@withLock
        fichas.ponerAlDia(pid)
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
            repo.recibirDeMesa(nota, codigo, i.creado)
        }
        val ultima = nuevas.lastOrNull() ?: return@withLock
        _recibida.value = ImagenRecibida(pid, p.nombre, ultima.titulo, ultima.bytes, nuevas.size - 1)
    }

    // ── Quien dirige ──

    // Crear y borrar, en la tarea de la app: si se cierra la pantalla a medias, terminan igual
    suspend fun crear(c: Campana): Campana = scope.async {
        nube.sesion()
        // Leer antes falla sin conexión: así no queda una escritura pendiente de una campaña que aquí no se guardó
        check(nube.leer(c.codigo) == null) { "Ese código ya existe" }
        nube.crear(c)
        val creada = c.copy(dirigida = true, confirmada = true)
        cambiar { it.con(creada) }
        creada
    }.await()

    suspend fun editar(c: Campana) {
        nube.sesion()
        nube.actualizar(c)
        cambiar { e -> e.con(c.copy(ambiente = e.campana(c.codigo)?.ambiente)) }
    }

    /** Cambia la ambientación de las fichas de los jugadores; con null, cada una recupera su tema. */
    suspend fun ambientar(codigo: String, ambiente: Ambiente?) {
        nube.sesion()
        nube.ambientar(codigo, ambiente?.id)
        cambiar { e -> e.campana(codigo)?.let { e.con(it.copy(ambiente = ambiente?.id)) } ?: e }
    }

    /** Borra la campaña de la nube. Los jugadores conservan sus personajes y las imágenes de sus notas. */
    suspend fun borrar(codigo: String) = scope.async {
        nube.sesion()
        nube.borrar(codigo)
        olvidar(codigo)
    }.await()

    /** Los personajes de la campaña que hay en este dispositivo: las copias de los jugadores y los propios. */
    fun personajes(codigo: String): Flow<List<ResumenPersonaje>> = repo.resumenes().map { l -> l.filter { it.personaje.mesa == codigo } }

    /** Mientras se mira la campaña, trae las fichas de los personajes que se unen y quita las de los que se van. */
    suspend fun seguirPersonajes(codigo: String, alCargar: () -> Unit) = escucharSiempre("Personajes de $codigo") { alRecibir ->
        nube.sesion()
        nube.personajes(codigo).collectLatest { personajes ->
            alRecibir()
            insistir("Fichas de $codigo") {
                try {
                    conFichas { actualizarCopias(codigo, personajes) }
                } finally {
                    alCargar()
                }
            }
        }
    }

    /** Con [mutexFichas] cogido. */
    private suspend fun actualizarCopias(codigo: String, personajes: Set<String>) {
        _estado.value.copias.filter { (p, c) -> c == codigo && p !in personajes }.keys.forEach { quitar(it) }
        var fallos = 0
        for (p in personajes) {
            val yaEsta = p in fichas.vinculos.value.values
            // Si ya estaba y no era una copia, es un personaje propio de quien dirige
            if (yaEsta && p !in _estado.value.copias) continue
            cambiar { it.copy(copias = it.copias + (p to codigo)) }
            if (!yaEsta && !intentar("Ficha de un jugador") { fichas.vincular(p) }) {
                cambiar { it.copy(copias = it.copias - p) }
                fallos++
            }
        }
        check(fallos == 0) { "$fallos fichas sin descargar" }
    }

    /** Quita de este dispositivo el personaje de [codigo]; el de la nube no cambia. Con [mutexFichas] cogido. */
    internal suspend fun quitar(codigo: String) {
        fichas.vinculos.value.entries.firstOrNull { it.value == codigo }?.let { fichas.quitar(it.key) }
        cambiar { it.copy(copias = it.copias - codigo, propios = it.propios - codigo) }
    }

    /** Saca al personaje de la campaña. El cambio va en su ficha, así que se sube antes de dejar de tener permiso. */
    suspend fun expulsar(pid: Long) {
        val personaje = fichas.vinculos.value[pid]
        val codigo = repo.getPersonaje(pid)?.mesa
        val fuera = conFichas {
            // Un cambio del jugador que llegue entre las dos líneas lo devuelve a la campaña: se repite
            (1..5).any {
                repo.setMesa(pid, null)
                if (personaje != null) intentar("Expulsión") { fichas.subir(pid) }
                repo.getPersonaje(pid)?.mesa == null
            }
        }
        // Sigue en la campaña y en su lista: se puede volver a intentar
        if (!fuera) return
        // Sin conexión lo hace el dispositivo del jugador, al recibir su ficha
        if (personaje != null && codigo != null) intentar("Baja de un personaje") { nube.darDeBaja(codigo, personaje) }
    }

    suspend fun enviar(codigo: String, titulo: String, imagen: ImagenLista) {
        nube.sesion()
        nube.enviar(codigo, titulo.trim(), imagen)
    }

    suspend fun borrarImagen(codigo: String, imagen: ImagenCampana) = nube.borrarImagen(codigo, imagen.id)

    fun enviadas(codigo: String): Flow<List<ImagenCampana>> = nube.imagenes(codigo, 0)
}
