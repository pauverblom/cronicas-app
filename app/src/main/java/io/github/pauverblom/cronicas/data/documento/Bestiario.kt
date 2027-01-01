package io.github.pauverblom.cronicas.data.documento

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Una criatura de los manuales: una entrada de assets/monstruos.json, generado con scripts/extract_monstruos.py. */
@Serializable
data class MonstruoEstandar(
    val id: String, val nombre: String, val origen: String, val pagina: Int, val dg: String, val pg: Int, val ca: String, val movimiento: String, val ataques: String,
    val salvacion: String, val alineamiento: String, val moral: String, val tesoro: String, val px: String,
    /** Con las de su clase: «Dragón», «Animales comunes». */
    val grupo: String? = null,
    val numero: String? = null, val tamano: String? = null, val especial: String? = null, val ba: String? = null, val inteligencia: String? = null, val tipo: String? = null,
    val texto: List<String> = emptyList(), val nota: String? = null,
    /** El archivo de su ilustración, sin extensión; null si ningún libro la dibuja. */
    val dibujo: String? = null
) {
    /** De la caja roja: un reglamento anterior, con otras salvaciones. */
    val antiguo get() = origen != CRONICAS

    /** «F y M» no se entiende fuera del manual; la caja roja salva como una clase y un nivel. */
    val salvacionEntera: String
        get() = when (salvacion) {
            "F" -> "Físicas"
            "M" -> "Mentales"
            "F y M" -> "Físicas y mentales"
            "N" -> "Ninguna"
            else -> Regex("(G|ELF)(\\d+)").matchEntire(salvacion)?.destructured?.let { (c, n) -> (if (c == "G") "Guerrero " else "Elfo ") + n } ?: salvacion
        }

    /** Lo que no tiene sitio propio en un monstruo de la campaña, con su nombre. */
    val otros: List<Pair<String, String>>
        get() = listOf(
            "DG" to dg, "BA" to ba, "Movimiento" to movimiento, "Especial" to especial?.takeIf { it != "nada" }, "Tamaño" to tamano, "Tipo" to tipo, "Número" to numero,
            "Inteligencia" to inteligencia, "Alineamiento" to alineamiento, "Tesoro" to tesoro, "PX" to px
        ).mapNotNull { (k, v) -> v?.takeIf { it.isNotBlank() }?.let { k to it } }

    /** Uno de la campaña con sus datos, que se cambia como los hechos a mano. En sus notas, lo que hace falta en la mesa. */
    fun paraLaCampana(id: String, nombre: String): Monstruo = Monstruo(
        id, nombre, ca, pg, ataques, moral = moral, salvacion = salvacionEntera,
        notas = (otros.filter { it.first in EN_NOTAS }.map { (k, v) -> "$k: $v" } + listOfNotNull(nota)).joinToString("\n"), estandar = this.id
    )

    companion object {
        const val CRONICAS = "Crónicas de la Marca"
        const val CAJA_ROJA = "Caja roja"
        private val EN_NOTAS = setOf("DG", "BA", "Movimiento", "Especial", "PX")
    }
}

private val jsonBestiario = Json { ignoreUnknownKeys = true }

/** El bestiario de los manuales (assets/monstruos.json), por orden alfabético como viene. */
fun bestiarioDesdeJson(texto: String): List<MonstruoEstandar> = jsonBestiario.decodeFromString(texto)
