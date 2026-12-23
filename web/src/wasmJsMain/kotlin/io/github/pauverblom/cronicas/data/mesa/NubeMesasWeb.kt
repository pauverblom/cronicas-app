package io.github.pauverblom.cronicas.data.mesa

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
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Las mesas en la web: los mismos documentos que Android, a través de nube.js. */
class NubeMesasWeb(override val disponible: Boolean) : NubeMesas {

    @Serializable
    private class ImagenJs(val id: String, val titulo: String, val imagen: String, val ancho: Int, val alto: Int, val creado: Double)

    override suspend fun sesion() = withTimeout(20_000) { Nube.sesion() }
    override suspend fun crear(codigo: String, nombre: String) = withTimeout(20_000) { Nube.crearMesa(codigo, nombre) }
    override suspend fun nombre(codigo: String): String? = withTimeout(20_000) { Nube.nombreMesa(codigo) }
    override suspend fun enviar(codigo: String, titulo: String, imagen: ImagenLista) =
        withTimeout(60_000) { Nube.enviarImagen(codigo, titulo, aBase64(imagen.bytes), imagen.ancho, imagen.alto) }
    override suspend fun borrar(codigo: String, id: String) = withTimeout(20_000) { Nube.borrarImagen(codigo, id) }

    override fun imagenes(codigo: String, desde: Long): Flow<List<ImagenMesa>> = callbackFlow {
        val id = Nube.escucharMesa(
            codigo, desde,
            { texto ->
                trySend(Json.decodeFromString<List<ImagenJs>>(texto).mapNotNull { i ->
                    runCatching { ImagenMesa(i.id, i.titulo, deBase64(i.imagen), i.ancho, i.alto, i.creado.toLong()) }.getOrNull()
                })
            },
            { error -> close(IllegalStateException(error)) }
        )
        awaitClose { Nube.dejar(id) }
    }.conflate()
}

class GuardadoMesas : GuardadoMesasPropias {
    private val serializador = ListSerializer(MesaPropia.serializer())

    override fun leer(): List<MesaPropia> =
        jsLeerLocal(CLAVE)?.let { runCatching { Json.decodeFromString(serializador, it) }.getOrNull() }.orEmpty()

    override fun escribir(mesas: List<MesaPropia>) {
        jsGuardarLocal(CLAVE, Json.encodeToString(serializador, mesas))
    }

    private companion object {
        const val CLAVE = "cronicas.mesas"
    }
}
