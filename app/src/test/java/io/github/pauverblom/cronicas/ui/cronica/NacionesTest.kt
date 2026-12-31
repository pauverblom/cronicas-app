package io.github.pauverblom.cronicas.ui.cronica

import io.github.pauverblom.cronicas.data.cronica.Clase
import io.github.pauverblom.cronicas.data.cronica.Hex
import io.github.pauverblom.cronicas.data.cronica.Mapa
import io.github.pauverblom.cronicas.data.cronica.conjuntos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NacionesTest {
    /** El vecino [Hex.vecino] es el que hay al cruzar el lado que une las puntas i e i + 1. */
    @Test
    fun elVecinoEstaAlOtroLado() {
        for (h in listOf(Hex(10, 20), Hex(11, 20), Hex(530, 20), Hex(531, 20))) for (i in 0..5) {
            val (ax, ay) = PUNTAS[i]
            val (bx, by) = PUNTAS[(i + 1) % 6]
            assertEquals("$h, lado $i", Hex.en(h.x + ax + bx, h.y + ay + by, h.mapa), h.vecino(i))
        }
    }

    @Test
    fun dosNacionesVecinasNoCompartenColor() = Mapa.entries.forEach { mapa ->
        val naciones = conjuntos(mapa).filter { it.clase == Clase.REINO }.map { Nacion(it.nombre, it.hexes) }
        assertTrue(naciones.all { it.centro in it.hexes })
        val color = colorear(naciones).toMap()
        assertEquals(naciones.size, color.size)
        val duena = naciones.flatMap { n -> n.hexes.map { it to n } }.toMap()
        for ((h, n) in duena) for (i in 0..5) {
            val otra = duena[h.vecino(i)] ?: continue
            if (otra != n) assertNotEquals("${n.nombre} y ${otra.nombre}", color[n], color[otra])
        }
    }
}
