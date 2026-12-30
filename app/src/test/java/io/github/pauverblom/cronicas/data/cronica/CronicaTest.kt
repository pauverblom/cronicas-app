package io.github.pauverblom.cronicas.data.cronica

import io.github.pauverblom.cronicas.data.cuenta.Sesion
import io.github.pauverblom.cronicas.data.cuenta.Usuario
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CronicaTest {
    private class Guardado(var json: String? = null) : GuardadoCronica {
        override fun leer() = json
        override fun escribir(json: String) { this.json = json }
        val ids get() = json?.let { Diario.deJson(it).relatos.map { r -> r.id } }.orEmpty()
    }

    private class Nube(inicial: FotoCronica?) : NubeCronica {
        override val disponible = true
        val foto = MutableStateFlow(inicial)
        var falla = false
        val subidas = mutableListOf<Diario>()
        override fun diario() = foto.filterNotNull()
        override suspend fun subir(d: Diario) {
            check(!falla) { "sin permiso" }
            subidas += d
            foto.value = foto.value!!.let { it.copy(diario = it.diario.mezclar(d), borrados = it.borrados - d.relatos.map { r -> r.id }.toSet()) }
        }
        override suspend fun borrar(id: String) {
            foto.value = foto.value!!.let { f -> f.copy(diario = f.diario.copy(relatos = f.diario.relatos.filter { it.id != id }), borrados = f.borrados + id) }
        }
    }

    private val scope = CoroutineScope(Dispatchers.Unconfined + Job())
    @After fun fin() = scope.cancel()

    private fun r(id: String, texto: String = "") = Relato(id, "Una", id, texto, Hex(10, 10), 1, 1, 622, "Ana", "1/1/2026")
    private fun foto(vararg r: Relato, borrados: Set<String> = emptySet(), confirmada: Boolean = true) =
        FotoCronica(Diario(mapOf("Una" to -1), r.toList()), borrados, confirmada)
    private fun cronica(g: Guardado, n: Nube) =
        Cronica(g, n, MutableStateFlow(Sesion.Dentro(Usuario("u", "Ana", ""))), scope).apply { iniciar() }

    @Test
    fun loQueSeEscribeAcabaEnLaNube() {
        val g = Guardado(); val n = Nube(foto(r("a")))
        val c = cronica(g, n)
        c.guardar(r("b"))
        assertEquals(listOf("a", "b"), c.diario.value.relatos.map { it.id })
        assertEquals(emptyList<String>(), g.ids)
        c.borrar("a")
        assertEquals(listOf("b"), c.diario.value.relatos.map { it.id })
    }

    @Test
    fun siLaNubeLoRechazaNoSePierde() {
        val g = Guardado(); val n = Nube(foto(r("a"))).apply { falla = true }
        cronica(g, n).guardar(r("b"))
        assertEquals(listOf("b"), g.ids)
        // Al volver a abrir la app
        n.falla = false
        val c = cronica(g, n)
        assertEquals(listOf("a", "b"), c.diario.value.relatos.map { it.id })
        assertEquals(emptyList<String>(), g.ids)
    }

    @Test
    fun loDeAntesNoPisaNiRecuperaLoDeLaNube() {
        val g = Guardado(Diario(mapOf("Una" to -2), listOf(r("a", "vieja"), r("b"), r("c"))).aJson())
        val n = Nube(foto(r("a", "nueva"), borrados = setOf("b")))
        val c = cronica(g, n)
        assertEquals(listOf("c"), n.subidas.flatMap { it.relatos }.map { it.id })
        assertEquals("nueva", c.diario.value.relato("a")!!.texto)
        assertEquals(setOf("a", "c"), c.diario.value.relatos.map { it.id }.toSet())
        assertEquals(-1, c.diario.value.campanas["Una"])
    }

    @Test
    fun noSubeNadaHastaQueConfirmaElServidor() {
        val g = Guardado(Diario(relatos = listOf(r("a", "vieja"))).aJson())
        val n = Nube(foto(confirmada = false))
        val c = cronica(g, n)
        assertTrue(n.subidas.isEmpty())
        n.foto.value = foto(r("a", "nueva"))
        assertTrue(n.subidas.isEmpty())
        assertEquals("nueva", c.diario.value.relato("a")!!.texto)
    }
}
