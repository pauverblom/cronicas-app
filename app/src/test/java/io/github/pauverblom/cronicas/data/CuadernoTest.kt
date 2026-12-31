package io.github.pauverblom.cronicas.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CuadernoTest {
    private val h = "ab".repeat(32)
    private fun raya(y0: Float, y1: Float = y0 + 20f) = AjusteCurvas.trazo(Util.PLUMA, 0xFF102030.toInt(), 4f, floatArrayOf(100f, y0, 0.5f, 200f, (y0 + y1) / 2, 0.5f, 300f, y1, 0.5f), 1f)

    /** Dónde queda cada trazo contando desde el principio de la nota. */
    private fun alturas(hojas: List<Hoja>): List<Float> {
        var y = 0f
        return hojas.flatMap { hoja -> hoja.trazos.map { it.curva[1] + y }.also { y += hoja.alto } }
    }

    @Test
    fun unaNotaCortaEsUnaPaginaYSeGuardaIgual() {
        val t = Tinta(Papel.RAYAS, listOf(raya(100f), raya(900f)))
        val hojas = paginar(t, emptyList())
        assertEquals(1, hojas.size)
        assertEquals(t.codificar(), juntar(Papel.RAYAS, hojas).first.codificar())
    }

    @Test
    fun unaNotaLargaDeAntesSeParteSinPerderNada() {
        // Renglones cada 40, y uno cruza justo por donde cabría la página
        val t = Tinta(Papel.RAYAS, (0 until 100).map { raya(30f + it * 40, 55f + it * 40) })
        val hojas = paginar(t, emptyList())
        assertTrue("${hojas.size}", hojas.size in 3..4)
        assertEquals(100, hojas.sumOf { it.trazos.size })
        for (hoja in hojas) for (x in hoja.trazos) assertTrue("${x.recorrido} en ${hoja.alto}", x.recorrido.start >= -1f && x.recorrido.endInclusive <= hoja.alto + 4f)
    }

    @Test
    fun loQueNoCabeEnUnaPaginaSigueEntero() {
        val t = Tinta(Papel.LISO, listOf(raya(100f), raya(300f, 4000f), raya(4100f)))
        val hojas = paginar(t, emptyList())
        assertEquals(3, hojas.sumOf { it.trazos.size })
        for (hoja in hojas) for (x in hoja.trazos) assertTrue(x.recorrido.endInclusive <= hoja.alto + 4f)
    }

    @Test
    fun paginasNotitasYFotosVuelvenIgual() {
        val foto = ImagenNota(h, 100, 100).en(500f, 200f, 300f, 0f)
        val hojas = listOf(
            Hoja(trazos = listOf(raya(100f)), notitas = listOf(Notita(10f, 20f, "trampa: CD 15\ny «ñ»"))),
            Hoja(), Hoja(alto = 1800f, trazos = listOf(raya(1700f)), imagenes = listOf(foto)), Hoja()
        )
        val (tinta, fotos) = juntar(Papel.CUADRICULA, hojas)
        val vuelta = paginar(Tinta.leer(tinta.codificar())!!, ImagenNota.leer(ImagenNota.escribir(fotos)))
        assertEquals(hojas.map { it.alto }, vuelta.map { it.alto })
        assertEquals(hojas.map { it.trazos.size }, vuelta.map { it.trazos.size })
        assertEquals(hojas[0].notitas, vuelta[0].notitas)
        assertEquals(200f, vuelta[2].imagenes.single().sitio!!.y, 0.5f)
        assertEquals(1700f, vuelta[2].trazos.single().curva[1], 0.5f)
        // Guardarla otra vez sin tocarla no la mueve
        assertEquals(alturas(vuelta), alturas(paginar(Tinta.leer(juntar(Papel.CUADRICULA, vuelta).first.codificar())!!, emptyList())))
    }
}
