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
        assertEquals("Cada conjunto sale una vez", CONJUNTOS.size, CONJUNTOS.map { it.clase to it.nombre }.toSet().size)
    }
}
