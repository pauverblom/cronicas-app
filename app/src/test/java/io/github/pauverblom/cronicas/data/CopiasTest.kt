package io.github.pauverblom.cronicas.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class CopiasTest {
    @get:Rule val carpeta = TemporaryFolder()

    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Application>(), AppDatabase::class.java).allowMainThreadQueries().build()
    private val repo = Repository(db)
    private var ahora = 1_000_000_000_000L
    private val locales by lazy { FichasLocalesRoom(repo, carpeta.newFolder()) }
    private val textos by lazy { TextosEnArchivos(carpeta.newFolder()) }
    private fun copias() = Copias(textos, locales, CoroutineScope(Dispatchers.Default)) { ahora }

    private suspend fun personaje() = repo.crearPersonaje(Personaje(nombre = "Ghitano", mesa = "AAAA"), Caracteristicas(0), 8, Tesoro(0))
    private suspend fun Copias.guardar(pid: Long, m: MotivoCopia = MotivoCopia.ANTES) = guardar(pid, locales.leer(pid)!!, m)

    @Test
    fun seRecuperaLaCopiaYTambienLoQueHabiaAntes() = runBlocking {
        val c = copias()
        val pid = personaje()
        repo.insertObjeto(Objeto(personajeId = pid, nombre = "Daga"))
        c.guardar(pid)
        c.guardar(pid)
        assertEquals("sin cambios no se repite", 1, c.todas.value.size)
        repo.deleteObjeto(locales.leer(pid)!!.objetos.single())
        repo.setMesa(pid, "BBBB")
        ahora += 1000

        // Otra vez abierta la app
        val d = copias()
        assertEquals(emptySet<String>(), d.imagenesEnUso())
        assertEquals(pid, d.recuperar(d.todas.value.single()))
        assertEquals("Daga", locales.leer(pid)!!.objetos.single().nombre)
        assertEquals("sigue en la campaña de ahora", "BBBB", repo.getPersonaje(pid)!!.mesa)
        d.recuperar(d.todas.value.first { it.motivo == MotivoCopia.RECUPERAR })
        assertTrue(locales.leer(pid)!!.objetos.isEmpty())
    }

    @Test
    fun elPersonajeEliminadoVuelveComoNuevo() = runBlocking {
        val c = copias()
        val pid = personaje()
        c.antesDeBorrar(pid)
        locales.borrar(pid)
        val nuevo = c.recuperar(c.todas.value.single())
        assertNotEquals(pid, nuevo)
        assertEquals("Ghitano" to null, repo.getPersonaje(nuevo)!!.let { it.nombre to it.mesa })
        c.vaciar()
        assertEquals(emptySet<String>(), textos.claves())
    }

    @Test
    fun deLosPersonajesDeOtrosNoSeGuardaNada() = runBlocking {
        val c = copias().apply { ajeno = { true } }
        c.guardar(personaje())
        assertEquals(emptyList<Copia>(), c.todas.value)
    }

    @Test
    fun quedanLasUltimasYUnaDeCadaDia() {
        val hora = 60 * 60_000L
        val dia = 24 * hora
        val hoy = 20_000 * dia + 23 * hora
        fun copia(h: Long, m: MotivoCopia) = Copia("$m$h", 1, "", 1, 0, 0, 0, 0, h, m, emptySet(), "$h")
        val automaticas = (0 until 24 * 30).map { copia(hoy - it * hora, MotivoCopia.AUTOMATICA) }
        val otra = copia(hoy - 3 * dia, MotivoCopia.OTRA)
        val sobran = Copias.sobran(automaticas + otra, hoy)
        val quedan = automaticas.filter { it.id !in sobran }
        assertTrue(otra.id !in sobran)
        assertTrue((0 until 12).all { automaticas[it] in quedan })
        assertEquals((0L..13L).toList(), quedan.map { (hoy - it.hora) / dia }.distinct())
        assertTrue(quedan.size in 20..30)
        // Con todas antiguas, la última se queda
        assertEquals(setOf("${MotivoCopia.ANTES}1"), Copias.sobran(listOf(copia(1, MotivoCopia.ANTES), copia(2, MotivoCopia.ANTES)), hoy))
    }
}
