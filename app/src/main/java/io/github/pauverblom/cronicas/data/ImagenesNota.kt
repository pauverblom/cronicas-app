package io.github.pauverblom.cronicas.data

import kotlin.random.Random

/**
 * Una imagen de una nota. El archivo se guarda aparte (AlmacenImagenes), con el SHA-256 de su contenido como nombre:
 * es el mismo en todos los dispositivos. El tamaño se guarda aquí para dejarle sitio antes de cargarla.
 */
data class ImagenNota(val hash: String, val ancho: Int, val alto: Int) {
    companion object {
        /** Como se guarda en [Nota.imagenes]: «hash:ancho:alto», separadas por «;». */
        fun escribir(lista: List<ImagenNota>): String = lista.joinToString(";") { "${it.hash}:${it.ancho}:${it.alto}" }

        fun leer(texto: String): List<ImagenNota> = texto.split(';').mapNotNull { parte ->
            val campos = parte.split(':')
            // El hash hace de nombre de archivo: solo se acepta si de verdad lo es
            val hash = campos[0].takeIf { h -> h.length == 64 && h.all { it in '0'..'9' || it in 'a'..'f' } } ?: return@mapNotNull null
            val ancho = campos.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            val alto = campos.getOrNull(2)?.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            ImagenNota(hash, ancho, alto)
        }
    }
}

val Nota.listaImagenes: List<ImagenNota> get() = ImagenNota.leer(imagenes)

/** Si la nota se abre en el lienzo (tiene algo escrito a mano o una imagen) y no en el formulario de texto. */
val Nota.esLienzo: Boolean get() = trazos.isNotEmpty() || imagenes.isNotEmpty()

/** Identificador nuevo para una nota, el mismo en todos los dispositivos. */
fun nuevoUidNota(): String = Random.nextLong().toULong().toString(16).padStart(16, '0')

/** Una imagen ya reducida y lista para enviar. */
class ImagenLista(val bytes: ByteArray, val ancho: Int, val alto: Int)

/** Lado mayor y peso con los que viaja una imagen: en base64 tiene que caber en un documento de Firestore (1 MiB). */
const val LADO_MAXIMO_IMAGEN = 2048
const val PESO_MAXIMO_IMAGEN = 690_000

/**
 * Letras de trazos que caben en todas las notas de un personaje. La ficha entera viaja en un documento de menos de
 * 900 000: así siempre queda sitio para el resto.
 */
const val TINTA_MAXIMA = 700_000
