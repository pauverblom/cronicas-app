package io.github.pauverblom.cronicas.data

import io.github.pauverblom.cronicas.web.ImagenesDb
import io.github.pauverblom.cronicas.web.aBase64
import io.github.pauverblom.cronicas.web.deBase64
import io.github.pauverblom.cronicas.web.prepararImagenJs
import io.github.pauverblom.cronicas.web.sha256Hex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Las imágenes de las notas en la web: en IndexedDB, por el SHA-256 de su contenido. */
class AlmacenImagenes {
    private val _cambios = MutableStateFlow(0)

    /** Cambia cada vez que llega una imagen, para volver a buscar las que faltaban. */
    val cambios: StateFlow<Int> = _cambios.asStateFlow()

    suspend fun leer(hash: String): ByteArray? = ImagenesDb.leer(hash)?.let(::deBase64)

    /** Guarda la imagen y devuelve su hash. */
    suspend fun guardar(bytes: ByteArray): String {
        val hash = sha256Hex(bytes)
        ImagenesDb.guardar(hash, aBase64(bytes))
        _cambios.update { it + 1 }
        return hash
    }

    /** Borra las imágenes que ya no están en ninguna nota. */
    suspend fun limpiar(enUso: Set<String>) =
        Json.decodeFromString<List<String>>(ImagenesDb.claves()).filter { it !in enUso }.forEach { ImagenesDb.borrar(it) }

    suspend fun exportar(e: PersonajeExportado): Map<String, String> {
        val salida = mutableMapOf<String, String>()
        for (i in e.notas.flatMap { it.listaImagenes }) ImagenesDb.leer(i.hash)?.let { salida[i.hash] = it }
        return salida
    }

    suspend fun importar(e: PersonajeExportado) = e.imagenes.values.forEach { guardar(deBase64(it)) }
}

@Serializable
private class ImagenJs(val base64: String, val ancho: Int, val alto: Int)

/** Prepara una imagen elegida para enviarla (ver ayudas.js). Null si no es una imagen. */
suspend fun prepararImagen(bytes: ByteArray, ladoMaximo: Int = LADO_MAXIMO_IMAGEN, pesoMaximo: Int = PESO_MAXIMO_IMAGEN): ImagenLista? =
    prepararImagenJs(aBase64(bytes), tipoDe(bytes), ladoMaximo, pesoMaximo)
        ?.let { Json.decodeFromString<ImagenJs>(it) }
        ?.let { ImagenLista(deBase64(it.base64), it.ancho, it.alto) }

/** El tipo de imagen por sus primeros bytes, o vacío si no es de los que muestran todos los dispositivos. */
private fun tipoDe(b: ByteArray): String {
    fun empieza(desde: Int, vararg v: Int) = b.size >= desde + v.size && v.indices.all { b[desde + it].toInt() and 0xFF == v[it] }
    return when {
        empieza(0, 0x89, 0x50, 0x4E, 0x47) -> "image/png"
        empieza(0, 0xFF, 0xD8, 0xFF) -> "image/jpeg"
        empieza(0, 0x47, 0x49, 0x46) -> "image/gif"
        empieza(0, 0x52, 0x49, 0x46, 0x46) && empieza(8, 0x57, 0x45, 0x42, 0x50) -> "image/webp"
        else -> ""
    }
}
