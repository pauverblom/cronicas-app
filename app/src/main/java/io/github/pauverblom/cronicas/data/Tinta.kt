package io.github.pauverblom.cronicas.data

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * Lo escrito a mano en una nota: trazos hechos de curvas de Bézier cúbicas. Las coordenadas son de una página de
 * [ANCHO_PAGINA] unidades de ancho (y todo el alto que haga falta), así que se ven igual en cualquier pantalla.
 * Sin interfaz: lo comparten la app Android y la web, y se prueba sin dispositivo.
 */

const val ANCHO_PAGINA = 1000f

/** Con qué se hace un trazo. El orden no se cambia: se guarda su posición. */
enum class Util { PLUMA, LAPIZ, SUBRAYADOR }

/** Fondo de la página. El orden no se cambia: se guarda su posición. */
enum class Papel(val etiqueta: String) { LISO("Liso"), RAYAS("Rayas"), CUADRICULA("Cuadrícula"), PUNTOS("Puntos") }

/**
 * Un trazo: una o más curvas cúbicas seguidas. [curva] son los puntos x, y: el primero y, por cada curva, sus dos
 * puntos de control y su final. [presion] (0..1) tiene un valor por cada extremo de curva.
 */
class Trazo(val util: Util, val color: Int, val grosor: Float, val curva: FloatArray, val presion: FloatArray) {

    /** Cuántas curvas tiene (0: un punto). */
    val curvas: Int get() = (curva.size / 2 - 1) / 3

    /** Mitad del ancho del trazo donde la presión es [p]. */
    fun radio(p: Float): Float = grosor / 2f * when (util) {
        Util.PLUMA -> 0.35f + 1.15f * p
        Util.LAPIZ -> 0.7f + 0.5f * p
        Util.SUBRAYADOR -> 1f
    }

    /** El trazo como puntos seguidos x, y, presión, lo bastante juntos para que no se vean esquinas. */
    val puntos: FloatArray by lazy {
        val salida = ArrayList<Float>()
        salida.add(curva[0]); salida.add(curva[1]); salida.add(presion[0])
        for (s in 0 until curvas) {
            val i = s * 6
            val largo = distancia(curva[i], curva[i + 1], curva[i + 2], curva[i + 3]) +
                distancia(curva[i + 2], curva[i + 3], curva[i + 4], curva[i + 5]) +
                distancia(curva[i + 4], curva[i + 5], curva[i + 6], curva[i + 7])
            val pasos = (largo / 2.5f).roundToInt().coerceIn(3, 40)
            for (k in 1..pasos) {
                val t = k / pasos.toFloat()
                val u = 1 - t
                val a = u * u * u; val b = 3 * u * u * t; val c = 3 * u * t * t; val d = t * t * t
                salida.add(a * curva[i] + b * curva[i + 2] + c * curva[i + 4] + d * curva[i + 6])
                salida.add(a * curva[i + 1] + b * curva[i + 3] + c * curva[i + 5] + d * curva[i + 7])
                salida.add(presion[s] * u + presion[s + 1] * t)
            }
        }
        salida.toFloatArray()
    }

    /** De qué altura a qué altura pasa la punta, sin contar el grosor. */
    val recorrido: ClosedFloatingPointRange<Float> by lazy {
        var a = Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (i in puntos.indices step 3) { a = minOf(a, puntos[i + 1]); b = maxOf(b, puntos[i + 1]) }
        a..b
    }

    /** El mismo trazo, [dy] más abajo. */
    fun bajado(dy: Float): Trazo =
        if (dy == 0f) this else Trazo(util, color, grosor, FloatArray(curva.size) { if (it % 2 == 1) curva[it] + dy else curva[it] }, presion)

    /** Izquierda, arriba, derecha y abajo, contando el grosor. */
    val limites: FloatArray by lazy {
        var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
        for (i in puntos.indices step 3) {
            x0 = minOf(x0, puntos[i]); x1 = maxOf(x1, puntos[i])
            y0 = minOf(y0, puntos[i + 1]); y1 = maxOf(y1, puntos[i + 1])
        }
        val m = radio(1f)
        floatArrayOf(x0 - m, y0 - m, x1 + m, y1 + m)
    }

    /** Si la goma, al pasar de (ax, ay) a (bx, by) con [radioGoma], toca el trazo. */
    fun toca(ax: Float, ay: Float, bx: Float, by: Float, radioGoma: Float): Boolean {
        val l = limites
        if (maxOf(ax, bx) + radioGoma < l[0] || minOf(ax, bx) - radioGoma > l[2]) return false
        if (maxOf(ay, by) + radioGoma < l[1] || minOf(ay, by) - radioGoma > l[3]) return false
        val alcance = radioGoma + radio(0.5f)
        for (i in puntos.indices step 3) {
            if (distanciaASegmento(puntos[i], puntos[i + 1], ax, ay, bx, by) <= alcance) return true
        }
        return false
    }
}

/** Una marca en la página que, al tocarla, abre un texto. */
data class Notita(val x: Float, val y: Float, val texto: String)

/**
 * Todo lo escrito en una nota. Las páginas van una debajo de otra, sin separación: [altos] es lo que mide cada una.
 * Vacío en las notas de antes de las páginas y en las que caben en una sola (ver Cuaderno.kt).
 */
class Tinta(
    val papel: Papel = Papel.RAYAS, val trazos: List<Trazo> = emptyList(),
    val altos: List<Float> = emptyList(), val notitas: List<Notita> = emptyList()
) {

    /** Hasta dónde llega lo escrito, hacia abajo. */
    val fondo: Float get() = trazos.maxOfOrNull { it.limites[3] } ?: 0f

    /** Como se guarda en [Nota.trazos]; vacío si no hay nada escrito y el papel es el de siempre. */
    fun codificar(): String = if (trazos.isEmpty() && papel == Papel.RAYAS && altos.isEmpty() && notitas.isEmpty()) "" else CodigoTinta.escribir(this)

    companion object {
        /** Lee lo que da [codificar]. Un texto vacío es una página en blanco; null si no se entiende. */
        fun leer(texto: String): Tinta? =
            if (texto.isEmpty()) Tinta() else runCatching { CodigoTinta.leer(texto) }.getOrNull()
    }
}

/**
 * Formato compacto: base64 de una versión, el papel y los trazos. Las coordenadas van en décimas de unidad, cada una
 * como diferencia con la anterior y en tantos bytes como necesite: una letra ocupa unas decenas de bytes.
 *
 * Detrás de los trazos van los añadidos, cada uno con su clase y su largo. Las versiones hasta la 1.1.1 dejan de leer al
 * acabar los trazos: muestran la nota seguida, sin páginas ni notitas, y conservan los añadidos mientras no la cambien.
 */
@OptIn(ExperimentalEncodingApi::class)
private object CodigoTinta {
    private const val VERSION = 1
    private const val ALTOS = 1
    private const val NOTITAS = 2

    fun escribir(t: Tinta): String {
        val s = Bytes()
        s.byte(VERSION)
        s.byte(t.papel.ordinal)
        s.entero(t.trazos.size)
        for (z in t.trazos) {
            s.byte(z.util.ordinal)
            for (d in 24 downTo 0 step 8) s.byte(z.color ushr d)
            s.entero((z.grosor * 10).roundToInt())
            s.entero(z.curvas)
            var x = 0
            var y = 0
            for (i in z.curva.indices step 2) {
                val nx = (z.curva[i] * 10).roundToInt()
                val ny = (z.curva[i + 1] * 10).roundToInt()
                s.conSigno(nx - x)
                s.conSigno(ny - y)
                x = nx
                y = ny
            }
            z.presion.forEach { s.byte((it.coerceIn(0f, 1f) * 255).roundToInt()) }
        }
        if (t.altos.isNotEmpty()) s.anadido(ALTOS) {
            entero(t.altos.size)
            t.altos.forEach { entero((it * 10).roundToInt()) }
        }
        if (t.notitas.isNotEmpty()) s.anadido(NOTITAS) {
            entero(t.notitas.size)
            for (n in t.notitas) {
                conSigno((n.x * 10).roundToInt())
                conSigno((n.y * 10).roundToInt())
                bytes(n.texto.encodeToByteArray())
            }
        }
        return Base64.encode(s.fin())
    }

    fun leer(texto: String): Tinta {
        val e = Lector(Base64.decode(texto))
        require(e.byte() == VERSION) { "Versión de tinta desconocida" }
        val papel = Papel.entries[e.byte()]
        val trazos = List(e.entero()) {
            val util = Util.entries[e.byte()]
            var color = 0
            repeat(4) { color = (color shl 8) or e.byte() }
            val grosor = e.entero() / 10f
            val curvas = e.entero()
            var x = 0
            var y = 0
            val curva = FloatArray((curvas * 3 + 1) * 2)
            for (i in curva.indices step 2) {
                x += e.conSigno()
                y += e.conSigno()
                curva[i] = x / 10f
                curva[i + 1] = y / 10f
            }
            Trazo(util, color, grosor, curva, FloatArray(curvas + 1) { e.byte() / 255f })
        }
        var altos = emptyList<Float>()
        var notitas = emptyList<Notita>()
        while (e.queda) {
            val clase = e.byte()
            val a = Lector(e.bytes())
            when (clase) {
                ALTOS -> altos = List(a.entero()) { a.entero() / 10f }
                NOTITAS -> notitas = List(a.entero()) { Notita(a.conSigno() / 10f, a.conSigno() / 10f, a.bytes().decodeToString()) }
            }
        }
        return Tinta(papel, trazos, altos, notitas)
    }

    private class Bytes {
        private var datos = ByteArray(1024)
        private var n = 0

        fun byte(v: Int) {
            if (n == datos.size) datos = datos.copyOf(n * 2)
            datos[n++] = v.toByte()
        }

        fun entero(v: Int) {
            var r = v
            while (r and 0x7F.inv() != 0) {
                byte((r and 0x7F) or 0x80)
                r = r ushr 7
            }
            byte(r)
        }

        fun conSigno(v: Int) = entero((v shl 1) xor (v shr 31))
        fun bytes(b: ByteArray) {
            entero(b.size)
            b.forEach { byte(it.toInt()) }
        }
        fun anadido(clase: Int, f: Bytes.() -> Unit) {
            byte(clase)
            bytes(Bytes().apply(f).fin())
        }
        fun fin(): ByteArray = datos.copyOf(n)
    }

    private class Lector(private val datos: ByteArray) {
        private var i = 0
        val queda: Boolean get() = i < datos.size
        fun bytes(): ByteArray = entero().let { n -> datos.copyOfRange(i, i + n).also { i += n } }
        fun byte(): Int = datos[i++].toInt() and 0xFF

        fun entero(): Int {
            var r = 0
            var d = 0
            while (true) {
                val b = byte()
                r = r or ((b and 0x7F) shl d)
                if (b and 0x80 == 0) return r
                d += 7
            }
        }

        fun conSigno(): Int = entero().let { (it ushr 1) xor -(it and 1) }
    }
}

/**
 * Convierte los puntos por los que pasó el lápiz en curvas de Bézier que no se separan de ellos más de una
 * tolerancia: el algoritmo de Schneider («An Algorithm for Automatically Fitting Digitized Curves», Graphics Gems,
 * 1990). Quita el temblor de la mano y deja unas pocas curvas en lugar de cientos de puntos.
 */
object AjusteCurvas {

    /** [puntos] son x, y, presión de cada punto, seguidos. */
    fun trazo(util: Util, color: Int, grosor: Float, puntos: FloatArray, tolerancia: Float): Trazo {
        val p = sinRepetidos(puntos)
        val n = p.size / 3
        if (n < 2) return Trazo(util, color, grosor, floatArrayOf(p[0], p[1]), floatArrayOf(p[2]))
        val a = Ajuste(DoubleArray(n) { p[it * 3].toDouble() }, DoubleArray(n) { p[it * 3 + 1].toDouble() }, (tolerancia * tolerancia).toDouble())
        a.ajustar()
        return Trazo(util, color, grosor, a.curva.toFloatArray(), FloatArray(a.cortes.size) { p[a.cortes[it] * 3 + 2] })
    }

    /** Dos puntos en el mismo sitio no tienen dirección: se queda el primero. */
    private fun sinRepetidos(p: FloatArray): FloatArray {
        val s = ArrayList<Float>(p.size)
        for (i in p.indices step 3) {
            if (s.isEmpty() || distancia(s[s.size - 3], s[s.size - 2], p[i], p[i + 1]) > 0.05f) {
                s.add(p[i]); s.add(p[i + 1]); s.add(p[i + 2])
            }
        }
        return s.toFloatArray()
    }

    private class Ajuste(val x: DoubleArray, val y: DoubleArray, val error: Double) {
        val curva = arrayListOf(x[0].toFloat(), y[0].toFloat())
        val cortes = arrayListOf(0)

        fun ajustar() {
            // Las esquinas (la punta de una «v») se respetan: cada tramo entre esquinas se ajusta por separado
            var desde = 0
            for (i in 1 until x.lastIndex) {
                if (esEsquina(i)) {
                    tramo(desde, i, tangente(desde, 1), tangente(i, -1))
                    desde = i
                }
            }
            tramo(desde, x.lastIndex, tangente(desde, 1), tangente(x.lastIndex, -1))
        }

        private fun esEsquina(i: Int): Boolean {
            val a = max(0, i - 2)
            val b = minOf(x.lastIndex, i + 2)
            val ux = x[i] - x[a]; val uy = y[i] - y[a]
            val vx = x[b] - x[i]; val vy = y[b] - y[i]
            val l = sqrt((ux * ux + uy * uy) * (vx * vx + vy * vy))
            if (l < 1e-9 || (ux * vx + uy * vy) / l > 0.0) return false
            // De varios puntos seguidos en la misma esquina, solo el más cerrado
            return cortes.last() != i - 1 && giro(i) >= giro(i - 1) && giro(i) >= giro(i + 1)
        }

        /** Cuánto se dobla el camino en [i]: 0 recto, 2 vuelta atrás. */
        private fun giro(i: Int): Double {
            if (i <= 0 || i >= x.lastIndex) return 0.0
            val ux = x[i] - x[i - 1]; val uy = y[i] - y[i - 1]
            val vx = x[i + 1] - x[i]; val vy = y[i + 1] - y[i]
            val l = sqrt((ux * ux + uy * uy) * (vx * vx + vy * vy))
            return if (l < 1e-9) 0.0 else 1 - (ux * vx + uy * vy) / l
        }

        private fun tangente(i: Int, sentido: Int): DoubleArray {
            val j = (i + 2 * sentido).coerceIn(0, x.lastIndex)
            return unitario(x[j] - x[i], y[j] - y[i]) ?: unitario(x[i + sentido] - x[i], y[i + sentido] - y[i])!!
        }

        private fun unitario(dx: Double, dy: Double): DoubleArray? {
            val l = sqrt(dx * dx + dy * dy)
            return if (l < 1e-9) null else doubleArrayOf(dx / l, dy / l)
        }

        private fun tramo(a: Int, b: Int, ta: DoubleArray, tb: DoubleArray) {
            if (b - a == 1) {
                val d = dist(a, b) / 3
                poner(doubleArrayOf(x[a], y[a], x[a] + ta[0] * d, y[a] + ta[1] * d, x[b] + tb[0] * d, y[b] + tb[1] * d, x[b], y[b]), b)
                return
            }
            var u = porLongitud(a, b)
            var bez = minimosCuadrados(a, b, u, ta, tb)
            var (peor, corte) = desvio(a, b, bez, u)
            if (peor < error) return poner(bez, b)
            if (peor < error * 16) {
                repeat(4) {
                    u = DoubleArray(u.size) { i -> newton(bez, x[a + i], y[a + i], u[i]) }
                    bez = minimosCuadrados(a, b, u, ta, tb)
                    val r = desvio(a, b, bez, u)
                    peor = r.first
                    corte = r.second
                    if (peor < error) return poner(bez, b)
                }
            }
            // No cabe en una curva: se parte por donde más se separa, con la misma dirección a los dos lados
            val t = unitario(x[corte - 1] - x[corte + 1], y[corte - 1] - y[corte + 1]) ?: tangente(corte, -1)
            tramo(a, corte, ta, t)
            tramo(corte, b, doubleArrayOf(-t[0], -t[1]), tb)
        }

        private fun poner(b: DoubleArray, fin: Int) {
            for (i in 2..7) curva.add(b[i].toFloat())
            cortes.add(fin)
        }

        private fun dist(i: Int, j: Int): Double = sqrt((x[i] - x[j]) * (x[i] - x[j]) + (y[i] - y[j]) * (y[i] - y[j]))

        private fun porLongitud(a: Int, b: Int): DoubleArray {
            val u = DoubleArray(b - a + 1)
            for (i in 1..b - a) u[i] = u[i - 1] + dist(a + i - 1, a + i)
            val total = u.last()
            return DoubleArray(u.size) { u[it] / total }
        }

        private fun minimosCuadrados(a: Int, b: Int, u: DoubleArray, ta: DoubleArray, tb: DoubleArray): DoubleArray {
            var c00 = 0.0; var c01 = 0.0; var c11 = 0.0; var x0 = 0.0; var x1 = 0.0
            for (i in u.indices) {
                val t = u[i]; val s = 1 - t
                val b0 = s * s * s; val b1 = 3 * t * s * s; val b2 = 3 * t * t * s; val b3 = t * t * t
                val a0x = ta[0] * b1; val a0y = ta[1] * b1
                val a1x = tb[0] * b2; val a1y = tb[1] * b2
                c00 += a0x * a0x + a0y * a0y
                c01 += a0x * a1x + a0y * a1y
                c11 += a1x * a1x + a1y * a1y
                val dx = x[a + i] - (x[a] * (b0 + b1) + x[b] * (b2 + b3))
                val dy = y[a + i] - (y[a] * (b0 + b1) + y[b] * (b2 + b3))
                x0 += a0x * dx + a0y * dy
                x1 += a1x * dx + a1y * dy
            }
            val det = c00 * c11 - c01 * c01
            val largo = dist(a, b)
            var da = if (abs(det) < 1e-12) 0.0 else (x0 * c11 - x1 * c01) / det
            var db = if (abs(det) < 1e-12) 0.0 else (c00 * x1 - c01 * x0) / det
            // Longitudes sin sentido (los puntos no bastan para calcularlas): un tercio de la cuerda
            if (da < 1e-6 * largo || db < 1e-6 * largo || da > 4 * max(largo, 1.0) || db > 4 * max(largo, 1.0)) {
                da = largo / 3
                db = largo / 3
            }
            return doubleArrayOf(x[a], y[a], x[a] + ta[0] * da, y[a] + ta[1] * da, x[b] + tb[0] * db, y[b] + tb[1] * db, x[b], y[b])
        }

        /** La mayor separación (al cuadrado) entre los puntos y la curva, y en qué punto está. */
        private fun desvio(a: Int, b: Int, bez: DoubleArray, u: DoubleArray): Pair<Double, Int> {
            var peor = 0.0
            var donde = (a + b) / 2
            for (i in 1 until u.lastIndex) {
                val dx = punto(bez, 0, u[i]) - x[a + i]
                val dy = punto(bez, 1, u[i]) - y[a + i]
                val d = dx * dx + dy * dy
                if (d > peor) { peor = d; donde = a + i }
            }
            return peor to donde
        }

        private fun punto(b: DoubleArray, eje: Int, t: Double): Double {
            val s = 1 - t
            return s * s * s * b[eje] + 3 * s * s * t * b[eje + 2] + 3 * s * t * t * b[eje + 4] + t * t * t * b[eje + 6]
        }

        /** Un paso de Newton hacia el punto de la curva más cercano a (px, py). */
        private fun newton(b: DoubleArray, px: Double, py: Double, t: Double): Double {
            val s = 1 - t
            fun d1(e: Int) = 3 * (s * s * (b[e + 2] - b[e]) + 2 * s * t * (b[e + 4] - b[e + 2]) + t * t * (b[e + 6] - b[e + 4]))
            fun d2(e: Int) = 6 * (s * (b[e + 4] - 2 * b[e + 2] + b[e]) + t * (b[e + 6] - 2 * b[e + 4] + b[e + 2]))
            val dx = punto(b, 0, t) - px
            val dy = punto(b, 1, t) - py
            val den = d1(0) * d1(0) + d1(1) * d1(1) + dx * d2(0) + dy * d2(1)
            if (abs(den) < 1e-12) return t
            return (t - (dx * d1(0) + dy * d1(1)) / den).coerceIn(0.0, 1.0)
        }
    }
}

private fun distancia(ax: Float, ay: Float, bx: Float, by: Float): Float = sqrt((ax - bx) * (ax - bx) + (ay - by) * (ay - by))

private fun distanciaASegmento(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = bx - ax
    val dy = by - ay
    val l2 = dx * dx + dy * dy
    val t = if (l2 == 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / l2).coerceIn(0f, 1f)
    return distancia(px, py, ax + t * dx, ay + t * dy)
}
