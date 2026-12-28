package io.github.pauverblom.cronicas.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

/** Las imágenes de las notas: un archivo por imagen en [dir], con el SHA-256 de su contenido como nombre. */
class AlmacenImagenes(private val dir: File) {

    private val _cambios = MutableStateFlow(0)

    /** Cambia cada vez que llega una imagen, para volver a buscar las que faltaban. */
    val cambios: StateFlow<Int> = _cambios.asStateFlow()

    suspend fun leer(hash: String): ByteArray? = withContext(Dispatchers.IO) { archivo(hash).takeIf { it.exists() }?.readBytes() }

    suspend fun existe(hash: String): Boolean = withContext(Dispatchers.IO) { archivo(hash).exists() }

    /** Guarda la imagen y devuelve su hash. */
    suspend fun guardar(bytes: ByteArray): String = withContext(Dispatchers.IO) {
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val f = archivo(hash)
        if (!f.exists()) {
            dir.mkdirs()
            // Primero con otro nombre: un corte a medias no deja una imagen rota con un hash bueno
            val temporal = File(dir, "$hash.tmp")
            temporal.writeBytes(bytes)
            temporal.renameTo(f)
        }
        _cambios.update { it + 1 }
        hash
    }

    /** Borra las imágenes que ya no están en ninguna nota. */
    suspend fun limpiar(enUso: Set<String>): Unit = withContext(Dispatchers.IO) {
        dir.listFiles().orEmpty().filter { it.name !in enUso }.forEach { it.delete() }
    }

    suspend fun exportar(e: PersonajeExportado): Map<String, String> = buildMap {
        for (i in e.notas.flatMap { it.listaImagenes }) leer(i.hash)?.let { put(i.hash, Base64.encodeToString(it, Base64.NO_WRAP)) }
    }

    suspend fun importar(e: PersonajeExportado) = e.imagenes.values.forEach { guardar(Base64.decode(it, Base64.DEFAULT)) }

    private fun archivo(hash: String) = File(dir, hash)
}

/**
 * Prepara una imagen elegida para enviarla. Si ya cabe, va tal cual (un PNG conserva su transparencia); si no, se
 * reduce: a PNG si tiene partes transparentes y a JPEG si no. Null si no es una imagen.
 */
suspend fun prepararImagen(bytes: ByteArray, ladoMaximo: Int = LADO_MAXIMO_IMAGEN, pesoMaximo: Int = PESO_MAXIMO_IMAGEN): ImagenLista? = withContext(Dispatchers.Default) {
    val medida = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, medida)
    val lado = maxOf(medida.outWidth, medida.outHeight)
    if (lado <= 0) return@withContext null
    val girada = medida.outMimeType == "image/jpeg" && orientacion(bytes) != 0
    val universal = medida.outMimeType in setOf("image/png", "image/jpeg", "image/webp", "image/gif")
    if (universal && !girada && lado <= ladoMaximo && bytes.size <= pesoMaximo) {
        return@withContext ImagenLista(bytes, medida.outWidth, medida.outHeight)
    }
    var muestra = 1
    while (lado / (muestra * 2) >= ladoMaximo) muestra *= 2
    val leida = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = muestra })
        ?: return@withContext null
    val giro = android.graphics.Matrix().apply { postRotate(if (girada) orientacion(bytes).toFloat() else 0f) }
    val original = Bitmap.createBitmap(leida, 0, 0, leida.width, leida.height, giro, true)
    val transparente = original.tieneTransparencia()
    var escala = minOf(1f, ladoMaximo / maxOf(original.width, original.height).toFloat())
    repeat(12) {
        val ancho = (original.width * escala).toInt().coerceAtLeast(1)
        val alto = (original.height * escala).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createScaledBitmap(original, ancho, alto, true)
        val formatos = if (transparente) listOf(Bitmap.CompressFormat.PNG to 100)
        else listOf(Bitmap.CompressFormat.JPEG to 90, Bitmap.CompressFormat.JPEG to 78)
        for ((formato, calidad) in formatos) {
            val s = ByteArrayOutputStream()
            bmp.compress(formato, calidad, s)
            if (s.size() <= pesoMaximo) return@withContext ImagenLista(s.toByteArray(), ancho, alto)
        }
        escala *= 0.8f
    }
    null
}

/** Si algún píxel se ve a través (muchos PNG tienen canal alfa pero son opacos). */
private fun Bitmap.tieneTransparencia(): Boolean {
    if (!hasAlpha()) return false
    val fila = IntArray(width)
    for (y in 0 until height) {
        getPixels(fila, 0, width, 0, y, width, 1)
        if (fila.any { it ushr 24 < 250 }) return true
    }
    return false
}

/** Grados que hay que girar una foto según su EXIF. */
private fun orientacion(bytes: ByteArray): Int = runCatching {
    when (android.media.ExifInterface(bytes.inputStream()).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90
        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270
        else -> 0
    }
}.getOrDefault(0)
