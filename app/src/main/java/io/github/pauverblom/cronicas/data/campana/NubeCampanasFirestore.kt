package io.github.pauverblom.cronicas.data.campana

import android.content.Context
import android.util.Base64
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import io.github.pauverblom.cronicas.data.ImagenLista
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

class NubeCampanasFirestore(context: Context) : NubeCampanas {

    override val disponible: Boolean = FirebaseApp.getApps(context).isNotEmpty()

    private val firestore by lazy { FirebaseFirestore.getInstance() }
    private val auth by lazy { FirebaseAuth.getInstance() }

    private fun doc(codigo: String) = firestore.collection("campanas").document(codigo)
    private fun imagenes(codigo: String) = doc(codigo).collection("imagenes")
    private fun inscritos(codigo: String) = doc(codigo).collection("personajes")

    private fun uid(): String = checkNotNull(auth.currentUser?.uid) { "No se ha entrado con ninguna cuenta" }

    override suspend fun sesion() {
        uid()
    }

    private fun visibles(c: Campana) = mapOf("nombre" to c.nombre, "icono" to c.icono, "color" to c.color, "imagen" to c.imagen)

    override suspend fun crear(c: Campana) {
        val datos = visibles(c) + mapOf(CAMPO_MASTER to uid(), "creado" to FieldValue.serverTimestamp())
        withTimeout(20_000) { doc(c.codigo).set(datos).await() }
    }

    override suspend fun actualizar(c: Campana) {
        withTimeout(20_000) { doc(c.codigo).update(visibles(c)).await() }
    }

    override suspend fun ambientar(codigo: String, ambiente: String?) {
        withTimeout(20_000) { doc(codigo).update(CAMPO_AMBIENTE, ambiente).await() }
    }

    override suspend fun borrar(codigo: String) = withTimeout(120_000) {
        // La campaña, al final: mientras existe, las reglas saben quién la dirige
        for (coleccion in listOf(imagenes(codigo), inscritos(codigo))) {
            coleccion.get(Source.SERVER).await().documents.forEach { it.reference.delete().await() }
        }
        doc(codigo).delete().await()
        Unit
    }

    private fun leerCampana(d: DocumentSnapshot) = Campana(
        d.id, d.getString("nombre").orEmpty(), d.getString("icono").orEmpty(), d.getLong("color")?.toInt(), d.getString("imagen"),
        dirigida = d.getString(CAMPO_MASTER) == auth.currentUser?.uid,
        ambiente = d.getString(CAMPO_AMBIENTE)
    )

    override suspend fun leer(codigo: String): Campana? =
        withTimeout(20_000) { doc(codigo).get(Source.SERVER).await() }.takeIf { it.exists() }?.let(::leerCampana)

    override fun campana(codigo: String): Flow<Campana?> = callbackFlow {
        // Con los cambios de metadatos: así avisa cuando el servidor confirma que no existe
        val escucha = doc(codigo).addSnapshotListener(MetadataChanges.INCLUDE) { s, error ->
            when {
                error != null -> close(error)
                s == null -> Unit
                s.exists() -> trySend(leerCampana(s))
                !s.metadata.isFromCache -> trySend(null)
            }
        }
        awaitClose { escucha.remove() }
    }.conflate().distinctUntilChanged()

    override fun dirigidas(): Flow<List<Campana>> = callbackFlow {
        val escucha = firestore.collection("campanas").whereEqualTo(CAMPO_MASTER, uid())
            .addSnapshotListener(MetadataChanges.INCLUDE) { s, error ->
                if (error != null) close(error)
                else if (s != null && !s.metadata.isFromCache) trySend(s.documents.map(::leerCampana))
            }
        awaitClose { escucha.remove() }
    }.conflate().distinctUntilChanged()

    override suspend fun inscribir(codigo: String, personaje: String, nombre: String, jugador: String) {
        val datos = mapOf(
            "nombre" to nombre.take(200), "jugador" to jugador.take(200), CAMPO_DUENO to uid(),
            "actualizado" to FieldValue.serverTimestamp()
        )
        withTimeout(20_000) { inscritos(codigo).document(personaje).set(datos).await() }
    }

    override suspend fun darDeBaja(codigo: String, personaje: String) {
        withTimeout(20_000) { inscritos(codigo).document(personaje).delete().await() }
    }

    override fun personajes(codigo: String): Flow<Set<String>> = callbackFlow {
        val escucha = inscritos(codigo).addSnapshotListener(MetadataChanges.INCLUDE) { s, error ->
            if (error != null) close(error)
            else if (s != null && !s.metadata.isFromCache) {
                trySend(s.documents.filter { it.getString(CAMPO_DUENO) != auth.currentUser?.uid }.map { it.id }.toSet())
            }
        }
        awaitClose { escucha.remove() }
    }.conflate().distinctUntilChanged()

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

    override suspend fun borrarImagen(codigo: String, id: String) {
        withTimeout(20_000) { imagenes(codigo).document(id).delete().await() }
    }

    override fun imagenes(codigo: String, desde: Long): Flow<List<ImagenCampana>> = callbackFlow {
        val escucha = imagenes(codigo)
            .whereGreaterThan("creado", Timestamp(desde / 1_000_000, (desde % 1_000_000).toInt() * 1000))
            .orderBy("creado")
            .addSnapshotListener { snap, error ->
                if (error != null) close(error)
                else if (snap != null) trySend(snap.documents.mapNotNull(::leerImagen))
            }
        awaitClose { escucha.remove() }
    }.conflate()

    private fun leerImagen(d: DocumentSnapshot): ImagenCampana? = runCatching {
        ImagenCampana(
            d.id,
            d.getString("titulo").orEmpty(),
            Base64.decode(d.getString("imagen")!!, Base64.DEFAULT),
            d.getLong("ancho")!!.toInt(),
            d.getLong("alto")!!.toInt(),
            // Null mientras el servidor no la confirma
            d.getTimestamp("creado")?.let { it.seconds * 1_000_000 + it.nanoseconds / 1000 } ?: 0
        )
    }.getOrNull()

    private companion object {
        const val CAMPO_MASTER = "master"
        const val CAMPO_DUENO = "dueno"
        const val CAMPO_AMBIENTE = "ambiente"
    }
}

class CampanasGuardadas(context: Context) : GuardadoCampanas {
    private val prefs = context.getSharedPreferences("campanas_nube", Context.MODE_PRIVATE)
    private val prefsMesas = context.getSharedPreferences("mesas", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    override fun leer(): EstadoCampanas? =
        prefs.getString("estado", null)?.let { runCatching { json.decodeFromString(EstadoCampanas.serializer(), it) }.getOrNull() }

    override fun escribir(e: EstadoCampanas) = prefs.edit().putString("estado", json.encodeToString(EstadoCampanas.serializer(), e)).apply()

    override fun mesasAntiguas(): List<MesaPropia> =
        prefsMesas.getString("propias", null)
            ?.let { runCatching { json.decodeFromString(ListSerializer(MesaPropia.serializer()), it) }.getOrNull() }.orEmpty()
}
