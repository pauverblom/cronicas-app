package io.github.pauverblom.cronicas.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Versión web del Actualizador de Android: la web siempre sirve la última versión, así que no hay nada que hacer. */
class Actualizador {
    val disponible: Boolean = false
    val versionInstalada: String = ""
    val estado: StateFlow<EstadoActualizacion> = MutableStateFlow(EstadoActualizacion.AlDia)
    val descartada: StateFlow<String?> = MutableStateFlow(null)

    @Suppress("UNUSED_PARAMETER")
    fun buscar(forzar: Boolean = false) {}

    @Suppress("UNUSED_PARAMETER")
    fun descartar(v: VersionPublicada) {}

    @Suppress("UNUSED_PARAMETER")
    fun actualizar(v: VersionPublicada) {}

    fun confirmar() {}
}
