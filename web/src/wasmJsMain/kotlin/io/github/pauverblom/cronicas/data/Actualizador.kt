package io.github.pauverblom.cronicas.data

import io.github.pauverblom.cronicas.web.jsAhora
import io.github.pauverblom.cronicas.web.jsLeerLocal
import io.github.pauverblom.cronicas.web.jsGuardarLocal
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.await
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.js.Promise

@JsFun("() => window.cronicasVersionPublicada()")
private external fun jsVersionPublicada(): Promise<JsString?>

@JsFun("(aviso) => window.cronicasAlVolver(aviso)")
private external fun jsAlVolver(aviso: () -> Unit)

@JsFun("() => window.cronicasRecargar()")
private external fun jsRecargar()

/**
 * Versión web del Actualizador de Android. La web no se instala: si se ha publicado una versión nueva mientras la
 * app estaba abierta (o el navegador guardaba la vieja), el aviso de la pantalla de inicio lo dice y «Actualizar»
 * recarga la página. Se comprueba al abrir, cada media hora y al volver a la app.
 */
class Actualizador {
    /** La sección «Actualizaciones» de Ajustes es solo de Android. */
    val disponible: Boolean = false
    val versionInstalada: String = VERSION_WEB

    private val _estado = MutableStateFlow<EstadoActualizacion>(EstadoActualizacion.AlDia)
    val estado: StateFlow<EstadoActualizacion> = _estado.asStateFlow()

    private val _descartada = MutableStateFlow(jsLeerLocal(DESCARTADA))
    val descartada: StateFlow<String?> = _descartada.asStateFlow()

    private val alcance = MainScope()
    private var ultima = 0.0

    init {
        if (VERSION_WEB != "dev") {
            alcance.launch {
                while (true) {
                    comprobar()
                    delay(CADA_CUANTO)
                }
            }
            jsAlVolver { if (jsAhora() - ultima > MINIMO) alcance.launch { comprobar() } }
        }
    }

    private suspend fun comprobar() {
        ultima = jsAhora()
        val publicada = runCatching { jsVersionPublicada().await<JsString?>()?.toString() }.getOrNull() ?: return
        val avisada = (_estado.value as? EstadoActualizacion.Disponible)?.version?.nombre
        if (publicada != VERSION_WEB && publicada != avisada) {
            // Código 0: la web no tiene números de versión y el aviso dice «Versión nueva disponible»
            _estado.value = EstadoActualizacion.Disponible(VersionPublicada(publicada, 0, "", urlApk = "", tamano = 0))
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun buscar(forzar: Boolean = false) {}

    /** Oculta el aviso hasta que se publique otra versión. */
    fun descartar(v: VersionPublicada) {
        jsGuardarLocal(DESCARTADA, v.nombre)
        _descartada.value = v.nombre
    }

    @Suppress("UNUSED_PARAMETER")
    fun actualizar(v: VersionPublicada) = jsRecargar()

    fun confirmar() {}

    private companion object {
        const val DESCARTADA = "cronicas.versionDescartada"
        const val CADA_CUANTO = 30 * 60 * 1000L
        /** Al volver a la app, no más de una comprobación por minuto. */
        const val MINIMO = 60 * 1000.0
    }
}
