package io.github.pauverblom.cronicas.ui.theme

import io.github.pauverblom.cronicas.data.AjustesApp
import io.github.pauverblom.cronicas.data.Modo
import io.github.pauverblom.cronicas.data.Tema
import io.github.pauverblom.cronicas.data.campana.Ambiente
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbienteTest {
    /** [paletaDe] devuelve el pergamino si el texto no se leyera: con eso la ambientación no cambiaría los colores. */
    @Test
    fun losColoresDeCadaAmbienteSeLeen() = Ambiente.entries.forEach {
        assertNotEquals(it.nombre, PergaminoOscuro, paletaDe(it.colores, PergaminoOscuro))
    }

    @Test
    fun siempreEnOscuroAunqueLaFichaSeaClara() = Ambiente.entries.forEach {
        val a = it.ajustes(AjustesApp(tema = Tema.PERGAMINO_CLARO, modo = Modo.CLARO))
        assertEquals(Modo.OSCURO, a.modo)
        assertEquals(it.colores, a.colores)
    }

    @Test
    fun unaAmbientacionDesconocidaNoCambiaNada() {
        assertNull(Ambiente.de("de-otra-version"))
        assertNull(Ambiente.de(null))
        // Lo que admiten las reglas de Firestore
        assertTrue(Ambiente.entries.all { it.id.length <= 20 && Ambiente.de(it.id) == it })
    }
}
