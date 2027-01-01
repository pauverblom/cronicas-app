package io.github.pauverblom.cronicas.data.campana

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
import io.github.pauverblom.cronicas.data.Objeto
import io.github.pauverblom.cronicas.data.Personaje
import io.github.pauverblom.cronicas.data.PersonajeExportado
import io.github.pauverblom.cronicas.data.Repository
import io.github.pauverblom.cronicas.data.Tesoro
import io.github.pauverblom.cronicas.data.cuenta.Cuenta
import io.github.pauverblom.cronicas.data.cuenta.NubeCuenta
import io.github.pauverblom.cronicas.data.cuenta.Reclamo
import io.github.pauverblom.cronicas.data.cuenta.Sesion
import io.github.pauverblom.cronicas.data.cuenta.Usuario
import io.github.pauverblom.cronicas.data.listaImagenes
import io.github.pauverblom.cronicas.data.sync.Canonica
import io.github.pauverblom.cronicas.data.sync.NubeImagenes
import io.github.pauverblom.cronicas.data.sync.SincronizadorImagenes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class CampanasTest {

    /** La nube que comparten los dispositivos de una prueba. */
    private class NubeFalsa : NubeCampanas {
        val campanas = MutableStateFlow(emptyMap<String, Campana>())
        /** «campaña/personaje» → nombre. */
        val apuntados = MutableStateFlow(emptyMap<String, String>())
        val enviadas = MutableStateFlow(emptyList<ImagenCampana>())
        /** Los personajes, por su código. */
        val fichas = MutableStateFlow(emptyMap<String, Documento>())
        /** Quién dirige cada campaña. */
        val masters = mutableMapOf<String, String>()
        val sinConexion = MutableStateFlow(false)

        /** La nube como la ve la cuenta de un dispositivo. */
        fun de(uid: () -> String): NubeCampanas = object : NubeCampanas by this {
            private fun Campana.vista() = copy(dirigida = masters[codigo] == uid())
            override suspend fun crear(c: Campana) { masters[c.codigo] = uid(); this@NubeFalsa.crear(c) }
            override suspend fun leer(codigo: String) = this@NubeFalsa.leer(codigo)?.vista()
            override fun campana(codigo: String) = this@NubeFalsa.campana(codigo).map { it?.vista() }
            override fun dirigidas() = campanas.map { m -> m.values.filter { masters[it.codigo] == uid() }.map { it.vista() } }.distinctUntilChanged()
            override suspend fun inscribir(codigo: String, personaje: String, nombre: String, jugador: String) {
                // Como las reglas: solo los propios, y en la campaña que dice su ficha
                val d = fichas.value.getValue(personaje)
                check(d.dueno == uid() && d.ficha.personaje.mesa == codigo) { "Sin permiso" }
                this@NubeFalsa.inscribir(codigo, personaje, nombre, jugador)
            }
            override fun personajes(codigo: String) =
                this@NubeFalsa.personajes(codigo).map { l -> l.filter { fichas.value[it]?.dueno != uid() }.toSet() }.distinctUntilChanged()

            // Como las reglas: el dueño de la ficha, o quien dirige la campaña del susurro si es la de la ficha
            private fun esSuyo(personaje: String) = fichas.value[personaje]?.dueno == uid()
            private fun narra(personaje: String, campana: String) =
                fichas.value[personaje]?.let { !it.borrado && it.dueno != null && it.ficha.personaje.mesa == campana } == true && masters[campana] == uid()
            override suspend fun susurrar(personaje: String, s: Susurro) {
                check(if (s.deDm) narra(personaje, s.campana) else esSuyo(personaje) && s.objeto == null && s.imagen == null) { "Sin permiso" }
                this@NubeFalsa.susurrar(personaje, s)
            }
            override fun susurros(personaje: String, campana: String) = combine(this@NubeFalsa.susurros(personaje, campana), fichas) { l, _ ->
                check(esSuyo(personaje) || narra(personaje, campana)) { "Sin permiso" }
                l
            }.distinctUntilChanged()
        }

        /** Cada personaje con sus susurros. */
        val susurros = MutableStateFlow(emptyMap<String, List<Susurro>>())
        private fun cambiar(personaje: String, id: String, f: (Susurro) -> Susurro) =
            susurros.update { m -> m + (personaje to m.getValue(personaje).map { if (it.id == id) f(it) else it }) }
        private var hora = 0L
        /** La respuesta del servidor al coger un objeto se pierde por el camino. */
        var seCortaAlCoger = false
        override suspend fun susurrar(personaje: String, s: Susurro) =
            susurros.update { it + (personaje to it[personaje].orEmpty() + s.copy(creado = ++hora * 1_000_000)) }
        override fun susurros(personaje: String, campana: String): Flow<List<Susurro>> =
            susurros.map { m -> m[personaje].orEmpty().filter { it.campana == campana } }.distinctUntilChanged()
        override suspend fun susurroLeido(personaje: String, id: String) = cambiar(personaje, id) { it.copy(leido = it.leido ?: 99) }
        override suspend fun coger(personaje: String, id: String, marca: String): Boolean = synchronized(this) {
            check(!sinConexion.value) { "Sin conexión" }
            cambiar(personaje, id) { if (it.cogido == null) it.copy(cogido = 99, cogidoPor = marca) else it }
            check(!seCortaAlCoger) { "Se ha cortado" }
            susurros.value.getValue(personaje).first { it.id == id }.cogidoPor == marca
        }

        override val disponible = true
        override suspend fun sesion() = Unit
        override suspend fun crear(c: Campana) = campanas.update { it + (c.codigo to c.copy(dirigida = false, confirmada = false)) }
        override suspend fun actualizar(c: Campana) = campanas.update { it + (c.codigo to c.copy(dirigida = false, confirmada = false, ambiente = it[c.codigo]?.ambiente)) }
        override suspend fun ambientar(codigo: String, ambiente: String?) = campanas.update { it + (codigo to it.getValue(codigo).copy(ambiente = ambiente)) }
        override suspend fun borrar(codigo: String) {
            apuntados.update { m -> m.filterKeys { !it.startsWith("$codigo/") } }
            campanas.update { it - codigo }
        }
        override suspend fun leer(codigo: String) = campanas.value[codigo]
        override fun campana(codigo: String): Flow<Campana?> = campanas.map { it[codigo] }.distinctUntilChanged()
        override fun dirigidas(): Flow<List<Campana>> = error("Depende de la cuenta")
        override suspend fun inscribir(codigo: String, personaje: String, nombre: String, jugador: String) = apuntados.update { it + ("$codigo/$personaje" to nombre) }
        override suspend fun darDeBaja(codigo: String, personaje: String) = apuntados.update { it - "$codigo/$personaje" }
        override fun personajes(codigo: String): Flow<Set<String>> =
            apuntados.map { m -> m.keys.filter { it.startsWith("$codigo/") }.map { it.substringAfter('/') }.toSet() }.distinctUntilChanged()
        override suspend fun enviar(codigo: String, titulo: String, imagen: ImagenLista) = enviadas.update {
            it + ImagenCampana("i${it.size}", titulo, imagen.bytes, imagen.ancho, imagen.alto, (it.size + 1) * 1_000_000L)
        }
        override suspend fun borrarImagen(codigo: String, id: String) = enviadas.update { l -> l.filter { it.id != id } }
        override fun imagenes(codigo: String, desde: Long): Flow<List<ImagenCampana>> = enviadas.map { l -> l.filter { it.creado > desde } }
    }

    /** `personajes/{codigo}`. Los de antes de las cuentas no tienen dueño. */
    private class Documento(val ficha: PersonajeExportado, val dueno: String?, val borrado: Boolean = false)

    private class EnMemoria(private var estado: EstadoCampanas?, private val mesas: List<MesaPropia>) : GuardadoCampanas {
        override fun leer() = estado
        override fun escribir(e: EstadoCampanas) { estado = e }
        override fun mesasAntiguas() = mesas
    }

    private inner class Dispositivo(private val nube: NubeFalsa, nombre: String, conocidas: List<Campana> = listOf(jueves), mesas: List<MesaPropia>? = null, uid: String? = nombre) {
        private val ctx = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val repo = Repository(db)
        val dir = File(ctx.cacheDir, nombre)
        val almacen = AlmacenImagenes(File(dir, "imagenes"))

        val sesion = MutableStateFlow(uid?.let(::dentro) ?: Sesion.Fuera)
        private fun dentro(uid: String): Sesion = Sesion.Dentro(Usuario(uid, uid, ""))
        private fun uid() = (sesion.value as Sesion.Dentro).usuario.uid
        fun entrar(uid: String) { sesion.value = dentro(uid) }

        val vinculos = MutableStateFlow(emptyMap<Long, String>())

        /** Como Sincronizador: sube lo que cambia aquí y aplica lo que cambia fuera, comparando la forma normalizada. */
        val fichas = object : FichasSincronizadas {
            override val vinculos = this@Dispositivo.vinculos
            private val ultima = mutableMapOf<Long, String>()
            private val mutex = Mutex()
            private var cuantas = 0
            private val seguidos = MutableStateFlow(emptySet<String>())

            init {
                scope.launch {
                    // Los resúmenes no cambian al cambiar el equipo
                    val equipos = vinculos.flatMapLatest { v -> combine(v.keys.map { repo.objetos(it) } + flowOf(emptyList())) { it.toList() } }
                    combine(repo.resumenes(), equipos, vinculos, seguidos) { _, _, v, s -> v.filterValues { it in s } }
                        .collect { v -> v.forEach { (pid, c) -> subir(pid, c) } }
                }
                scope.launch {
                    combine(nube.fichas, seguidos) { m, s -> m.filterKeys { it in s } }.collect { m ->
                        vinculos.value.forEach { (pid, c) -> m[c]?.takeIf { !it.borrado }?.let { bajar(pid, it.ficha) } }
                    }
                }
            }

            override suspend fun seguir(codigos: Set<String>) = mutex.withLock {
                for ((pid, c) in vinculos.value) if (c in codigos && pid !in ultima && repo.getPersonaje(pid) != null) {
                    ultima[pid] = Canonica.de(Backup.instantanea(repo, pid, conRetrato = false))
                }
                seguidos.value = codigos
            }

            private suspend fun subir(pid: Long, codigo: String, dueno: String? = null) = mutex.withLock {
                if (repo.getPersonaje(pid) == null) return@withLock desvincular(pid)
                val e = Backup.instantanea(repo, pid, conRetrato = false)
                if (ultima.put(pid, Canonica.de(e)) != Canonica.de(e)) nube.fichas.update { m ->
                    val antes = m[codigo]
                    if (antes?.borrado == true) m else m + (codigo to Documento(e, dueno ?: antes?.dueno))
                }
            }

            override suspend fun subir(pid: Long) { vinculos.value[pid]?.let { subir(pid, it) } }
            override suspend fun terminar() {
                check(!nube.sinConexion.value) { "Sin conexión" }
                vinculos.value.keys.forEach { subir(it) }
            }

            private suspend fun bajar(pid: Long, e: PersonajeExportado) = mutex.withLock {
                if (pid in vinculos.value && ultima.put(pid, Canonica.de(e)) != Canonica.de(e)) Backup.escribir(db, e, sobre = pid, dir)
                Unit
            }

            override suspend fun activar(pid: Long): String = vinculos.value[pid] ?: "$nombre${cuantas++}".padEnd(12, 'X').uppercase().also { c ->
                vinculos.update { it + (pid to c) }
                subir(pid, c, uid())
            }

            override suspend fun vincular(codigo: String): Long {
                vinculos.value.entries.firstOrNull { it.value == codigo }?.let { return it.key }
                val e = requireNotNull(nube.fichas.value[codigo]?.takeIf { !it.borrado }).ficha
                return mutex.withLock {
                    val pid = Backup.escribir(db, e, sobre = null, dir)
                    ultima[pid] = Canonica.de(e)
                    vinculos.update { it + (pid to codigo) }
                    pid
                }
            }

            override suspend fun desvincular(pid: Long) {
                ultima.remove(pid)
                vinculos.update { it - pid }
            }
            override suspend fun quitar(pid: Long) = mutex.withLock {
                repo.getPersonaje(pid)?.let { repo.deletePersonaje(it) }
                desvincular(pid)
            }
            override suspend fun ponerAlDia(pid: Long) = Unit
        }

        val guardado = EnMemoria(if (mesas == null) EstadoCampanas(conocidas) else null, mesas.orEmpty())
        val campanas = Campanas(repo, almacen, nube.de(::uid), fichas, guardado, scope)
        val cuenta = Cuenta(repo, object : NubeCuenta {
            override val disponible = true
            override val sesion = this@Dispositivo.sesion
            override suspend fun salir() { sesion.value = Sesion.Fuera }
            override suspend fun olvidar() = Unit
            override fun personajes(): Flow<Map<String, Boolean>> =
                nube.fichas.map { m -> m.filterValues { it.dueno == uid() }.mapValues { it.value.borrado } }.distinctUntilChanged()
            override suspend fun reclamar(codigo: String): Reclamo {
                val d = nube.fichas.value[codigo] ?: return Reclamo.NO_EXISTE
                if (d.dueno == null) nube.fichas.update { it + (codigo to Documento(d.ficha, uid())) }
                return if (nube.fichas.value.getValue(codigo).dueno == uid()) Reclamo.HECHO else Reclamo.DE_OTRA
            }
            override fun borrar(codigo: String, imagenes: List<String>) =
                nube.fichas.update { it + (codigo to Documento(it.getValue(codigo).ficha, uid(), borrado = true)) }
            override suspend fun esperarEnvios() = Unit
        }, fichas, campanas, scope)

        fun iniciar() {
            campanas.iniciar()
            cuenta.iniciar()
        }

        suspend fun nombres(cuantos: Int) = esperar(campanas.propios) { it.size == cuantos }.map { it.personaje.nombre }.toSet()
        suspend fun personaje(nombre: String = "Ghitano") = repo.crearPersonaje(Personaje(nombre = nombre), Caracteristicas(0), 8, Tesoro(0))
        suspend fun esperarNotas(pid: Long, n: Int): List<Nota> = withTimeout(5_000) { repo.notas(pid).first { it.size == n } }
        suspend fun unir(pid: Long, codigo: String) = campanas.asignar(pid, campanas.unirse(codigo).codigo)
    }

    private suspend fun <T> esperar(f: Flow<T>, condicion: (T) -> Boolean): T = withTimeout(10_000) { f.first(condicion) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jueves = Campana(CODIGO, "Jueves", "castillo")
    private fun nubeConJueves() = NubeFalsa().apply { campanas.value = mapOf(CODIGO to jueves) }
    private fun imagen(b: Int) = ImagenLista(byteArrayOf(1, 2, b.toByte()), 400, 300)

    @After
    fun parar() = scope.cancel()

    @Test
    fun loQueEnviaElDmAcabaEnLasNotas() = runBlocking {
        val nube = nubeConJueves()
        val d = Dispositivo(nube, "a")
        val pid = d.personaje()
        d.iniciar()
        assertEquals("Jueves", d.campanas.unirse("abcd-efgh-jkmn").nombre)
        d.campanas.asignar(pid, CODIGO)
        d.campanas.enviar(CODIGO, "Puertas de Robleda", imagen(1))

        val nota = d.esperarNotas(pid, 1).single()
        assertEquals("Puertas de Robleda", nota.titulo)
        val i = nota.listaImagenes.single()
        assertEquals(400 to 300, i.ancho to i.alto)
        assertArrayEquals(imagen(1).bytes, d.almacen.leer(i.hash))
        assertEquals("Puertas de Robleda", withTimeout(5_000) { d.campanas.recibida.first { it != null } }!!.titulo)

        // Que se quite de la campaña no la quita de las notas, y borrar la nota no la vuelve a traer
        d.repo.deleteNota(nota.id)
        d.campanas.enviar(CODIGO, "Mapa", imagen(2))
        assertEquals(listOf("Mapa"), withTimeout(5_000) { d.repo.notas(pid).first { l -> l.any { it.titulo == "Mapa" } } }.map { it.titulo })
        d.campanas.borrarImagen(CODIGO, nube.enviadas.value.last())
        delay(200)
        assertEquals(1, d.repo.notas(pid).first().size)
    }

    @Test
    fun dosDispositivosDelMismoPersonajeHacenLaMismaNota() = runBlocking {
        val nube = nubeConJueves()
        val a = Dispositivo(nube, "a", uid = "pau")
        val b = Dispositivo(nube, "b", uid = "pau")
        a.iniciar()
        b.iniciar()
        val pa = a.personaje()
        a.unir(pa, CODIGO)
        val pb = esperar(b.campanas.propios) { l -> l.singleOrNull()?.personaje?.mesa == CODIGO }.single().personaje.id
        a.campanas.enviar(CODIGO, "Mapa", imagen(1))
        a.esperarNotas(pa, 1)
        b.esperarNotas(pb, 1)
        assertEquals(
            Canonica.de(Backup.instantanea(a.repo, pa, conRetrato = false)),
            Canonica.de(Backup.instantanea(b.repo, pb, conRetrato = false))
        )
    }

    /** El DM con [n] personajes de una jugadora en su campaña: el dispositivo de ella, el de él y los ids en cada uno. */
    private inner class Mesa(val nube: NubeFalsa, n: Int = 1) {
        val ana = Dispositivo(nube, "ana")
        val dm = Dispositivo(nube, "dm")
        val deAna: List<Long> = runBlocking {
            nube.masters[CODIGO] = "dm"
            ana.iniciar()
            dm.iniciar()
            scope.launch { dm.campanas.seguirPersonajes(CODIGO) {} }
            (1..n).map { i -> ana.personaje("P$i").also { ana.unir(it, CODIGO) } }
        }
        val delDm: List<Long> = runBlocking {
            deAna.forEach { pid -> esperar(ana.campanas.estado) { ana.vinculos.value[pid] in it.propios } }
            esperar(dm.campanas.personajes(CODIGO)) { it.size == n }.sortedBy { it.personaje.nombre }.map { it.personaje.id }
        }

        suspend fun leeAna(i: Int = 0, condicion: (List<Susurro>) -> Boolean) = esperar(ana.campanas.susurros.de(deAna[i]), condicion)
        suspend fun leeDm(i: Int = 0, condicion: (List<Susurro>) -> Boolean) =
            esperar(dm.campanas.susurros.deCampana(CODIGO)) { condicion(it[delDm[i]].orEmpty()) }.getValue(delDm[i])
        suspend fun enviar(texto: String, vararg a: Int, objeto: Objeto? = null, imagen: ImagenLista? = null) =
            dm.campanas.susurros.enviar(CODIGO, a.map { delDm[it] }, texto, objeto, imagen)
    }

    private val daga = Objeto(personajeId = 7, id = 3, nombre = "Daga negra", equipado = true, contenedorId = 5, conjuroId = 9, notas = "Susurra")

    @Test
    fun unSusurroLlegaSoloASuPersonajeYSeSabeCuandoSeLee() = runBlocking {
        val m = Mesa(nubeConJueves(), 2)
        assertEquals(emptySet<Long>(), m.enviar("  El posadero miente ", 0))
        val s = m.leeAna { it.size == 1 }.single()
        assertEquals("El posadero miente", s.texto)
        assertTrue(s.deDm)
        assertEquals(listOf(s), listOf(s).sinLeerDelDm)
        assertEquals(emptyList<Susurro>(), m.ana.campanas.susurros.de(m.deAna[1]).first())
        assertNull(m.leeDm { it.size == 1 }.single().leido)

        m.ana.campanas.susurros.leer(m.deAna[0], listOf(s))
        m.leeDm { it.singleOrNull()?.leido != null }
        assertEquals(emptyList<Susurro>(), m.leeAna { it.singleOrNull()?.leido != null }.sinLeerDelDm)
    }

    @Test
    fun elMismoSusurroAVariosSonMensajesSueltos() = runBlocking {
        val m = Mesa(nubeConJueves(), 3)
        m.enviar("Corred", 0, 2)
        val a = m.leeAna(0) { it.size == 1 }.single()
        val b = m.leeAna(2) { it.size == 1 }.single()
        assertEquals("Corred" to "Corred", a.texto to b.texto)
        assertTrue(a.id != b.id)
        assertNull(m.nube.susurros.value[m.ana.vinculos.value.getValue(m.deAna[1])])
    }

    @Test
    fun laRespuestaLeLlegaAQuienDirige() = runBlocking {
        val m = Mesa(nubeConJueves())
        m.enviar("¿Lo coges?", 0)
        m.leeAna { it.size == 1 }
        assertTrue(m.ana.campanas.susurros.responder(m.deAna[0], "Sí, sin que me vean"))
        val l = m.leeDm { it.size == 2 }
        assertEquals(listOf(true, false), l.map { it.deDm })
        assertEquals(listOf("Sí, sin que me vean"), l.sinLeerDelJugador.map { it.texto })
        m.dm.campanas.susurros.leer(m.delDm[0], l.sinLeerDelJugador)
        assertEquals(emptyList<Susurro>(), m.leeDm { x -> x.lastOrNull()?.leido != null }.sinLeerDelJugador)
    }

    @Test
    fun elObjetoSeCogeUnaSolaVezAunqueSeToqueDosYHayaDosDispositivos() = runBlocking {
        val m = Mesa(nubeConJueves())
        val otro = Dispositivo(m.nube, "ana2", uid = "ana")
        otro.iniciar()
        val pidOtro = esperar(otro.campanas.propios) { it.size == 1 }.single().personaje.id
        m.enviar("", 0, objeto = daga)
        val s = m.leeAna { it.size == 1 }.single()
        val veces = listOf(
            async(Dispatchers.IO) { m.ana.campanas.susurros.coger(m.deAna[0], s) },
            async(Dispatchers.IO) { m.ana.campanas.susurros.coger(m.deAna[0], s) },
            async(Dispatchers.IO) { otro.campanas.susurros.coger(pidOtro, s) }
        ).map { it.await() }
        assertEquals(1, veces.count { it })
        m.leeDm { it.singleOrNull()?.cogido != null }
        for ((d, pid) in listOf(m.ana to m.deAna[0], otro to pidOtro)) {
            val o = esperar(d.repo.objetos(pid)) { it.isNotEmpty() }.single()
            assertEquals("Daga negra" to "Susurra", o.nombre to o.notas)
            // Lo que era de la ficha de quien lo mandó no viaja
            assertEquals(listOf(null, null, false), listOf(o.contenedorId, o.conjuroId, o.equipado))
            assertTrue(d.campanas.estado.value.cogiendo.isEmpty())
        }
        assertFalse(m.ana.campanas.susurros.coger(m.deAna[0], s))
        delay(300)
        assertEquals(1, m.ana.repo.objetos(m.deAna[0]).first().size)
    }

    @Test
    fun siSeCortaAlCogerloElObjetoNoSePierde() = runBlocking {
        val m = Mesa(nubeConJueves())
        m.enviar("", 0, objeto = daga)
        val s = m.leeAna { it.size == 1 }.single()
        m.nube.sinConexion.value = true
        assertTrue(runCatching { m.ana.campanas.susurros.coger(m.deAna[0], s) }.isFailure)
        assertEquals(emptyList<Objeto>(), m.ana.repo.objetos(m.deAna[0]).first())
        m.nube.sinConexion.value = false
        // La nube lo apunta, pero este dispositivo no llega a saberlo: al ver el susurro cogido con su marca, lo mete
        m.nube.seCortaAlCoger = true
        assertTrue(runCatching { m.ana.campanas.susurros.coger(m.deAna[0], s) }.isFailure)
        m.leeAna { it.singleOrNull()?.cogido != null }
        assertEquals("Daga negra", esperar(m.ana.repo.objetos(m.deAna[0])) { it.isNotEmpty() }.single().nombre)
        esperar(m.ana.campanas.estado) { it.cogiendo.isEmpty() }
        m.leeAna { it.singleOrNull()?.cogido != null }
        delay(300)
        assertEquals(1, m.ana.repo.objetos(m.deAna[0]).first().size)
    }

    @Test
    fun laImagenDeUnSusurroSeGuardaEnLasNotasUnaVez() = runBlocking {
        val m = Mesa(nubeConJueves())
        m.enviar("El sello", 0, imagen = imagen(5))
        val s = m.leeAna { it.size == 1 }.single()
        assertArrayEquals(imagen(5).bytes, s.imagenBytes)
        // No llega a las notas hasta que se guarda
        assertEquals(0, m.ana.repo.notas(m.deAna[0]).first().size)
        repeat(2) { m.ana.campanas.susurros.guardarEnNotas(m.deAna[0], s) }
        val nota = m.ana.esperarNotas(m.deAna[0], 1).single()
        assertEquals("El sello", nota.titulo)
        assertArrayEquals(imagen(5).bytes, m.ana.almacen.leer(nota.listaImagenes.single().hash))
    }

    @Test
    fun alCambiarDeCampanaNadieVeLosDeAntes() = runBlocking {
        val nube = nubeConJueves()
        val m = Mesa(nube)
        m.enviar("Del jueves", 0)
        m.leeAna { it.size == 1 }
        nube.campanas.update { it + ("VIERNES22222" to Campana("VIERNES22222", "Viernes")) }
        nube.masters["VIERNES22222"] = "leo"
        val leo = Dispositivo(nube, "leo")
        leo.iniciar()
        scope.launch { leo.campanas.seguirPersonajes("VIERNES22222") {} }
        m.ana.unir(m.deAna[0], "VIERNES22222")
        val pid = esperar(leo.campanas.personajes("VIERNES22222")) { it.size == 1 }.single().personaje.id
        assertEquals(emptyList<Susurro>(), m.leeAna { it.isEmpty() })
        assertEquals(emptySet<Long>(), leo.campanas.susurros.enviar("VIERNES22222", listOf(pid), "Del viernes", null, null))
        val visto = esperar(leo.campanas.susurros.deCampana("VIERNES22222")) { it[pid].orEmpty().isNotEmpty() }
        assertEquals(listOf("Del viernes"), visto.getValue(pid).map { it.texto })
        assertEquals(listOf("Del viernes"), m.leeAna { it.size == 1 }.map { it.texto })
        // Quien dirigía antes ya no le puede susurrar
        esperar(m.dm.campanas.personajes(CODIGO)) { it.isEmpty() }
        m.ana.repo.setMesa(m.deAna[0], null)
        assertEquals(emptyList<Susurro>(), m.leeAna { it.isEmpty() })
        assertFalse(m.ana.campanas.susurros.responder(m.deAna[0], "¿Hola?"))
    }

    @Test
    fun quienDirigeNoVeComoSuyosLosDeUnJugador() = runBlocking {
        val m = Mesa(nubeConJueves())
        m.enviar("Chis", 0)
        m.leeDm { it.size == 1 }
        // La copia de la ficha en su dispositivo no es un personaje suyo
        assertEquals(emptyList<Susurro>(), m.dm.campanas.susurros.de(m.delDm[0]).first())
    }

    @Test
    fun unCodigoQueNoExisteNoUne() = runBlocking {
        val d = Dispositivo(nubeConJueves(), "a")
        val pid = d.personaje()
        assertTrue(runCatching { d.unir(pid, "ZZZZZZZZZZZZ") }.exceptionOrNull() is IllegalArgumentException)
        assertNull(d.repo.getPersonaje(pid)!!.mesa)
    }

    @Test
    fun escribirMientrasLlegaLaFichaDeOtroDispositivoNoPierdeLaNota() = runBlocking {
        val d = Dispositivo(nubeConJueves(), "a")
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
        val a = Dispositivo(nubeConJueves(), "a")
        val b = Dispositivo(nubeConJueves(), "b")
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
        val a = Dispositivo(nubeConJueves(), "a")
        val b = Dispositivo(nubeConJueves(), "b")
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

    @Test
    fun elDmVeYCambiaLasFichasDeSusJugadores() = runBlocking {
        val nube = NubeFalsa()
        val dm = Dispositivo(nube, "dm", emptyList())
        val jugador = Dispositivo(nube, "ju", emptyList())
        dm.iniciar()
        jugador.iniciar()
        dm.campanas.crear(jueves)
        val pid = jugador.personaje()
        jugador.unir(pid, CODIGO)
        assertEquals(listOf("Ghitano"), esperar(nube.apuntados) { it.isNotEmpty() }.values.toList())

        val mirando = scope.launch { dm.campanas.seguirPersonajes(CODIGO) {} }
        val copia = esperar(dm.campanas.personajes(CODIGO)) { it.isNotEmpty() }.single()
        val copiaId = copia.personaje.id
        // No es un personaje de quien dirige, ni recibe las imágenes. Se espera: mientras se crea, aún parece propio
        esperar(dm.campanas.propios) { it.isEmpty() }
        assertTrue(dm.campanas.esCopia(copiaId))

        dm.repo.upsertEstado(dm.repo.getEstado(copiaId)!!.copy(pgActuales = 3))
        assertEquals(3, esperar(jugador.repo.estado(pid)) { it?.pgActuales == 3 }!!.pgActuales)
        jugador.repo.upsertEstado(jugador.repo.getEstado(pid)!!.copy(pgActuales = 5))
        esperar(dm.repo.estado(copiaId)) { it?.pgActuales == 5 }

        dm.campanas.enviar(CODIGO, "Mapa", imagen(1))
        jugador.esperarNotas(pid, 1)
        assertNull(dm.campanas.recibida.value)
        // La ficha con la imagen ya ha subido: si se cruzara con la expulsión, ganaría la última en llegar
        dm.esperarNotas(copiaId, 1)

        // Al expulsarlo, el jugador se queda con su personaje y quien dirige, sin la copia
        dm.campanas.expulsar(copiaId)
        esperar(jugador.repo.personaje(pid)) { it != null && it.mesa == null }
        esperar(nube.apuntados) { it.isEmpty() }
        esperar(dm.repo.resumenes()) { it.isEmpty() }
        assertEquals("Ghitano", jugador.repo.getPersonaje(pid)!!.nombre)
        mirando.cancel()
    }

    @Test
    fun cambiarDeCampanaLoApuntaSoloEnLaNueva() = runBlocking {
        val otra = "NNNNNNNNNNNN"
        val nube = nubeConJueves().apply { campanas.update { it + (otra to Campana(otra, "Viernes")) } }
        val d = Dispositivo(nube, "a")
        val pid = d.personaje()
        d.iniciar()
        d.unir(pid, CODIGO)
        esperar(nube.apuntados) { m -> m.keys.any { it.startsWith(CODIGO) } }
        d.unir(pid, otra)
        esperar(nube.apuntados) { m -> m.size == 1 && m.keys.single().startsWith(otra) }
        // Al borrar el personaje, se da de baja
        d.cuenta.eliminar(d.repo.getPersonaje(pid)!!)
        esperar(nube.apuntados) { it.isEmpty() }
        Unit
    }

    @Test
    fun laAmbientacionLlegaALosJugadoresYNoTocaSuTema() = runBlocking {
        val nube = NubeFalsa()
        val dm = Dispositivo(nube, "dm", emptyList())
        val jugador = Dispositivo(nube, "ju", emptyList())
        dm.iniciar()
        jugador.iniciar()
        dm.campanas.crear(Campana(CODIGO, "Jueves"))
        val pid = jugador.personaje()
        jugador.unir(pid, CODIGO)
        val antes = jugador.repo.getPersonaje(pid)

        dm.campanas.ambientar(CODIGO, Ambiente.BATALLA)
        esperar(jugador.campanas.estado) { it.campana(CODIGO)?.ambiente == "batalla" }
        // Editar la campaña no la quita, aunque el formulario se abriera antes de ponerla
        dm.campanas.editar(Campana(CODIGO, "Viernes", dirigida = true, confirmada = true))
        esperar(jugador.campanas.estado) { it.campana(CODIGO)?.nombre == "Viernes" }
        assertEquals("batalla", jugador.campanas.estado.value.campana(CODIGO)?.ambiente)
        assertEquals("batalla", dm.campanas.estado.value.campana(CODIGO)?.ambiente)

        dm.campanas.ambientar(CODIGO, null)
        esperar(jugador.campanas.estado) { it.campana(CODIGO)!!.ambiente == null }
        assertEquals(antes?.tema, jugador.repo.getPersonaje(pid)?.tema)
    }

    @Test
    fun borrarLaCampanaDejaLosPersonajesSinElla() = runBlocking {
        val nube = NubeFalsa()
        val dm = Dispositivo(nube, "dm", emptyList())
        val jugador = Dispositivo(nube, "ju", emptyList())
        dm.iniciar()
        jugador.iniciar()
        dm.campanas.crear(jueves)
        val pid = jugador.personaje()
        jugador.unir(pid, CODIGO)
        val propio = dm.personaje("Del DM")
        dm.campanas.asignar(propio, CODIGO)
        val mirando = scope.launch { dm.campanas.seguirPersonajes(CODIGO) {} }
        assertEquals(setOf("Ghitano", "Del DM"), esperar(dm.campanas.personajes(CODIGO)) { it.size == 2 }.map { it.personaje.nombre }.toSet())
        assertFalse(dm.campanas.esCopia(propio))
        dm.campanas.borrar(CODIGO)
        esperar(jugador.repo.personaje(pid)) { it != null && it.mesa == null }
        esperar(jugador.campanas.estado) { it.campanas.isEmpty() }
        // Quien dirige conserva su propio personaje
        assertEquals(listOf("Del DM"), esperar(dm.repo.resumenes()) { it.size == 1 }.map { it.personaje.nombre })
        mirando.cancel()
    }

    @Test
    fun unaMesaAntiguaPasaASerUnaCampana() = runBlocking {
        val nube = NubeFalsa()
        // El jugador se actualiza antes que quien dirige: su personaje sigue en la mesa aunque la campaña aún no exista
        val jugador = Dispositivo(nube, "ju", emptyList())
        val pid = jugador.personaje()
        jugador.repo.setMesa(pid, CODIGO)
        jugador.iniciar()
        delay(1_000)
        assertEquals(CODIGO, jugador.repo.getPersonaje(pid)!!.mesa)
        val dm = Dispositivo(nube, "dm", mesas = listOf(MesaPropia(CODIGO, "Jueves")))
        dm.iniciar()
        assertEquals("Jueves", esperar(jugador.campanas.estado) { it.campanas.isNotEmpty() }.campanas.single().nombre)
        val c = esperar(dm.campanas.estado) { it.campana(CODIGO)?.confirmada == true }.campana(CODIGO)!!
        assertTrue(c.dirigida)
    }

    @Test
    fun losPersonajesDeLaCuentaEstanEnTodosSusDispositivos() = runBlocking {
        val nube = nubeConJueves()
        val movil = Dispositivo(nube, "mo", uid = null)
        val pc = Dispositivo(nube, "pc", uid = "pau")
        val otro = Dispositivo(nube, "ot", uid = "ana")
        listOf(movil, pc, otro).forEach { it.iniciar() }
        // De antes de las cuentas: se sube al entrar
        val pid = movil.personaje()
        assertEquals(1, movil.cuenta.sinCuenta.first())
        delay(700)
        assertTrue(nube.fichas.value.isEmpty())
        movil.entrar("pau")
        assertEquals(setOf("Ghitano"), pc.nombres(1))

        val enPc = pc.campanas.propios.first().single().personaje.id
        pc.repo.upsertEstado(pc.repo.getEstado(enPc)!!.copy(pgActuales = 2))
        esperar(movil.repo.estado(pid)) { it?.pgActuales == 2 }
        pc.personaje("Druida")
        assertEquals(setOf("Ghitano", "Druida"), movil.nombres(2))
        assertTrue(otro.campanas.propios.first().isEmpty())

        // Se borra en todos, y no vuelve
        pc.cuenta.eliminar(pc.repo.getPersonaje(enPc)!!)
        assertEquals(setOf("Druida"), movil.nombres(1))
        delay(700)
        assertEquals(setOf("Druida"), pc.nombres(1))
        assertEquals(1, nube.fichas.value.values.count { !it.borrado })
    }

    @Test
    fun losPersonajesSincronizadosConCodigoNoSeDuplican() = runBlocking {
        val nube = nubeConJueves()
        val a = Dispositivo(nube, "a", uid = null)
        val b = Dispositivo(nube, "b", uid = null)
        val ana = Dispositivo(nube, "c", uid = null)
        val codigo = "VIEJOVIEJO22"
        val pid = a.personaje()
        nube.fichas.value = mapOf(codigo to Documento(Backup.instantanea(a.repo, pid, conRetrato = false), null))
        a.vinculos.value = mapOf(pid to codigo)
        b.fichas.vincular(codigo)
        ana.fichas.vincular(codigo)
        listOf(a, b, ana).forEach { it.iniciar() }
        a.entrar("pau")
        esperar(a.campanas.estado) { codigo in it.propios }
        b.entrar("pau")
        esperar(b.campanas.estado) { codigo in it.propios }
        // Compartido con otra persona: cada una se queda con el suyo
        ana.entrar("ana")
        esperar(ana.campanas.estado) { it.propios.isNotEmpty() }
        delay(700)
        assertEquals(1, a.nombres(1).size)
        assertEquals(1, b.nombres(1).size)
        assertEquals(1, ana.nombres(1).size)
        assertEquals(mapOf("pau" to 1, "ana" to 1), nube.fichas.value.values.groupingBy { it.dueno!! }.eachCount())
    }

    @Test
    fun alCerrarSesionSeQuitanDelDispositivoYVuelvenAlEntrar() = runBlocking {
        val nube = nubeConJueves()
        val d = Dispositivo(nube, "a", uid = "pau")
        d.iniciar()
        d.unir(d.personaje(), CODIGO)
        esperar(d.campanas.estado) { it.inscritos.isNotEmpty() && it.cargada }

        nube.sinConexion.value = true
        assertTrue(runCatching { d.cuenta.salir() }.isFailure)
        assertEquals(setOf("Ghitano"), d.nombres(1))

        nube.sinConexion.value = false
        d.cuenta.salir()
        assertTrue(d.repo.resumenes().first().isEmpty())
        assertEquals(EstadoCampanas(), d.campanas.estado.value)
        assertFalse(nube.fichas.value.values.single().borrado)
        // Sigue en su campaña
        assertEquals(1, nube.apuntados.value.size)

        d.entrar("ana")
        esperar(d.campanas.estado) { it.cargada }
        assertTrue(d.campanas.propios.first().isEmpty())
        d.cuenta.salir()
        d.entrar("pau")
        assertEquals(setOf("Ghitano"), d.nombres(1))
        assertEquals("Jueves", esperar(d.campanas.estado) { it.campanas.isNotEmpty() }.campanas.single().nombre)
    }

    @Test
    fun quienDirigeTieneSusCampanasEnTodosSusDispositivos() = runBlocking {
        val nube = NubeFalsa()
        val movil = Dispositivo(nube, "mo", emptyList(), uid = "pau")
        val pc = Dispositivo(nube, "pc", emptyList(), uid = "pau")
        val jugador = Dispositivo(nube, "ju", emptyList(), uid = "ana")
        listOf(movil, pc, jugador).forEach { it.iniciar() }
        movil.campanas.crear(jueves)
        assertTrue(esperar(pc.campanas.estado) { it.campanas.isNotEmpty() }.campanas.single().dirigida)
        val pid = jugador.personaje()
        jugador.unir(pid, CODIGO)
        assertFalse(jugador.campanas.estado.value.campana(CODIGO)!!.dirigida)
        val mirando = scope.launch { pc.campanas.seguirPersonajes(CODIGO) {} }
        val copia = esperar(pc.campanas.personajes(CODIGO)) { it.isNotEmpty() }.single().personaje
        pc.repo.upsertEstado(pc.repo.getEstado(copia.id)!!.copy(pgActuales = 4))
        esperar(jugador.repo.estado(pid)) { it?.pgActuales == 4 }
        // La copia no pasa a ser de quien dirige
        delay(700)
        assertEquals("ana", nube.fichas.value.values.single().dueno)
        assertTrue(movil.campanas.propios.first().isEmpty())
        // Si el jugador borra el personaje, desaparece de la campaña
        jugador.cuenta.eliminar(jugador.repo.getPersonaje(pid)!!)
        esperar(pc.repo.resumenes()) { it.isEmpty() }
        mirando.cancel()
    }

    private companion object {
        const val CODIGO = "ABCDEFGHJKMN"
    }
}
