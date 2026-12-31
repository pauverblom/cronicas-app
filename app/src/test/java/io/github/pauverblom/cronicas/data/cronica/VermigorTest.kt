package io.github.pauverblom.cronicas.data.cronica

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VermigorTest {
    private val lugares = LUGARES.filter { it.mapa == Mapa.VERMIGOR }

    @Test
    fun cadaLugarTieneSuHexagono() {
        assertEquals(49, lugares.size)
        assertEquals(49, lugares.map { it.hex }.toSet().size)
        assertEquals("Los nombres identifican los lugares recolocados", LUGARES.size, LUGARES.map { it.nombre }.toSet().size)
        for (l in lugares) {
            assertEquals(l.nombre, Mapa.VERMIGOR, l.hex.mapa)
            assertTrue(l.nombre, distancia2(l.x, l.y, l.hex.x, l.hex.y) < 2f)
            assertNotNull(l.nombre, enMapa(l.hex)?.reino)
            // El Lacul Dragan es un lago, no un sitio
            if (l.nombre != "Lacul Dragan") assertNotNull(l.nombre, enMapa(l.hex)?.sitio)
        }
        assertEquals("Svarog", enMapa(lugares.first { it.nombre == "Slovovia" }.hex)?.reino)
    }

    @Test
    fun lasClavesCabenEnLasReglasYNoSeConfundenConLaMarca() {
        val permitida = Regex("^[0-9]{1,3},[0-9]{1,3}$")
        for (h in leyenda(Mapa.VERMIGOR).hexagonos.filter { it.existe }) {
            assertTrue(h.clave, permitida.matches(h.clave))
            assertEquals(h, Hex.deClave(h.clave))
            assertEquals(h, Hex.en(h.x, h.y, Mapa.VERMIGOR))
            // Así las descarta la 1.1.0, que solo conoce la Marca, en vez de pintarlas en otro sitio
            assertTrue(8.85 + h.k * 41.919 > Mapa.MARCA.ancho)
        }
        assertEquals(Mapa.MARCA, Hex.deClave("106,22")?.mapa)
        assertNull(Hex.deClave("300,22"))
        assertNull(Hex.deClave("590,22"))
    }

    @Test
    fun elMarcoNoSeToca() {
        assertFalse(Hex.en(100f, 100f, Mapa.VERMIGOR).existe)
        assertTrue(lugares.all { it.hex.existe })
        assertTrue(Hex(106, 22).existe)
    }

    @Test
    fun seNombraYSeGuardaComoLosDemas() {
        val golesh = lugares.first { it.nombre == "Golesh" }.hex
        val d = Diario(relatos = listOf(Relato("1", "Vermigor", "t", "x", golesh, 1, 1, 0, "", "")), campanas = mapOf("Vermigor" to -1))
        assertEquals("Golesh", d.nombreDe(golesh))
        assertEquals("Junto a Golesh", d.nombreDe(golesh.vecino(1)))
        assertEquals("Hexágono 40-3 de Vermigor", d.nombreDe(Hex(540, 3)))
        assertEquals(d.relatos, Diario.deJson(d.aJson()).relatos)
    }
}
