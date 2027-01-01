package io.github.pauverblom.cronicas.ui.campana

import io.github.pauverblom.cronicas.data.documento.ElementoDm
import io.github.pauverblom.cronicas.data.documento.EnEscena
import io.github.pauverblom.cronicas.data.documento.FichaMonstruo
import io.github.pauverblom.cronicas.data.documento.Monstruo
import io.github.pauverblom.cronicas.data.documento.ficha
import io.github.pauverblom.cronicas.data.documento.MonstruoEstandar
import io.github.pauverblom.cronicas.data.documento.bestiarioDesdeJson
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** El bestiario de los manuales: los datos que trae la app, buscar en él y pasar una criatura a la campaña. */
class BestiarioTest {
    private val assets = File("src/main/assets")
    private val todas = bestiarioDesdeJson(File(assets, "monstruos.json").readText())
    private fun de(id: String) = todas.first { it.id == id }

    @Test
    fun seLeeEntero() {
        assertEquals(191, todas.size)
        assertEquals(191, todas.map { it.id }.toSet().size)
        assertEquals(setOf(MonstruoEstandar.CRONICAS, MonstruoEstandar.CAJA_ROJA, MonstruoEstandar.VISIRTAN), todas.map { it.origen }.toSet())
        for (m in todas) assertTrue(m.nombre, m.pg > 0 && m.ca.toInt() > 0 && m.texto.isNotEmpty())
        assertTrue(de("zombi").nota!!.isNotBlank())
    }

    @Test
    fun losDeAntesSiguenIgual() {
        val antes = Json.parseToJsonElement(File(assets, "monstruos.json").readText()).jsonArray.filter { it.jsonObject.getValue("origen").jsonPrimitive.content != MonstruoEstandar.VISIRTAN }
        assertEquals(148, antes.size)
        val suma = MessageDigest.getInstance("SHA-256").digest(antes.joinToString("\n") { it.toString() }.toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals("7360e257e2f5ffe5e1c593befef6f7aad0857eb604be9480f114cc455c14d7eb", suma)
    }

    @Test
    fun losDeVisirtan() {
        val l = buscarEstandar(todas, "", MonstruoEstandar.VISIRTAN)
        assertEquals(43, l.size)
        assertTrue(l.all { it.antiguo && it.id.startsWith("vis_") && it.pagina in 73..83 && it.lugar == "Visirtán, pág. ${it.pagina}" })
        assertEquals("Crónicas de la Marca, pág. 164 del PDF", de("aboleth").lugar)
        assertEquals(setOf("Guerrero", "Mago", "Ladrón"), l.map { it.salvacionEntera.substringBefore(" ") }.toSet())
        assertEquals("Mago 5", l.first { it.salvacion == "M5" }.salvacionEntera)
        assertEquals("Ladrón 2", l.first { it.salvacion == "L2" }.salvacionEntera)
        // La «M» sola sigue siendo la de Crónicas
        assertEquals("Mentales", de("aboleth").salvacionEntera)
        assertEquals("vis_sharah", buscarEstandar(todas, "sharah", null).first().id)
        for (b in listOf("easef", "‘easef", "'Easef")) assertEquals(b, "vis_easef", buscarEstandar(todas, b, null).first().id)
        assertEquals("Al-mi’raj", buscarEstandar(todas, "al-mi'raj", null).single().nombre)
        // Por orden alfabético, sin contar el apóstrofo
        assertEquals(todas.map { it.nombre.sinTildes() }, todas.map { it.nombre.sinTildes() }.sortedBy { n -> n.filter { it.isLetterOrDigit() || it == ' ' } })
    }

    @Test
    fun estanTodosLosDibujos() {
        val citados = todas.mapNotNull { it.dibujo }.toSet()
        val hay = File(assets, "ilustraciones").list()!!.filter { it.startsWith("monstruo_") }.map { it.removeSuffix(".webp") }.toSet()
        assertEquals(hay, citados)
        assertEquals(19 + 39, todas.count { it.dibujo == null })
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
        for (x in listOf("Movimiento: 20 metros nadando", "PX: 1.600")) assertTrue(x, x in m.notas)
        for (x in listOf("Tesoro", "DG", "Especial")) assertFalse(x, x in m.notas)
        assertEquals("9 (d8)", m.dg)
        assertEquals("esclavizar, habilidades mágicas, causar enfermedad", m.especial)
        // «nada» no dice nada; la nota del zombi, sí
        val z = de("zombi").paraLaCampana("id2", "Zombi")
        assertEquals("", z.especial)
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

    @Test
    fun losDeLa122SacanLoEspecialDeSusNotas() {
        val ogro = de("ogro")
        // Como lo guardaba la 1.2.2
        val viejo = Monstruo("m", "Ogro", "16", 18, ogro.ataques, notas = "DG: 4 (d8)\nMovimiento: 10 metros\nEspecial: infravisión\nPX: 40", estandar = "ogro")
        assertEquals(FichaMonstruo("4 (d8)", "infravisión", "Movimiento: 10 metros\nPX: 40"), viejo.ficha(ogro))
        // También antes de leer los manuales
        assertEquals(viejo.ficha(ogro), viejo.ficha(null))
        // Lo que cambió quien dirige manda sobre el manual
        assertEquals("infravisión, furia", viejo.copy(notas = "Especial: infravisión, furia").ficha(ogro).especial)
        // Si borró las notas, lo del manual
        viejo.copy(notas = "").ficha(ogro).let { assertEquals("infravisión" to "4 (d8)", it.especial to it.dg) }
        // Con campo propio vale el campo, aunque se haya dejado vacío, y las notas no se tocan
        viejo.copy(dg = "5", especial = "", notas = "Especial: mío").ficha(ogro).let { assertEquals(FichaMonstruo("5", "", "Especial: mío"), it) }
        // Uno a mano
        assertEquals(FichaMonstruo("", "", "vive en la cueva"), Monstruo("m", "Uno", notas = "vive en la cueva").ficha(null))
    }

    @Test
    fun todosTraenLoEspecial() {
        for (m in todas) {
            assertFalse(m.nombre, m.especial.isNullOrBlank())
            val esperado = m.especial!!.takeIf { it != "nada" }.orEmpty()
            m.paraLaCampana("i", m.nombre).ficha(m).let { f -> assertEquals(m.nombre, esperado to m.dg, f.especial to f.dg) }
            assertTrue(m.nombre, esperado.length <= 1000)
        }
        // Uno de la caja roja añadido con la 1.2.2, que no lo traía
        val pudin = de("cr_pudin_negro")
        assertTrue("solo le daña el fuego" in Monstruo("m", "Pudin negro", notas = "DG: 10\nPX: 1", estandar = pudin.id).ficha(pudin).especial)
    }

    @Test
    fun loQueHabiaEnEscenaSeSigueLeyendo() {
        val json = Json { ignoreUnknownKeys = true }
        val e = json.decodeFromString<ElementoDm>("""{"type":"escena","id":"e1","monstruo":"m1","nombre":"Ogro 2","pg":7,"pgMax":18,"creado":5}""")
        assertEquals(EnEscena("e1", "m1", "Ogro 2", 7, 18, 5), e)
        assertEquals(e, json.decodeFromString<ElementoDm>(json.encodeToString(e)))
    }
}
