package io.github.pauverblom.cronicas.data.cronica

/** Qué es lo que se busca. Los sitios son hexágonos sueltos; lo demás ocupa superficie. */
enum class Clase { SITIO, REINO, TERRENO, VIA }

/** Los hexágonos del mapa que tienen algo en común: «Ruinas», «Ungoloz», «Ruinas en Ofir». */
class Conjunto(val nombre: String, val clase: Clase, val hexes: List<Hex>) {
    val mapa: Mapa get() = hexes.first().mapa
}

/** Lo que se puede buscar por lo que dibuja un mapa, primero lo que más se repite. El mar y la costa no: están en todas partes. */
fun conjuntos(mapa: Mapa): List<Conjunto> = Conjuntos.getValue(mapa).value

private val Conjuntos = Mapa.entries.associateWith { lazy { agrupar(it) } }

private fun agrupar(mapa: Mapa): List<Conjunto> {
    val grupos = Clase.entries.associateWith { mutableMapOf<String, MutableList<Hex>>() }
    for (h in leyenda(mapa).hexagonos) {
        val m = enMapa(h) ?: continue
        fun poner(clase: Clase, nombre: String?) {
            if (nombre != null && nombre !in SIN_BUSCAR) grupos.getValue(clase).getOrPut(nombre) { mutableListOf() } += h
        }
        poner(Clase.SITIO, m.sitio)
        poner(Clase.REINO, m.reino)
        poner(Clase.TERRENO, m.terreno)
        // La orilla de un lago ya cuenta como lago
        m.pasa.forEach { if (it == "Lago") { if (m.terreno != it) poner(Clase.TERRENO, it) } else poner(Clase.VIA, it) }
    }
    return grupos.flatMap { (clase, l) -> l.map { (nombre, hexes) -> Conjunto(nombre, clase, hexes) }.sortedByDescending { it.hexes.size } }
}

private val SIN_BUSCAR = setOf("Alta mar", "Aguas costeras", "Costa")

/** En minúsculas y sin acentos: «Ôsman» se encuentra con «osman». */
fun paraBuscar(t: String): String = t.lowercase().map { ch ->
    when (ch) { 'á', 'à', 'â', 'ä' -> 'a'; 'é', 'è', 'ê', 'ë' -> 'e'; 'í', 'ì', 'î', 'ï' -> 'i'; 'ó', 'ò', 'ô', 'ö' -> 'o'; 'ú', 'ù', 'û', 'ü' -> 'u'; 'ñ' -> 'n'; else -> ch }
}.joinToString("")

private val ENLACES = setOf("en", "de", "del", "la", "las", "el", "los", "por")

/**
 * Lo que se llama como [consulta], en singular o en plural («ciudades»). También un tipo de sitio, terreno o vía dentro de
 * un reino: «ruinas en Ofir», «Kang pueblos». Mira en todos los mapas, primero en [mapa].
 */
fun buscarEnMapa(consulta: String, mapa: Mapa = Mapa.MARCA): List<Conjunto> =
    Mapa.entries.sortedBy { it != mapa }.flatMap { buscarEn(conjuntos(it), consulta) }

private fun buscarEn(todos: List<Conjunto>, consulta: String): List<Conjunto> {
    val palabras = paraBuscar(consulta).split(' ').filter { it.isNotEmpty() }
    val q = palabras.joinToString(" ")
    if (q.length < 2) return emptyList()
    val enteros = todos.filter { it.seLlama(q) }.sortedBy { !formas(q).any(paraBuscar(it.nombre)::startsWith) }
    val dentro = (1..<palabras.size).flatMap { i ->
        val a = palabras.take(i)
        val b = palabras.drop(i)
        cruzar(todos, a, b) + cruzar(todos, b, a)
    }.distinctBy { it.nombre }
    return enteros + dentro
}

private fun cruzar(todos: List<Conjunto>, que: List<String>, donde: List<String>): List<Conjunto> {
    val tipo = que.dropLastWhile { it in ENLACES }.joinToString(" ")
    val reino = donde.dropWhile { it in ENLACES }.joinToString(" ")
    if (tipo.length < 3 || reino.length < 3) return emptyList()
    val reinos = todos.filter { it.clase == Clase.REINO && it.seLlama(reino) }
    if (reinos.isEmpty()) return emptyList()
    return todos.filter { it.clase != Clase.REINO && it.seLlama(tipo) }.flatMap { t ->
        reinos.mapNotNull { r ->
            val suyos = r.hexes.toSet()
            t.hexes.filter { it in suyos }.takeIf { it.isNotEmpty() }?.let { Conjunto("${t.nombre} en ${r.nombre}", t.clase, it) }
        }
    }
}

/** Tal cual y en singular. */
private fun formas(q: String) = listOfNotNull(q, q.removeSuffix("s"), q.removeSuffix("es")).filter { it.length > 1 }.distinct()

/** Alguna palabra del nombre empieza así. */
private fun Conjunto.seLlama(q: String): Boolean {
    val n = " " + paraBuscar(nombre)
    return formas(q).any { " $it" in n }
}
