package io.github.pauverblom.cronicas.data.documento

import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Lo que quien dirige prepara para una campaña, además de sus PDF. Va con los documentos (ver Documentos), un texto por
 * elemento, con la clave `dm-{campaña}-{id}`: cambiar uno no toca los demás, y dos dispositivos que cambian cosas distintas
 * no se pisan. Solo lo lee su cuenta.
 */
@Serializable
sealed interface ElementoDm {
    /** Solo letras y cifras: va en la clave, y con ella en el nombre de un archivo. */
    val id: String
}

/** Un monstruo de la lista de quien dirige. Todo lo escribe a mano: las cifras son textos porque admiten de todo («1d8 / 1d8»). */
@Serializable
@SerialName("monstruo")
data class Monstruo(
    override val id: String, val nombre: String, val ca: String = "", val pg: Int = 0, val ataques: String = "", val dano: String = "",
    val moral: String = "", val salvacion: String = "", val notas: String = "",
    /** Dónde sale: un PDF de la campaña y la página de él, desde 1. */
    val documento: String? = null, val pagina: Int? = null,
    /** La criatura de los manuales de la que salió (ver [MonstruoEstandar]). */
    val estandar: String? = null,
    /** Los dados de golpe y las habilidades especiales. Null en los de antes de la 1.2.3, que no los tenían aparte: ver [ficha]. */
    val dg: String? = null, val especial: String? = null
) : ElementoDm

/** Un monstruo en escena: una copia con sus propios PG. */
@Serializable
@SerialName("escena")
data class EnEscena(override val id: String, val monstruo: String, val nombre: String, val pg: Int, val pgMax: Int, val creado: Long) : ElementoDm

/** Dónde está una ficha en el mapa de batalla: [de] es el código de un personaje o el id de un monstruo en escena. */
@Serializable
@SerialName("ficha")
data class FichaMapa(override val id: String, val de: String, val x: Int, val y: Int) : ElementoDm

enum class TipoEntrada(val etiqueta: String, val uno: String) { LUGAR("Lugares", "Lugar"), PNJ("PNJ", "PNJ"), MARCA("Marcas", "Marca") }

/** Una entrada del índice: lleva a una página, que se busca por su id ([hoja]) y así la encuentra aunque se cambie de sitio. */
@Serializable
@SerialName("entrada")
data class EntradaIndice(
    override val id: String, val tipo: TipoEntrada, val nombre: String, val grupo: String = "", val documento: String, val hoja: String
) : ElementoDm

@Serializable
@SerialName("nota")
data class NotaDm(override val id: String, val titulo: String, val texto: String, val fijada: Boolean = false, val cambiada: Long = 0) : ElementoDm

/** Una imagen lista para enviar. Hasta que se envía solo está en la cuenta de quien dirige. */
@Serializable
@SerialName("imagen")
data class ImagenPreparada(override val id: String, val titulo: String, val hash: String, val ancho: Int, val alto: Int, val creado: Long) : ElementoDm

/** Todo lo de una campaña, en el orden en que se enseña. */
class MesaDm(elementos: Collection<ElementoDm> = emptyList()) {
    val monstruos = elementos.filterIsInstance<Monstruo>().sortedBy { it.nombre.lowercase() }
    val enEscena = elementos.filterIsInstance<EnEscena>().sortedWith(compareBy({ it.creado }, { it.nombre }))
    val fichas = elementos.filterIsInstance<FichaMapa>().associateBy { it.de }
    val indice = elementos.filterIsInstance<EntradaIndice>()
    val notas = elementos.filterIsInstance<NotaDm>().sortedWith(compareBy({ !it.fijada }, { -it.cambiada }))
    val imagenes = elementos.filterIsInstance<ImagenPreparada>().sortedBy { it.creado }

    fun monstruo(id: String) = monstruos.firstOrNull { it.id == id }
}

/** El nombre de otra copia de [nombre]: el primer número libre («Ghoul», «Ghoul 2», «Ghoul 3»). */
fun nombreCopia(nombre: String, hay: Collection<String>): String =
    if (nombre !in hay) nombre else generateSequence(2) { it + 1 }.map { "$nombre $it" }.first { it !in hay }

/** Las notas a mano de quien dirige son documentos de esta «campaña»: así las versiones de antes no las mezclan con los PDF. */
fun notasDe(codigo: String): String = "notas:$codigo"

/** Lo que hay abierto en una campaña. Es de este dispositivo: no va a la cuenta. */
@Serializable
data class VistaDm(
    /** Las pestañas: ids de documentos, y [BATALLA]. */
    val abiertos: List<String> = emptyList(), val activa: String? = null,
    /** Los paneles abiertos, de más antiguo a más reciente. En la 1.2.0 aquí iban solo los que se fijaban. */
    @SerialName("fijados") val paneles: List<String> = emptyList(),
    /** Por dónde va cada documento abierto. Al cerrarlo pasa a la cuenta (ver [Documento.ultima]). */
    val paginas: Map<String, Int> = emptyMap()
) {
    companion object {
        /** La pestaña del mapa de batalla. */
        const val BATALLA = "batalla"
    }

    /** Sin las pestañas que no están en [hay]: si se miraba una de ellas, se pasa a la última que queda. */
    fun soloCon(hay: (String) -> Boolean): VistaDm = abiertos.filter(hay).let { l -> copy(abiertos = l, activa = activa?.takeIf { it in l } ?: l.lastOrNull()) }
}

/**
 * El mapa de batalla no se enseña por ahora. Con true vuelve a salir donde estaba: lo que se puso en él sigue guardado en la
 * cuenta, y se conserva mientras tanto.
 */
const val CON_MAPA_DE_BATALLA = false

/**
 * Llevar en la app cada ejemplar de un monstruo, con sus PG ([EnEscena]), no se enseña por ahora: quien dirige lo apunta en su
 * hoja y aquí solo consulta los datos. Con true vuelve; lo que hubiera en escena sigue guardado en la cuenta.
 */
const val CON_EJEMPLARES = false

/** El mapa de batalla: una cuadrícula de [ANCHO] por [ALTO] casillas de [METROS] metros. */
object Mapa {
    const val ANCHO = 30
    const val ALTO = 20
    const val METROS = 1.5f

    /** La casilla libre más cercana a ([x], [y]), dentro del mapa; ella misma si lo está. */
    fun libre(x: Int, y: Int, ocupadas: Set<Pair<Int, Int>>): Pair<Int, Int> {
        val a = x.coerceIn(0, ANCHO - 1)
        val b = y.coerceIn(0, ALTO - 1)
        if (a to b !in ocupadas) return a to b
        return (0 until ANCHO * ALTO).map { it % ANCHO to it / ANCHO }.filter { it !in ocupadas }
            .minByOrNull { (i, j) -> (i - a) * (i - a) + (j - b) * (j - b) } ?: (a to b)
    }

    /** Las casillas que hay en línea recta entre dos puntos. */
    fun casillas(dx: Int, dy: Int): Int = sqrt((dx * dx + dy * dy).toFloat()).roundToInt()

    /** «3 casillas · 4,5 m». */
    fun distancia(dx: Int, dy: Int): String {
        val n = casillas(dx, dy)
        return "${if (n == 1) "1 casilla" else "$n casillas"} · ${metros(n)}"
    }

    fun metros(n: Int): String = if (n % 2 == 0) "${n / 2 * 3} m" else "${n * 3 / 2},5 m"
}
