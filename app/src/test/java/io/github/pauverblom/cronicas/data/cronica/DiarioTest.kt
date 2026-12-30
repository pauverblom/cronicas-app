package io.github.pauverblom.cronicas.data.cronica

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiarioTest {

    /** Sacados de la función idDe del diario web de Jorge, en hexágonos al azar. */
    @Test
    fun numeraComoElDiarioWeb() {
        mapOf(
            "121,46" to "519-6", "22,111" to "96-15", "125,120" to "531-22", "146,37" to "619-24", "102,2" to "435-11",
            "125,52" to "520-8", "49,96" to "221-20", "59,84" to "244-36", "29,82" to "117-8", "54,67" to "216-26",
            "118,19" to "489-2", "58,27" to "235-15", "101,88" to "424-8", "215,24" to "897-36", "27,43" to "110-28",
            "105,18" to "437-35", "7,85" to "41-3", "194,130" to "839-4", "240,14" to "998-9", "81,55" to "342-4",
            "238,21" to "999-15", "137,106" to "580-8", "211,36" to "899-34", "141,37" to "594-4", "164,109" to "708-1",
            "23,139" to "101-5", "15,141" to "76-2", "93,47" to "391-30", "191,25" to "796-5", "171,117" to "735-2",
            "62,24" to "260-17", "93,19" to "387-4", "71,109" to "300-5", "142,36" to "593-33", "82,116" to "352-8",
            "63,121" to "276-28", "198,137" to "840-12", "163,134" to "712-10", "138,100" to "604-20", "2,9" to "2-68"
        ).forEach { (clave, nombre) -> assertEquals(clave, nombre, Hex.deClave(clave)!!.nombre) }
    }

    @Test
    fun encuentraElHexagonoDeUnPunto() {
        for (h in listOf(Hex(0, 0), Hex(107, 60), Hex(108, 59))) {
            assertEquals(h, Hex.en(h.x, h.y))
            assertEquals(h, Hex.en(h.x + 12, h.y - 18))
        }
    }

    @Test
    fun rechazaClavesQueNoSonDelMapa() {
        for (mala in listOf("", "5", "a,b", "1,2,3", "9999,3", "-4,3")) assertNull(mala, Hex.deClave(mala))
    }

    private fun entrada(id: String, orden: String?, sesion: String = "\"1\"", pos: String = "10,10") =
        """{"id":"$id","campana":"Una","titulo":"$id","texto":"a\nb","sesion":$sesion,"anio":"622","autor":"Ana","fecha":"1/1/2026","hex":"1-1","pos":"$pos"${orden?.let { ",\"orden\":\"$it\"" }.orEmpty()}}"""

    private fun copia(vararg entradas: String) = """{"campanas":{"Una":"#1e9e3a"},"entradas":[${entradas.joinToString(",")}],"lugares":{"Robleda":"107,60"}}"""

    @Test
    fun daElHuecoDeSuSesionALasQueNoDicenSuOrden() {
        val d = Diario.deJson(copia(entrada("c", "3"), entrada("b", null), entrada("a", "1"), entrada("d", "1", sesion = "2")))
        assertEquals(listOf("a", "b", "c", "d"), d.de("Una").map { it.id })
        assertEquals(2, d.relato("b")!!.orden)
    }

    @Test
    fun saltaLasHistoriasQueNoSeEntienden() {
        var saltadas = 0
        val d = Diario.deJson(copia(entrada("a", "1"), entrada("b", "2", pos = "nada"), "3")) { saltadas = it }
        assertEquals(1, d.relatos.size)
        assertEquals(2, saltadas)
        assertTrue(runCatching { Diario.deJson("""{"personaje":{}}""") }.isFailure)
    }

    @Test
    fun loQueSeExportaSeVuelveALeerIgual() {
        val d = Diario.deJson(copia(entrada("a", "1"), entrada("b", null)))
        assertEquals(d, Diario.deJson(d.aJson()))
        assertEquals(0xFF1E9E3A.toInt(), d.campanas["Una"])
        assertEquals(Hex(107, 60), d.hexDe(LUGARES.first { it.nombre == "Robleda" }))
    }

    @Test
    fun importarDosVecesNoRepite() {
        val d = Diario.deJson(copia(entrada("a", "1")))
        assertEquals(1, d.mezclar(d).relatos.size)
    }

    @Test
    fun nombraElSitioPorElLugarMasCercano() {
        val d = Diario()
        val robleda = LUGARES.first { it.nombre == "Robleda" }.hex
        assertEquals("Robleda", d.nombreDe(robleda))
        assertEquals("Junto a Robleda", d.nombreDe(Hex(robleda.k, robleda.r + 1)))
        assertEquals("Hexágono 2-68", d.nombreDe(Hex(2, 9)))
    }
}
