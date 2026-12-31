package io.github.pauverblom.cronicas.data.documento

import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.ImagenNota
import io.github.pauverblom.cronicas.data.Papel
import io.github.pauverblom.cronicas.data.cuenta.Sesion
import io.github.pauverblom.cronicas.data.cuenta.Usuario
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Los documentos en dos dispositivos con la misma cuenta, y una nube de mentira entre los dos. */
class DocumentosTest {
    @get:Rule val carpeta = TemporaryFolder()

    private val textos = MutableStateFlow<Map<String, Map<String, CambioNube>>>(emptyMap())
    private val pdfNube = HashMap<String, HashMap<String, Long>>()
    private val fotosNube = HashMap<String, ByteArray>()
    private var hora = 1_000_000_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @After fun fin() = scope.cancel()

    private inner class Dispositivo(nombre: String, uid: String? = "ana") {
        val textosAqui = java.util.concurrent.ConcurrentHashMap<String, String>()
        val pdfs = java.util.concurrent.ConcurrentHashMap<String, Long>()
        val guardado = object : GuardadoDocumentos {
            override suspend fun leer(clave: String) = textosAqui[clave]
            override suspend fun escribir(clave: String, texto: String) { textosAqui[clave] = texto }
            override suspend fun borrar(clave: String) { textosAqui.remove(clave) }
            override suspend fun claves() = textosAqui.keys.toSet()
            override suspend fun tamanoPdf(hash: String) = pdfs[hash]
            override suspend fun limpiarPdf(enUso: Set<String>) { pdfs.keys.retainAll(enUso) }
        }
        val sesion = MutableStateFlow(uid?.let { Sesion.Dentro(Usuario(it, "", "")) } ?: Sesion.Fuera)
        val sinRed = MutableStateFlow(false)
        val imagenes = AlmacenImagenes(carpeta.newFolder(nombre))
        private fun yo(): String { check(!sinRed.value) { "sin red" }; return (sesion.value as Sesion.Dentro).usuario.uid }
        val nube = object : NubeDocumentos {
            override val disponible = true
            override suspend fun escribir(clave: String, texto: String) {
                val uid = yo()
                textos.update { it + (uid to it[uid].orEmpty() + (clave to CambioNube(clave, texto, ++hora))) }
            }
            override suspend fun borrar(clave: String) { val uid = yo(); textos.update { it + (uid to it[uid].orEmpty() - clave) } }
            override fun cambios(desde: Long): Flow<List<CambioNube>> { val uid = yo(); return textos.map { t -> t[uid].orEmpty().values.filter { it.hora > desde }.sortedBy { it.hora } } }
            override suspend fun pdfs() = pdfNube[yo()].orEmpty().toMap()
            override suspend fun subirPdf(hash: String, avance: (Float) -> Unit) { pdfNube.getOrPut(yo()) { HashMap() }[hash] = pdfs.getValue(hash) }
            override suspend fun bajarPdf(hash: String, avance: (Float) -> Unit): Boolean { pdfs[hash] = pdfNube[yo()]?.get(hash) ?: return false; return true }
            override suspend fun borrarPdf(hash: String) { pdfNube[yo()]?.remove(hash) }
            override suspend fun subirImagen(hash: String, bytes: ByteArray) { yo(); fotosNube[hash] = bytes }
            override suspend fun bajarImagen(hash: String): ByteArray? { yo(); return fotosNube[hash] }
        }
        val docs = Documentos(guardado)
        val sinc = SincronizadorDocumentos(docs, guardado, nube, imagenes, sesion, scope).also { it.iniciar() }

        suspend fun anadir(hash: String = "ab", tamano: Long = 1000, paginas: Int = 3): Documento {
            pdfs[hash] = tamano
            return docs.crear("CAMP", "Módulo", PdfGuardado(hash, List(paginas) { 600f to 800f }), 1)
        }
        fun lista() = docs.todos.value.orEmpty()
        suspend fun escribir(d: Documento, hoja: Int, texto: String, fotos: String = "") {
            val ahora = lista().first { it.id == d.id }
            docs.guardar(d.id, CambiosDocumento(ahora.titulo, Papel.LISO, ahora.hojas, mapOf(ahora.hojas[hoja].id to ContenidoHoja(texto, fotos))))
        }
    }

    private suspend fun hasta(que: String, f: suspend () -> Boolean) =
        try { withTimeout(25_000) { while (!f()) delay(50) } } catch (e: kotlinx.coroutines.TimeoutCancellationException) { throw AssertionError("No ha pasado: $que") }

    @Test
    fun loEscritoEnUnoLlegaAlOtro() = runBlocking {
        val a = Dispositivo("a"); val b = Dispositivo("b")
        val d = a.anadir()
        assertEquals(1000f * 800 / 600, d.hojas[0].alto, 0.1f)
        val bytes = byteArrayOf(1, 2, 3)
        val foto = a.imagenes.guardar(bytes)
        a.escribir(d, 1, "tinta", ImagenNota.escribir(listOf(ImagenNota(foto, 10, 10).en(500f, 500f, 100f, 0f))))
        hasta("llega el documento") { b.lista().isNotEmpty() }
        assertEquals(d.hojas, b.lista().single().hojas)
        assertEquals("tinta", b.docs.contenidos(b.lista().single()).values.single().trazos)
        hasta("se sube el PDF") { pdfNube["ana"]?.get("ab") == 1000L }
        assertTrue(b.sinc.traer(b.lista().single()))
        assertEquals(1000L, b.pdfs["ab"])
        hasta("llega la foto") { b.imagenes.leer(foto) != null }
        assertArrayEquals(bytes, b.imagenes.leer(foto))
        // Y de vuelta
        b.escribir(d, 2, "otra")
        hasta("vuelve") { a.docs.contenidos(a.lista().single()).size == 2 }
        hasta("nada por subir") { !a.sinc.porSubir.first() && !b.sinc.porSubir.first() }
    }

    @Test
    fun paginasAnadidasALaVezNoSePierden() = runBlocking {
        val a = Dispositivo("a"); val b = Dispositivo("b")
        val d = a.anadir()
        hasta("llega") { b.lista().isNotEmpty() }
        // En b hay abierto el documento de antes; en a se añade una página
        val abiertas = b.lista().single().hojas
        a.docs.guardar(d.id, CambiosDocumento("Módulo", Papel.LISO, d.hojas + HojaIndice("nueva", 1400f), mapOf("nueva" to ContenidoHoja("x"))))
        hasta("llega la página") { b.lista().single().hojas.size == 4 }
        b.docs.guardar(d.id, CambiosDocumento("Módulo", Papel.LISO, abiertas.drop(1), emptyMap(), setOf(abiertas[0].id)))
        hasta("quedan las tres") { a.lista().single().hojas.map { it.id } == abiertas.drop(1).map { it.id } + "nueva" }
    }

    @Test
    fun borrarLoBorraEnTodasPartes() = runBlocking {
        val a = Dispositivo("a"); val b = Dispositivo("b")
        val d = a.anadir()
        a.escribir(d, 0, "tinta")
        hasta("llega") { b.lista().isNotEmpty() && pdfNube["ana"]?.get("ab") != null }
        b.docs.borrarDe("CAMP")
        hasta("se borra en a") { a.lista().isEmpty() }
        assertNull(a.pdfs["ab"])
        hasta("y en la nube") { pdfNube["ana"].orEmpty().isEmpty() }
        assertTrue(textos.value.getValue("ana").values.all { it.clave.startsWith("doc-") && it.texto.isEmpty() })
        assertEquals(setOf("nube"), a.textosAqui.keys)
    }

    @Test
    fun sinConexionSeSubeAlVolver() = runBlocking {
        val a = Dispositivo("a"); val b = Dispositivo("b")
        a.sinRed.value = true
        val d = a.anadir()
        a.escribir(d, 0, "tinta")
        assertTrue(a.sinc.porSubir.first())
        assertTrue(runCatching { a.sinc.subirTodo() }.isFailure)
        a.sinRed.value = false
        hasta("llega") { b.lista().isNotEmpty() }
        assertEquals(1, b.docs.contenidos(b.lista().single()).size)
    }

    @Test
    fun cadaCuentaTieneLosSuyos() = runBlocking {
        val a = Dispositivo("a", uid = null)
        val d = a.anadir()
        a.escribir(d, 0, "tinta")
        val grande = a.anadir("cd", PDF_MAXIMO + 1)
        delay(300)
        assertTrue(textos.value.isEmpty())
        // Al entrar, lo que había pasa a la cuenta
        a.sesion.value = Sesion.Dentro(Usuario("ana", "", ""))
        hasta("se sube") { textos.value["ana"]?.size == 3 }
        hasta("el grande se queda aquí") { a.sinc.soloAqui.first() == setOf("cd") }
        a.sinc.subirTodo()
        a.sinc.vaciar()
        a.sesion.value = Sesion.Fuera
        assertTrue(a.lista().isEmpty())
        assertNull(a.pdfs["ab"])
        assertNotNull(a.pdfs["cd"])
        // Entra otra persona en el mismo dispositivo
        a.sesion.value = Sesion.Dentro(Usuario("eva", "", ""))
        delay(1000)
        assertTrue(a.lista().isEmpty())
        assertFalse("eva" in textos.value)
        a.sinc.vaciar()
        a.sesion.value = Sesion.Dentro(Usuario("ana", "", ""))
        hasta("vuelven") { a.lista().size == 2 }
        assertTrue(a.sinc.traer(a.lista().first { it.id == grande.id }))
        assertTrue(a.sinc.traer(a.lista().first { it.id == d.id }))
    }
}
