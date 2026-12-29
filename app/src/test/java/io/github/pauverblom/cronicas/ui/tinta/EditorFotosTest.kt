package io.github.pauverblom.cronicas.ui.tinta

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import io.github.pauverblom.cronicas.data.ImagenNota
import io.github.pauverblom.cronicas.data.Nota
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorFotosTest {
    private val h = "ab".repeat(32)
    private fun abrir(imagenes: String = "") = EditorTinta(Nota(personajeId = 1, uid = "u", imagenes = imagenes), 0).apply { medir(Size(500f, 800f)) }

    private fun EditorTinta.arrastrar(desde: Offset, hasta: Offset) {
        elegirFoto(fotoEn(desde))
        empezarFoto(desde, null)
        repeat(10) { transformarFoto((hasta - desde) / 10f, 1f, 0f, desde) }
        terminarFoto()
    }

    @Test
    fun insertarMoverYDeshacer() {
        val e = abrir()
        assertTrue(e.enBlanco)
        e.insertarFoto(ImagenNota(h, 100, 100))
        assertFalse(e.enBlanco)
        assertEquals(0, e.elegida)
        val antes = e.imagenes.single()
        e.arrastrar(Offset(250f, 400f), Offset(300f, 450f))
        // La pantalla mide la mitad que la página
        assertEquals(antes.sitio!!.x + 100, e.imagenes.single().sitio!!.x, 0.5f)
        assertEquals(antes.sitio!!.y + 100, e.imagenes.single().sitio!!.y, 0.5f)
        // Un arrastre entero es un solo paso
        e.deshacer()
        assertEquals(antes, e.imagenes.single())
        e.deshacer()
        assertTrue(e.imagenes.isEmpty())
        e.rehacer(); e.rehacer()
        assertEquals(antes.sitio!!.x + 100, e.imagenes.single().sitio!!.x, 0.5f)
        assertEquals(e.imagenes.single().hash, ImagenNota.leer(e.paraGuardar(1).imagenes).single().hash)
    }

    @Test
    fun escribirSinMoverLaImagenRecibidaNoCambiaSuTexto() {
        val texto = "$h:800:600"
        val e = abrir(texto)
        e.empezar(Herramienta.PLUMA, Offset(100f, 100f), 0, 0.5f)
        e.seguir(Offset(200f, 200f), 20, 0.5f)
        e.terminar()
        assertEquals(texto, e.paraGuardar(1).imagenes)
        e.elegirFoto(0)
        e.girarFoto()
        assertTrue(e.paraGuardar(2).imagenes.startsWith("$texto:"))
        assertEquals(1, e.trazos.size)
        e.deshacer()
        assertEquals(texto, e.paraGuardar(3).imagenes)
    }

    @Test
    fun tiradores() {
        val e = abrir()
        e.insertarFoto(ImagenNota(h, 200, 100))
        val l = e.tiradores(36f)
        assertEquals(2, e.tiradorEn(l[2], 36f, 24f))
        assertEquals(GIRAR, e.tiradorEn(l[GIRAR], 36f, 24f))
        val centro = (l[0] + l[2]) / 2f
        assertNull(e.tiradorEn(centro, 36f, 24f))
        // Girar un cuarto de vuelta: del tirador de abajo a la izquierda del centro
        e.empezarFoto(l[GIRAR], GIRAR)
        e.tirarDeFoto(GIRAR, centro + Offset(-(l[GIRAR] - centro).getDistance(), 3f))
        e.terminarFoto()
        assertEquals(90f, e.imagenes.single().sitio!!.giro, 0.01f)
    }

    @Test
    fun ordenYQuitar() {
        val e = abrir()
        e.insertarFoto(ImagenNota(h, 100, 100))
        e.insertarFoto(ImagenNota("cd".repeat(32), 100, 100))
        assertEquals(1, e.fotoEn(Offset(250f, 400f)))
        e.ordenarFoto(false)
        assertEquals(0, e.elegida)
        e.elegirFoto(null)
        assertEquals(h, e.imagenes[e.fotoEn(Offset(250f, 400f))!!].hash)
        e.elegirFoto(0)
        e.quitarFoto()
        assertNull(e.elegida)
        assertEquals(h, e.imagenes.single().hash)
    }
}
