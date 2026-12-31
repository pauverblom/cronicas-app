package io.github.pauverblom.cronicas.data.cronica

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnElMapaTest {
    private fun nombres(q: String) = buscarEnMapa(q).map { it.nombre }

    @Test
    fun encuentraPorTipoEnSingularYPlural() {
        val ruinas = buscarEnMapa("ruinas").first()
        assertEquals("Ruinas", ruinas.nombre)
        assertTrue(ruinas.hexes.all { enMapa(it)?.sitio == "Ruinas" })
        assertEquals("Ciudad", nombres("ciudades").first())
        assertEquals("Torreón", nombres("TORREONES").first())
        assertEquals("Volcán", nombres("volcan").single())
        assertEquals("Visirtán", nombres("visirt").single())
        assertTrue("Río" in nombres("ríos"))
    }

    @Test
    fun encuentraUnTipoDentroDeUnReino() {
        for (q in listOf("ruinas en ofir", "Ofir ruinas")) {
            val r = buscarEnMapa(q).single()
            assertEquals("Ruinas en Ofir", r.nombre)
            assertTrue(r.hexes.size == 4 && r.hexes.all { enMapa(it)?.sitio == "Ruinas" && enMapa(it)?.reino == "Ofir" })
        }
        assertEquals("Pueblo en Marca del Este", nombres("pueblos de la marca del este").first())
    }

    @Test
    fun noEncuentraDeMas() {
        assertEquals(emptyList<String>(), nombres(""))
        assertEquals(emptyList<String>(), nombres("a"))
        assertEquals(emptyList<String>(), nombres("xyzzy"))
        assertEquals(emptyList<String>(), nombres("alta mar"))
        for (m in Mapa.entries) assertEquals("Cada conjunto sale una vez", conjuntos(m).size, conjuntos(m).map { it.clase to it.nombre }.toSet().size)
    }

    @Test
    fun buscaEnTodosLosMapasPrimeroEnElQueSeVe() {
        assertEquals("Svarog", nombres("svarog").single())
        val aqui = buscarEnMapa("ciudades", Mapa.VERMIGOR)
        assertEquals(listOf(Mapa.VERMIGOR, Mapa.MARCA), aqui.map { it.mapa }.distinct())
        val castillos = buscarEnMapa("castillos en svarog", Mapa.VERMIGOR).single()
        assertEquals("Castillo en Svarog", castillos.nombre)
        assertEquals(2, castillos.hexes.size)
        assertTrue(castillos.hexes.all { it.mapa == Mapa.VERMIGOR })
        assertTrue("Bosque de Hardyff" in nombres("bosques"))
        for (m in Mapa.entries) assertTrue(m.ejemplo, buscarEnMapa(m.ejemplo, m).isNotEmpty())
    }
}
