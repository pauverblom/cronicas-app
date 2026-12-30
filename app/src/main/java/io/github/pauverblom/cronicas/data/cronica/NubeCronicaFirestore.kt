package io.github.pauverblom.cronicas.data.cronica

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await

/**
 * Cada historia es un documento de `relatos`; las campañas (nombre → color) y los lugares recolocados (nombre →
 * hexágono) van juntos en `cronica/mapa`. En la web hace lo mismo nube.js.
 */
class NubeCronicaFirestore(
    context: Context,
    private val uid: () -> String? = { FirebaseAuth.getInstance().currentUser?.uid }
) : NubeCronica {

    override val disponible: Boolean = FirebaseApp.getApps(context).isNotEmpty()

    private val firestore by lazy { FirebaseFirestore.getInstance() }
    private val relatos get() = firestore.collection("relatos")
    private val mapa get() = firestore.collection("cronica").document("mapa")

    /** Quién lo cambia y cuándo. */
    private fun firma() = mapOf(
        "editor" to checkNotNull(uid()) { "No se ha entrado con ninguna cuenta" },
        "actualizado" to FieldValue.serverTimestamp()
    )

    override fun diario(): Flow<FotoCronica> = callbackFlow {
        var historias: QuerySnapshot? = null
        var resto: DocumentSnapshot? = null
        fun contar() {
            val h = historias ?: return
            val m = resto ?: return
            val (borrados, vivos) = h.documents.partition { it.getBoolean("borrado") == true }
            trySend(FotoCronica(
                Diario.de(vivos.mapNotNull(::leer), textos(m, "campanas"), textos(m, "lugares")),
                borrados.map { it.id }.toSet(),
                confirmada = !h.metadata.isFromCache && !m.metadata.isFromCache
            ))
        }
        val escuchas = listOf(
            relatos.addSnapshotListener(MetadataChanges.INCLUDE) { s, error ->
                if (error != null) close(error) else { historias = s; contar() }
            },
            mapa.addSnapshotListener(MetadataChanges.INCLUDE) { s, error ->
                if (error != null) close(error) else { resto = s; contar() }
            }
        )
        awaitClose { escuchas.forEach { it.remove() } }
    }.conflate().distinctUntilChanged()

    private fun textos(d: DocumentSnapshot, campo: String): Map<String, String> =
        (d.get(campo) as? Map<*, *>).orEmpty().entries.associate { (k, v) -> k.toString() to v.toString() }

    private fun leer(d: DocumentSnapshot): Relato? {
        fun t(k: String) = d.getString(k).orEmpty()
        fun n(k: String) = d.getLong(k)?.toInt() ?: 0
        return Relato(
            d.id, t("campana"), t("titulo"), t("texto"), Hex.deClave(t("pos")) ?: return null,
            n("sesion"), n("orden"), n("anio"), t("autor"), t("fecha"), d.getString("uid")
        )
    }

    override suspend fun subir(d: Diario) {
        val firma = firma()
        val escrituras = d.relatos.map { r ->
            relatos.document(r.id) to mapOf(
                "campana" to r.campana, "titulo" to r.titulo, "texto" to r.texto, "pos" to r.hex.clave, "sesion" to r.sesion,
                "orden" to r.orden, "anio" to r.anio, "autor" to r.autor, "fecha" to r.fecha, "uid" to r.uid, "borrado" to false
            ) + firma
        }
        // Un mapa vacío borraría lo que hay
        val nombres = buildMap {
            if (d.campanas.isNotEmpty()) put("campanas", d.campanas.mapValues { colorHex(it.value) })
            if (d.correcciones.isNotEmpty()) put("lugares", d.correcciones.mapValues { it.value.clave })
        }
        if (nombres.isNotEmpty()) mapa.set(nombres + firma, SetOptions.merge()).await()
        // Un lote admite 500 escrituras
        for (parte in escrituras.chunked(400)) {
            firestore.batch().apply { parte.forEach { (ref, datos) -> set(ref, datos) } }.commit().await()
        }
    }

    override suspend fun borrar(id: String) {
        relatos.document(id).update(mapOf("borrado" to true) + firma()).await()
    }
}
