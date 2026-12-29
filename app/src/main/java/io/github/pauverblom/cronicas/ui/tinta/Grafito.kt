package io.github.pauverblom.cronicas.ui.tinta

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TileMode
import io.github.pauverblom.cronicas.ui.plataforma.dibujarMalla
import io.github.pauverblom.cronicas.ui.plataforma.imagenBlanca
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * El lápiz, como los pinceles de los programas de dibujo: no es una línea rellena, sino cientos de toques de la punta
 * seguidos, cada uno algo distinto y casi transparente, que dejan grafito en el grano del papel. Apretar o repasar
 * oscurece, y los huecos del papel se van llenando poco a poco.
 */

/** Los triángulos de unos cuantos toques, listos para pintar. */
class Malla(val posiciones: FloatArray, val textura: FloatArray, val colores: IntArray, val indices: ShortArray)

/** El grafito que deja un trazo de lápiz. Se le van dando los puntos por los que pasa, también mientras se dibuja. */
internal class Grafito(private val grosor: Float, private val color: Int) {
    private val ancha = grosor >= PUNTA_ANCHA
    private val lados = if (ancha) 12 else 5
    /** Fina: un polígono irregular. Ancha: además, un borde que se desvanece, y el centro. */
    private val vertices = if (ancha) lados * 2 + 1 else lados
    private val porToque = (if (ancha) lados * 3 else lados - 2) * 3
    private val paso = (grosor * if (ancha) 0.12f else 0.24f).coerceAtLeast(0.35f)

    private val cerradas = ArrayList<Malla>()
    private var posiciones = FloatArray(0)
    private var textura = FloatArray(0)
    private var colores = IntArray(0)
    private var enMalla = 0
    private var abierta: Malla? = null

    /** Toques dados hasta ahora. */
    var toques = 0
        private set
    private var x = 0f
    private var y = 0f
    private var presion = 0f
    private var empezado = false
    /** Lo que falta por recorrer hasta el siguiente toque. */
    private var falta = 0f

    fun seguir(nx: Float, ny: Float, p: Float) {
        if (!empezado) {
            empezado = true
            // Apoyar la punta deja marca aunque no se mueva
            repeat(3) { toque(nx, ny, p) }
            falta = paso
        } else {
            val dx = nx - x
            val dy = ny - y
            val largo = sqrt(dx * dx + dy * dy)
            var d = falta
            while (d <= largo) {
                val t = d / largo
                toque(x + dx * t, y + dy * t, presion + (p - presion) * t)
                d += paso
            }
            falta = d - largo
        }
        x = nx
        y = ny
        presion = p
    }

    private fun toque(cx: Float, cy: Float, p: Float) {
        if (enMalla == TOQUES_POR_MALLA) cerrarMalla()
        val v = enMalla * vertices
        if (posiciones.size < (v + vertices) * 2) {
            val n = minOf(maxOf(16, enMalla * 2), TOQUES_POR_MALLA) * vertices
            posiciones = posiciones.copyOf(n * 2)
            textura = textura.copyOf(n * 2)
            colores = colores.copyOf(n)
        }
        val n = toques++
        val radio = grosor / 2 * (0.72f + 0.45f * p) * (if (ancha) 0.95f + 0.1f * azar(n, 0) else 0.86f + 0.28f * azar(n, 0))
        val fuera = grosor * if (ancha) 0.015f else 0.09f
        val px = cx + (azar(n, 1) - 0.5f) * 2 * fuera
        val py = cy + (azar(n, 2) - 0.5f) * 2 * fuera
        val fuerza = (if (ancha) 0.05f + 0.34f * p.coerceIn(0f, 1f).pow(1.5f) else 0.14f + 0.72f * p.coerceIn(0f, 1f).pow(1.3f)) * (0.55f + 0.9f * azar(n, 3))
        val tono = (color and 0xFFFFFF) or ((fuerza.coerceAtMost(1f) * 255).toInt() shl 24)
        val giro = azar(n, 4) * 2 * PI.toFloat()
        for (i in 0 until lados) {
            val a = giro + i * 2 * PI.toFloat() / lados
            val r = radio * ((if (ancha) 0.92f else 0.8f) + (if (ancha) 0.12f else 0.4f) * azar(n, 5 + i))
            if (ancha) {
                vertice(v + i, px + cos(a) * r * 0.88f, py + sin(a) * r * 0.88f, tono)
                vertice(v + lados + i, px + cos(a) * r, py + sin(a) * r, color and 0xFFFFFF)
            } else vertice(v + i, px + cos(a) * r, py + sin(a) * r, tono)
        }
        if (ancha) vertice(v + lados * 2, px, py, tono)
        enMalla++
        abierta = null
    }

    /** La textura va fija a la página: es el grano del papel, y no se mueve con la punta. */
    private fun vertice(i: Int, vx: Float, vy: Float, c: Int) {
        posiciones[i * 2] = vx
        posiciones[i * 2 + 1] = vy
        textura[i * 2] = vx * GRANOS_POR_UNIDAD
        textura[i * 2 + 1] = vy * GRANOS_POR_UNIDAD
        colores[i] = c
    }

    private fun malla(): Malla {
        val indices = ShortArray(enMalla * porToque)
        var k = 0
        for (t in 0 until enMalla) {
            val v = t * vertices
            fun triangulo(a: Int, b: Int, c: Int) {
                indices[k++] = (v + a).toShort(); indices[k++] = (v + b).toShort(); indices[k++] = (v + c).toShort()
            }
            if (ancha) for (i in 0 until lados) {
                val j = (i + 1) % lados
                triangulo(lados * 2, i, j)
                triangulo(i, lados + i, lados + j)
                triangulo(i, lados + j, j)
            } else for (i in 1 until lados - 1) triangulo(0, i, i + 1)
        }
        val n = enMalla * vertices
        return Malla(posiciones.copyOf(n * 2), textura.copyOf(n * 2), colores.copyOf(n), indices)
    }

    private fun cerrarMalla() {
        cerradas.add(malla())
        enMalla = 0
        abierta = null
    }

    /** Ya no se le van a dar más puntos: suelta la memoria de trabajo. */
    fun terminar(): Grafito {
        if (enMalla > 0) cerrarMalla()
        posiciones = FloatArray(0)
        textura = FloatArray(0)
        colores = IntArray(0)
        return this
    }

    val mallas: List<Malla>
        get() = if (enMalla == 0) cerradas else cerradas + (abierta ?: malla().also { abierta = it })

    fun pintar(lienzo: Canvas) { for (m in mallas) lienzo.dibujarMalla(m, pinturaGrafito) }

    private companion object {
        const val PUNTA_ANCHA = 14f
        const val TOQUES_POR_MALLA = 512
    }
}

/** El grafito de un trazo entero: [p] son x, y, presión de cada punto. */
internal fun grafito(p: FloatArray, grosor: Float, color: Int): Grafito {
    val g = Grafito(grosor, color)
    for (i in p.indices step 3) g.seguir(p[i], p[i + 1], p[i + 2])
    return g.terminar()
}

/** Un número entre 0 y 1 que siempre es el mismo para el toque [n]: el trazo no cambia cada vez que se pinta. */
private fun azar(n: Int, cual: Int): Float {
    var h = n * 374761393 + cual * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFF) / 65535f
}

// ── El grano del papel ──

internal const val LADO_GRANO = 512
private const val GRANOS_POR_UNIDAD = 2f

private val pinturaGrafito: Paint by lazy {
    val imagen: ImageBitmap = imagenBlanca(LADO_GRANO, granoDelPapel())
    Paint().apply { shader = ImageShader(imagen, TileMode.Repeated, TileMode.Repeated) }
}

/**
 * Cuánto grafito coge cada punto del papel (0..255): las crestas mucho y los valles poco. Es un mosaico: por cada lado
 * sigue por el opuesto, sin costuras.
 */
internal fun granoDelPapel(): ByteArray {
    val altura = FloatArray(LADO_GRANO * LADO_GRANO)
    // Motas sueltas, el diente del papel y ondas más anchas; cada capa es ruido desenfocado con un radio y tiene su peso
    for ((c, capa) in listOf(0 to 0.45f, 1 to 0.8f, 3 to 0.45f).withIndex()) {
        val (radio, peso) = capa
        var ruido = FloatArray(altura.size) { azar(it, 40 + c) - 0.5f }
        if (radio > 0) repeat(2) { ruido = desenfocado(desenfocado(ruido, radio, 1), radio, LADO_GRANO) }
        var suma = 0f
        for (v in ruido) suma += v * v
        val desviacion = sqrt(suma / ruido.size)
        for (i in altura.indices) altura[i] += ruido[i] / desviacion * peso
    }
    return ByteArray(altura.size) { ((0.18f + 0.82f * suave(((altura[it] + 1.25f) / 2.6f).coerceIn(0f, 1f))) * 255).toInt().toByte() }
}

/** La media de cada punto con sus vecinos hasta [radio]; en horizontal con [salto] 1 y en vertical con el lado. */
private fun desenfocado(r: FloatArray, radio: Int, salto: Int): FloatArray {
    val n = LADO_GRANO
    return FloatArray(r.size) { i ->
        val x = i % n
        val y = i / n
        var s = 0f
        for (d in -radio..radio) s += if (salto == 1) r[y * n + (x + d + n) % n] else r[(y + d + n) % n * n + x]
        s / (2 * radio + 1)
    }
}

private fun suave(t: Float): Float = t * t * (3 - 2 * t)
