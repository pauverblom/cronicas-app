package io.github.pauverblom.cronicas.data.cronica

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LeyendaTest {

    /** Mirados uno a uno en el mapa. Los últimos están al final de los datos: si faltara una letra, se descolocarían. */
    @Test
    fun diceLoQueDibujaElMapa() {
        assertEquals("Metrópoli", enMapa(Hex(107, 59))?.sitio)
        assertEquals("Mina", enMapa(Hex(110, 68))?.sitio)
        assertEquals(EnMapa("Puente", "Llanura", listOf("Río"), "Marca del Oeste"), enMapa(Hex(93, 59)))
        assertEquals("Volcán", enMapa(Hex(205, 118))?.terreno)
        assertEquals("Meseta", enMapa(Hex(205, 131))?.terreno)
        assertNull(enMapa(Hex(-1, 5)))
        assertNull(enMapa(Hex(400, 5)))
    }

    /** Los lugares los situó Jorge a mano, y los iconos salen de la imagen: tienen que caer juntos. */
    @Test
    fun losLugaresConNombreTienenSuIcono() {
        val puntos = LUGARES.filter { !it.region }
        assertTrue(puntos.count { enMapa(it.hex)?.sitio != null } >= puntos.size - 1)
    }

    @Test
    fun diceDeQueReinoEs() {
        fun de(lugar: String) = enMapa(LUGARES.first { it.nombre == lugar }.hex)?.reino
        assertEquals("Marca del Este", de("Robleda"))
        assertEquals("Marca del Oeste", de("Marvalar"))
        assertEquals("Las Frondas de los Medianos", de("Casa Pomar"))
        assertEquals("Ungoloz", de("Augelmir"))
        val reinos = (0..247).flatMap { k -> (0..146).mapNotNull { enMapa(Hex(k, it))?.reino } }.toSet()
        assertTrue(reinos.containsAll(ESCUDOS.keys))
        assertNull("En el mar", enMapa(Hex(0, 60))?.reino)
    }

    @Test
    fun cubreElMapaEntero() {
        val hexes = (0..247).flatMap { k -> (0..146).mapNotNull { Hex.deClave("$k,$it") } }
        assertTrue(hexes.count { enMapa(it) == null } < hexes.size / 100)
    }
}
