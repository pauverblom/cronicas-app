package io.github.pauverblom.cronicas.ui.tinta

import io.github.pauverblom.cronicas.data.PaginaPdf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Qué páginas de un PDF se pintan y cuáles se conservan. Una copia es aquí solo su ancho. */
class CachePdfTest {
    private val paginas: List<PaginaPdf?> = List(200) { PaginaPdf("h", it) }
    private fun cache(borradores: Long = 40L * 400, nitidas: Long = 13_000) = CachePdf<Int>({ it.toLong() }, { it }, borradores, nitidas)
    private fun en(i: Int, ancho: Int = 1000) = VistaPdf(paginas, i, i, ancho)

    /** Pinta hasta que no falta nada, o [n] veces; devuelve lo pintado. */
    private fun CachePdf<Int>.llenar(v: VistaPdf, n: Int = 500): List<PedidoPdf> {
        val hechos = ArrayList<PedidoPdf>()
        while (hechos.size < n) { val p = siguiente(v) ?: break; guardar(p, p.ancho, v); hechos.add(p) }
        assertTrue("No acaba nunca", hechos.size < 500)
        return hechos
    }

    @Test
    fun primeroQueSeVeaAlgo() {
        val hechos = cache().llenar(en(50))
        assertEquals(PedidoPdf(PaginaPdf("h", 50), ANCHO_BORRADOR), hechos[0])
        // La que se lee, antes que las copias lejanas
        assertTrue(hechos.indexOf(PedidoPdf(PaginaPdf("h", 50), 1000)) <= 3)
        // Más por delante que por detrás
        assertTrue(hechos.any { it.pagina.numero == 62 })
        assertFalse(hechos.any { it.pagina.numero == 44 })
        assertEquals(hechos.size, hechos.distinct().size)
    }

    @Test
    fun haciaAtrasPreparaLasDeAtras() {
        val c = cache()
        c.siguiente(en(100))
        c.siguiente(en(99))
        val hechos = c.llenar(en(99))
        assertTrue(hechos.any { it.pagina.numero == 87 })
        assertFalse(hechos.any { it.pagina.numero == 106 })
    }

    @Test
    fun alPasarDeprisaSiempreHayAlgo() {
        val c = cache()
        c.llenar(en(0))
        // Cada página da tiempo a pintar dos cosas; ida y vuelta
        for (i in (1..40) + (39 downTo 20)) {
            assertNotNull("Página $i en blanco", c[PaginaPdf("h", i)])
            c.llenar(en(i), 2)
        }
    }

    @Test
    fun noPasaDelLimiteNiRepite() {
        val c = cache()
        for (i in 0..199) {
            c.llenar(en(i))
            assertTrue("${c.bytes}", c.bytes <= 40L * 400 + 13_000)
            assertNull(c.siguiente(en(i)))
        }
        // Las recién leídas siguen; las del principio, no
        assertEquals(1000, c[PaginaPdf("h", 195)])
        assertNull(c[PaginaPdf("h", 3)])
        // Aunque el límite sea ridículo, lo que se pide se queda: si no, se pintaría sin parar
        cache(0, 0).llenar(en(50))
    }

    @Test
    fun alAmpliarLlegaUnaMasNitida() {
        val c = cache()
        c.llenar(en(5))
        val p = c.siguiente(en(5, 2400))
        assertEquals(PedidoPdf(PaginaPdf("h", 5), 2400, mejora = true), p)
        c.llenar(en(5, 2400))
        assertEquals(2400, c[PaginaPdf("h", 5)])
        // Al alejarse se queda la que hay
        assertNull(c.siguiente(en(5)))
    }

    @Test
    fun loQueNoSePuedePintarNoSeRepite() {
        val c = cache()
        val v = VistaPdf(listOf(PaginaPdf("h", 0), null), 0, 1, 1000)
        c.guardar(c.siguiente(v)!!, null, v)
        assertNull(c.siguiente(v))
        c.reintentar()
        assertNotNull(c.siguiente(v))
    }

    @Test
    fun sinMemoriaSoloQuedaLoQueSeVe() {
        val c = cache()
        c.llenar(en(50))
        c.soltar(en(50))
        assertEquals(1400L, c.bytes)
        c.soltar(null)
        assertEquals(0L, c.bytes)
    }
}
