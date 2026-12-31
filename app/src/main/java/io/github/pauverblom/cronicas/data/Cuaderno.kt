package io.github.pauverblom.cronicas.data

import kotlin.math.ceil
import kotlin.math.floor

/*
 * Las páginas de una nota. Una nota se guarda como siempre, en una tira seguida ([Tinta] y [ImagenNota]), y aquí se parte
 * en páginas al abrirla y se vuelve a juntar al guardarla. Sin interfaz: lo comparten la app Android y la web.
 */

/** Alto de una página nueva: casi las proporciones de un A4, y un número entero de renglones. */
const val ALTO_PAGINA = 1400f

/** Las páginas empiezan en un múltiplo de esto: así lo escrito sobre los renglones sigue sobre ellos. */
private const val RENGLON = 40f

/** De qué PDF es una página: el SHA-256 del archivo y la página, desde 0. */
data class PaginaPdf(val hash: String, val numero: Int)

/** Una página, con las posiciones contadas desde su esquina de arriba. Las imágenes van colocadas, de abajo arriba. */
class Hoja(
    val alto: Float = ALTO_PAGINA,
    val trazos: List<Trazo> = emptyList(),
    val imagenes: List<ImagenNota> = emptyList(),
    val notitas: List<Notita> = emptyList()
)

private fun ImagenNota.bajada(dy: Float): ImagenNota = if (dy == 0f || sitio == null) this else copy(sitio = sitio.copy(y = sitio.y + dy))

/** Un trozo de la tira: lo que va de [desde] a [hasta], en una página que empieza en [origen]. */
private class Corte(val desde: Float, val hasta: Float, val origen: Float, val alto: Float)

/** Parte una nota en páginas. */
fun paginar(tinta: Tinta, imagenes: List<ImagenNota>): List<Hoja> {
    val puestas = imagenes.colocadas()
    val cortes = if (tinta.altos.isNotEmpty()) guardados(tinta.altos) else deducidos(tinta, puestas)
    // Lo que quede por encima o por debajo de todas va a la primera o a la última: nada se pierde
    fun donde(y: Float) = cortes.indexOfLast { y >= it.desde }.coerceAtLeast(0)
    val trazos = tinta.trazos.groupBy { donde(if (tinta.altos.isEmpty()) it.recorrido.start else it.curva[1]) }
    val fotos = puestas.groupBy { donde(if (tinta.altos.isEmpty()) it.limites[1] else it.sitio!!.y) }
    val notitas = tinta.notitas.groupBy { donde(it.y) }
    return cortes.mapIndexed { i, c ->
        Hoja(
            c.alto, trazos[i].orEmpty().map { it.bajado(-c.origen) }, fotos[i].orEmpty().map { it.bajada(-c.origen) },
            notitas[i].orEmpty().map { it.copy(y = it.y - c.origen) }
        )
    }
}

private fun guardados(altos: List<Float>): List<Corte> {
    var y = 0f
    return altos.map { Corte(y, y + it, y, it).also { c -> y = c.hasta } }
}

/**
 * Una nota de antes de las páginas: se corta donde cabe una página y, si por ahí pasa un dibujo o una foto, en el hueco
 * anterior. Lo que no cabe en una página sin partirlo se queda entero en una más alta.
 */
private fun deducidos(tinta: Tinta, imagenes: List<ImagenNota>): List<Corte> {
    val tramos = (tinta.trazos.map { it.recorrido.start to it.recorrido.endInclusive } + imagenes.map { it.limites[1] to it.limites[3] } +
        tinta.notitas.map { it.y to it.y }).sortedBy { it.first }
    // Lo que se solapa hacia abajo va junto
    val bloques = ArrayList<Pair<Float, Float>>()
    for ((a, b) in tramos) {
        val u = bloques.lastOrNull()
        if (u != null && a < u.second) bloques[bloques.lastIndex] = u.first to maxOf(u.second, b) else bloques += a to b
    }
    val cortes = ArrayList<Corte>()
    var desde = 0f
    var origen = 0f
    while (true) {
        val tope = origen + ALTO_PAGINA
        // Por poco que se salga lo último (el punto de una «j») no hace falta otra página
        if ((bloques.lastOrNull()?.second ?: 0f) <= tope) break
        val partido = bloques.firstOrNull { it.first < tope && tope < it.second }
        val corte = when {
            partido == null -> tope
            bloques.any { it.first >= desde && it.second <= partido.first && it !== partido } -> partido.first
            else -> partido.second
        }
        val alto = maxOf(ALTO_PAGINA, ceil((corte - origen) / RENGLON) * RENGLON)
        cortes += Corte(desde, corte, origen, alto)
        if (corte > tope && bloques.last().second <= corte) return cortes
        desde = corte
        origen = floor(corte / RENGLON) * RENGLON
    }
    cortes += Corte(desde, Float.MAX_VALUE, origen, ALTO_PAGINA)
    return cortes
}

/** Vuelve a poner las páginas una debajo de otra, para guardarlas. */
fun juntar(papel: Papel, hojas: List<Hoja>): Pair<Tinta, List<ImagenNota>> {
    var y = 0f
    val trazos = ArrayList<Trazo>()
    val fotos = ArrayList<ImagenNota>()
    val notitas = ArrayList<Notita>()
    for (h in hojas) {
        h.trazos.mapTo(trazos) { it.bajado(y) }
        h.imagenes.mapTo(fotos) { it.bajada(y) }
        h.notitas.mapTo(notitas) { it.copy(y = it.y + y) }
        y += h.alto
    }
    // Una nota que cabe en una página se guarda igual que antes de que las hubiera
    val h = hojas.singleOrNull()
    val sencilla = h != null && h.alto == ALTO_PAGINA &&
        h.trazos.all { it.recorrido.endInclusive <= ALTO_PAGINA } && h.imagenes.all { it.limites[3] <= ALTO_PAGINA }
    return Tinta(papel, trazos, if (sencilla) emptyList() else hojas.map { it.alto }, notitas) to fotos
}
