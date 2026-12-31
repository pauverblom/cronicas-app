package io.github.pauverblom.cronicas.data.documento

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import io.github.pauverblom.cronicas.web.DocumentosDb
import io.github.pauverblom.cronicas.web.deBase64
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Un PDF elegido por el usuario: su nombre y con qué clave lo tiene JavaScript, que es quien lo lee. */
@Serializable
class ArchivoPdf(val nombre: String, val clave: Int)

/** Los documentos y sus PDF en la web, en IndexedDB. Los PDF los abre pdf.js y no pasan por Kotlin: pueden ser enormes. */
class AlmacenDocumentos : GuardadoDocumentos {
    override suspend fun leer(clave: String): String? = DocumentosDb.leer(clave)
    override suspend fun escribir(clave: String, texto: String) = DocumentosDb.guardar(clave, texto)
    override suspend fun borrar(clave: String) = DocumentosDb.borrar(clave)
    override suspend fun claves(): Set<String> = Json.decodeFromString<List<String>>(DocumentosDb.claves()).toSet()
    override suspend fun tamanoPdf(hash: String): Long? = DocumentosDb.tamanoPdf(hash)
    override suspend fun limpiarPdf(enUso: Set<String>) = DocumentosDb.limpiarPdf(Json.encodeToString(enUso.toList()))

    suspend fun nombre(pdf: ArchivoPdf): String = pdf.nombre

    @Serializable
    private class ImportadoJs(val hash: String, val medidas: List<List<Float>>)

    /** Guarda el PDF en el navegador. Null si no se puede abrir (no es un PDF, o tiene contraseña). */
    suspend fun importar(pdf: ArchivoPdf): PdfGuardado? =
        DocumentosDb.importarPdf(pdf.clave)?.let { Json.decodeFromString<ImportadoJs>(it) }?.let { PdfGuardado(it.hash, it.medidas.map { m -> m[0] to m[1] }) }

    private val pintando = Mutex()

    /** La página [numero] del PDF, de [ancho] píxeles; null si no está o no se puede pintar. */
    suspend fun pagina(hash: String, numero: Int, ancho: Int): ImageBitmap? = pintando.withLock {
        DocumentosDb.paginaPdf(hash, numero, ancho)?.let { org.jetbrains.skia.Image.makeFromEncoded(deBase64(it)).toComposeImageBitmap() }
    }
}
