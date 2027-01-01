package io.github.pauverblom.cronicas.data.sync

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

private const val ESPERA_MINIMA = 5_000L
private const val ESPERA_MAXIMA = 5 * 60_000L

/** Hace [f]; false si falla (sin conexión, sin permiso...). */
internal suspend fun intentar(que: String, f: suspend () -> Unit): Boolean = try {
    f()
    true
} catch (e: Throwable) {
    // Throwable: en la web, lo que rechaza JavaScript no es una Exception.
    // Un tiempo de espera agotado también es una cancelación, pero no de esta tarea
    currentCoroutineContext().ensureActive()
    println("$que: $e")
    false
}

/** Repite [f] hasta que salga bien, cada vez con más espera. */
internal suspend fun insistir(que: String, maxima: Long = ESPERA_MAXIMA, f: suspend () -> Unit) {
    var espera = ESPERA_MINIMA
    while (!intentar(que, f)) {
        delay(espera)
        espera = (espera * 2).coerceAtMost(maxima)
    }
}

/** Escucha con [f], que avisa cuando recibe algo, y vuelve a empezar si se corta. No termina. */
internal suspend fun escucharSiempre(que: String, f: suspend (alRecibir: () -> Unit) -> Unit) {
    var espera = ESPERA_MINIMA
    while (true) {
        intentar(que) { f { espera = ESPERA_MINIMA } }
        delay(espera)
        espera = (espera * 2).coerceAtMost(ESPERA_MAXIMA)
    }
}
