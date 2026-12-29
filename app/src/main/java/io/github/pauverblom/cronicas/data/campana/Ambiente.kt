package io.github.pauverblom.cronicas.data.campana

import io.github.pauverblom.cronicas.data.AjustesApp
import io.github.pauverblom.cronicas.data.ColoresTema
import io.github.pauverblom.cronicas.data.Modo
import io.github.pauverblom.cronicas.data.Tema

/**
 * La ambientación que quien dirige pone a su campaña: mientras dura, las fichas de sus personajes se ven con estos
 * colores y su efecto (ui/campana/Ambientacion.kt). El tema de cada ficha no se toca. El [id] se guarda en la nube: no
 * se cambia.
 */
enum class Ambiente(val id: String, val nombre: String, val descripcion: String, val colores: ColoresTema) {
    BATALLA(
        "batalla", "Batalla", "Llamas, brasas y chispas",
        ColoresTema(0xFFFF9A3D.toInt(), 0xFFD0622E.toInt(), 0xFFB3261E.toInt())
    ),
    OSCURIDAD(
        "oscuridad", "Oscuridad", "La sombra se cierra desde los bordes",
        ColoresTema(0xFFB4BFD0.toInt(), 0xFF6F7788.toInt(), 0xFF4B4E66.toInt())
    ),
    BOSQUE(
        "bosque", "Bosque feérico", "Niebla y luciérnagas",
        ColoresTema(0xFFA6E08A.toInt(), 0xFF8FA85A.toInt(), 0xFF1F7A5C.toInt())
    );

    /** Los ajustes con los que se pinta una ficha en este ambiente: siempre en oscuro, para que el efecto se vea. */
    fun ajustes(base: AjustesApp): AjustesApp = base.copy(tema = Tema.PERSONALIZADO, modo = Modo.OSCURO, colores = colores)

    companion object {
        /** Null también si es de una versión más nueva de la app. */
        fun de(id: String?): Ambiente? = entries.firstOrNull { it.id == id }
    }
}
