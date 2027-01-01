package io.github.pauverblom.cronicas.data.documento

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest

/** Un PDF elegido por el usuario, sin leer todavía. */
typealias ArchivoPdf = Uri

/** Los documentos y sus PDF, en archivos dentro de [dir]. La versión web tiene una clase con las mismas funciones. */
class AlmacenDocumentos(private val contexto: Context, private val dir: File) : GuardadoDocumentos {
    private val textos = File(dir, "textos")
    private val pdfs = File(dir, "pdf")

    override suspend fun leer(clave: String): String? = withContext(Dispatchers.IO) { File(textos, clave).takeIf { it.exists() }?.readText() }

    override suspend fun escribir(clave: String, texto: String) = withContext(Dispatchers.IO) {
        textos.mkdirs()
        // Primero con otro nombre: un corte a medias no estropea lo que había
        val temporal = File(dir, "$clave.tmp")
        temporal.writeText(texto)
        check(temporal.renameTo(File(textos, clave))) { "No se pudo guardar $clave" }
    }

    override suspend fun borrar(clave: String): Unit = withContext(Dispatchers.IO) { File(textos, clave).delete() }

    override suspend fun claves(): Set<String> = withContext(Dispatchers.IO) { textos.list().orEmpty().toSet() }

    /** El archivo de un PDF, esté o no. */
    internal fun archivoPdf(hash: String): File = File(pdfs.apply { mkdirs() }, hash)

    override suspend fun tamanoPdf(hash: String): Long? = withContext(Dispatchers.IO) { File(pdfs, hash).takeIf { it.exists() }?.length() }

    override suspend fun limpiarPdf(enUso: Set<String>) = pintando.withLock {
        if (abierto?.first !in enUso) cerrar()
        withContext(Dispatchers.IO) { pdfs.listFiles().orEmpty().filter { it.name !in enUso }.forEach { it.delete() } }
    }

    suspend fun nombre(pdf: ArchivoPdf): String = withContext(Dispatchers.IO) {
        contexto.contentResolver.query(pdf, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }.orEmpty()
    }

    /** Copia el PDF a la app. Null si no se puede abrir (no es un PDF, o tiene contraseña). */
    suspend fun importar(pdf: ArchivoPdf): PdfGuardado? = withContext(Dispatchers.IO) {
        pdfs.mkdirs()
        val temporal = File.createTempFile("nuevo", ".tmp", dir)
        try {
            val resumen = MessageDigest.getInstance("SHA-256")
            contexto.contentResolver.openInputStream(pdf)!!.use { entrada ->
                temporal.outputStream().use { DigestInputStream(entrada, resumen).copyTo(it) }
            }
            val medidas = abrir(temporal).use { r -> List(r.pageCount) { i -> r.openPage(i).use { it.width.toFloat() to it.height.toFloat() } } }
            val hash = resumen.digest().joinToString("") { "%02x".format(it) }
            check(medidas.isNotEmpty() && temporal.renameTo(File(pdfs, hash)))
            PdfGuardado(hash, medidas)
        } catch (e: Exception) {
            println("PDF: $e")
            null
        } finally {
            temporal.delete()
        }
    }

    /** PdfRenderer solo deja tener abierta una página cada vez, y no admite varios hilos. */
    private val pintando = Mutex()

    /** El último que se ha pintado sigue abierto: abrir uno grande cuesta más que pintar una página. */
    private var abierto: Pair<String, PdfRenderer>? = null
    private var pintadas = 0

    private fun cerrar() {
        runCatching { abierto?.second?.close() }
        abierto = null
    }

    private fun tener(hash: String): PdfRenderer {
        // Guarda cosas de cada página por la que pasa: de vez en cuando se empieza de cero
        if (abierto?.first != hash || ++pintadas > 40) {
            cerrar()
            pintadas = 0
            abierto = hash to abrir(File(pdfs, hash))
        }
        return abierto!!.second
    }

    private fun abrir(f: File) = PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY))

    /** La página [numero] del PDF, de [ancho] píxeles; null si no está o no se puede pintar. */
    suspend fun pagina(hash: String, numero: Int, ancho: Int): ImageBitmap? = pintando.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                tener(hash).openPage(numero).use { p ->
                    val b = Bitmap.createBitmap(ancho, (ancho.toLong() * p.height / p.width).toInt().coerceIn(1, ancho * 4), Bitmap.Config.ARGB_8888)
                    // Muchos PDF no pintan el papel
                    b.eraseColor(Color.WHITE)
                    p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    b.asImageBitmap()
                }
            }.onFailure { println("Página de PDF: $it"); cerrar() }.getOrNull()
        }
    }
}
