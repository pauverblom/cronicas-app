package io.github.pauverblom.cronicas.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GruposLocalesTest {

    /** Lo que guardaba la versión 0.7. */
    private val antiguos = Json.decodeFromString(
        DatosGrupos.serializer(),
        """{"campanas":[{"id":1,"nombre":"La Marca"},{"id":2,"nombre":"Pozasdemugre"}],"miembros":{"1":1,"2":2,"3":1},"plegadas":[2],"siguienteId":3}"""
    )

    @Test
    fun losGruposAntiguosSeSiguenLeyendo() {
        assertEquals("La Marca", antiguos.grupoDe(3)?.nombre)
        assertEquals("Pozasdemugre", antiguos.grupoDe(2)?.nombre)
        assertNull(antiguos.grupoDe(4))
    }

    @Test
    fun unGrupoVacioDesaparece() {
        val d = antiguos.sacar(2)
        assertEquals(listOf("La Marca"), d.campanas.map { it.nombre })
        assertTrue(d.plegadas.isEmpty())
        assertEquals("La Marca", d.sacar(1).grupoDe(3)?.nombre)
    }
}
