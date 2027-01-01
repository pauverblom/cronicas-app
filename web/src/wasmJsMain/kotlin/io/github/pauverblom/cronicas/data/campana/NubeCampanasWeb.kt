package io.github.pauverblom.cronicas.data.campana

import io.github.pauverblom.cronicas.data.ImagenLista
import io.github.pauverblom.cronicas.web.Nube
import io.github.pauverblom.cronicas.web.aBase64
import io.github.pauverblom.cronicas.web.deBase64
import io.github.pauverblom.cronicas.web.jsGuardarLocal
import io.github.pauverblom.cronicas.web.jsLeerLocal
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Las campañas en la web: los mismos documentos que Android, a través de nube.js. */
class NubeCampanasWeb(override val disponible: Boolean) : NubeCampanas {

    @Serializable
    private class ImagenJs(val id: String, val titulo: String, val imagen: String, val ancho: Int, val alto: Int, val creado: Double)

    /** Lo que se ve de una campaña, tal como está en su documento. */
    @Serializable
    private class CampanaJs(val nombre: String, val icono: String, val color: Int?, val imagen: String?)

    @Serializable
    private class CampanaLeida(
        val codigo: String, val nombre: String, val icono: String, val color: Int?, val imagen: String?, val dirigida: Boolean,
        val ambiente: String?
    ) {
        fun campana() = Campana(codigo, nombre, icono, color, imagen, dirigida, ambiente = ambiente)
    }

    private fun json(c: Campana) = Json.encodeToString(CampanaJs.serializer(), CampanaJs(c.nombre, c.icono, c.color, c.imagen))

    override suspend fun sesion() = Nube.exigirSesion()
    override suspend fun crear(c: Campana) = withTimeout(20_000) { Nube.crearCampana(c.codigo, json(c)) }
    override suspend fun actualizar(c: Campana) = withTimeout(20_000) { Nube.actualizarCampana(c.codigo, json(c)) }
    override suspend fun ambientar(codigo: String, ambiente: String?) = withTimeout(20_000) { Nube.ambientar(codigo, ambiente) }
    override suspend fun borrar(codigo: String) = withTimeout(120_000) { Nube.borrarCampana(codigo) }
    override suspend fun leer(codigo: String): Campana? =
        withTimeout(20_000) { Nube.leerCampana(codigo) }?.let { Json.decodeFromString<CampanaLeida>(it).campana() }

    override fun campana(codigo: String): Flow<Campana?> = callbackFlow {
        val id = Nube.escucharCampana(
            codigo,
            // Vacío: el servidor confirma que no existe
            { texto -> trySend(if (texto.isEmpty()) null else Json.decodeFromString<CampanaLeida>(texto).campana()) },
            { error -> close(IllegalStateException(error)) }
        )
        awaitClose { Nube.dejar(id) }
    }.conflate().distinctUntilChanged()

    override fun dirigidas(): Flow<List<Campana>> = callbackFlow {
        val id = Nube.escucharDirigidas(
            { texto -> trySend(Json.decodeFromString<List<CampanaLeida>>(texto).map { it.campana() }) },
            { error -> close(IllegalStateException(error)) }
        )
        awaitClose { Nube.dejar(id) }
    }.conflate().distinctUntilChanged()

    override suspend fun inscribir(codigo: String, personaje: String, nombre: String, jugador: String) =
        withTimeout(20_000) { Nube.inscribir(codigo, personaje, nombre.take(200), jugador.take(200)) }
    override suspend fun darDeBaja(codigo: String, personaje: String) = withTimeout(20_000) { Nube.darDeBaja(codigo, personaje) }

    override fun personajes(codigo: String): Flow<Set<String>> = callbackFlow {
        val id = Nube.escucharPersonajes(
            codigo,
            { texto -> trySend(Json.decodeFromString<List<String>>(texto).toSet()) },
            { error -> close(IllegalStateException(error)) }
        )
        awaitClose { Nube.dejar(id) }
    }.conflate().distinctUntilChanged()

    override suspend fun enviar(codigo: String, titulo: String, imagen: ImagenLista) =
        withTimeout(60_000) { Nube.enviarImagen(codigo, titulo, aBase64(imagen.bytes), imagen.ancho, imagen.alto) }
    override suspend fun borrarImagen(codigo: String, id: String) = withTimeout(20_000) { Nube.borrarImagen(codigo, id) }

    override fun imagenes(codigo: String, desde: Long): Flow<List<ImagenCampana>> = callbackFlow {
        val id = Nube.escucharImagenes(
            codigo, desde,
            { texto ->
                trySend(Json.decodeFromString<List<ImagenJs>>(texto).mapNotNull { i ->
                    runCatching { ImagenCampana(i.id, i.titulo, deBase64(i.imagen), i.ancho, i.alto, i.creado.toLong()) }.getOrNull()
                })
            },
            { error -> close(IllegalStateException(error)) }
        )
        awaitClose { Nube.dejar(id) }
    }.conflate()

    override suspend fun susurrar(personaje: String, s: Susurro) = Nube.susurrar(personaje, Json.encodeToString(Susurro.serializer(), s))
    override fun susurros(personaje: String, campana: String): Flow<List<Susurro>> = callbackFlow {
        val id = Nube.escucharSusurros(
            personaje, campana,
            { texto -> trySend(Json.decodeFromString<List<Susurro>>(texto)) },
            { error -> close(IllegalStateException(error)) }
        )
        awaitClose { Nube.dejar(id) }
    }.conflate().distinctUntilChanged()
    override suspend fun susurroLeido(personaje: String, id: String) = Nube.susurroLeido(personaje, id)
    override suspend fun coger(personaje: String, id: String, marca: String): Boolean = Nube.cogerSusurro(personaje, id, marca)
}

class CampanasGuardadas : GuardadoCampanas {
    private val json = Json { ignoreUnknownKeys = true }

    override fun leer(): EstadoCampanas? =
        jsLeerLocal(CLAVE)?.let { runCatching { json.decodeFromString(EstadoCampanas.serializer(), it) }.getOrNull() }

    override fun escribir(e: EstadoCampanas) {
        jsGuardarLocal(CLAVE, json.encodeToString(EstadoCampanas.serializer(), e))
    }

    override fun mesasAntiguas(): List<MesaPropia> =
        jsLeerLocal(CLAVE_MESAS)?.let { runCatching { json.decodeFromString(ListSerializer(MesaPropia.serializer()), it) }.getOrNull() }.orEmpty()

    private companion object {
        const val CLAVE = "cronicas.campanasNube"
        /** De la versión 0.7. */
        const val CLAVE_MESAS = "cronicas.mesas"
    }
}
