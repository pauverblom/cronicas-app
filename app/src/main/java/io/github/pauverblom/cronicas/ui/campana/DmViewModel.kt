package io.github.pauverblom.cronicas.ui.campana

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.pauverblom.cronicas.CronicasApp
import io.github.pauverblom.cronicas.data.ImagenLista
import io.github.pauverblom.cronicas.data.campana.Ambiente
import io.github.pauverblom.cronicas.data.campana.ImagenCampana
import io.github.pauverblom.cronicas.data.prepararImagen
import io.github.pauverblom.cronicas.ui.plataforma.Archivo
import io.github.pauverblom.cronicas.ui.plataforma.leerArchivo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pauverblom.cronicas.data.ALTO_PAGINA
import io.github.pauverblom.cronicas.data.Caracteristicas
import io.github.pauverblom.cronicas.data.Condicion
import io.github.pauverblom.cronicas.data.Estado
import io.github.pauverblom.cronicas.data.ImagenNota
import io.github.pauverblom.cronicas.data.Nota
import io.github.pauverblom.cronicas.data.Papel
import io.github.pauverblom.cronicas.data.Personaje
import io.github.pauverblom.cronicas.data.documento.ArchivoPdf
import io.github.pauverblom.cronicas.data.documento.Documento
import io.github.pauverblom.cronicas.data.nuevoUidNota
import io.github.pauverblom.cronicas.rules.Hoja
import io.github.pauverblom.cronicas.rules.HojaDerivada
import io.github.pauverblom.cronicas.ui.plataforma.ahora
import io.github.pauverblom.cronicas.ui.tinta.EditorTinta
import io.github.pauverblom.cronicas.ui.tinta.Estuche
import io.github.pauverblom.cronicas.ui.tinta.Herramienta
import io.github.pauverblom.cronicas.ui.tinta.HojaAbierta
import io.github.pauverblom.cronicas.ui.tinta.recordarEstuche
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Un personaje de la campaña, con lo que hace falta en la mesa. */
class FichaMesa(val personaje: Personaje, val estado: Estado, val condiciones: List<Condicion>, val hoja: HojaDerivada)

/** Lo que hace quien dirige: sus campañas, los personajes que tienen y las imágenes que envía. */
class DmViewModel(app: Application) : AndroidViewModel(app) {
    val campanas = (app as CronicasApp).campanas
    private val repo = (app as CronicasApp).repository
    val imagenes = (app as CronicasApp).imagenes
    val pdfs = (app as CronicasApp).almacenDocumentos
    val sincronizador = (app as CronicasApp).sincronizadorDocumentos
    private val documentos = sincronizador.documentos

    init {
        val ajustes = (app as CronicasApp).ajustes
        viewModelScope.launch { recordarEstuche(ajustes) }
        viewModelScope.launch {
            documentos.llegadas.collect { id ->
                val e = lienzo
                val d = documento(id)
                if (e != null && d != null && abierto == id) {
                    val hojas = abrirHojas(d)
                    if (lienzo === e) e.recibir(d.titulo, papelDe(d), hojas)
                    sincronizador.traer(d)
                }
            }
        }
    }

    fun personajes(codigo: String) = campanas.personajes(codigo)

    /** Las imágenes de la campaña; [onError] si no se pueden leer. */
    fun enviadas(codigo: String, onError: () -> Unit): Flow<List<ImagenCampana>> = campanas.enviadas(codigo).catch { onError() }

    fun borrar(codigo: String, onFin: (Boolean) -> Unit) = hacer(onFin) { campanas.borrar(codigo); documentos.borrarDe(codigo) }

    fun ambientar(codigo: String, ambiente: Ambiente?, onFin: (Boolean) -> Unit) = hacer(onFin) { campanas.ambientar(codigo, ambiente) }

    fun expulsar(pid: Long) = viewModelScope.launch { campanas.expulsar(pid) }

    /** Lee y reduce la imagen elegida; null si no es una imagen. */
    fun preparar(archivo: Archivo, onFin: (ImagenLista?) -> Unit) = viewModelScope.launch {
        onFin(runCatching { prepararImagen(leerArchivo(getApplication(), archivo)) }.getOrNull())
    }

    fun enviar(codigo: String, titulo: String, imagen: ImagenLista, onFin: (Boolean) -> Unit) = hacer(onFin) { campanas.enviar(codigo, titulo, imagen) }

    fun borrarImagen(codigo: String, imagen: ImagenCampana, onFin: (Boolean) -> Unit) = hacer(onFin) { campanas.borrarImagen(codigo, imagen) }

    // ── Los PDF de la campaña ──

    /** Null mientras se leen. */
    fun documentos(codigo: String): Flow<List<Documento>?> = documentos.todos.map { l -> l?.filter { it.campana == codigo } }

    private fun documento(id: String) = documentos.todos.value?.firstOrNull { it.id == id }

    /** Guarda el PDF elegido en la campaña. [onFin]: false si no se puede abrir. */
    fun anadirPdf(codigo: String, archivo: ArchivoPdf, onFin: (Boolean) -> Unit) = hacer(onFin) {
        val pdf = checkNotNull(pdfs.importar(archivo))
        val nombre = pdfs.nombre(archivo)
        documentos.crear(codigo, if (nombre.endsWith(".pdf", ignoreCase = true)) nombre.dropLast(4) else nombre, pdf, ahora())
    }

    fun borrarDocumento(d: Documento) = viewModelScope.launch { documentos.borrar(d.id) }

    /** El documento abierto en el lienzo, si hay uno. */
    var lienzo by mutableStateOf<EditorTinta?>(null)
        private set
    private var abierto: String? = null
    /** Se está mirando si hay que traer el PDF de lo que hay abierto. */
    var trayendo by mutableStateOf(false)
        private set
    /** No está aquí el PDF de lo que hay abierto, y no se ha podido traer. */
    var faltaPdf by mutableStateOf(false)
        private set

    private fun papelDe(d: Documento) = Papel.entries.firstOrNull { it.name == d.papel } ?: Papel.LISO

    private suspend fun abrirHojas(d: Documento): List<HojaAbierta> {
        val contenidos = documentos.contenidos(d)
        return withContext(Dispatchers.Default) { d.hojas.map { HojaAbierta.de(it, contenidos[it.id]) } }
            .ifEmpty { listOf(HojaAbierta(nuevoUidNota(), ALTO_PAGINA)) }
    }

    fun abrirDocumento(d: Documento) = viewModelScope.launch {
        val hojas = abrirHojas(d)
        // Se abre para leerlo: el dedo mueve hasta que se elija con qué escribir
        Estuche.herramienta = Herramienta.MANO
        abierto = d.id
        lienzo = EditorTinta(Nota(personajeId = 0, uid = d.id, titulo = d.titulo), 0, hojas, papelDe(d)).apply { irAHoja(d.ultima.coerceIn(hojas.indices)) }
        traerPdf()
    }

    fun traerPdf() = viewModelScope.launch {
        faltaPdf = false
        val d = abierto?.let(::documento) ?: return@launch
        trayendo = true
        val bien = try { sincronizador.traer(d) } finally { trayendo = false }
        if (abierto == d.id) faltaPdf = !bien
    }

    fun guardarDocumento() {
        val e = lienzo ?: return
        val id = abierto ?: return
        if (!e.sucio) return
        val cambios = e.cambiosDocumento()
        viewModelScope.launch { e.alGuardar { documentos.guardar(id, cambios) } }
    }

    fun cerrarDocumento() {
        guardarDocumento()
        val id = abierto
        val pagina = lienzo?.actual ?: 0
        lienzo = null
        abierto = null
        if (id != null) viewModelScope.launch { documentos.dejarEn(id, pagina) }
    }

    /** Pone la foto en la página que está abierta. */
    fun fotoEnDocumento(archivo: Archivo, alTerminar: (Boolean) -> Unit) = viewModelScope.launch {
        val e = lienzo
        val foto = runCatching {
            prepararImagen(leerArchivo(getApplication(), archivo))?.let { ImagenNota(imagenes.guardar(it.bytes), it.ancho, it.alto) }
        }.getOrNull()
        if (foto != null && e != null && lienzo === e) e.insertarFoto(foto)
        alTerminar(foto != null)
    }

    /** Las fichas de los personajes de la campaña con sus cifras calculadas, siempre al día. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun fichas(codigo: String): Flow<List<FichaMesa>> = campanas.personajes(codigo).map { l -> l.map { it.personaje.id } }.distinctUntilChanged()
        .flatMapLatest { ids -> if (ids.isEmpty()) flowOf(emptyList()) else combine(ids.map(::ficha)) { l -> l.filterNotNull() } }
        .flowOn(Dispatchers.Default)

    private fun ficha(pid: Long): Flow<FichaMesa?> = combine(
        combine(repo.personaje(pid), repo.caracteristicas(pid), repo.estado(pid)) { p, c, e -> Triple(p, c, e) },
        combine(repo.objetos(pid), repo.tesoro(pid), repo.companias(pid)) { o, t, x -> Triple(o, t, x) },
        repo.condiciones(pid)
    ) { (p, c, e), (o, t, x), condiciones ->
        if (p == null) return@combine null
        val estado = e ?: Estado(pid)
        FichaMesa(p, estado, condiciones, Hoja.calcular(p, c ?: Caracteristicas(pid), estado, o, t, x))
    }

    private fun hacer(onFin: (Boolean) -> Unit, f: suspend () -> Unit) = viewModelScope.launch { onFin(runCatching { f() }.isSuccess) }
}
