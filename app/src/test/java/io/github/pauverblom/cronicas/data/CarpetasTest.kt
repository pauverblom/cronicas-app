package io.github.pauverblom.cronicas.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pauverblom.cronicas.data.sync.Canonica
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class CarpetasTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: Repository

    @Before
    fun crear() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Application>(), AppDatabase::class.java).allowMainThreadQueries().build()
        repo = Repository(db)
    }

    @After
    fun cerrar() = db.close()

    private suspend fun personaje() = repo.crearPersonaje(Personaje(nombre = "Dako"), Caracteristicas(0), 8, Tesoro(0))
    private suspend fun notas(pid: Long) = repo.notas(pid).first()
    private suspend fun nota(pid: Long, titulo: String) = notas(pid).first { it.titulo == titulo }

    /** Una carpeta «Pistas» y las notas «Uno» y «Dos», la primera dentro. */
    private suspend fun conCarpeta(): Long {
        val pid = personaje()
        repo.insertNota(Nota(personajeId = pid, titulo = "Uno", uid = "u1"))
        repo.insertNota(Nota(personajeId = pid, titulo = "Dos", uid = "u2"))
        repo.insertNota(Nota(personajeId = pid, titulo = "Pistas", uid = "c1", esCarpeta = true))
        repo.moverNota(nota(pid, "Uno"), "c1")
        return pid
    }

    @Test
    fun meterYSacarUnaNotaLaDejaArriba() = runBlocking {
        val pid = conCarpeta()
        assertEquals("c1", nota(pid, "Uno").carpeta)
        assertEquals("", nota(pid, "Dos").carpeta)
        repo.moverNota(nota(pid, "Uno"), "")
        assertEquals("", nota(pid, "Uno").carpeta)
        assertEquals("Uno", notas(pid).first { !it.esCarpeta }.titulo)
    }

    @Test
    fun eliminarLaCarpetaConservaSusNotas() = runBlocking {
        val pid = conCarpeta()
        repo.deleteCarpeta(nota(pid, "Pistas"))
        assertEquals(setOf("Uno", "Dos"), notas(pid).map { it.titulo }.toSet())
        assertEquals("", nota(pid, "Uno").carpeta)
    }

    @Test
    fun unaCarpetaNoEntraEnOtra() = runBlocking {
        val pid = conCarpeta()
        repo.insertNota(Nota(personajeId = pid, titulo = "Lugares", uid = "c2", esCarpeta = true))
        repo.moverNota(nota(pid, "Lugares"), "c1")
        assertEquals("", nota(pid, "Lugares").carpeta)
    }

    /** La nota abierta en el editor cuando se cambió de carpeta en otro dispositivo no vuelve a la de antes. */
    @Test
    fun guardarUnaNotaNoLaCambiaDeCarpeta() = runBlocking {
        val pid = personaje()
        repo.insertNota(Nota(personajeId = pid, titulo = "Uno", uid = "u1"))
        val enElEditor = nota(pid, "Uno")
        repo.moverNota(enElEditor, "c1")
        repo.guardarNota(enElEditor.copy(contenido = "más"))
        assertEquals("c1", nota(pid, "Uno").carpeta)
        assertEquals("más", nota(pid, "Uno").contenido)
    }

    @Test
    fun lasCarpetasViajanConLaFicha() = runBlocking {
        val pid = conCarpeta()
        val antes = Backup.instantanea(repo, pid, conRetrato = false)
        val texto = Backup.json.encodeToString(PersonajeExportado.serializer(), antes)
        val dir = File(ApplicationProvider.getApplicationContext<Application>().filesDir, "retratos")
        val otro = Backup.escribir(db, Backup.json.decodeFromString(PersonajeExportado.serializer(), texto), sobre = null, dirRetratos = dir)
        assertEquals("c1", nota(otro, "Uno").carpeta)
        assertEquals(true, nota(otro, "Pistas").esCarpeta)
        assertEquals(Canonica.de(antes), Canonica.de(Backup.instantanea(repo, otro, conRetrato = false)))
        repo.moverNota(nota(pid, "Uno"), "")
        assertNotEquals(Canonica.de(antes), Canonica.de(Backup.instantanea(repo, pid, conRetrato = false)))
    }
}
