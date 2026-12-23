package io.github.pauverblom.cronicas.data.mesa

import android.content.Context
import android.util.Base64
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import io.github.pauverblom.cronicas.data.ImagenLista
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

class NubeMesasFirestore(context: Context) : NubeMesas {

    override val disponible: Boolean = FirebaseApp.getApps(context).isNotEmpty()

    private val firestore by lazy { FirebaseFirestore.getInstance() }
    private val auth by lazy { FirebaseAuth.getInstance() }

    private fun mesa(codigo: String) = firestore.collection("mesas").document(codigo)
    private fun imagenes(codigo: String) = mesa(codigo).collection("imagenes")

    override suspend fun sesion() {
        if (auth.currentUser == null) withTimeout(20_000) { auth.signInAnonymously().await() }
    }

    override suspend fun crear(codigo: String, nombre: String) {
        val datos = mapOf("nombre" to nombre, "master" to auth.currentUser!!.uid, "creado" to FieldValue.serverTimestamp())
        withTimeout(20_000) { mesa(codigo).set(datos).await() }
    }

    override suspend fun nombre(codigo: String): String? =
        withTimeout(20_000) { mesa(codigo).get(Source.SERVER).await() }.takeIf { it.exists() }?.let { it.getString("nombre").orEmpty() }

    override suspend fun enviar(codigo: String, titulo: String, imagen: ImagenLista) {
        val datos = mapOf(
            "titulo" to titulo,
            "imagen" to Base64.encodeToString(imagen.bytes, Base64.NO_WRAP),
            "ancho" to imagen.ancho,
            "alto" to imagen.alto,
            "creado" to FieldValue.serverTimestamp()
        )
        withTimeout(60_000) { imagenes(codigo).document().set(datos).await() }
    }

    override suspend fun borrar(codigo: String, id: String) {
        withTimeout(20_000) { imagenes(codigo).document(id).delete().await() }
    }

    override fun imagenes(codigo: String, desde: Long): Flow<List<ImagenMesa>> = callbackFlow {
        val escucha = imagenes(codigo)
            .whereGreaterThan("creado", Timestamp(desde / 1_000_000, (desde % 1_000_000).toInt() * 1000))
            .orderBy("creado")
            .addSnapshotListener { snap, error ->
                if (error != null) close(error)
                else if (snap != null) trySend(snap.documents.mapNotNull(::leer))
            }
        awaitClose { escucha.remove() }
    }.conflate()

    private fun leer(d: DocumentSnapshot): ImagenMesa? = runCatching {
        ImagenMesa(
            d.id,
            d.getString("titulo").orEmpty(),
            Base64.decode(d.getString("imagen")!!, Base64.DEFAULT),
            d.getLong("ancho")!!.toInt(),
            d.getLong("alto")!!.toInt(),
            // Null mientras el servidor no la confirma
            d.getTimestamp("creado")?.let { it.seconds * 1_000_000 + it.nanoseconds / 1000 } ?: 0
        )
    }.getOrNull()
}

class GuardadoMesas(context: Context) : GuardadoMesasPropias {
    private val prefs = context.getSharedPreferences("mesas", Context.MODE_PRIVATE)
    private val serializador = ListSerializer(MesaPropia.serializer())

    override fun leer(): List<MesaPropia> =
        prefs.getString("propias", null)?.let { runCatching { Json.decodeFromString(serializador, it) }.getOrNull() }.orEmpty()

    override fun escribir(mesas: List<MesaPropia>) = prefs.edit().putString("propias", Json.encodeToString(serializador, mesas)).apply()
}
