package io.github.pauverblom.cronicas.data

import kotlinx.serialization.Serializable

/**
 * Un grupo de personajes de las versiones anteriores a la 0.8, cuando las campañas eran solo de este dispositivo. Ya no
 * se crean: se siguen viendo en la vista de jugador hasta que cada personaje pasa a una campaña de verdad
 * (data/campana/Campanas.kt).
 */
@Serializable
data class GrupoLocal(val id: Long, val nombre: String)

@Serializable
data class DatosGrupos(
    val campanas: List<GrupoLocal> = emptyList(),
    /** Id de personaje → id de grupo. */
    val miembros: Map<Long, Long> = emptyMap(),
    /** Grupos plegados en la vista de jugador. */
    val plegadas: Set<Long> = emptySet(),
    val siguienteId: Long = 1
) {
    fun grupoDe(pid: Long): GrupoLocal? = miembros[pid]?.let { id -> campanas.firstOrNull { it.id == id } }

    /** Saca a [pid] de su grupo. Un grupo vacío desaparece. */
    fun sacar(pid: Long): DatosGrupos {
        val quedan = miembros - pid
        val usados = quedan.values.toSet()
        return copy(miembros = quedan, campanas = campanas.filter { it.id in usados }, plegadas = plegadas.filter { it in usados }.toSet())
    }

    fun plegar(id: Long, plegado: Boolean): DatosGrupos = copy(plegadas = if (plegado) plegadas + id else plegadas - id)
}
