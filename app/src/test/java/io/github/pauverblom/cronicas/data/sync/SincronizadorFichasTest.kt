package io.github.pauverblom.cronicas.data.sync

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.AppDatabase
import io.github.pauverblom.cronicas.data.Backup
import io.github.pauverblom.cronicas.data.Caracteristicas
import io.github.pauverblom.cronicas.data.Copia
import io.github.pauverblom.cronicas.data.Copias
import io.github.pauverblom.cronicas.data.FichasLocalesRoom
import io.github.pauverblom.cronicas.data.MotivoCopia
import io.github.pauverblom.cronicas.data.Objeto
import io.github.pauverblom.cronicas.data.Personaje
import io.github.pauverblom.cronicas.data.PersonajeExportado
import io.github.pauverblom.cronicas.data.Repository
import io.github.pauverblom.cronicas.data.Tesoro
import io.github.pauverblom.cronicas.data.TextosEnArchivos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

/** La misma ficha en dos dispositivos, con la base de datos de verdad y una nube de mentira entre los dos. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class SincronizadorFichasTest {
    @get:Rule val carpeta = TemporaryFolder()

    private val documentos = MutableStateFlow<Map<String, FichaNube>>(emptyMap())
    private val retratos = HashMap<String, RetratoNube>()
    private var hora = 1_000L
    private val scopes = mutableListOf<CoroutineScope>()

    @After fun fin() = scopes.forEach { it.cancel() }

    private fun poner(codigo: String, e: EscrituraFicha) = synchronized(this) {
        e.retratoNuevo?.let { retratos[codigo] = it }
        documentos.update { it + (codigo to FichaNube(1, e.datos, e.retrato, false, ++hora)) }
    }

    /** [dir] se conserva al cerrar la app y volver a abrirla. */
    private inner class Dispositivo(val dir: File, val db: AppDatabase = nuevaBase()) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val conRed = MutableStateFlow(true)
        /** Se llama entre leer y escribir en la nube. */
        var aMedias: suspend () -> Unit = {}
        /** La nube lo guarda, pero la respuesta no llega. */
        var sinRespuesta = false
        /** La subida se da por perdida, pero sigue en marcha y llega más tarde. */
        var tarde = false
        val repo = Repository(db)
        val locales = FichasLocalesRoom(repo, File(dir, "retratos"))
        val textos = TextosEnArchivos(File(dir, "fichas"))
        val copias = Copias(textos, locales, scope, System::currentTimeMillis)
        private val vinculos = File(dir, "vinculos")
        private fun red() = check(conRed.value) { "sin red" }

        private val nube = object : NubeFichas {
            override fun exigirSesion() = Unit
            override suspend fun leer(codigo: String): FichaNube? { red(); return documentos.value[codigo] }
            override suspend fun crear(codigo: String, e: EscrituraFicha) { scope.launch { conRed.first { it }; poner(codigo, e) } }
            override suspend fun modificar(codigo: String, f: (FichaNube?) -> EscrituraFicha?) {
                if (tarde) {
                    tarde = false
                    scope.launch { delay(2_000); runCatching { modificar(codigo, f) } }
                    error("tarda demasiado")
                }
                while (true) {
                    red()
                    val antes = documentos.value[codigo]
                    val e = f(antes)
                    aMedias()
                    val hecho = synchronized(this@SincronizadorFichasTest) { (documentos.value[codigo] === antes).also { if (it && e != null) poner(codigo, e) } }
                    if (hecho) { if (sinRespuesta) { sinRespuesta = false; error("se ha cortado") }; return }
                }
            }
            override suspend fun esperarEnvios() = red()
            override fun escuchar(codigo: String, alCambiar: (FichaNube) -> Unit): () -> Unit {
                val t = scope.launch { documentos.collect { m -> conRed.first { it }; m[codigo]?.let(alCambiar) } }
                return { t.cancel() }
            }
            override suspend fun leerRetrato(codigo: String): RetratoNube? { red(); return retratos[codigo] }
        }
        private val sinImagenes = SincronizadorImagenes(AlmacenImagenes(File(dir, "imagenes")), object : NubeImagenes {
            override suspend fun subir(codigo: String, hash: String, bytes: ByteArray) = Unit
            override suspend fun bajar(codigo: String, hash: String): ByteArray? = null
        }, { emptySet() }, {}, scope)

        val sinc = object : SincronizadorFichas(
            locales, nube, object : GuardadoVinculos {
                override fun leer() = vinculos.takeIf { it.exists() }?.readLines().orEmpty().associate { it.substringBefore(' ').toLong() to it.substringAfter(' ') }
                override fun escribir(v: Map<Long, String>) = vinculos.writeText(v.entries.joinToString("\n") { "${it.key} ${it.value}" })
            },
            textos, copias, sinImagenes, scope,
            { b -> MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) } }, { kotlin.random.Random.nextInt(it) }, System::currentTimeMillis
        ) { init { empezar() } }

        /** Cierra la app y la vuelve a abrir, con los mismos datos. */
        fun reabrir(): Dispositivo { scope.cancel(); return Dispositivo(dir, db) }

        suspend fun ficha(pid: Long): PersonajeExportado = Backup.instantanea(repo, pid, conRetrato = false)
        suspend fun pg(pid: Long, n: Int) = repo.upsertEstado(repo.getEstado(pid)!!.copy(pgActuales = n))
        suspend fun anadir(pid: Long, nombre: String) { repo.insertObjeto(Objeto(personajeId = pid, nombre = nombre)) }
        suspend fun objetos(pid: Long) = ficha(pid).objetos.map { it.nombre }.sorted()
        suspend fun motivos(pid: Long) = copias.todas.value.filter { it.pid == pid }.map { it.motivo }
    }

    private fun nuevaBase() = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Application>(), AppDatabase::class.java).allowMainThreadQueries().build()

    private suspend fun hasta(que: String, f: suspend () -> Boolean) =
        try { withTimeout(25_000) { while (!f()) delay(40) } } catch (e: kotlinx.coroutines.TimeoutCancellationException) { throw AssertionError("No ha pasado: $que") }

    private class Dos<D>(val a: D, val pa: Long, val b: D, val pb: Long, val codigo: String)

    private suspend fun dos(): Dos<Dispositivo> {
        val a = Dispositivo(carpeta.newFolder())
        val b = Dispositivo(carpeta.newFolder())
        val pa = a.repo.crearPersonaje(Personaje(nombre = "Ghitano"), Caracteristicas(0), 8, Tesoro(0, oro = 10))
        a.anadir(pa, "Daga")
        val codigo = a.sinc.activar(pa)
        a.sinc.seguir(setOf(codigo))
        hasta("está en la nube") { codigo in documentos.value }
        val pb = b.sinc.vincular(codigo)
        b.sinc.seguir(setOf(codigo))
        return Dos(a, pa, b, pb, codigo)
    }

    private suspend fun Dos<Dispositivo>.iguales(objetos: List<String>) = hasta("las dos fichas con $objetos") {
        a.objetos(pa) == objetos && b.objetos(pb) == objetos && Fusion.iguales(a.ficha(pa), b.ficha(pb))
    }

    private fun enNube(codigo: String) = Backup.json.decodeFromString(PersonajeExportado.serializer(), documentos.value.getValue(codigo).datos)

    @Test
    fun loHechoSinConexionNoPisaLoDelOtro() = runBlocking {
        dos().run {
            a.conRed.value = false
            a.pg(pa, 3)
            a.anadir(pa, "Espada")
            b.anadir(pb, "Cuerda")
            b.repo.upsertTesoro(Tesoro(pb, oro = 50))
            hasta("sube lo de b") { enNube(codigo).objetos.size == 2 && enNube(codigo).tesoro!!.oro == 50 }
            delay(600)
            a.conRed.value = true
            iguales(listOf("Cuerda", "Daga", "Espada"))
            assertEquals(3, b.ficha(pb).estado!!.pgActuales)
            assertEquals(50, a.ficha(pa).tesoro!!.oro)
            assertTrue(MotivoCopia.ANTES in a.motivos(pa))
        }
    }

    @Test
    fun cerrarLaAppAntesDeSubirNoPierdeNada() = runBlocking {
        dos().run {
            a.conRed.value = false
            a.anadir(pa, "Espada")
            val otra = a.reabrir()
            b.anadir(pb, "Cuerda")
            otra.sinc.seguir(setOf(codigo))
            hasta("las dos") { otra.objetos(pa) == listOf("Cuerda", "Daga", "Espada") && b.objetos(pb) == listOf("Cuerda", "Daga", "Espada") }
        }
    }

    @Test
    fun loQueSeTocaMientrasSeSubeNoSeDeshace() = runBlocking {
        dos().run {
            // Con la subida a medias, aquí se cambia otra vez (y se vuelve al valor de antes) y el otro dispositivo escribe
            var veces = 0
            a.aMedias = {
                if (veces++ == 0) {
                    a.pg(pa, 8)
                    a.anadir(pa, "Espada")
                    b.anadir(pb, "Cuerda")
                    hasta("sube lo de b") { enNube(codigo).objetos.any { it.nombre == "Cuerda" } }
                }
            }
            a.pg(pa, 7)
            iguales(listOf("Cuerda", "Daga", "Espada"))
            hasta("los PG") { a.ficha(pa).estado!!.pgActuales == 8 && b.ficha(pb).estado!!.pgActuales == 8 }
            assertTrue(veces >= 2)
        }
    }

    @Test
    fun siLaRespuestaSePierdeNoSeRepiteLoAnadido() = runBlocking {
        dos().run {
            a.sinRespuesta = true
            a.anadir(pa, "Espada")
            hasta("sube") { enNube(codigo).objetos.size == 2 }
            delay(6_500)
            iguales(listOf("Daga", "Espada"))
        }
    }

    @Test
    fun unaSubidaQueLlegaTardeNoDeshaceLaSiguiente() = runBlocking {
        dos().run {
            a.tarde = true
            a.pg(pa, 3)
            hasta("la primera se ha dado por perdida") { !a.tarde }
            a.pg(pa, 5)
            hasta("sube la segunda") { enNube(codigo).estado!!.pgActuales == 5 }
            delay(2_500)
            assertEquals(5, enNube(codigo).estado!!.pgActuales)
            assertEquals(5, a.ficha(pa).estado!!.pgActuales)
        }
    }

    @Test
    fun siUnaVersionAntiguaPisaLaFichaQuedaUnaCopia() = runBlocking {
        dos().run {
            val vieja = enNube(codigo)
            a.anadir(pa, "Espada")
            iguales(listOf("Daga", "Espada"))
            poner(codigo, EscrituraFicha(Backup.json.encodeToString(PersonajeExportado.serializer(), vieja), "", null, null))
            iguales(listOf("Daga"))
            hasta("hay copia") { MotivoCopia.ANTES in a.motivos(pa) }
            // Y recuperarla llega a los dos
            val copia: Copia = a.copias.todas.value.first { it.motivo == MotivoCopia.ANTES && it.objetos == 2 }
            assertEquals(pa, a.copias.recuperar(copia))
            iguales(listOf("Daga", "Espada"))
        }
    }

    @Test
    fun siLosDosCambianLoMismoSeGuardaLaOtra() = runBlocking {
        dos().run {
            a.conRed.value = false
            a.pg(pa, 3)
            b.pg(pb, 5)
            hasta("sube lo de b") { enNube(codigo).estado!!.pgActuales == 5 }
            delay(600)
            a.conRed.value = true
            hasta("los dos con 3") { a.ficha(pa).estado!!.pgActuales == 3 && b.ficha(pb).estado!!.pgActuales == 3 }
            hasta("la otra, guardada") { a.copias.todas.value.any { it.motivo == MotivoCopia.OTRA && it.pg == 5 } }
            assertTrue(b.copias.todas.value.any { it.pg == 5 })
        }
    }

    @Test
    fun alActualizarDesdeUnaVersionSinBaseNoSePierdeLoDeAqui() = runBlocking {
        dos().run {
            a.scope.cancel()
            a.textos.claves().forEach { a.textos.borrar(it) }
            a.anadir(pa, "Espada")
            b.anadir(pb, "Cuerda")
            hasta("sube lo de b") { enNube(codigo).objetos.size == 2 }
            val nueva = a.reabrir()
            nueva.sinc.seguir(setOf(codigo))
            hasta("llega lo de la nube") { nueva.objetos(pa) == listOf("Cuerda", "Daga") }
            // No se sabe qué es más nuevo: gana la nube, como antes, pero lo de aquí queda guardado
            assertTrue(nueva.copias.todas.value.any { it.motivo == MotivoCopia.ANTES && it.objetos == 2 })
        }
    }

    @Test
    fun creadoSinConexionLlegaEnteroAlVolver() = runBlocking {
        val a = Dispositivo(carpeta.newFolder()).apply { conRed.value = false }
        val pid = a.repo.crearPersonaje(Personaje(nombre = "Nuevo"), Caracteristicas(0), 8, Tesoro(0))
        val codigo = a.sinc.activar(pid)
        a.sinc.seguir(setOf(codigo))
        a.anadir(pid, "Espada")
        delay(800)
        assertNull(documentos.value[codigo])
        a.conRed.value = true
        hasta("llega con la espada") { documentos.value[codigo] != null && enNube(codigo).objetos.size == 1 }
    }

    @Test
    fun elRetratoCambiadoSinConexionSeSubeAunqueSeCierreLaApp() = runBlocking {
        dos().run {
            a.conRed.value = false
            a.locales.ponerRetrato(pa, byteArrayOf(1, 2, 3))
            delay(600)
            val otra = a.reabrir()
            otra.sinc.seguir(setOf(codigo))
            hasta("llega el retrato") { b.locales.retrato(pb) != null }
            assertArrayEquals(byteArrayOf(1, 2, 3), b.locales.retrato(pb))
            assertArrayEquals(byteArrayOf(1, 2, 3), otra.locales.retrato(pa))
        }
    }

    @Test
    fun sinConexionNoSePuedeTerminarYEnCalmaNoSeEscribeNada() = runBlocking {
        dos().run {
            a.anadir(pa, "Espada")
            iguales(listOf("Daga", "Espada"))
            delay(1_500)
            val antes = documentos.value[codigo]
            delay(2_500)
            assertTrue(antes === documentos.value[codigo])
            a.conRed.value = false
            a.anadir(pa, "Cuerda")
            assertTrue(runCatching { a.sinc.terminar() }.isFailure)
            a.conRed.value = true
            a.sinc.terminar()
            assertEquals(3, enNube(codigo).objetos.size)
        }
    }
}
