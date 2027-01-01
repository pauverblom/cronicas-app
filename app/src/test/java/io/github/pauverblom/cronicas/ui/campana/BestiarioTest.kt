package io.github.pauverblom.cronicas.ui.campana

import io.github.pauverblom.cronicas.data.documento.ElementoDm
import io.github.pauverblom.cronicas.data.documento.Monstruo
import io.github.pauverblom.cronicas.data.documento.MonstruoEstandar
import io.github.pauverblom.cronicas.data.documento.bestiarioDesdeJson
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** El bestiario de los manuales: los datos que trae la app, buscar en él y pasar una criatura a la campaña. */
class BestiarioTest {
    private val assets = File("src/main/assets")
    private val todas = bestiarioDesdeJson(File(assets, "monstruos.json").readText())
    private fun de(id: String) = todas.first { it.id == id }

    @Test
    fun seLeeEntero() {
        assertEquals(148, todas.size)
        assertEquals(148, todas.map { it.id }.toSet().size)
        assertEquals(setOf(MonstruoEstandar.CRONICAS, MonstruoEstandar.CAJA_ROJA), todas.map { it.origen }.toSet())
        for (m in todas) assertTrue(m.nombre, m.pg > 0 && m.ca.toInt() > 0 && m.texto.isNotEmpty())
        assertTrue(de("zombi").nota!!.isNotBlank())
    }

    @Test
    fun estanTodosLosDibujos() {
        val citados = todas.mapNotNull { it.dibujo }.toSet()
        val hay = File(assets, "ilustraciones").list()!!.filter { it.startsWith("monstruo_") }.map { it.removeSuffix(".webp") }.toSet()
        assertEquals(hay, citados)
        assertEquals(19, todas.count { it.dibujo == null })
    }

    @Test
    fun seBuscaSinTildesPorNombreGrupoYTipo() {
        val dragones = buscarEstandar(todas, " DRAGON", null)
        assertTrue(dragones.size >= 7)
        assertTrue(dragones.first().nombre.startsWith("Dragón"))
        // Por su grupo: no lo llevan en el nombre
        assertTrue(buscarEstandar(todas, "animales comunes", null).any { it.id == "aguila" })
        assertTrue(buscarEstandar(todas, "MUERTO viviente", null).any { it.id == "zombi" })
        assertTrue(buscarEstandar(todas, "", MonstruoEstandar.CAJA_ROJA).let { l -> l.size == 33 && l.all { it.antiguo } })
        assertTrue(buscarEstandar(todas, "xyz", null).isEmpty())
        // Sin buscar nada, en su orden
        assertEquals(todas, buscarEstandar(todas, "", null))
    }

    @Test
    fun pasaALaCampanaConSusDatos() {
        val m = de("aboleth").paraLaCampana("id1", "Aboleth 2")
        assertEquals("Aboleth 2", m.nombre)
        assertEquals("16", m.ca)
        assertEquals(40, m.pg)
        assertEquals("4 tentáculos (1d6+8)", m.ataques)
        assertEquals("7", m.moral)
        assertEquals("Mentales", m.salvacion)
        assertEquals("aboleth", m.estandar)
        for (x in listOf("DG: 9 (d8)", "Movimiento: 20 metros nadando", "Especial: esclavizar", "PX: 1.600")) assertTrue(x, x in m.notas)
        assertFalse("Tesoro" in m.notas)
        // «nada» no dice nada; la nota del zombi, sí
        val z = de("zombi").paraLaCampana("id2", "Zombi")
        assertFalse("Especial" in z.notas)
        assertTrue(de("zombi").nota!! in z.notas)
        assertEquals("Guerrero 1", todas.first { it.salvacion == "G1" }.salvacionEntera)
        // Caben en los campos con los que se cambian a mano
        for (e in todas) e.paraLaCampana("i", e.nombre).let { assertTrue(e.nombre, it.ataques.length <= 200 && it.salvacion.length <= 80 && it.notas.length <= 4000 && it.nombre.length <= 80) }
    }

    @Test
    fun convivenConLosDeLa121() {
        val json = Json { ignoreUnknownKeys = true }
        // Uno guardado por la 1.2.1
        val viejo = json.decodeFromString<ElementoDm>("""{"type":"monstruo","id":"m1","nombre":"Ghoul","ca":"14","pg":9}""") as Monstruo
        assertEquals(null, viejo.estandar)
        // La 1.2.1 se salta lo que no conoce: lo demás va donde iba
        val texto = json.encodeToString<ElementoDm>(de("zombi").paraLaCampana("m2", "Zombi"))
        assertTrue("\"estandar\":\"zombi\"" in texto && "\"ca\":\"12\"" in texto && "\"pg\":9" in texto)
    }
}
