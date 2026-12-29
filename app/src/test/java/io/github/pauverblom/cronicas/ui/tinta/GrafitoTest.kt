package io.github.pauverblom.cronicas.ui.tinta

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GrafitoTest {
    private val linea = FloatArray(300) { if (it % 3 == 0) it * 1f else if (it % 3 == 1) 50f else 0.5f }

    private fun opacidad(g: Grafito) = g.mallas.flatMap { m -> m.colores.map { it ushr 24 } }.average()

    @Test
    fun elTrazoEnMarchaEsIgualQueElTerminado() {
        for (grosor in listOf(0.5f, 5f, 80f, 500f)) {
            val vivo = Grafito(grosor, 0xFF102030.toInt())
            for (i in linea.indices step 3) { vivo.seguir(linea[i], linea[i + 1], linea[i + 2]); vivo.mallas }
            val fin = grafito(linea, grosor, 0xFF102030.toInt())
            assertEquals(vivo.mallas.size, fin.mallas.size)
            vivo.mallas.zip(fin.mallas).forEach { (a, b) ->
                assertArrayEquals(a.posiciones, b.posiciones, 0f)
                assertArrayEquals(a.colores, b.colores)
                assertArrayEquals(a.indices, b.indices)
            }
        }
    }

    @Test
    fun losToquesNoDependenDeCuantosPuntosHaya() {
        val pocos = grafito(floatArrayOf(0f, 50f, 0.5f, 297f, 50f, 0.5f), 5f, 0)
        assertEquals(pocos.toques.toFloat(), grafito(linea, 5f, 0).toques.toFloat(), 2f)
    }

    @Test
    fun apretarOscurece() {
        fun con(p: Float) = opacidad(grafito(floatArrayOf(0f, 0f, p, 300f, 0f, p), 5f, 0))
        assertTrue(con(0.9f) > con(0.2f) * 2)
    }

    @Test
    fun losIndicesSonValidos() {
        for (g in listOf(grafito(linea, 5f, 0), grafito(linea, 60f, 0))) for (m in g.mallas) {
            assertEquals(m.colores.size * 2, m.posiciones.size)
            assertEquals(m.posiciones.size, m.textura.size)
            assertTrue(m.indices.all { it in 0 until m.colores.size })
        }
        assertTrue("un punto deja marca", grafito(floatArrayOf(1f, 1f, 0.5f), 5f, 0).toques > 0)
    }

    @Test
    fun elGranoTieneCrestasYValles() {
        val g = granoDelPapel().map { it.toInt() and 0xFF }
        assertTrue(g.count { it < 60 } > g.size / 10)
        assertTrue(g.count { it > 195 } > g.size / 10)
    }
}
