package io.github.pauverblom.cronicas.data.sync

import android.content.Context
import android.util.Base64
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.Copias
import io.github.pauverblom.cronicas.data.FORMATO_FICHA
import io.github.pauverblom.cronicas.data.FichasLocales
import io.github.pauverblom.cronicas.data.GuardadoTextos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Sincroniza fichas entre dispositivos con Firestore ([SincronizadorFichas]). Cada personaje es un documento
 * `personajes/{codigo}` con su ficha (PersonajeExportado sin retrato) en «datos», la cuenta a la que pertenece y su campaña;
 * el retrato va en `personajes/{codigo}/retrato/actual` y solo se sube cuando cambia.
 *
 * Sin `google-services.json` en la compilación, Firebase no se inicia y [disponible] es false: la app funciona igual, sin cuentas.
 */
class Sincronizador private constructor(
    val disponible: Boolean, context: Context, locales: FichasLocales, guardado: GuardadoTextos, copias: Copias, imagenes: AlmacenImagenes, scope: CoroutineScope
) : SincronizadorFichas(
    locales, FichasFirestore, VinculosGuardados(context), guardado, copias, adjuntos(context, imagenes, scope), scope,
    ::sha256, SecureRandom().let { r -> { n -> r.nextInt(n) } }, System::currentTimeMillis
) {
    constructor(context: Context, locales: FichasLocales, guardado: GuardadoTextos, copias: Copias, imagenes: AlmacenImagenes) : this(
        FirebaseApp.getApps(context).isNotEmpty(), context, locales, guardado, copias, imagenes, CoroutineScope(SupervisorJob() + Dispatchers.IO)
    )

    /** Se llama una vez, al iniciar la app. No sincroniza nada hasta que se llama a [seguir]. */
    fun iniciar() {
        if (disponible) empezar()
    }

    companion object {
        const val COLECCION = "personajes"
        const val COLECCION_RETRATO = "retrato"
        const val COLECCION_IMAGENES = "imagenes"
        const val DOC_RETRATO = "actual"
        internal const val CAMPO_FORMATO = "formato"
        const val CAMPO_DATOS = "datos"
        const val CAMPO_RETRATO = "retratoHash"
        const val CAMPO_ACTUALIZADO = "actualizado"
        const val CAMPO_DUENO = "dueno"
        const val CAMPO_CAMPANA = "campana"
        const val CAMPO_BORRADO = "borrado"
        internal const val CAMPO_HASH = "hash"
        internal const val CAMPO_IMAGEN = "imagen"
        private const val CLAVE_SUBIDAS = "subidas"

        private fun adjuntos(context: Context, imagenes: AlmacenImagenes, scope: CoroutineScope): SincronizadorImagenes {
            // Aparte de «sincronizacion», donde cada entrada es un personaje
            val prefs = context.getSharedPreferences("sincronizacion_imagenes", Context.MODE_PRIVATE)
            return SincronizadorImagenes(
                imagenes,
                object : NubeImagenes {
                    private fun doc(codigo: String, hash: String) = FichasFirestore.doc(codigo).collection(COLECCION_IMAGENES).document(hash)

                    override suspend fun subir(codigo: String, hash: String, bytes: ByteArray) {
                        doc(codigo, hash).set(mapOf(CAMPO_IMAGEN to Base64.encodeToString(bytes, Base64.NO_WRAP))).await()
                    }

                    override suspend fun bajar(codigo: String, hash: String): ByteArray? = withTimeout(60_000) {
                        doc(codigo, hash).get().await().getString(CAMPO_IMAGEN)?.let { Base64.decode(it, Base64.DEFAULT) }
                    }
                },
                leerSubidas = { prefs.getStringSet(CLAVE_SUBIDAS, null).orEmpty().toSet() },
                guardarSubidas = { prefs.edit().putStringSet(CLAVE_SUBIDAS, it).apply() },
                scope
            )
        }

        private fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}

private class VinculosGuardados(context: Context) : GuardadoVinculos {
    private val prefs = context.getSharedPreferences("sincronizacion", Context.MODE_PRIVATE)

    override fun leer(): Map<Long, String> = prefs.all.mapNotNull { (k, v) ->
        val pid = k.removePrefix(PREFIJO).toLongOrNull() ?: return@mapNotNull null
        (v as? String)?.let { pid to it }
    }.toMap()

    override fun escribir(v: Map<Long, String>) {
        val e = prefs.edit()
        prefs.all.keys.filter { it.startsWith(PREFIJO) && it.removePrefix(PREFIJO).toLongOrNull() !in v }.forEach(e::remove)
        v.forEach { (pid, codigo) -> e.putString("$PREFIJO$pid", codigo) }
        e.apply()
    }

    private companion object {
        const val PREFIJO = "pj_"
    }
}

private object FichasFirestore : NubeFichas {
    private const val TAG = "Sincronizador"
    private const val ESPERA = 20_000L

    private val firestore by lazy { FirebaseFirestore.getInstance() }

    private fun uid(): String = checkNotNull(FirebaseAuth.getInstance().currentUser?.uid) { "No se ha entrado con ninguna cuenta" }

    fun doc(codigo: String): DocumentReference = firestore.collection(Sincronizador.COLECCION).document(codigo)
    private fun docRetrato(codigo: String) = doc(codigo).collection(Sincronizador.COLECCION_RETRATO).document(Sincronizador.DOC_RETRATO)

    override fun exigirSesion() {
        uid()
    }

    override suspend fun leer(codigo: String): FichaNube? = withTimeout(ESPERA) {
        doc(codigo).get(Source.SERVER).await().takeIf { it.exists() }?.let(::ficha)
    }

    override suspend fun crear(codigo: String, e: EscrituraFicha) {
        val lote = firestore.batch()
        e.retratoNuevo?.let { lote.set(docRetrato(codigo), retrato(it)) }
        lote.set(doc(codigo), datos(e) + (Sincronizador.CAMPO_DUENO to uid()), SetOptions.merge())
        // No se espera: sin conexión, Firestore guarda lo escrito y lo envía al volver la red
        lote.commit().addOnFailureListener { Log.w(TAG, "No se pudo crear la ficha $codigo", it) }
    }

    override suspend fun modificar(codigo: String, f: (FichaNube?) -> EscrituraFicha?) {
        withTimeout(ESPERA) {
            firestore.runTransaction { t ->
                val ahora = t.get(doc(codigo)).takeIf { it.exists() }?.let(::ficha)
                f(ahora)?.let { e ->
                    e.retratoNuevo?.let { t.set(docRetrato(codigo), retrato(it)) }
                    t.set(doc(codigo), if (ahora == null) datos(e) + (Sincronizador.CAMPO_DUENO to uid()) else datos(e), SetOptions.merge())
                }
                null
            }.await()
        }
    }

    override suspend fun esperarEnvios() {
        withTimeout(ESPERA) { firestore.waitForPendingWrites().await() }
    }

    override fun escuchar(codigo: String, alCambiar: (FichaNube) -> Unit): () -> Unit {
        val escucha = doc(codigo).addSnapshotListener(MetadataChanges.EXCLUDE) { snap, error ->
            if (error != null) Log.w(TAG, "Error escuchando $codigo", error)
            // Los cambios propios aún sin confirmar ya están en este dispositivo
            else if (snap != null && snap.exists() && !snap.metadata.hasPendingWrites()) alCambiar(ficha(snap))
        }
        return { escucha.remove() }
    }

    override suspend fun leerRetrato(codigo: String): RetratoNube? = withTimeout(ESPERA) {
        val s = docRetrato(codigo).get().await()
        s.getString(Sincronizador.CAMPO_IMAGEN)?.let { RetratoNube(s.getString(Sincronizador.CAMPO_HASH).orEmpty(), Base64.decode(it, Base64.DEFAULT)) }
    }

    private fun ficha(s: DocumentSnapshot) = FichaNube(
        formato = s.getLong(Sincronizador.CAMPO_FORMATO)?.toInt() ?: 0,
        datos = s.getString(Sincronizador.CAMPO_DATOS).orEmpty(),
        retrato = s.getString(Sincronizador.CAMPO_RETRATO).orEmpty(),
        borrado = s.getBoolean(Sincronizador.CAMPO_BORRADO) == true,
        hora = s.getTimestamp(Sincronizador.CAMPO_ACTUALIZADO)?.let { it.seconds * 1_000_000 + it.nanoseconds / 1000 } ?: 0
    )

    private fun datos(e: EscrituraFicha): Map<String, Any?> = mapOf(
        Sincronizador.CAMPO_FORMATO to FORMATO_FICHA,
        Sincronizador.CAMPO_DATOS to e.datos,
        Sincronizador.CAMPO_RETRATO to e.retrato,
        Sincronizador.CAMPO_CAMPANA to e.campana,
        Sincronizador.CAMPO_ACTUALIZADO to FieldValue.serverTimestamp()
    )

    private fun retrato(r: RetratoNube): Map<String, Any?> =
        mapOf(Sincronizador.CAMPO_HASH to r.hash, Sincronizador.CAMPO_IMAGEN to r.bytes?.let { Base64.encodeToString(it, Base64.NO_WRAP) })
}
