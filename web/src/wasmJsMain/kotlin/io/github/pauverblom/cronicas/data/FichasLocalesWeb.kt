package io.github.pauverblom.cronicas.data

import io.github.pauverblom.cronicas.ui.foto.AlmacenRetratos
import io.github.pauverblom.cronicas.ui.plataforma.ahora
import io.github.pauverblom.cronicas.web.FichasDb
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/** En la web todo va en un solo hilo: entre leer y escribir el [almacen] no se cuela nada. */
class FichasLocalesWeb(private val almacen: Almacen) : FichasLocales {
    override val cambios: Flow<Unit> = almacen.fichas.drop(1).map { }

    override suspend fun ids(): List<Long> = almacen.fichas.value.keys.toList()

    override suspend fun leer(pid: Long): PersonajeExportado? = almacen.exportable(pid)

    override suspend fun cambiar(pid: Long, f: (PersonajeExportado) -> PersonajeExportado?) {
        val actual = almacen.ficha(pid)?.personaje ?: return
        val e = almacen.exportable(pid)?.let(f) ?: return
        almacen.poner(pid, almacen.adoptar(e, pid, actual.fotoPath, actual.creado))
    }

    override suspend fun crear(e: PersonajeExportado): Long {
        val pid = almacen.nuevoId()
        almacen.poner(pid, almacen.adoptar(e, pid, fotoPath = null, creado = ahora()))
        return pid
    }

    override suspend fun borrar(pid: Long) {
        almacen.ficha(pid)?.personaje?.fotoPath?.let(AlmacenRetratos::borrar)
        almacen.quitar(pid)
    }

    override suspend fun asentar(): Boolean = almacen.guardarYa()

    override suspend fun retrato(pid: Long): ByteArray? = almacen.ficha(pid)?.personaje?.fotoPath?.let(AlmacenRetratos::leer)

    override suspend fun ponerRetrato(pid: Long, bytes: ByteArray?) {
        val anterior = almacen.ficha(pid)?.personaje?.fotoPath
        val path = bytes?.let { b -> AlmacenRetratos.nuevaRuta(pid).also { AlmacenRetratos.guardar(it, b) } }
        almacen.editar(pid) { it.copy(personaje = it.personaje.copy(fotoPath = path)) }
        anterior?.takeIf { it != path }?.let(AlmacenRetratos::borrar)
    }
}

/** En IndexedDB (ayudas.js). */
object TextosWeb : GuardadoTextos {
    override suspend fun leer(clave: String): String? = FichasDb.leer(clave)
    override suspend fun escribir(clave: String, texto: String) = FichasDb.guardar(clave, texto)
    override suspend fun borrar(clave: String) = FichasDb.borrar(clave)
    override suspend fun claves(): Set<String> = Json.decodeFromString<List<String>>(FichasDb.claves()).toSet()
}
