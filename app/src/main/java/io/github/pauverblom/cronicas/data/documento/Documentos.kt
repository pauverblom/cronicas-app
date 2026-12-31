package io.github.pauverblom.cronicas.data.documento

import io.github.pauverblom.cronicas.data.ALTO_PAGINA
import io.github.pauverblom.cronicas.data.ANCHO_PAGINA
import io.github.pauverblom.cronicas.data.ImagenNota
import io.github.pauverblom.cronicas.data.PaginaPdf
import io.github.pauverblom.cronicas.data.Papel
import io.github.pauverblom.cronicas.data.nuevoUidNota
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/*
 * Los documentos de quien dirige: los PDF de una campaña, con lo que se escribe en sus páginas. Se guardan en este
 * dispositivo y en la cuenta de Google. Cada página es una hoja como las de las notas, y se guarda por separado: escribir en
 * una de un módulo de doscientas no vuelve a guardar las demás.
 */

/** Una página de un documento: su alto y, si viene de un PDF, de cuál (su SHA-256) y qué página es (desde 0). */
@Serializable
data class HojaIndice(val id: String, val alto: Float, val pdf: String = "", val pagina: Int = 0)

/** Lo escrito en una página, con los formatos de las notas. */
@Serializable
data class ContenidoHoja(val trazos: String = "", val imagenes: String = "")

@Serializable
data class Documento(
    val id: String, val campana: String, val titulo: String, val creado: Long, val papel: String = "",
    val hojas: List<HojaIndice> = emptyList(),
    /** La página por la que se dejó. */
    val ultima: Int = 0
)

/**
 * Lo que hay que guardar de un documento abierto: [tocadas], solo las páginas que han cambiado, por su id. [quitadas]: las
 * que se han borrado aquí; una que falte en [hojas] y no esté en ellas la ha añadido otro dispositivo.
 */
class CambiosDocumento(
    val titulo: String, val papel: Papel, val hojas: List<HojaIndice>, val tocadas: Map<String, ContenidoHoja>, val quitadas: Set<String> = emptySet()
)

/** Un PDF ya guardado: su SHA-256 y el ancho y el alto de cada página, en la unidad que sea. */
class PdfGuardado(val hash: String, val medidas: List<Pair<Float, Float>>)

/** Lo que hay en este dispositivo: textos por su clave, y los PDF por su hash. */
interface GuardadoDocumentos {
    suspend fun leer(clave: String): String?
    suspend fun escribir(clave: String, texto: String)
    suspend fun borrar(clave: String)
    suspend fun claves(): Set<String>
    /** Lo que ocupa el PDF en bytes; null si no está. */
    suspend fun tamanoPdf(hash: String): Long?
    /** Borra los PDF que no están en [enUso]. */
    suspend fun limpiarPdf(enUso: Set<String>)
}

/** Qué falta por llevar a la cuenta, y hasta dónde se ha leído de ella. */
@Serializable
internal data class EstadoNube(
    val cuenta: String? = null,
    /** La hora del servidor, en microsegundos, del último cambio recibido. */
    val desde: Long = 0,
    val pendientes: Set<String> = emptySet(),
    /** Los PDF y las fotos que ya están en la cuenta. */
    val subidos: Set<String> = emptySet(),
    /** PDF que ya no usa ningún documento y siguen en la cuenta. */
    val sobran: Set<String> = emptySet(),
    /** PDF que no caben en la cuenta: solo están aquí. */
    val soloAqui: Set<String> = emptySet()
)

/** Un texto que ha cambiado en la cuenta; vacío, si se ha borrado. */
class CambioNube(val clave: String, val texto: String, val hora: Long)

/**
 * Los documentos en este dispositivo. Cada uno son varios textos: `doc-{id}`, el índice, y `hoja-{id}-{página}`, lo escrito
 * en cada página. En la cuenta son los mismos, con las mismas claves (ver SincronizadorDocumentos).
 */
class Documentos(private val guardado: GuardadoDocumentos) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val _todos = MutableStateFlow<List<Documento>?>(null)

    /** Null mientras se leen. */
    val todos: StateFlow<List<Documento>?> = _todos.asStateFlow()

    private val _nube = MutableStateFlow(EstadoNube())
    internal val nube: StateFlow<EstadoNube> = _nube.asStateFlow()

    private val _llegadas = MutableSharedFlow<String>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    /** El id de cada documento que cambia desde otro dispositivo. */
    val llegadas: SharedFlow<String> = _llegadas.asSharedFlow()

    private fun claveDoc(id: String) = "$DOC$id"
    private fun claveHoja(doc: String, hoja: String) = "$HOJA$doc-$hoja"

    suspend fun cargar() = mutex.withLock { leerTodos(); Unit }

    private suspend fun leerTodos(): List<Documento> = _todos.value ?: run {
        guardado.leer(NUBE)?.let { _nube.value = json.decodeFromString(EstadoNube.serializer(), it) }
        val l = guardado.claves().filter { it.startsWith(DOC) }
            .mapNotNull { k -> guardado.leer(k)?.let { json.decodeFromString(Documento.serializer(), it) } }.sortedBy { it.creado }
        _todos.value = l
        l
    }

    private suspend fun cambiarNube(f: (EstadoNube) -> EstadoNube) {
        val nuevo = f(_nube.value)
        if (nuevo == _nube.value) return
        guardado.escribir(NUBE, json.encodeToString(EstadoNube.serializer(), nuevo))
        _nube.value = nuevo
    }

    /** Se apunta que falta por subir antes de cambiarlo: si se corta en medio, como mucho se sube de más. */
    private suspend fun apuntar(claves: Collection<String>) = cambiarNube { it.copy(pendientes = it.pendientes + claves) }

    private suspend fun escribir(d: Documento) {
        apuntar(listOf(claveDoc(d.id)))
        guardado.escribir(claveDoc(d.id), json.encodeToString(Documento.serializer(), d))
        _todos.value = (leerTodos().filter { it.id != d.id } + d).sortedBy { it.creado }
    }

    /** Un documento nuevo con las páginas de [pdf], todas al ancho de las notas. */
    suspend fun crear(campana: String, titulo: String, pdf: PdfGuardado, ahora: Long): Documento = mutex.withLock {
        leerTodos()
        val hojas = pdf.medidas.mapIndexed { i, (ancho, alto) ->
            HojaIndice(nuevoUidNota(), if (ancho > 0f && alto > 0f) alto / ancho * ANCHO_PAGINA else ALTO_PAGINA, pdf.hash, i)
        }
        cambiarNube { it.copy(sobran = it.sobran - pdf.hash) }
        Documento(nuevoUidNota(), campana, titulo, ahora, Papel.LISO.name, hojas).also { escribir(it) }
    }

    /** Lo escrito en cada página, por su id. Las que no tienen nada no salen. */
    suspend fun contenidos(d: Documento): Map<String, ContenidoHoja> = mutex.withLock {
        val hay = guardado.claves()
        d.hojas.filter { claveHoja(d.id, it.id) in hay }.mapNotNull { h -> guardado.leer(claveHoja(d.id, h.id))?.let { h.id to leerHoja(it) } }.toMap()
    }

    private fun leerHoja(texto: String) = json.decodeFromString(ContenidoHoja.serializer(), texto)

    /** Primero las páginas y después el índice: un corte a medias no deja en él una página sin lo suyo. */
    suspend fun guardar(id: String, c: CambiosDocumento) = mutex.withLock {
        val d = leerTodos().firstOrNull { it.id == id } ?: return@withLock
        apuntar((c.tocadas.keys + c.quitadas).map { claveHoja(id, it) })
        for ((hoja, contenido) in c.tocadas) {
            if (contenido == ContenidoHoja()) guardado.borrar(claveHoja(id, hoja))
            else guardado.escribir(claveHoja(id, hoja), json.encodeToString(ContenidoHoja.serializer(), contenido))
        }
        val conocidas = c.hojas.map { it.id }.toSet() + c.quitadas
        val nuevo = d.copy(titulo = c.titulo, papel = c.papel.name, hojas = c.hojas + d.hojas.filter { it.id !in conocidas })
        if (nuevo != d) escribir(nuevo)
        // Deshacer las vuelve a guardar
        c.quitadas.forEach { guardado.borrar(claveHoja(id, it)) }
    }

    suspend fun dejarEn(id: String, pagina: Int) = mutex.withLock {
        leerTodos().firstOrNull { it.id == id }?.takeIf { it.ultima != pagina }?.let { escribir(it.copy(ultima = pagina)) }
        Unit
    }

    suspend fun borrar(id: String) = mutex.withLock { quitar { it.id == id } }

    suspend fun borrarDe(campana: String) = mutex.withLock { quitar { it.campana == campana } }

    /** [aqui]: se borra en este dispositivo, y hay que borrarlo también en la cuenta. */
    private suspend fun quitar(aqui: Boolean = true, cuales: (Documento) -> Boolean) {
        val (fuera, quedan) = leerTodos().partition(cuales)
        if (fuera.isEmpty()) return
        val claves = guardado.claves().filter { k -> fuera.any { k == claveDoc(it.id) || k.startsWith("$HOJA${it.id}-") } }
        val enUso = quedan.flatMap(::pdfDe).toSet()
        val sobran = fuera.flatMap(::pdfDe).toSet() - enUso
        cambiarNube {
            if (aqui) it.copy(pendientes = it.pendientes + claves, sobran = it.sobran + (sobran - it.soloAqui), soloAqui = it.soloAqui - sobran)
            else it.copy(pendientes = it.pendientes - claves.toSet(), soloAqui = it.soloAqui - sobran, subidos = it.subidos - sobran)
        }
        claves.forEach { guardado.borrar(it) }
        _todos.value = quedan
        guardado.limpiarPdf(enUso)
    }

    private fun pdfDe(d: Documento) = d.hojas.map { it.pdf }.filter { it.isNotEmpty() }.distinct()

    /** Los PDF de todos los documentos. */
    internal suspend fun pdfEnUso(): Set<String> = mutex.withLock { leerTodos().flatMap(::pdfDe).toSet() }

    /** Los hashes de las fotos puestas en las páginas. Falla si algo no se puede leer. */
    suspend fun imagenesEnUso(): Set<String> = mutex.withLock {
        guardado.claves().filter { it.startsWith(HOJA) }.mapNotNull { guardado.leer(it) }.flatMap(::fotosDe).toSet()
    }

    internal fun fotosDe(textoHoja: String): List<String> = ImagenNota.leer(leerHoja(textoHoja).imagenes).map { it.hash }

    // ── La cuenta ──

    /**
     * Deja los documentos para la cuenta [uid] (null: para ninguna). Los de otra se quitan de aquí, menos los PDF que solo
     * están en este dispositivo: si vuelve, los encuentra. Los que no eran de ninguna pasan a ser de esta.
     */
    internal suspend fun cambiarCuenta(uid: String?) = mutex.withLock {
        leerTodos()
        val antes = _nube.value
        if (antes.cuenta == uid) return@withLock
        val claves = guardado.claves().filter { it != NUBE }
        if (antes.cuenta == null) {
            cambiarNube { it.copy(cuenta = uid, pendientes = claves.toSet()) }
        } else {
            claves.forEach { guardado.borrar(it) }
            _todos.value = emptyList()
            cambiarNube { EstadoNube(uid, soloAqui = antes.soloAqui) }
            guardado.limpiarPdf(antes.soloAqui)
        }
    }

    /** Lo que hay que subir de [clave]: su texto; vacío, si ya no está; null, si hay que quitarla del todo (la página de un documento borrado). */
    internal suspend fun paraSubir(clave: String): String? = mutex.withLock {
        guardado.leer(clave) ?: if (clave.startsWith(HOJA) && leerTodos().none { clave.startsWith("$HOJA${it.id}-") }) null else ""
    }

    /** [texto] ya está en la cuenta; si entretanto ha cambiado aquí, sigue pendiente. */
    internal suspend fun subido(clave: String, texto: String?) = mutex.withLock {
        if (guardado.leer(clave).orEmpty() == texto.orEmpty()) cambiarNube { it.copy(pendientes = it.pendientes - clave) }
    }

    internal suspend fun anotar(f: (EstadoNube) -> EstadoNube) = mutex.withLock { cambiarNube(f) }

    /** Aplica lo que llega de la cuenta. Lo que aquí está por subir no se toca: gana lo último que se guarda. */
    internal suspend fun recibir(cambios: List<CambioNube>) {
        val tocados = mutex.withLock {
            leerTodos()
            val tocados = mutableSetOf<String>()
            for (c in cambios) {
                if (c.clave in _nube.value.pendientes || guardado.leer(c.clave).orEmpty() == c.texto) continue
                val id = c.clave.substringAfter('-').substringBefore('-')
                when {
                    c.clave.startsWith(DOC) && c.texto.isEmpty() -> quitar(aqui = false) { it.id == id }
                    c.clave.startsWith(DOC) -> {
                        val d = json.decodeFromString(Documento.serializer(), c.texto)
                        guardado.escribir(c.clave, c.texto)
                        _todos.value = (leerTodos().filter { it.id != d.id } + d).sortedBy { it.creado }
                    }
                    !c.clave.startsWith(HOJA) -> continue
                    c.texto.isEmpty() -> guardado.borrar(c.clave)
                    else -> guardado.escribir(c.clave, c.texto)
                }
                tocados += id
            }
            cambios.maxOfOrNull { it.hora }?.let { h -> cambiarNube { it.copy(desde = maxOf(it.desde, h)) } }
            tocados
        }
        tocados.forEach { _llegadas.emit(it) }
    }

    internal companion object {
        const val DOC = "doc-"
        const val HOJA = "hoja-"
        const val NUBE = "nube"
    }
}

val HojaIndice.paginaPdf: PaginaPdf? get() = pdf.takeIf { it.isNotEmpty() }?.let { PaginaPdf(it, pagina) }
