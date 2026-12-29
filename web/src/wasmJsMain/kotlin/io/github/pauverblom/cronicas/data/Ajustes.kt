package io.github.pauverblom.cronicas.data

import io.github.pauverblom.cronicas.web.jsGuardarLocal
import io.github.pauverblom.cronicas.web.jsLeerLocal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update

/** Ajustes de la versión web, en localStorage. */
class AjustesRepository {
    private val estado = MutableStateFlow(
        AjustesApp(
            // «Desde retrato» ya no es un tema de toda la app (ahora es de cada ficha)
            tema = Tema.DE_LA_APP.firstOrNull { it.name == jsLeerLocal(CLAVE_TEMA) } ?: Tema.PERGAMINO_OSCURO,
            modo = Modo.entries.firstOrNull { it.name == jsLeerLocal(CLAVE_MODO) } ?: Modo.SISTEMA,
            colores = ColoresTema.PREDETERMINADOS.let { p ->
                ColoresTema(leerColor(CLAVE_ACENTO) ?: p.acento, leerColor(CLAVE_MARCO) ?: p.marco, leerColor(CLAVE_FONDO) ?: p.fondo)
            }
        )
    )

    val ajustes: Flow<AjustesApp> = estado

    /** Los ajustes ya cargados (en la web se leen al instante). */
    val actuales: AjustesApp get() = estado.value

    private val vistas = MutableStateFlow(jsLeerLocal(CLAVE_NOVEDADES))

    /** La última versión cuyas novedades se han visto (ver Novedades), o null si ninguna. */
    val novedadesVistas: Flow<String?> = vistas

    suspend fun setNovedadesVistas(version: String) {
        jsGuardarLocal(CLAVE_NOVEDADES, version)
        vistas.value = version
    }

    private val solos = MutableStateFlow(jsLeerLocal(CLAVE_SIN_CAMPANA)?.split(',')?.toSet().orEmpty())

    /** Los personajes (su id en este dispositivo) que siguen sin campaña a propósito: al abrirlos ya no se pregunta. */
    val sinCampana: Flow<Set<String>> = solos

    suspend fun setSinCampana(pid: Long) {
        solos.update { it + pid.toString() }
        jsGuardarLocal(CLAVE_SIN_CAMPANA, solos.value.joinToString(","))
    }

    /** La paleta, los colores y los grosores de escribir a mano (ver Estuche), o null si nunca se han cambiado. */
    val estuche: Flow<String?> = flow { emit(jsLeerLocal(CLAVE_ESTUCHE)) }

    suspend fun setEstuche(texto: String) = jsGuardarLocal(CLAVE_ESTUCHE, texto)

    suspend fun setTema(t: Tema) {
        jsGuardarLocal(CLAVE_TEMA, t.name)
        estado.update { it.copy(tema = t) }
    }

    suspend fun setModo(m: Modo) {
        jsGuardarLocal(CLAVE_MODO, m.name)
        estado.update { it.copy(modo = m) }
    }

    suspend fun setColores(c: ColoresTema) {
        jsGuardarLocal(CLAVE_ACENTO, c.acento.toString())
        jsGuardarLocal(CLAVE_MARCO, c.marco.toString())
        jsGuardarLocal(CLAVE_FONDO, c.fondo.toString())
        estado.update { it.copy(colores = c) }
    }

    private fun leerColor(clave: String): Int? = jsLeerLocal(clave)?.toIntOrNull()

    private companion object {
        const val CLAVE_ACENTO = "cronicas.ajustes.acento"
        const val CLAVE_MARCO = "cronicas.ajustes.marco"
        const val CLAVE_FONDO = "cronicas.ajustes.fondo"
        const val CLAVE_TEMA = "cronicas.ajustes.tema"
        const val CLAVE_MODO = "cronicas.ajustes.modo"
        const val CLAVE_NOVEDADES = "cronicas.novedadesVistas"
        const val CLAVE_ESTUCHE = "cronicas.estuche"
        const val CLAVE_SIN_CAMPANA = "cronicas.sinCampana"
    }
}
