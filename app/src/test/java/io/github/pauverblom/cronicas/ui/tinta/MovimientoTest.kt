package io.github.pauverblom.cronicas.ui.tinta

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import io.github.pauverblom.cronicas.data.Nota
import io.github.pauverblom.cronicas.data.Tinta
import io.github.pauverblom.cronicas.data.Trazo
import io.github.pauverblom.cronicas.data.Util
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** La inercia, el pellizco y la rueda. La pantalla mide 1000 de ancho: con la escala 1, una página entera a lo ancho. */
class MovimientoTest {
    /** Fotogramas de 16 ms, sin esperarlos. */
    private class Reloj(var alPasar: () -> Unit = {}) : MonotonicFrameClock {
        private var t = 0L
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { yield(); t += 16_000_000; return onFrame(t).also { alPasar() } }
    }

    private fun abrir(paginas: Int = 6, pantalla: Size = Size(1000f, 1000f)) = EditorTinta(Nota(personajeId = 1, uid = "u"), 0).apply {
        medir(pantalla)
        tiron = 100f
        repeat(paginas - 1) { anadirHoja(0) }
    }

    private fun con(reloj: Reloj = Reloj(), f: suspend CoroutineScope.() -> Unit) = runBlocking(reloj) { f() }
    private fun cerca(a: Offset, b: Offset, margen: Float = 0.5f) = assertTrue("$a no es $b", (a - b).getDistance() <= margen)
    /** El punto de la mesa que hay en [p]. */
    private fun EditorTinta.bajo(p: Offset) = (p - desplazamiento) / escala

    @Test
    fun sigueAlSoltarlaYSeFrena() {
        val e = abrir()
        val pasos = ArrayList<Float>()
        var antes = 0f
        con(Reloj { pasos.add(antes - e.desplazamiento.y); antes = e.desplazamiento.y }) { Movimiento(e, this, 1f).lanzar(Offset(0f, -2000f)) }
        assertEquals(-525f, e.desplazamiento.y, 30f)
        // Cada paso es más corto que el anterior, y el último casi nada: no se para de golpe
        val dados = pasos.filter { it > 0f }
        assertTrue(dados.zipWithNext().all { (a, b) -> b <= a + 0.01f })
        assertTrue(dados.last() < 0.5f)
    }

    @Test
    fun elImpulsoNoAnadePaginasNiSeSaleDelBorde() {
        val e = abrir(2)
        con { Movimiento(e, this, 1f).lanzar(Offset(0f, -9000f)) }
        assertEquals(1000f - e.alto, e.desplazamiento.y, 0.5f)
        assertEquals(0f, e.estirado, 0f)
        e.soltar()
        assertEquals(2, e.hojas.size)
        con { Movimiento(e, this, 1f).lanzar(Offset(0f, 9000f)) }
        assertEquals(0f, e.desplazamiento.y, 0f)
    }

    @Test
    fun tocarlaLaPara() {
        val e = abrir()
        var n = 0
        lateinit var m: Movimiento
        con(Reloj { if (++n == 5) { assertTrue(m.lanzada); m.parar() } }) { m = Movimiento(e, this, 1f); m.lanzar(Offset(0f, -3000f)) }
        assertFalse(m.lanzada)
        assertTrue(e.desplazamiento.y in -300f..-50f)
    }

    @Test
    fun irAOtraPaginaDejaElImpulso() {
        val e = abrir()
        var n = 0
        con(Reloj { if (++n == 5) e.irAHoja(3) }) { Movimiento(e, this, 1f).lanzar(Offset(0f, -3000f)) }
        assertEquals(-e.arriba(3), e.desplazamiento.y, 0.5f)
    }

    @Test
    fun sinAnimacionesODespacioNoHayImpulso() {
        val e = abrir()
        con { Movimiento(e, this, 1f).lanzar(Offset(0f, -50f)) }
        con { Movimiento(e, this, 1f).apply { anima = false }.lanzar(Offset(0f, -3000f)) }
        assertEquals(0f, e.desplazamiento.y, 0f)
    }

    @Test
    fun arrastrarConDosDedosNoAmplia() {
        val e = abrir()
        val g = GestoPagina(e, 18f).apply { empezar(0) }
        // Los dedos tiemblan: un 3 % arriba y abajo
        for (i in 1..40) g.seguir(2, Offset(0f, -10f), if (i % 2 == 0) 1.03f else 1 / 1.03f, Offset(500f, 500f), 150f, i * 8L)
        assertEquals(1f, e.escala, 0f)
        assertEquals(-400f, e.desplazamiento.y, 0.5f)
        assertTrue(g.enMarcha)
        assertEquals(-1250f, g.velocidad(325).y, 60f)
        // Parado un momento antes de soltar, no sale lanzada
        assertEquals(Offset.Zero, g.velocidad(500))
    }

    @Test
    fun loQueHayEntreLosDedosSigueEntreEllos() {
        // Apaisada: la página es más estrecha que la pantalla, y antes se volvía al centro a cada paso
        val e = abrir(pantalla = Size(2000f, 1000f))
        e.irAHoja(2)
        val g = GestoPagina(e, 18f).apply { empezar(0) }
        var centro = Offset(700f, 300f)
        fun paso(zoom: Float, pan: Offset, ms: Long) { g.seguir(2, pan, zoom, centro, 150f, ms); centro += pan }
        var ms = 0L
        while (!g.ampliando) { ms += 8; paso(1.03f, Offset.Zero, ms) }
        val punto = e.bajo(centro)
        repeat(20) { ms += 8; paso(if (it < 10) 1.02f else 0.95f, Offset(6f, -4f), ms); cerca(centro, punto * e.escala + e.desplazamiento) }
        assertTrue(e.desplazamiento != e.reposo())
        // Levantar un dedo no la mueve, aunque el otro se arrastre un poco al salir
        val antes = e.desplazamiento
        g.seguir(1, Offset(9f, 9f), 1f, centro, 0f, ms + 8)
        assertEquals(antes, e.desplazamiento)
        // Al acabar vuelve a su sitio, sin saltos
        var mayor = 0f
        var previo = e.desplazamiento
        con(Reloj { mayor = maxOf(mayor, (e.desplazamiento - previo).getDistance()); previo = e.desplazamiento }) { Movimiento(e, this, 1f).asentar() }
        cerca(e.reposo(), e.desplazamiento, 0.01f)
        assertTrue(mayor < (antes - e.desplazamiento).getDistance() * 0.35f + 1f)
    }

    @Test
    fun pellizcarAlFinalNoAnadePaginas() {
        val e = abrir(1, Size(1000f, 1500f))
        e.mover(Offset(0f, -60f))
        assertTrue(e.estirado > 0f)
        val g = GestoPagina(e, 18f).apply { empezar(0) }
        for (i in 1..30) g.seguir(2, Offset(0f, -20f), 1.03f, Offset(500f, 700f), 150f, i * 8L)
        assertEquals(0f, e.estirado, 60f)
        assertFalse(e.anadira)
        e.soltar()
        assertEquals(1, e.hojas.size)
    }

    @Test
    fun dobleToqueAjustaAlAncho() {
        val e = abrir(pantalla = Size(2000f, 1000f))
        e.irAHoja(2)
        assertTrue(e.escala < 1.5f)
        val p = Offset(900f, 400f)
        val y = e.bajo(p).y
        con { Movimiento(e, this, 1f).ajustarAlAncho(p) }
        assertEquals(2f, e.escala, 0.001f)
        assertEquals(0f, e.desplazamiento.x, 0.01f)
        assertEquals(y, e.bajo(p).y, 0.5f)
        // También desde más cerca
        e.ampliar(3f, p)
        con { Movimiento(e, this, 1f).ajustarAlAncho(p) }
        assertEquals(2f, e.escala, 0.001f)
    }

    @Test
    fun laRuedaAmpliaSegunLoQueGira() {
        assertEquals(1.12f, factorDeRueda(-100f), 0.01f)
        assertEquals(1 / 1.12f, factorDeRueda(100f), 0.01f)
        // El pellizco del panel táctil llega en pasos de pocos píxeles
        assertEquals(1.02f, factorDeRueda(-2f), 0.001f)
        assertEquals(1f, factorDeRueda(-3f) * factorDeRueda(3f), 0.0001f)
    }

    // ── El subrayador ──

    @Test
    fun loYaSubrayadoSeVeIgual() {
        for (c in COLORES_SUBRAYADOR) assertEquals(0.38f, alfaSubrayado(c), 0f)
        // Escrito por la 1.2.0: amarillo opaco, de (10, 10) a (40, 10)
        val viejo = Trazo(Util.SUBRAYADOR, COLORES_SUBRAYADOR[0], 28f, floatArrayOf(10f, 10f, 20f, 10f, 30f, 10f, 40f, 10f), floatArrayOf(0.5f, 0.5f))
        val texto = Tinta(trazos = listOf(viejo)).codificar()
        val leido = Tinta.leer(texto)!!
        assertEquals(COLORES_SUBRAYADOR[0], leido.trazos.single().color)
        assertEquals(texto, leido.codificar())
    }

    @Test
    fun laOpacidadVaConElTrazo() {
        val deFabrica = Estuche.escribir()
        try {
            assertEquals(0.25f, Estuche.opacidad, 0f)
            val e = abrir(1)
            fun subrayar() { e.empezar(Herramienta.SUBRAYADOR, Offset(100f, 100f), 0, null); e.seguir(Offset(300f, 100f), 50, null); e.terminar() }
            subrayar()
            Estuche.ponerOpacidad(0.6f)
            subrayar()
            Estuche.ponerOpacidad(5f)
            assertEquals(OPACIDAD_MAXIMA, Estuche.opacidad, 0f)
            val t = Tinta.leer(e.paraGuardar(1).trazos)!!.trazos
            assertEquals(0.25f, alfaSubrayado(t[0].color), 0.003f)
            assertEquals(0.6f, alfaSubrayado(t[1].color), 0.003f)
            // El color de verdad no cambia: la 1.2.0 lo pinta con él y con su opacidad de siempre
            assertTrue(t.all { it.color and 0xFFFFFF == COLORES_SUBRAYADOR[0] and 0xFFFFFF })
            assertTrue(abs(alfaSubrayado(conOpacidad(t[0].color, 1f)) - 1f) < 0.01f)
            // Se recuerda, y lo guardado por la 1.2.0 se lee sin ella
            val guardado = Estuche.escribir()
            Estuche.leer(deFabrica)
            Estuche.leer(guardado)
            assertEquals(OPACIDAD_MAXIMA, Estuche.opacidad, 0f)
            Estuche.leer("""{"grosores":{"SUBRAYADOR":30.0}}""")
            assertEquals(OPACIDAD_NORMAL, Estuche.opacidad, 0f)
        } finally {
            Estuche.leer(deFabrica)
        }
    }
}
