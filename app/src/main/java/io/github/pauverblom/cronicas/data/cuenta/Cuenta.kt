package io.github.pauverblom.cronicas.data.cuenta

import io.github.pauverblom.cronicas.data.Copias
import io.github.pauverblom.cronicas.data.Personaje
import io.github.pauverblom.cronicas.data.Repository
import io.github.pauverblom.cronicas.data.campana.Campanas
import io.github.pauverblom.cronicas.data.campana.EstadoCampanas
import io.github.pauverblom.cronicas.data.campana.FichasSincronizadas
import io.github.pauverblom.cronicas.data.documento.SincronizadorDocumentos
import io.github.pauverblom.cronicas.data.listaImagenes
import io.github.pauverblom.cronicas.data.sync.escucharSiempre
import io.github.pauverblom.cronicas.data.sync.insistir
import io.github.pauverblom.cronicas.data.sync.intentar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/*
 * La cuenta de Google. Cada personaje es de una (campo «dueno» de `personajes/{codigo}`) y está en todos los
 * dispositivos en los que se entra con ella. Lo comparten Android y la web.
 */

data class Usuario(val uid: String, val nombre: String, val correo: String)

sealed interface Sesion {
    /** Aún no se sabe. */
    data object Cargando : Sesion
    data object Fuera : Sesion
    data class Dentro(val usuario: Usuario) : Sesion
}

/** Quien entraba ha cerrado la ventana de Google: no es un error. */
class EntradaCancelada : Exception()

enum class Reclamo {
    /** El personaje es de la cuenta. */
    HECHO,
    /** Ya es de otra cuenta. */
    DE_OTRA,
    NO_EXISTE
}

/** Firebase, para la cuenta y sus personajes. Entrar depende de la plataforma: ui/cuenta/EntrarGoogle.kt. */
interface NubeCuenta {
    val disponible: Boolean
    val sesion: StateFlow<Sesion>
    suspend fun salir()
    /** Quita lo que Firebase guarda en este dispositivo, después de [salir]. */
    suspend fun olvidar()

    /** Los personajes de la cuenta, confirmados por el servidor: código → si se ha borrado. */
    fun personajes(): Flow<Map<String, Boolean>>
    /** Pone a nombre de la cuenta un personaje de cuando no había cuentas. */
    suspend fun reclamar(codigo: String): Reclamo
    /** Marca el personaje como borrado y vacía su contenido. No espera: sin conexión, se hace al volver. */
    fun borrar(codigo: String, imagenes: List<String>)
    /** Espera a que el servidor tenga todo lo escrito. Falla si tarda demasiado. */
    suspend fun esperarEnvios()
}

@OptIn(FlowPreview::class)
class Cuenta(
    private val repo: Repository,
    val nube: NubeCuenta,
    private val fichas: FichasSincronizadas,
    private val campanas: Campanas,
    private val scope: CoroutineScope,
    private val documentos: SincronizadorDocumentos? = null,
    private val copias: Copias? = null
) {
    /** Sin Firebase no hay cuentas, y todo se queda en el dispositivo. */
    val disponible: Boolean get() = nube.disponible
    val sesion: StateFlow<Sesion> get() = nube.sesion

    /** Falta por descargar los personajes de la cuenta por primera vez. */
    val descargando: Flow<Boolean> = campanas.estado.map { disponible && !it.cargada }.distinctUntilChanged()

    /** Cuántos personajes hay aquí de antes de las cuentas. */
    val sinCuenta: Flow<Int> = combine(campanas.propios, campanas.estado) { l, e -> if (e.cuenta == null) l.size else 0 }

    private val estado: EstadoCampanas get() = campanas.estado.value

    /** Se llama una vez, al iniciar la app. */
    fun iniciar() {
        if (!disponible) return
        scope.launch {
            sesion.map { (it as? Sesion.Dentro)?.usuario?.uid }.distinctUntilChanged().collectLatest { uid ->
                if (uid == null) fichas.seguir(emptySet()) else conCuenta(uid)
            }
        }
    }

    private suspend fun conCuenta(uid: String): Unit = coroutineScope {
        if (estado.cuenta != uid) cambiarA(uid)
        launch {
            combine(fichas.vinculos, campanas.estado) { v, e -> v.values.filter { it in e.propios || it in e.copias }.toSet() }
                .distinctUntilChanged().collect { fichas.seguir(it) }
        }
        launch { campanas.trabajar() }
        launch {
            escucharSiempre("Personajes de la cuenta") { alRecibir ->
                nube.personajes().collectLatest { lista ->
                    alRecibir()
                    insistir("Descarga de personajes") { traer(uid, lista) }
                }
            }
        }
        launch {
            combine(campanas.propios, fichas.vinculos, campanas.estado) { l, v, e ->
                l.map { it.personaje.id }.filter { v[it] == null || v[it] !in e.propios }.toSet()
            }.distinctUntilChanged().debounce(500).collectLatest { faltan ->
                if (faltan.isNotEmpty()) insistir("Personajes sin subir") { subirPropios() }
            }
        }
    }

    /**
     * Deja el dispositivo para la cuenta [uid] (null: para ninguna). Lo que ya estaba en la nube de otra cuenta se quita de
     * aquí; los personajes que no son de ninguna se quedan, y pasan a ser de esta.
     */
    private suspend fun cambiarA(uid: String?) = campanas.conFichas {
        val antes = estado
        if (antes.cuenta == null && uid != null) {
            campanas.cambiar { it.copy(cuenta = uid) }
        } else {
            (antes.propios + antes.copias.keys).forEach { campanas.quitar(it) }
            campanas.cambiar { EstadoCampanas(cuenta = uid) }
            copias?.vaciar()
        }
    }

    /** Trae los personajes de la cuenta que faltan aquí y quita los que se han borrado en otro dispositivo. */
    private suspend fun traer(uid: String, lista: Map<String, Boolean>) = campanas.conFichas {
        // Se ha salido mientras esperaba su turno
        if (estado.cuenta != uid) return@conFichas
        var fallos = 0
        for ((codigo, borrado) in lista) {
            when {
                borrado -> campanas.quitar(codigo)
                // Se borró aquí y la lista aún no lo sabe
                codigo in estado.borrados -> Unit
                codigo in fichas.vinculos.value.values -> reconocer(codigo)
                intentar("Descarga de $codigo") { fichas.vincular(codigo) } -> reconocer(codigo)
                else -> fallos++
            }
        }
        // Aunque falte alguno (sin conexión, o de una versión más nueva de la app): los demás ya se pueden usar
        campanas.cambiar { it.copy(cargada = true) }
        check(fallos == 0) { "$fallos personajes sin descargar" }
    }

    private suspend fun reconocer(codigo: String) = campanas.cambiar { it.copy(propios = it.propios + codigo, copias = it.copias - codigo) }

    /** Pone a nombre de la cuenta los personajes de este dispositivo que aún no lo están. */
    private suspend fun subirPropios() = campanas.conFichas {
        var fallos = 0
        for (r in campanas.propios.first()) {
            val pid = r.personaje.id
            val codigo = fichas.vinculos.value[pid]
            if (codigo != null && codigo in estado.propios) continue
            val ok = intentar("Alta de un personaje en la cuenta") {
                if (codigo != null && nube.reclamar(codigo) == Reclamo.HECHO) {
                    reconocer(codigo)
                } else {
                    // Nuevo, o de otra cuenta con la que se compartía: este dispositivo se queda con su propia copia
                    if (codigo != null) fichas.desvincular(pid)
                    reconocer(fichas.activar(pid))
                }
            }
            if (!ok) fallos++
        }
        check(fallos == 0) { "$fallos personajes sin subir" }
    }

    /** Borra el personaje de este dispositivo y, si es de la cuenta, de todos. */
    suspend fun eliminar(p: Personaje) = campanas.conFichas {
        val codigo = fichas.vinculos.value[p.id]
        copias?.antesDeBorrar(p.id)
        if (codigo == null || codigo !in estado.propios) {
            repo.deletePersonaje(p)
        } else {
            campanas.cambiar { it.copy(borrados = it.borrados + codigo) }
            nube.borrar(codigo, repo.notas(p.id).first().flatMap { it.listaImagenes }.map { it.hash }.distinct())
            campanas.quitar(codigo)
        }
    }

    /** Cierra la sesión y quita los personajes de este dispositivo. Falla, sin quitar nada, si queda algo por subir. */
    suspend fun salir() = scope.async {
        subirPropios()
        documentos?.subirTodo()
        campanas.conFichas {
            fichas.terminar()
            nube.esperarEnvios()
        }
        fichas.seguir(emptySet())
        nube.salir()
        cambiarA(null)
        documentos?.vaciar()
        nube.olvidar()
    }.await()
}
