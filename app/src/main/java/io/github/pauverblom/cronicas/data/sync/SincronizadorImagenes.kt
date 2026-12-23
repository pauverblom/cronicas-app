package io.github.pauverblom.cronicas.data.sync

import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.Nota
import io.github.pauverblom.cronicas.data.listaImagenes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Las imágenes de un personaje sincronizado en la nube: `personajes/{codigo}/imagenes/{hash}`. */
interface NubeImagenes {
    /** Vuelve cuando el servidor la ha guardado. */
    suspend fun subir(codigo: String, hash: String, bytes: ByteArray)
    suspend fun bajar(codigo: String, hash: String): ByteArray?
}

/**
 * Lleva las imágenes de las notas entre los dispositivos de un personaje. La ficha solo dice qué imágenes tiene; cada
 * una va en su documento y viaja una vez, no con cada cambio de la ficha.
 */
class SincronizadorImagenes(
    private val almacen: AlmacenImagenes,
    private val nube: NubeImagenes,
    leerSubidas: () -> Set<String>,
    private val guardarSubidas: (Set<String>) -> Unit,
    private val scope: CoroutineScope
) {
    /** «codigo/hash» de las imágenes que ya están en la nube. */
    private val subidas by lazy { leerSubidas().toMutableSet() }
    private val enCurso = mutableSetOf<String>()
    private val mutex = Mutex()

    /** Sube las imágenes de [notas] que falten en la nube y baja las que falten aquí. No espera a que acabe. */
    fun revisar(codigo: String, notas: List<Nota>) {
        for (hash in notas.flatMap { it.listaImagenes }.map { it.hash }.distinct()) {
            val clave = "$codigo/$hash"
            scope.launch {
                mutex.withLock { if (!enCurso.add(clave)) return@launch }
                try {
                    val local = almacen.leer(hash)
                    val subida = mutex.withLock { clave in subidas }
                    if (local == null) {
                        // Se comprueba al guardarla: si lo que llega no es lo que dice su hash, no se marca
                        val bytes = nube.bajar(codigo, hash) ?: return@launch
                        if (almacen.guardar(bytes) != hash) return@launch
                    } else if (!subida) {
                        nube.subir(codigo, hash, local)
                    }
                    if (!subida) mutex.withLock {
                        subidas.add(clave)
                        guardarSubidas(subidas.toSet())
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    // Un tiempo de espera agotado también llega aquí: se reintenta con el siguiente cambio
                } catch (e: Exception) {
                    println("Imagen $hash sin sincronizar: $e")
                } finally {
                    mutex.withLock { enCurso.remove(clave) }
                }
            }
        }
    }
}
