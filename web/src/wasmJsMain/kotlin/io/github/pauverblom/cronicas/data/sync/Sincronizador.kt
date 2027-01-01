package io.github.pauverblom.cronicas.data.sync

import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.Copias
import io.github.pauverblom.cronicas.data.FORMATO_FICHA
import io.github.pauverblom.cronicas.data.FichasLocales
import io.github.pauverblom.cronicas.data.GuardadoTextos
import io.github.pauverblom.cronicas.ui.plataforma.ahora
import io.github.pauverblom.cronicas.web.Nube
import io.github.pauverblom.cronicas.web.aBase64
import io.github.pauverblom.cronicas.web.deBase64
import io.github.pauverblom.cronicas.web.jsAzar
import io.github.pauverblom.cronicas.web.jsGuardarLocal
import io.github.pauverblom.cronicas.web.jsLeerLocal
import io.github.pauverblom.cronicas.web.sha256Hex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/**
 * Versión web del Sincronizador: los mismos documentos de Firestore que la app Android (a través de nube.js),
 * así que un personaje está igual en un móvil Android y en un navegador.
 */
class Sincronizador(
    locales: FichasLocales, val disponible: Boolean, guardado: GuardadoTextos, copias: Copias, scope: CoroutineScope, imagenes: AlmacenImagenes
) : SincronizadorFichas(locales, FichasWeb, VinculosWeb, guardado, copias, adjuntos(imagenes, scope), scope, ::sha256Hex, ::jsAzar, ::ahora) {

    /** Se llama una vez, al iniciar la app. No sincroniza nada hasta que se llama a [seguir]. */
    fun iniciar() {
        if (disponible) empezar()
    }

    private companion object {
        const val CLAVE_SUBIDAS = "cronicas.imagenesSubidas"
        val serSubidas = SetSerializer(String.serializer())

        fun adjuntos(imagenes: AlmacenImagenes, scope: CoroutineScope) = SincronizadorImagenes(
            imagenes,
            object : NubeImagenes {
                override suspend fun subir(codigo: String, hash: String, bytes: ByteArray) = Nube.subirImagen(codigo, hash, aBase64(bytes))
                override suspend fun bajar(codigo: String, hash: String): ByteArray? =
                    withTimeout(60_000) { Nube.bajarImagen(codigo, hash) }?.let(::deBase64)
            },
            leerSubidas = { jsLeerLocal(CLAVE_SUBIDAS)?.let { runCatching { json.decodeFromString(serSubidas, it) }.getOrNull() }.orEmpty() },
            guardarSubidas = { jsGuardarLocal(CLAVE_SUBIDAS, json.encodeToString(serSubidas, it)) },
            scope
        )
    }
}

private object VinculosWeb : GuardadoVinculos {
    private const val CLAVE = "cronicas.vinculos"
    private val ser = MapSerializer(Long.serializer(), String.serializer())

    override fun leer(): Map<Long, String> =
        jsLeerLocal(CLAVE)?.let { runCatching { json.decodeFromString(ser, it) }.getOrNull() } ?: emptyMap()

    override fun escribir(v: Map<Long, String>) {
        jsGuardarLocal(CLAVE, json.encodeToString(ser, v))
    }
}

private object FichasWeb : NubeFichas {
    private const val ESPERA = 20_000L

    @Serializable
    private class FichaJs(val formato: Int = 0, val datos: String = "", val retratoHash: String = "", val borrado: Boolean = false, val hora: Long = 0)

    @Serializable
    private class RetratoJs(val hash: String = "", val imagen: String? = null)

    @Serializable
    private class EscrituraJs(val formato: Int, val datos: String, val retratoHash: String, val campana: String?, val retrato: RetratoJs?)

    private fun ficha(texto: String) = json.decodeFromString(FichaJs.serializer(), texto).let { FichaNube(it.formato, it.datos, it.retratoHash, it.borrado, it.hora) }

    private fun escritura(e: EscrituraFicha) = json.encodeToString(
        EscrituraJs.serializer(),
        EscrituraJs(FORMATO_FICHA, e.datos, e.retrato, e.campana, e.retratoNuevo?.let { RetratoJs(it.hash, it.bytes?.let(::aBase64)) })
    )

    override fun exigirSesion() = Nube.exigirSesion()

    override suspend fun leer(codigo: String): FichaNube? = withTimeout(ESPERA) { Nube.leer(codigo) }?.let(::ficha)

    override suspend fun crear(codigo: String, e: EscrituraFicha) = Nube.crear(codigo, escritura(e))

    override suspend fun modificar(codigo: String, f: (FichaNube?) -> EscrituraFicha?) =
        withTimeout(ESPERA) { Nube.modificar(codigo) { texto -> f(texto?.let(::ficha))?.let(::escritura) } }

    override suspend fun esperarEnvios() = withTimeout(ESPERA) { Nube.esperarEnvios() }

    override fun escuchar(codigo: String, alCambiar: (FichaNube) -> Unit): () -> Unit {
        val id = Nube.escuchar(codigo) { alCambiar(ficha(it)) }
        return { Nube.dejar(id) }
    }

    override suspend fun leerRetrato(codigo: String): RetratoNube? = withTimeout(ESPERA) { Nube.leerRetrato(codigo) }
        ?.let { json.decodeFromString(RetratoJs.serializer(), it) }?.let { r -> r.imagen?.let { RetratoNube(r.hash, deBase64(it)) } }
}
