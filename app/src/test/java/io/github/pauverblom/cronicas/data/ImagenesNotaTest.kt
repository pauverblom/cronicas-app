package io.github.pauverblom.cronicas.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImagenesNotaTest {
    private val h = "ab".repeat(32)
    private val foto = ImagenNota(h, 800, 400).en(500f, 600f, 400f, 0f)

    @Test
    fun elSitioSeGuardaYSeLee() {
        val lista = listOf(ImagenNota(h, 800, 600), foto.en(123.4f, 700f, 321.5f, 47.3f))
        assertEquals(lista, ImagenNota.leer(ImagenNota.escribir(lista)))
        // Sin sitio, el texto es el de siempre: dos dispositivos que reciben la misma imagen hacen la misma nota
        assertEquals("$h:800:600", ImagenNota.escribir(lista.take(1)))
    }

    @Test
    fun lasVersionesAnterioresSiguenLeyendoLaImagen() {
        // Así la leía la 0.8.1: los tres primeros campos
        val campos = ImagenNota.escribir(listOf(foto)).split(':')
        assertEquals(listOf(h, "800", "400"), campos.take(3))
    }

    @Test
    fun unSitioIlegibleNoPierdeLaImagen() {
        for (mal in listOf("$h:800:400:1:2", "$h:800:400:a:b:c:d", "$h:800:400:1:2:0:0", "$h:800:400:1:2:-5:0"))
            assertNull(ImagenNota.leer(mal).single().sitio)
    }

    @Test
    fun sinSitioVanUnaDebajoDeOtraATodoElAncho() {
        val (a, b, c) = listOf(ImagenNota(h, 1000, 500), foto, ImagenNota(h, 500, 500)).colocadas()
        assertArrayEquals(floatArrayOf(0f, 0f, 1000f, 500f), a.limites, 0.1f)
        assertEquals(foto, b)
        assertArrayEquals(floatArrayOf(0f, 500f, 1000f, 1500f), c.limites, 0.1f)
    }

    @Test
    fun giradaOcupaYSeTocaDondeSeVe() {
        val g = foto.en(500f, 600f, 400f, 90f)
        assertArrayEquals(floatArrayOf(400f, 400f, 600f, 800f), g.limites, 0.1f)
        assertTrue(g.contiene(500f, 790f))
        assertFalse(g.contiene(690f, 600f))
        // La esquina de arriba a la izquierda pasa a la derecha
        assertEquals(600f, g.esquinas[0], 0.1f)
        assertEquals(400f, g.esquinas[1], 0.1f)
    }

    @Test
    fun estirarDejaQuietaLaEsquinaDeEnfrente() {
        for (giro in listOf(0f, 30f, 200f)) for (i in 0..3) {
            val f = foto.en(500f, 600f, 400f, giro)
            val e = f.esquinas
            val o = (i + 2) % 4
            // El doble de lejos de la esquina de enfrente
            val g = f.estirada(i, 2 * e[i * 2] - e[o * 2], 2 * e[i * 2 + 1] - e[o * 2 + 1])
            assertEquals(800f, g.sitio!!.ancho, 0.5f)
            assertEquals(e[o * 2], g.esquinas[o * 2], 0.5f)
            assertEquals(e[o * 2 + 1], g.esquinas[o * 2 + 1], 0.5f)
        }
    }

    @Test
    fun dosDedosAmplianAlrededorDeSuCentro() {
        val g = foto.transformada(10f, 0f, 2f, 90f, 300f, 600f)
        // El centro estaba 200 a la derecha de los dedos: ahora, 400 por debajo, más el arrastre
        assertEquals(310f, g.sitio!!.x, 0.1f)
        assertEquals(1000f, g.sitio!!.y, 0.1f)
        assertEquals(800f, g.sitio!!.ancho, 0.1f)
        assertEquals(90f, g.sitio!!.giro, 0.1f)
    }

    @Test
    fun noSePierdeFueraDeLaPaginaNiSeHaceInvisible() {
        val g = foto.transformada(-9000f, -9000f, 0.0001f, 0f, 500f, 600f).sitio!!
        assertEquals(0f, g.x, 0f)
        assertEquals(0f, g.y, 0f)
        assertTrue(g.ancho >= 60f)
        assertTrue(foto.estirada(2, -5000f, -5000f).sitio!!.ancho >= 60f)
        assertEquals(0f, foto.en(500f, 600f, 400f, 357f).enderezada().sitio!!.giro, 0f)
        assertEquals(350f, foto.en(500f, 600f, 400f, 350f).enderezada().sitio!!.giro, 0f)
    }
}
