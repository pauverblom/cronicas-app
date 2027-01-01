package io.github.pauverblom.cronicas.data.cuenta

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import io.github.pauverblom.cronicas.data.Backup
import io.github.pauverblom.cronicas.data.PersonajeExportado
import io.github.pauverblom.cronicas.data.campana.NubeCampanasFirestore
import io.github.pauverblom.cronicas.data.sync.Sincronizador
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

class NubeCuentaFirebase(context: Context) : NubeCuenta {

    override val disponible: Boolean = FirebaseApp.getApps(context).isNotEmpty()

    private val firestore by lazy { FirebaseFirestore.getInstance() }
    private val auth by lazy { FirebaseAuth.getInstance() }

    private val _sesion = MutableStateFlow<Sesion>(Sesion.Fuera)
    override val sesion: StateFlow<Sesion> = _sesion.asStateFlow()

    init {
        if (disponible) {
            _sesion.value = sesionDe(auth.currentUser)
            auth.addAuthStateListener { _sesion.value = sesionDe(it.currentUser) }
        }
    }

    /** Los usuarios anónimos son de antes de las cuentas. */
    private fun sesionDe(u: FirebaseUser?): Sesion {
        if (u == null || u.isAnonymous) return Sesion.Fuera
        // En un usuario que era anónimo, el nombre solo está en los datos de Google
        val nombre = (listOf(u.displayName) + u.providerData.map { it.displayName }).firstOrNull { !it.isNullOrBlank() }
        val correo = (listOf(u.email) + u.providerData.map { it.email }).firstOrNull { !it.isNullOrBlank() }
        return Sesion.Dentro(Usuario(u.uid, nombre.orEmpty(), correo.orEmpty()))
    }

    /** Entra con el [idToken] que da Google (ui/cuenta/EntrarGoogle.kt). */
    suspend fun entrar(idToken: String) = withTimeout(30_000) {
        val credencial = GoogleAuthProvider.getCredential(idToken, null)
        val anonimo = auth.currentUser?.takeIf { it.isAnonymous }
        if (anonimo == null) {
            auth.signInWithCredential(credencial).await()
        } else {
            try {
                // El usuario anónimo de este dispositivo pasa a ser el de Google, y sigue dirigiendo sus campañas
                anonimo.linkWithCredential(credencial).await()
            } catch (e: FirebaseAuthUserCollisionException) {
                // Con esa cuenta ya se ha entrado en otro dispositivo
                auth.signInWithCredential(e.updatedCredential ?: credencial).await()
            }
        }
        // Cuando el anónimo pasa a ser el de Google, Firebase no avisa
        _sesion.value = sesionDe(auth.currentUser)
    }

    override suspend fun salir() = auth.signOut()

    /** Aquí no hace falta: a lo que guarda Firestore solo llega la app, y ya no lo pide. */
    override suspend fun olvidar() = Unit

    private fun uid(): String = checkNotNull(auth.currentUser?.uid) { "No se ha entrado con ninguna cuenta" }
    private fun doc(codigo: String) = firestore.collection(Sincronizador.COLECCION).document(codigo)

    override fun personajes(): Flow<Map<String, Boolean>> = callbackFlow {
        val escucha = firestore.collection(Sincronizador.COLECCION).whereEqualTo(Sincronizador.CAMPO_DUENO, uid())
            .addSnapshotListener(MetadataChanges.INCLUDE) { s, error ->
                if (error != null) close(error)
                else if (s != null && !s.metadata.isFromCache) {
                    trySend(s.documents.associate { it.id to (it.getBoolean(Sincronizador.CAMPO_BORRADO) == true) })
                }
            }
        awaitClose { escucha.remove() }
    }.conflate().distinctUntilChanged()

    override suspend fun reclamar(codigo: String): Reclamo = withTimeout(20_000) {
        val s = doc(codigo).get(Source.SERVER).await()
        val dueno = s.getString(Sincronizador.CAMPO_DUENO)
        when {
            !s.exists() -> Reclamo.NO_EXISTE
            dueno == uid() -> Reclamo.HECHO
            dueno != null -> Reclamo.DE_OTRA
            else -> {
                val ficha = s.getString(Sincronizador.CAMPO_DATOS).orEmpty()
                val campana = runCatching { Backup.json.decodeFromString(PersonajeExportado.serializer(), ficha).personaje.mesa }.getOrNull()
                doc(codigo).update(mapOf(Sincronizador.CAMPO_DUENO to uid(), Sincronizador.CAMPO_CAMPANA to campana)).await()
                Reclamo.HECHO
            }
        }
    }

    override fun borrar(codigo: String, imagenes: List<String>) {
        val ref = doc(codigo)
        val borrado = mapOf(
            Sincronizador.CAMPO_BORRADO to true,
            Sincronizador.CAMPO_DATOS to "",
            Sincronizador.CAMPO_RETRATO to "",
            Sincronizador.CAMPO_ACTUALIZADO to FieldValue.serverTimestamp()
        )
        firestore.batch()
            .update(ref, borrado)
            .delete(ref.collection(Sincronizador.COLECCION_RETRATO).document(Sincronizador.DOC_RETRATO))
            .commit().addOnFailureListener { Log.w("Cuenta", "No se pudo borrar $codigo", it) }
        for (hash in imagenes) ref.collection(Sincronizador.COLECCION_IMAGENES).document(hash).delete()
        // Con la ficha borrada ya no los lee nadie más; aquí se quitan del todo
        ref.collection(NubeCampanasFirestore.COLECCION_SUSURROS).get()
            .addOnSuccessListener { s -> s.documents.forEach { it.reference.delete() } }
            .addOnFailureListener { Log.w("Cuenta", "No se pudieron borrar los susurros", it) }
    }

    override suspend fun esperarEnvios() {
        withTimeout(30_000) { firestore.waitForPendingWrites().await() }
    }
}
