package io.github.pauverblom.cronicas.ui.tinta

import io.github.pauverblom.cronicas.data.Nota
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EstucheTest {
    private val deFabrica = Estuche.escribir()

    @After
    fun dejarComoEstaba() = Estuche.leer(deFabrica)

    @Test
    fun cambiarUnColorDeLaPaletaCambiaElQueSeUsa() {
        val verde = 0xFF00FF00.toInt()
        Estuche.ponerColor(Herramienta.PLUMA, COLORES_TINTA[2])
        Estuche.cambiarColor(Herramienta.LAPIZ, 2, verde)
        assertEquals(verde, Estuche.paleta(Herramienta.PLUMA)[2])
        assertEquals(verde, Estuche.color(Herramienta.PLUMA))
        assertEquals(COLORES_SUBRAYADOR, Estuche.paleta(Herramienta.SUBRAYADOR))
    }

    @Test
    fun siempreQuedaUnColor() {
        repeat(20) { Estuche.quitarColor(Herramienta.SUBRAYADOR, 0) }
        assertEquals(1, Estuche.paleta(Herramienta.SUBRAYADOR).size)
        assertEquals(Estuche.paleta(Herramienta.SUBRAYADOR)[0], Estuche.color(Herramienta.SUBRAYADOR))
        Estuche.restaurarPaleta(Herramienta.SUBRAYADOR)
        assertEquals(COLORES_SUBRAYADOR, Estuche.paleta(Herramienta.SUBRAYADOR))
    }

    @Test
    fun seGuardaYSeLee() {
        Estuche.anadirColor(Herramienta.LAPIZ, 0xFF123456.toInt())
        Estuche.ponerGrosor(Herramienta.LAPIZ, 333.33f)
        val texto = Estuche.escribir()
        Estuche.leer(deFabrica)
        Estuche.leer(texto)
        assertEquals(texto, Estuche.escribir())
        assertEquals(333.3f, Estuche.grosor(Herramienta.LAPIZ), 0.01f)
        Estuche.leer("esto no es nada")
        assertEquals(texto, Estuche.escribir())
    }

    @Test
    fun laBarraLlegaALosDosExtremos() {
        assertEquals(GROSOR_MINIMO, grosorEn(0f), 0.001f)
        assertEquals(GROSOR_MAXIMO, grosorEn(1f), 0.1f)
        assertEquals(0.4f, posicionGrosor(grosorEn(0.4f)), 0.001f)
    }

    @Test
    fun elBotonSoloDiceGuardadoCuandoLoEsta() = runBlocking {
        val e = EditorTinta(Nota(personajeId = 1), 0)
        assertEquals(Guardado.FALTA, e.guardado)
        assertFalse("en blanco no hay nada que guardar", e.porGuardar)
        e.ponerTexto("Hola", "")
        assertTrue(e.porGuardar)
        e.paraGuardar(1)
        e.alGuardar { assertEquals(Guardado.EN_MARCHA, e.guardado); error("disco lleno") }
        assertEquals(Guardado.FALLO, e.guardado)
        assertTrue(e.sucio)
        e.paraGuardar(2)
        e.alGuardar { }
        assertEquals(Guardado.HECHO, e.guardado)
        e.ponerTexto("", "")
        assertTrue("una nota guardada que se vacía sí se guarda", e.porGuardar)
    }
}
