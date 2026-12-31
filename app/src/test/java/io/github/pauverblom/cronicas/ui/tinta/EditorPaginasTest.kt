package io.github.pauverblom.cronicas.ui.tinta

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import io.github.pauverblom.cronicas.data.ALTO_PAGINA
import io.github.pauverblom.cronicas.data.Nota
import io.github.pauverblom.cronicas.data.PaginaPdf
import io.github.pauverblom.cronicas.data.Papel
import io.github.pauverblom.cronicas.data.documento.HojaIndice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorPaginasTest {
    // La pantalla mide la mitad que la página: una página entera son 700 píxeles
    private fun abrir() = EditorTinta(Nota(personajeId = 1, uid = "u"), 0).apply { medir(Size(500f, 800f)); tiron = 100f }
    private fun EditorTinta.raya(y: Float) {
        empezar(Herramienta.PLUMA, Offset(100f, y), 0, 0.5f); seguir(Offset(200f, y + 5), 20, 0.5f); terminar()
    }

    @Test
    fun tirarAlFinalAnadeUnaPagina() {
        val e = abrir()
        e.mover(Offset(0f, -60f))
        assertFalse(e.anadira)
        e.soltar()
        assertEquals(1, e.hojas.size)
        repeat(6) { e.mover(Offset(0f, -30f)) }
        assertTrue(e.anadira)
        // Si se arrepiente y vuelve, no
        repeat(6) { e.mover(Offset(0f, 30f)) }
        e.soltar()
        assertEquals(1, e.hojas.size)
        repeat(6) { e.mover(Offset(0f, -30f)) }
        e.soltar()
        assertEquals(2, e.hojas.size)
        assertEquals(1, e.actual)
        assertTrue(e.enBlanco)
        e.deshacer()
        assertEquals(1, e.hojas.size)
    }

    @Test
    fun conLaRuedaNoSeAnadenPaginasSinQuerer() {
        val e = abrir()
        fun rodar() { e.empezarRueda(); repeat(8) { e.mover(Offset(0f, -200f)) }; e.soltar() }
        e.anadirHoja(0)
        e.raya(100f)
        // Llega al final, y la última está en blanco
        rodar(); rodar()
        assertEquals(2, e.hojas.size)
        e.raya(400f)
        e.irAHoja(0)
        rodar()
        assertEquals(2, e.hojas.size)
        // Ya estaba al final
        rodar()
        assertEquals(3, e.hojas.size)
    }

    @Test
    fun seEscribeEnLaPaginaQueSeTocaYSeGuarda() {
        val e = abrir()
        e.raya(100f)
        e.anadirHoja(0)
        e.irAHoja(1)
        e.raya(400f)
        assertEquals(listOf(1, 1), e.hojas.map { it.trazos.size })
        val vuelta = EditorTinta(e.paraGuardar(1), 0)
        assertEquals(listOf(1, 1), vuelta.hojas.map { it.trazos.size })
    }

    @Test
    fun ordenarDuplicarYQuitar() {
        val e = abrir()
        e.raya(100f)
        e.anadirHoja(0)
        val (a, b) = e.hojas.map { it.id }
        e.ordenarHojas(listOf(b, a))
        assertEquals(listOf(0, 1), e.hojas.map { it.trazos.size })
        e.duplicarHoja(1)
        assertEquals(listOf(0, 1, 1), e.hojas.map { it.trazos.size })
        assertEquals(3, e.hojas.map { it.id }.toSet().size)
        e.quitarHoja(1)
        assertEquals(listOf(0, 1), e.hojas.map { it.trazos.size })
        repeat(4) { e.quitarHoja(0) }
        assertEquals(1, e.hojas.size)
        repeat(20) { e.deshacer() }
        assertEquals(1, e.hojas.size)
        assertNull(e.elegida)
    }

    @Test
    fun notitas() {
        val e = abrir()
        val (hoja, donde) = e.sitioNotita(Offset(250f, 300f))!!
        e.ponerNotita(hoja, donde, " El cofre es falso ")
        val s = e.notitaEn(Offset(255f, 303f), 20f)!!
        assertEquals("El cofre es falso", e.textoNotita(s))
        assertNull(e.notitaEn(Offset(255f, 400f), 20f))
        repeat(5) { e.llevarNotita(s, Offset(250f, 300f + it * 20)) }
        e.soltarNotita()
        assertEquals("El cofre es falso", e.textoNotita(e.notitaEn(Offset(250f, 380f), 10f)!!))
        e.deshacer()
        assertEquals(s, e.notitaEn(Offset(250f, 300f), 10f))
        e.cambiarNotita(s, "")
        assertTrue(e.hojas.single().notitas.isEmpty())
    }

    private fun documento(n: Int) = EditorTinta(
        Nota(personajeId = 0, uid = "d", titulo = "Módulo"), 0, List(n) { HojaAbierta.de(HojaIndice("p$it", 1400f, "ab", it), null) }, Papel.LISO
    ).apply { medir(Size(500f, 800f)) }

    @Test
    fun deUnDocumentoSoloSeGuardanLasPaginasTocadas() {
        val e = documento(200)
        assertFalse(e.sucio)
        e.irAHoja(57)
        e.raya(300f)
        val c = e.cambiosDocumento()
        assertEquals(setOf("p57"), c.tocadas.keys)
        assertEquals(200, c.hojas.size)
        assertFalse(e.sucio)
        e.quitarHoja(3)
        assertEquals(setOf("p3"), e.cambiosDocumento().quitadas)
        // La página en blanco nueva mide como la del PDF, y no es del PDF
        e.anadirHoja(0)
        assertNull(e.hojas[1].pdf)
        assertEquals(ALTO_PAGINA, e.hojas[1].alto, 0f)
        assertEquals(PaginaPdf("ab", 1), e.hojas[2].pdf)
    }

    @Test
    fun loQueLlegaDeOtroDispositivoNoPisaLoQueSeEstaEscribiendo() {
        val e = documento(2)
        val otras = List(3) { HojaAbierta.de(HojaIndice("p$it", 1400f, "ab", it), null) }
        e.raya(100f)
        e.recibir("Otro", Papel.LISO, otras)
        assertEquals(2, e.hojas.size)
        e.cambiosDocumento()
        e.recibir("Otro", Papel.LISO, otras)
        assertEquals(3, e.hojas.size)
        assertFalse(e.sucio)
    }
}
