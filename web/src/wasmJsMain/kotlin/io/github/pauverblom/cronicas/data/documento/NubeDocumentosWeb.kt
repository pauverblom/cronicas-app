package io.github.pauverblom.cronicas.data.documento

import io.github.pauverblom.cronicas.web.Nube
import io.github.pauverblom.cronicas.web.NubeMia
import io.github.pauverblom.cronicas.web.aBase64
import io.github.pauverblom.cronicas.web.deBase64
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Los documentos de la cuenta en la web: los mismos que en Android, a través de nube.js. */
class NubeDocumentosWeb(override val disponible: Boolean) : NubeDocumentos {
    @Serializable
    private class CambioJs(val clave: String, val texto: String, val hora: Double)

    override suspend fun escribir(clave: String, texto: String) = withTimeout(60_000) { NubeMia.escribir(clave, texto) }
    override suspend fun borrar(clave: String) = withTimeout(30_000) { NubeMia.borrar(clave) }

    override fun cambios(desde: Long): Flow<List<CambioNube>> = callbackFlow {
        val id = NubeMia.escuchar(
            desde,
            { texto -> trySend(Json.decodeFromString<List<CambioJs>>(texto).map { CambioNube(it.clave, it.texto, it.hora.toLong()) }) },
            { error -> close(IllegalStateException(error)) }
        )
        awaitClose { Nube.dejar(id) }
    }

    override suspend fun pdfs(): Map<String, Long> =
        withTimeout(30_000) { Json.decodeFromString<Map<String, Double>>(NubeMia.pdfs()) }.mapValues { it.value.toLong() }
    override suspend fun subirPdf(hash: String, avance: (Float) -> Unit) = NubeMia.subirPdf(hash, avance)
    override suspend fun bajarPdf(hash: String, avance: (Float) -> Unit): Boolean = NubeMia.bajarPdf(hash, avance)
    override suspend fun borrarPdf(hash: String) = NubeMia.borrarPdf(hash)
    override suspend fun subirImagen(hash: String, bytes: ByteArray) = withTimeout(60_000) { NubeMia.subirImagen(hash, aBase64(bytes)) }
    override suspend fun bajarImagen(hash: String): ByteArray? = withTimeout(60_000) { NubeMia.bajarImagen(hash) }?.let(::deBase64)
}
