package io.github.pauverblom.cronicas.data.cronica

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Los mapas de la crónica. [ancho] y [alto], en sus unidades: en todos, los hexágonos miden lo mismo. [columna]: la primera.
 * Cada mapa numera las suyas aparte, así que un hexágono ya dice de qué mapa es, y se guarda igual en todos.
 *
 * Las teselas están en assets/mapa: empiezan por [teselas], y [detalle] son los píxeles por unidad de cada nivel.
 */
enum class Mapa(
    val nombre: String, val ancho: Float, val alto: Float, val columna: Int, val teselas: String, val detalle: List<Float>, val ejemplo: String
) {
    /** scripts/generar_mapa.py */
    MARCA("La Marca", 10394f, 7087f, 0, "n", listOf(0.25f, 0.5f, 1f), "ruinas en Ofir"),
    /** scripts/generar_vermigor.py */
    VERMIGOR("Vermigor", 3376f, 2428f, 500, "vn", listOf(0.5f, 1.5f), "castillos en Svarog");

    fun contiene(x: Float, y: Float) = x in 0f..ancho && y in 0f..alto
}

/**
 * Un hexágono pequeño de un mapa: columna [k] y fila [r]. Tienen el lado plano arriba, y las columnas impares van media
 * fila más abajo. El mapa numera los grandes, que contienen unos 36 pequeños cada uno: [nombre] los combina.
 *
 * Las medidas y la numeración son las del diario web de Jorge, para que sus historias caigan en el mismo sitio.
 */
data class Hex(val k: Int, val r: Int) {
    val mapa: Mapa get() = if (k >= Mapa.VERMIGOR.columna) Mapa.VERMIGOR else Mapa.MARCA

    val x: Float get() = (X0 + (k - mapa.columna) * PASO_X).toFloat()
    val y: Float get() = (Y0 + r * PASO_Y + if (k and 1 == 1) PASO_Y / 2 else 0.0).toFloat()

    /** Como lo guarda el diario: «106,22». */
    val clave: String get() = "$k,$r"

    /** «438-22»: el hexágono grande y, dentro de él, el pequeño, contando por filas. En Vermigor, la columna y la fila. */
    val nombre: String
        get() {
            if (mapa == Mapa.VERMIGOR) return "${k - mapa.columna}-$r"
            val grande = grande(x, y)
            val dentro = (k - 7..k + 7).flatMap { i -> (r - 7..r + 7).map { Hex(i, it) } }
                .filter { grande(it.x, it.y) == grande }
                // Las filas distan 24 unidades: redondear evita que dos de la misma se ordenen por un decimal
                .sortedWith(compareBy({ it.y.roundToInt() }, { it.k }))
            return "$grande-${dentro.indexOf(this) + 1}"
        }

    /** El que hay al otro lado del lado [i]: 0, abajo a la derecha; los demás siguen hacia abajo y dan la vuelta. */
    fun vecino(i: Int): Hex {
        val baja = k and 1
        return when (i) {
            0 -> Hex(k + 1, r + baja)
            1 -> Hex(k, r + 1)
            2 -> Hex(k - 1, r + baja)
            3 -> Hex(k - 1, r + baja - 1)
            4 -> Hex(k, r - 1)
            else -> Hex(k + 1, r + baja - 1)
        }
    }

    companion object {
        /** Del centro a la punta. */
        const val RADIO = 27.9f
        /** Del centro al lado de arriba. */
        const val APOTEMA = 24.2f

        /** Lo que avanza cada columna. */
        const val ANCHO = 41.919f

        private const val PASO_X = 41.919
        private const val PASO_Y = 48.407
        private const val X0 = 8.85
        private const val Y0 = 1.389

        /** El hexágono que hay en un punto del mapa. */
        fun en(x: Float, y: Float, mapa: Mapa = Mapa.MARCA): Hex {
            val k = mapa.columna + ((x - X0) / PASO_X).roundToInt()
            return (k - 1..k + 1).flatMap { i ->
                val r = ((y - Y0 - if (i and 1 == 1) PASO_Y / 2 else 0.0) / PASO_Y).roundToInt()
                listOf(Hex(i, r), Hex(i, r - 1), Hex(i, r + 1))
            }.minBy { distancia2(it.x, it.y, x, y) }
        }

        fun deClave(clave: String): Hex? {
            val (k, r) = clave.split(',').map { it.trim().toIntOrNull() ?: return null }.takeIf { it.size == 2 } ?: return null
            return Hex(k, r).takeIf { it.mapa.contiene(it.x, it.y) }
        }

        /** El número del hexágono grande que hay en un punto: 26 y 25 por columna, alternando. */
        private fun grande(x: Float, y: Float): Int {
            val c0 = ((x - 134.6) / 251.515).roundToInt()
            var mejor = 0
            var menor = Float.MAX_VALUE
            for (c in c0 - 1..c0 + 1) {
                if (c !in 0..41) continue
                val impar = c and 1 == 1
                val arriba = if (impar) 170.9 else 25.0
                val r = ((y - arriba) / 290.44).roundToInt().coerceIn(0, if (impar) 24 else 25)
                val d = distancia2((134.6 + c * 251.515).toFloat(), (arriba + r * 290.44).toFloat(), x, y)
                if (d < menor) {
                    menor = d
                    mejor = (if (impar) 27 + 51 * ((c - 1) / 2) else 1 + 51 * (c / 2)) + r
                }
            }
            return mejor
        }
    }
}

internal fun distancia2(x1: Float, y1: Float, x2: Float, y2: Float): Float = (x1 - x2) * (x1 - x2) + (y1 - y2) * (y1 - y2)

/** Si está pegado a [otro]. */
fun Hex.junto(otro: Hex): Boolean = this != otro && abs(k - otro.k) <= 1 && distancia2(x, y, otro.x, otro.y) < 50f * 50f
