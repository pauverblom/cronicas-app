package io.github.pauverblom.cronicas.data.mesa

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.AppDatabase
import io.github.pauverblom.cronicas.data.Backup
import io.github.pauverblom.cronicas.data.Caracteristicas
import io.github.pauverblom.cronicas.data.ImagenLista
import io.github.pauverblom.cronicas.data.Nota
import io.github.pauverblom.cronicas.data.Personaje
import io.github.pauverblom.cronicas.data.Repository
import io.github.pauverblom.cronicas.data.Tesoro
import io.github.pauverblom.cronicas.data.listaImagenes
import io.github.pauverblom.cronicas.data.sync.Canonica
import io.github.pauverblom.cronicas.data.sync.NubeImagenes
import io.github.pauverblom.cronicas.data.sync.SincronizadorImagenes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class MesasTest {

    private class NubeFalsa : NubeMesas {
        val enviadas = MutableStateFlow(emptyList<ImagenMesa>())
        override val disponible = true
        override suspend fun sesion() = Unit
        override suspend fun crear(codigo: String, nombre: String) = Unit
        override suspend fun nombre(codigo: String): String? = "Jueves".takeIf { codigo == CODIGO }
        override suspend fun enviar(codigo: String, titulo: String, imagen: ImagenLista) = enviadas.update {
            it + ImagenMesa("i${it.size}", titulo, imagen.bytes, imagen.ancho, imagen.alto, (it.size + 1) * 1_000_000L)
        }
        override suspend fun borrar(codigo: String, id: String) = enviadas.update { l -> l.filter { it.id != id } }
        override fun imagenes(codigo: String, desde: Long): Flow<List<ImagenMesa>> = enviadas.map { l -> l.filter { it.creado > desde } }
    }

    private object SinGuardar : GuardadoMesasPropias {
        override fun leer() = emptyList<MesaPropia>()
        override fun escribir(mesas: List<MesaPropia>) = Unit
    }

    private inner class Dispositivo(nube: NubeMesas, nombre: String) {
        private val ctx = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val repo = Repository(db)
        val dir = File(ctx.cacheDir, nombre)
        val almacen = AlmacenImagenes(File(dir, "imagenes"))
        val mesas = Mesas(repo, almacen, nube, SinGuardar, {}, scope)
        suspend fun personaje() = repo.crearPersonaje(Personaje(nombre = "Ghitano"), Caracteristicas(0), 8, Tesoro(0))
        suspend fun esperarNotas(pid: Long, n: Int): List<Nota> = withTimeout(5_000) { repo.notas(pid).first { it.size == n } }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mesa = MesaPropia(CODIGO, "Jueves")
    private fun imagen(b: Int) = ImagenLista(byteArrayOf(1, 2, b.toByte()), 400, 300)

    @After
    fun parar() = scope.cancel()

    @Test
    fun loQueEnviaElMasterAcabaEnLasNotas() = runBlocking {
        val nube = NubeFalsa()
        val d = Dispositivo(nube, "a")
        val pid = d.personaje()
        d.mesas.iniciar()
        assertEquals("Jueves", d.mesas.unir(pid, "abcd-efgh-jkmn"))
        d.mesas.enviar(mesa, "Puertas de Robleda", imagen(1))

        val nota = d.esperarNotas(pid, 1).single()
        assertEquals("Puertas de Robleda", nota.titulo)
        val i = nota.listaImagenes.single()
        assertEquals(400 to 300, i.ancho to i.alto)
        assertArrayEquals(imagen(1).bytes, d.almacen.leer(i.hash))
        assertEquals("Puertas de Robleda", withTimeout(5_000) { d.mesas.recibida.first { it != null } }!!.titulo)

        // Que se quite de la mesa no la quita de las notas, y borrar la nota no la vuelve a traer
        d.repo.deleteNota(nota.id)
        d.mesas.enviar(mesa, "Mapa", imagen(2))
        assertEquals(listOf("Mapa"), withTimeout(5_000) { d.repo.notas(pid).first { l -> l.any { it.titulo == "Mapa" } } }.map { it.titulo })
        d.mesas.borrar(mesa, nube.enviadas.value.last())
        delay(200)
        assertEquals(1, d.repo.notas(pid).first().size)
    }

    @Test
    fun dosDispositivosDelMismoPersonajeHacenLaMismaNota() = runBlocking {
        val nube = NubeFalsa()
        val a = Dispositivo(nube, "a")
        val b = Dispositivo(nube, "b")
        val pa = a.personaje()
        val pb = Backup.escribir(b.db, Backup.instantanea(a.repo, pa, conRetrato = false), sobre = null, b.dir)
        listOf(a to pa, b to pb).forEach { (d, pid) ->
            d.mesas.iniciar()
            d.mesas.unir(pid, CODIGO)
        }
        a.mesas.enviar(mesa, "Mapa", imagen(1))
        a.esperarNotas(pa, 1)
        b.esperarNotas(pb, 1)
        assertEquals(
            Canonica.de(Backup.instantanea(a.repo, pa, conRetrato = false)),
            Canonica.de(Backup.instantanea(b.repo, pb, conRetrato = false))
        )
    }

    @Test
    fun unCodigoQueNoExisteNoUne() = runBlocking {
        val d = Dispositivo(NubeFalsa(), "a")
        val pid = d.personaje()
        assertTrue(runCatching { d.mesas.unir(pid, "ZZZZZZZZZZZZ") }.exceptionOrNull() is IllegalArgumentException)
        assertNull(d.repo.getPersonaje(pid)!!.mesa)
    }

    @Test
    fun escribirMientrasLlegaLaFichaDeOtroDispositivoNoPierdeLaNota() = runBlocking {
        val d = Dispositivo(NubeFalsa(), "a")
        val pid = d.personaje()
        d.repo.guardarNota(Nota(personajeId = pid, titulo = "Mapa", uid = "u1"))
        val abierta = d.repo.notas(pid).first().single()
        // La ficha remota sustituye a la local: la nota pasa a tener otro id
        Backup.escribir(d.db, Backup.instantanea(d.repo, pid, conRetrato = false), sobre = pid, d.dir)
        d.repo.guardarNota(abierta.copy(trazos = "AQE="))
        assertEquals(listOf("AQE="), d.repo.notas(pid).first().map { it.trazos })
        // Y si en el otro dispositivo se borró, vuelve
        d.repo.deleteNota(d.repo.notas(pid).first().single().id)
        d.repo.guardarNota(abierta.copy(trazos = "AQI="))
        assertEquals(listOf("AQI="), d.repo.notas(pid).first().map { it.trazos })
    }

    @Test
    fun exportarEImportarLlevaLasImagenes() = runBlocking {
        val a = Dispositivo(NubeFalsa(), "a")
        val b = Dispositivo(NubeFalsa(), "b")
        val pid = a.personaje()
        val hash = a.almacen.guardar(imagen(7).bytes)
        a.repo.guardarNota(Nota(personajeId = pid, titulo = "Mapa", uid = "u1", imagenes = "$hash:400:300"))
        val nuevo = Backup.importar(b.repo, Backup.exportar(a.repo, pid, a.almacen), b.dir, b.almacen)
        assertEquals(hash, b.repo.notas(nuevo).first().single().listaImagenes.single().hash)
        assertArrayEquals(imagen(7).bytes, b.almacen.leer(hash))
        b.almacen.limpiar(b.repo.imagenesEnUso())
        assertArrayEquals(imagen(7).bytes, b.almacen.leer(hash))
        b.almacen.limpiar(emptySet())
        assertNull(b.almacen.leer(hash))
    }

    @Test
    fun lasImagenesViajanUnaVezEntreDispositivos() = runBlocking {
        val nube = mutableMapOf<String, ByteArray>()
        var subidas = 0
        fun adjuntos(d: Dispositivo) = SincronizadorImagenes(d.almacen, object : NubeImagenes {
            override suspend fun subir(codigo: String, hash: String, bytes: ByteArray) { subidas++; nube["$codigo/$hash"] = bytes }
            override suspend fun bajar(codigo: String, hash: String) = nube["$codigo/$hash"]
        }, { emptySet() }, {}, scope)
        val a = Dispositivo(NubeFalsa(), "a")
        val b = Dispositivo(NubeFalsa(), "b")
        val hash = a.almacen.guardar(imagen(3).bytes)
        val notas = listOf(Nota(personajeId = 1, imagenes = "$hash:400:300"))
        val sa = adjuntos(a)
        sa.revisar("C", notas)
        withTimeout(5_000) { while ("C/$hash" !in nube) delay(10) }
        delay(100)
        sa.revisar("C", notas)
        val sb = adjuntos(b)
        sb.revisar("C", notas)
        withTimeout(5_000) { while (b.almacen.leer(hash) == null) delay(10) }
        delay(100)
        sb.revisar("C", notas)
        delay(100)
        assertEquals(1, subidas)
    }

    private companion object {
        const val CODIGO = "ABCDEFGHJKMN"
    }
}
