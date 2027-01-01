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
        dg = dg, especial = especial?.takeIf { it != "nada" }.orEmpty(),
        notas = (otros.filter { it.first in EN_NOTAS }.map { (k, v) -> "$k: $v" } + listOfNotNull(nota)).joinToString("\n"), estandar = this.id
    )

    companion object {
        const val CRONICAS = "Crónicas de la Marca"
        const val CAJA_ROJA = "Caja roja"
        private val EN_NOTAS = setOf("BA", "Movimiento", "PX")
    }
}

/** Lo que se consulta de un monstruo: sus [notas] van sin lo que ya sale en [dg] y en [especial]. */
data class FichaMonstruo(
    val dg: String, val especial: String, val notas: String,
    /** El manual cuenta sus habilidades en el texto, sin una lista que enseñar aquí: las de la caja roja. */
    val enElTexto: Boolean
)

/**
 * Los datos de un monstruo de la campaña. La 1.2.2 dejaba los DG y lo especial en las notas, cada uno en su línea («Especial: …»):
 * si siguen ahí valen esos, que quien dirige pudo cambiar; si no, los de [manual], la criatura de la que salió.
 */
fun Monstruo.ficha(manual: MonstruoEstandar?): FichaMonstruo {
    var resto = notas.lines()
    fun enNotas(k: String): String? = resto.firstOrNull { it.startsWith("$k: ") }?.let { l -> resto = resto - l; l.removePrefix("$k: ").trim() }
    val d = dg ?: enNotas("DG") ?: manual?.dg.orEmpty()
    val e = especial ?: enNotas("Especial") ?: manual?.especial?.takeIf { it != "nada" }.orEmpty()
    return FichaMonstruo(d, e, resto.joinToString("\n").trim(), enElTexto = e.isBlank() && manual != null && manual.especial == null)
}

private val jsonBestiario = Json { ignoreUnknownKeys = true }

/** El bestiario de los manuales (assets/monstruos.json), por orden alfabético como viene. */
fun bestiarioDesdeJson(texto: String): List<MonstruoEstandar> = jsonBestiario.decodeFromString(texto)
