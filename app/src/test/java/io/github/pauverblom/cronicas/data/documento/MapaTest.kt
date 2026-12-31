package io.github.pauverblom.cronicas.data.documento

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapaTest {
    @Test
    fun distancias() {
        assertEquals("1 casilla · 1,5 m", Mapa.distancia(1, 0))
        assertEquals("1 casilla · 1,5 m", Mapa.distancia(-1, 1))
        assertEquals("4 casillas · 6 m", Mapa.distancia(0, -4))
        assertEquals("5 casillas · 7,5 m", Mapa.distancia(3, 4))
        assertEquals("0 casillas · 0 m", Mapa.distancia(0, 0))
    }

    @Test
    fun dosFichasNoCaenEnLaMismaCasilla() {
        assertEquals(5 to 5, Mapa.libre(5, 5, emptySet()))
        val (x, y) = Mapa.libre(5, 5, setOf(5 to 5))
        assertEquals(1, Mapa.casillas(x - 5, y - 5))
        // Fuera del mapa, al borde
        assertEquals(0 to Mapa.ALTO - 1, Mapa.libre(-3, 99, emptySet()))
        val lleno = (0 until Mapa.ANCHO).flatMap { i -> (0 until Mapa.ALTO).map { i to it } }.toSet()
        assertEquals(2 to 2, Mapa.libre(2, 2, lleno))
        assertTrue(Mapa.libre(0, 0, setOf(0 to 0)) != 0 to 0)
    }

    @Test
    fun lasCopiasCogenElPrimerNumeroLibre() {
        assertEquals("Ghoul", nombreCopia("Ghoul", emptyList()))
        assertEquals("Ghoul 3", nombreCopia("Ghoul", listOf("Ghoul", "Ghoul 2", "Ghoul 4")))
    }
}
