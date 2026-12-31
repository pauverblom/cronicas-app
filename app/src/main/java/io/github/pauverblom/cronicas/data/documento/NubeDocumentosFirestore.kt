package io.github.pauverblom.cronicas.data.documento

import android.content.Context
import android.util.Base64
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.security.MessageDigest

/** `cuentas/{uid}`: `documentos/{clave}`, `pdf/{hash}` con sus `partes/{n}`, e `imagenes/{hash}`. */
class NubeDocumentosFirestore(context: Context, private val almacen: AlmacenDocumentos) : NubeDocumentos {
    override val disponible: Boolean = FirebaseApp.getApps(context).isNotEmpty()

    private val firestore by lazy { FirebaseFirestore.getInstance() }
    private val auth by lazy { FirebaseAuth.getInstance() }

    private fun mio() = firestore.collection("cuentas").document(checkNotNull(auth.currentUser?.uid) { "No se ha entrado con ninguna cuenta" })
    private fun textos() = mio().collection("documentos")
    private fun pdf(hash: String) = mio().collection("pdf").document(hash)
    private fun parte(hash: String, n: Int) = pdf(hash).collection("partes").document("$n")

    override suspend fun escribir(clave: String, texto: String) {
        withTimeout(60_000) { textos().document(clave).set(mapOf("texto" to texto, "actualizado" to FieldValue.serverTimestamp())).await() }
    }

    override suspend fun borrar(clave: String) {
        withTimeout(30_000) { textos().document(clave).delete().await() }
    }

    override fun cambios(desde: Long): Flow<List<CambioNube>> = callbackFlow {
        val escucha = textos().whereGreaterThan("actualizado", Timestamp(desde / 1_000_000, (desde % 1_000_000).toInt() * 1000)).orderBy("actualizado")
            .addSnapshotListener { s, error ->
                if (error != null) close(error)
                else if (s != null) trySend(s.documentChanges.filter { it.type != com.google.firebase.firestore.DocumentChange.Type.REMOVED }.map { it.document }
                    .filter { !it.metadata.hasPendingWrites() }.mapNotNull { d ->
                        d.getTimestamp("actualizado")?.let { CambioNube(d.id, d.getString("texto").orEmpty(), it.seconds * 1_000_000 + it.nanoseconds / 1000) }
                    })
            }
        awaitClose { escucha.remove() }
    }

    override suspend fun pdfs(): Map<String, Long> = withTimeout(30_000) {
        mio().collection("pdf").get(Source.SERVER).await().documents.associate { it.id to (it.getLong("tamano") ?: 0) }
    }

    override suspend fun subirPdf(hash: String, avance: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val f = almacen.archivoPdf(hash)
        val partes = ((f.length() + PARTE - 1) / PARTE).toInt()
        f.inputStream().buffered().use { entrada ->
            for (n in 0 until partes) {
                val trozo = ByteArray(minOf(PARTE.toLong(), f.length() - n.toLong() * PARTE).toInt())
                java.io.DataInputStream(entrada).readFully(trozo)
                withTimeout(120_000) { parte(hash, n).set(mapOf("datos" to Blob.fromBytes(trozo))).await() }
                avance((n + 1f) / partes)
            }
        }
        // Al final: mientras no está, para los demás el PDF no ha llegado
        withTimeout(30_000) { pdf(hash).set(mapOf("tamano" to f.length(), "partes" to partes, "creado" to FieldValue.serverTimestamp())).await() }
        Unit
    }

    override suspend fun bajarPdf(hash: String, avance: (Float) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val cabecera = withTimeout(30_000) { pdf(hash).get(Source.SERVER).await() }
        val partes = cabecera.getLong("partes")?.toInt() ?: return@withContext false
        val destino = almacen.archivoPdf(hash)
        val temporal = File(destino.parentFile!!.parentFile, "$hash.tmp")
        try {
            val resumen = MessageDigest.getInstance("SHA-256")
            temporal.outputStream().use { salida ->
                for (n in 0 until partes) {
                    val trozo = withTimeout(120_000) { parte(hash, n).get(Source.SERVER).await() }.getBlob("datos")!!.toBytes()
                    resumen.update(trozo)
                    salida.write(trozo)
                    avance((n + 1f) / partes)
                }
            }
            check(resumen.digest().joinToString("") { "%02x".format(it) } == hash) { "El PDF no ha llegado entero" }
            check(temporal.renameTo(destino))
            true
        } finally {
            temporal.delete()
        }
    }

    override suspend fun borrarPdf(hash: String) {
        val partes = withTimeout(30_000) { pdf(hash).get(Source.SERVER).await() }.getLong("partes")?.toInt() ?: return
        // La cabecera, al final: si se corta, se sabe cuántas partes hay que borrar
        for (n in 0 until partes) withTimeout(30_000) { parte(hash, n).delete().await() }
        withTimeout(30_000) { pdf(hash).delete().await() }
    }

    private fun imagen(hash: String) = mio().collection("imagenes").document(hash)

    override suspend fun subirImagen(hash: String, bytes: ByteArray) {
        withTimeout(60_000) { imagen(hash).set(mapOf("imagen" to Base64.encodeToString(bytes, Base64.NO_WRAP))).await() }
    }

    override suspend fun bajarImagen(hash: String): ByteArray? =
        withTimeout(60_000) { imagen(hash).get().await() }.getString("imagen")?.let { Base64.decode(it, Base64.DEFAULT) }

    private companion object {
        /** Lo que cabe de un PDF en cada documento, con margen. La web usa lo mismo (nube.js). */
        const val PARTE = 900_000
    }
}
