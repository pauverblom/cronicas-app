package io.github.pauverblom.cronicas.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionesTest {
    @Test
    fun codigoComoLaPublicacion() {
        assertEquals(505L, Versiones.codigo("v0.5.5"))
        assertEquals(10203L, Versiones.codigo("v1.2.3"))
        assertEquals(10203L, Versiones.codigo("1.2.3"))
        assertEquals(9999L, Versiones.codigo("v0.99.99"))
        // Más nueva aunque el número de parche baje
        assert(Versiones.codigo("v0.6.0")!! > Versiones.codigo("v0.5.12")!!)
        assertNull(Versiones.codigo("v0.5"))
        assertNull(Versiones.codigo("v0.5.100"))
        assertNull(Versiones.codigo("latest"))
    }

    @Test
    fun notasSinMarkdown() {
        val md = "Three changes:\r\n\r\n- **Ammo.** A counter.\r\n- **Notes.** Drag them.\r\n\r\n" +
            "**Full Changelog**: https://github.com/pauverblom/cronicas-app/compare/v0.5.4...v0.5.5"
        assertEquals("Three changes:\n\n• Ammo. A counter.\n• Notes. Drag them.", Versiones.notasEnTexto(md))
        assertEquals("", Versiones.notasEnTexto("**Full Changelog**: https://example.com"))
    }

    @Test
    fun historialOrdenadoYConEtiquetasValidas() {
        val codigos = Novedades.lista.map { Versiones.codigo(it.version) }
        assertTrue("Todas las versiones del historial tienen forma X.Y.Z", codigos.all { it != null })
        assertEquals("La más reciente va primero", codigos.sortedByDescending { it }, codigos)
    }

    @Test
    fun novedadesDesdeLaUltimaVista() {
        val l = Novedades.lista
        assertEquals(emptyList<Novedad>(), Novedades.desde(l[0].version))
        assertEquals(l.take(2), Novedades.desde(l[2].version))
        assertEquals(l.take(1), Novedades.desde(null))
        assertEquals(l.take(1), Novedades.desde("9.9.9"))
    }
}
