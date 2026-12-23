package io.github.pauverblom.cronicas.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

class TintaTest {

    private fun puntos(n: Int, f: (Float) -> Pair<Float, Float>): FloatArray =
        (0 until n).flatMap { i -> f(i / (n - 1f)).let { (x, y) -> listOf(x, y, 0.5f) } }.toFloatArray()

    private fun ajustar(p: FloatArray, tolerancia: Float = 1f) = AjusteCurvas.trazo(Util.PLUMA, 0xFF102030.toInt(), 4.5f, p, tolerancia)

    /** Lo más que se separa un punto de los originales de la línea dibujada (de sus segmentos, no solo de sus puntos). */
    private fun separacion(p: FloatArray, t: Trazo): Float = (p.indices step 3).maxOf { i ->
        (0 until t.puntos.size - 3 step 3).minOf { j ->
            val (ax, ay) = t.puntos[j] to t.puntos[j + 1]
            val (dx, dy) = t.puntos[j + 3] - ax to t.puntos[j + 4] - ay
            val u = (((p[i] - ax) * dx + (p[i + 1] - ay) * dy) / (dx * dx + dy * dy).coerceAtLeast(1e-6f)).coerceIn(0f, 1f)
            hypot(p[i] - ax - u * dx, p[i + 1] - ay - u * dy)
        }
    }

    @Test
    fun unCirculoSonPocasCurvasYNoSeSepara() {
        val p = puntos(200) { t -> (500 + 100 * cos(2 * PI * t)).toFloat() to (500 + 100 * sin(2 * PI * t)).toFloat() }
        val t = ajustar(p)
        assertTrue("curvas: ${t.curvas}", t.curvas in 2..12)
        assertTrue("separación: ${separacion(p, t)}", separacion(p, t) < 1.5f)
        assertEquals(t.curvas + 1, t.presion.size)
    }

    @Test
    fun laPuntaDeUnaUveNoSeRedondea() {
        val p = puntos(41) { t -> 100 + 200 * t to (if (t < 0.5f) 100 + 400 * t else 500 - 400 * t) }
        val t = ajustar(p)
        val punta = (t.puntos.indices step 3).minOf { hypot(t.puntos[it] - 200, t.puntos[it + 1] - 300) }
        assertTrue("punta a $punta", punta < 1f)
    }

    @Test
    fun trazosRarosNoFallan() {
        assertEquals(0, ajustar(floatArrayOf(5f, 5f, 0.5f)).curvas)
        assertEquals(0, ajustar(floatArrayOf(5f, 5f, 0.5f, 5f, 5f, 0.6f)).curvas)
        assertEquals(1, ajustar(floatArrayOf(5f, 5f, 0.5f, 9f, 5f, 0.6f)).curvas)
        val azar = Random(1)
        repeat(300) {
            val p = FloatArray(3 * azar.nextInt(1, 80)) { azar.nextFloat() * if (azar.nextBoolean()) 1000 else 3 }
            val t = ajustar(p, 0.3f)
            assertTrue(t.curva.all { it.isFinite() })
            assertTrue(t.puntos.all { it.isFinite() })
        }
    }

    @Test
    fun guardarYLeerDaLoMismo() {
        val azar = Random(2)
        val trazos = List(40) { i ->
            AjusteCurvas.trazo(Util.entries[i % 3], azar.nextInt(), 2.5f + i, FloatArray(60) { k -> if (k % 3 == 2) azar.nextFloat() else azar.nextFloat() * 1000 - 20 }, 1f)
        }
        val texto = Tinta(Papel.PUNTOS, trazos).codificar()
        val leida = Tinta.leer(texto)!!
        assertEquals(Papel.PUNTOS, leida.papel)
        assertEquals(40, leida.trazos.size)
        trazos.zip(leida.trazos).forEach { (a, b) ->
            assertEquals(a.util, b.util)
            assertEquals(a.color, b.color)
            assertArrayEquals(a.curva, b.curva, 0.051f)
            assertArrayEquals(a.presion, b.presion, 0.003f)
        }
        // Volver a guardarla no la cambia: si no, cada apertura parecería un cambio que sincronizar
        assertEquals(texto, leida.codificar())
    }

    @Test
    fun unaPaginaEscritaCabeDeSobra() {
        // Unas 600 letras, cada una un trazo de 40 puntos
        val trazos = List(600) { i ->
            val x = 30f + i % 30 * 31
            val y = 60f + i / 30 * 60
            ajustar(puntos(40) { t -> x + 20 * t + 6 * sin(9 * t) to y + 18 * cos(7 * t) }, 0.8f)
        }
        val largo = Tinta(trazos = trazos).codificar().length
        assertTrue("ocupa $largo", largo < 70_000)
    }

    @Test
    fun loIlegibleNoSeTomaPorVacio() {
        assertNull(Tinta.leer("esto no es tinta"))
        assertNull(Tinta.leer("/w=="))
        assertEquals("", Tinta().codificar())
        assertEquals(0, Tinta.leer("")!!.trazos.size)
    }

    @Test
    fun laGomaTocaSoloLoQueCruza() {
        val t = ajustar(puntos(20) { 100 + 200 * it to 100f })
        assertTrue(t.toca(200f, 50f, 200f, 150f, 6f))
        assertFalse(t.toca(200f, 130f, 300f, 130f, 6f))
    }

    @Test
    fun soloSeAceptanHashesDeVerdad() {
        val h = "ab".repeat(32)
        val i = ImagenNota(h, 800, 600)
        assertEquals(listOf(i), ImagenNota.leer(ImagenNota.escribir(listOf(i))))
        assertEquals(emptyList<ImagenNota>(), ImagenNota.leer("../../databases/x:1:1;$h:0:5;$h"))
        assertEquals(emptyList<ImagenNota>(), ImagenNota.leer(""))
    }
}
