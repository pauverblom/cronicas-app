package io.github.pauverblom.cronicas.data.sync

import io.github.pauverblom.cronicas.data.Caracteristicas
import io.github.pauverblom.cronicas.data.Compania
import io.github.pauverblom.cronicas.data.Conjuro
import io.github.pauverblom.cronicas.data.ConjuroExportado
import io.github.pauverblom.cronicas.data.Estado
import io.github.pauverblom.cronicas.data.Nota
import io.github.pauverblom.cronicas.data.Objeto
import io.github.pauverblom.cronicas.data.Personaje
import io.github.pauverblom.cronicas.data.PersonajeExportado
import io.github.pauverblom.cronicas.data.Tesoro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FusionTest {

    /** La misma ficha con los ids que tendría en cada dispositivo. */
    private fun ficha(n: Long) = PersonajeExportado(
        personaje = Personaje(id = n, nombre = "Ghitano", nivel = 2, creado = n),
        caracteristicas = Caracteristicas(n, fue = 9),
        estado = Estado(n, pgActuales = 7, pgMaximos = 8),
        tesoro = Tesoro(n, oro = 12, plata = 3),
        objetos = listOf(
            Objeto(id = n + 1, personajeId = n, nombre = "Daga", contenedorId = n + 2),
            Objeto(id = n + 2, personajeId = n, nombre = "Mochila", capacidad = 10, companiaId = n + 50),
            Objeto(id = n + 3, personajeId = n, nombre = "Pergamino", conjuroId = n + 70),
            Objeto(id = n + 4, personajeId = n, nombre = "Antorcha", cantidad = 6)
        ),
        habilidades = emptyList(), condiciones = emptyList(),
        companias = listOf(Compania(id = n + 50, personajeId = n, nombre = "Rucio")),
        conjuros = listOf(ConjuroExportado(Conjuro(id = n + 71, nombre = "Luz", descripcion = "texto $n"), 1, 1, 0)),
        espacios = emptyList(),
        notas = listOf(Nota(id = n + 5, personajeId = n, titulo = "Pista", contenido = "a", timestamp = 1000, uid = "u1")),
        conjurosPergaminos = listOf(Conjuro(id = n + 70, nombre = "Escudo"))
    )

    private val base = ficha(100)
    private fun PersonajeExportado.objeto(nombre: String, f: (Objeto) -> Objeto?) = copy(objetos = objetos.mapNotNull { if (it.nombre == nombre) f(it) else it })
    private fun PersonajeExportado.con(nombre: String) = copy(objetos = objetos + Objeto(id = 9000, personajeId = personaje.id, nombre = nombre))
    private fun PersonajeExportado.nota(texto: String) = copy(notas = notas.map { it.copy(contenido = texto) })
    private val PersonajeExportado.nombres get() = objetos.map { it.nombre }.sorted()

    @Test
    fun seJuntanLosCambiosDeLosDos() {
        val a = ficha(500).let { it.copy(estado = it.estado!!.copy(pgActuales = 3), tesoro = it.tesoro!!.copy(oro = 2)) }.con("Espada")
        val b = ficha(900).let { it.copy(personaje = it.personaje.copy(nivel = 3), tesoro = it.tesoro!!.copy(plata = 30)) }.con("Cuerda").objeto("Antorcha") { it.copy(cantidad = 5) }
        val r = Fusion.de(base, a, b)
        assertFalse(r.choque)
        assertEquals(3, r.ficha.estado!!.pgActuales)
        assertEquals(3, r.ficha.personaje.nivel)
        assertEquals(2 to 30, r.ficha.tesoro!!.oro to r.ficha.tesoro!!.plata)
        assertEquals(listOf("Antorcha", "Cuerda", "Daga", "Espada", "Mochila", "Pergamino"), r.ficha.nombres)
        assertEquals(5, r.ficha.objetos.first { it.nombre == "Antorcha" }.cantidad)
        // Cada cosa sigue en su sitio
        val mochila = r.ficha.objetos.first { it.nombre == "Mochila" }
        assertEquals(mochila.id, r.ficha.objetos.first { it.nombre == "Daga" }.contenedorId)
        assertEquals(r.ficha.companias.single().id, mochila.companiaId)
        assertEquals("Escudo", r.ficha.conjurosPergaminos.single { c -> c.id == r.ficha.objetos.first { it.nombre == "Pergamino" }.conjuroId }.nombre)
        assertTrue(Fusion.iguales(r.ficha, Fusion.de(base, b, a).ficha))
    }

    @Test
    fun siNadieMasHaCambiadoNoSeInventaNada() {
        val b = ficha(900).con("Cuerda")
        assertEquals(b, Fusion.de(base, ficha(500), b).ficha)
        assertEquals(b, Fusion.de(base, b, ficha(500)).ficha)
        // Repetir la mezcla con lo que ya la lleva no añade nada: una subida que parecía fallida se puede repetir
        val a = ficha(500).con("Espada")
        val junta = Fusion.de(base, a, b).ficha
        assertTrue(Fusion.iguales(junta, Fusion.de(base, a, junta).ficha))
    }

    @Test
    fun loBorradoSeBorraSalvoQueElOtroLoHayaCambiado() {
        val sinDaga = ficha(500).objeto("Daga") { null }
        assertEquals(listOf("Antorcha", "Cuerda", "Mochila", "Pergamino"), Fusion.de(base, sinDaga, ficha(900).con("Cuerda")).ficha.nombres)
        val afilada = ficha(900).objeto("Daga") { it.copy(bonoMagico = 1) }
        assertEquals(1, Fusion.de(base, sinDaga, afilada).ficha.objetos.first { it.nombre == "Daga" }.bonoMagico)
        // La mochila ya no está: la daga que quedaba dentro se queda suelta
        val sinMochila = ficha(500).objeto("Mochila") { null }.objeto("Daga") { it.copy(contenedorId = null) }
        val r = Fusion.de(base, sinMochila, afilada).ficha
        assertNull(r.objetos.first { it.nombre == "Daga" }.contenedorId)
        assertFalse("Mochila" in r.nombres)
    }

    @Test
    fun siLosDosCambianLoMismoGanaLoDeAquiYSeAvisa() {
        val a = ficha(500).let { it.copy(estado = it.estado!!.copy(pgActuales = 3)) }
        val b = ficha(900).let { it.copy(estado = it.estado!!.copy(pgActuales = 5)) }
        val r = Fusion.de(base, a, b)
        assertTrue(r.choque)
        assertEquals(3, r.ficha.estado!!.pgActuales)
    }

    @Test
    fun laNotaEscritaEnLosDosNoPierdeNingunTexto() {
        val r = Fusion.de(base, ficha(500).nota("a y lo de aquí"), ficha(900).nota("a y lo de allí")).ficha
        assertEquals(setOf("a y lo de aquí", "a y lo de allí"), r.notas.map { it.contenido }.toSet())
        assertEquals(2, r.notas.map { it.uid }.toSet().size)
        // Ordenarlas en un dispositivo no devuelve la que se borró en el otro
        val borrada = ficha(500).copy(notas = emptyList())
        val ordenada = ficha(900).let { e -> e.copy(notas = e.notas.map { it.copy(orden = 4) }) }
        assertEquals(emptyList<Nota>(), Fusion.de(base, borrada, ordenada).ficha.notas)
    }

    @Test
    fun dosContenedoresMetidosUnoEnOtroNoDesaparecen() {
        fun con(n: Long) = ficha(n).let { e -> e.copy(objetos = e.objetos + Objeto(id = n + 6, personajeId = n, nombre = "Saco", capacidad = 5)) }
        val a = con(500).let { e -> e.objeto("Saco") { it.copy(contenedorId = 502) } }
        val b = con(900).let { e -> e.objeto("Mochila") { it.copy(contenedorId = 906) } }
        val r = Fusion.de(con(100), a, b).ficha.objetos.associateBy { it.id }
        for (o in r.values) {
            var n = 0
            var x: Objeto? = o
            while (x != null && n < 10) { x = x.contenedorId?.let(r::get); n++ }
            assertTrue(n < 10)
        }
    }

    @Test
    fun lasFilasRepetidasNoSeConfunden() {
        fun tres(n: Long) = ficha(n).con("Poción").let { it.copy(objetos = it.objetos + it.objetos.last().copy(id = 9001)) }
        assertEquals(1, Fusion.de(tres(100), tres(500).let { it.copy(objetos = it.objetos.dropLast(1)) }, tres(900).con("Cuerda")).ficha.nombres.count { it == "Poción" })
    }
}
