package io.github.pauverblom.cronicas.ui.campana

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.pauverblom.cronicas.CronicasApp
import io.github.pauverblom.cronicas.data.ImagenLista
import io.github.pauverblom.cronicas.data.campana.Ambiente
import io.github.pauverblom.cronicas.data.campana.ImagenCampana
import io.github.pauverblom.cronicas.data.campana.Susurro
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
import io.github.pauverblom.cronicas.data.Objeto
import io.github.pauverblom.cronicas.data.Papel
import io.github.pauverblom.cronicas.data.Personaje
import io.github.pauverblom.cronicas.data.documento.ArchivoPdf
import io.github.pauverblom.cronicas.data.documento.CON_EJEMPLARES
import io.github.pauverblom.cronicas.data.documento.CON_MAPA_DE_BATALLA
import androidx.compose.runtime.mutableStateMapOf
import io.github.pauverblom.cronicas.data.documento.Documento
import io.github.pauverblom.cronicas.data.documento.ElementoDm
import io.github.pauverblom.cronicas.data.documento.EnEscena
import io.github.pauverblom.cronicas.data.documento.FichaMapa
import io.github.pauverblom.cronicas.data.documento.ImagenPreparada
import io.github.pauverblom.cronicas.data.documento.MesaDm
import io.github.pauverblom.cronicas.data.documento.Monstruo
import io.github.pauverblom.cronicas.data.documento.MonstruoEstandar
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import io.github.pauverblom.cronicas.data.documento.VistaDm
import io.github.pauverblom.cronicas.data.documento.nombreCopia
import io.github.pauverblom.cronicas.data.documento.notasDe
import io.github.pauverblom.cronicas.ui.plataforma.formatoFechaHora
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Un personaje de la campaña, con lo que hace falta en la mesa. */
class FichaMesa(val personaje: Personaje, val estado: Estado, val condiciones: List<Condicion>, val hoja: HojaDerivada)

/** Un susurro a medio escribir. */
internal class BorradorSusurro {
    var texto by mutableStateOf("")
    var objeto by mutableStateOf<Objeto?>(null)
    var imagen by mutableStateOf<ImagenLista?>(null)
    /** Los demás que recibirán lo mismo, cada uno el suyo. */
    var tambien by mutableStateOf(emptySet<Long>())

    val vacio get() = texto.isBlank() && objeto == null && imagen == null

    fun vaciar() {
        texto = ""
        objeto = null
        imagen = null
        tambien = emptySet()
    }

    /** Lo que no se ha podido enviar, sin perder lo que se haya escrito mientras. */
    fun devolver(texto: String, objeto: Objeto?, imagen: ImagenLista?, tambien: Set<Long>) {
        this.texto = listOf(texto, this.texto).filter { it.isNotBlank() }.joinToString("\n")
        this.objeto = this.objeto ?: objeto
        this.imagen = this.imagen ?: imagen
        this.tambien += tambien
    }
}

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
                val a = abiertos[id]
                val d = documento(id)
                if (a != null && d != null) {
                    a.editor.recibir(d.titulo, papelDe(d), abrirHojas(d))
                    traerPdf(a)
                }
            }
        }
    }

    fun personajes(codigo: String) = campanas.personajes(codigo)

    /** Las imágenes de la campaña; [onError] si no se pueden leer. */
    fun enviadas(codigo: String, onError: () -> Unit): Flow<List<ImagenCampana>> = campanas.enviadas(codigo).catch { onError() }

    fun borrar(codigo: String, onFin: (Boolean) -> Unit) = hacer(onFin) {
        // Al borrarse se cierra esta pantalla: lo demás se borra igual
        withContext(NonCancellable) { campanas.borrar(codigo); documentos.borrarDe(codigo) }
    }

    fun ambientar(codigo: String, ambiente: Ambiente?, onFin: (Boolean) -> Unit) = hacer(onFin) { campanas.ambientar(codigo, ambiente) }

    fun expulsar(pid: Long) = viewModelScope.launch { campanas.expulsar(pid) }

    /** Lee y reduce la imagen elegida; null si no es una imagen. */
    fun preparar(archivo: Archivo, onFin: (ImagenLista?) -> Unit) = viewModelScope.launch {
        onFin(runCatching { prepararImagen(leerArchivo(getApplication(), archivo)) }.getOrNull())
    }

    fun enviar(codigo: String, titulo: String, imagen: ImagenLista, onFin: (Boolean) -> Unit) = hacer(onFin) { campanas.enviar(codigo, titulo, imagen) }

    fun borrarImagen(codigo: String, imagen: ImagenCampana, onFin: (Boolean) -> Unit) = hacer(onFin) { campanas.borrarImagen(codigo, imagen) }

    // ── Los susurros ──

    /** La conversación secreta con cada personaje de la campaña. */
    fun susurros(codigo: String): Flow<Map<Long, List<Susurro>>> = campanas.susurros.deCampana(codigo)

    fun leerSusurros(pid: Long, lista: List<Susurro>) = campanas.susurros.leer(pid, lista)

    /** Lo que se está escribiendo a cada uno: se puede cerrar, mirar el PDF y seguir. */
    private val borradores = mutableMapOf<Long, BorradorSusurro>()

    internal fun borrador(pid: Long) = borradores.getOrPut(pid) { BorradorSusurro() }

    /** Envía el borrador de [pid], también a los que se hayan marcado. [onFallo]: a quiénes no se ha podido; les queda escrito. */
    fun susurrar(codigo: String, pid: Long, onFallo: (Set<Long>) -> Unit) = viewModelScope.launch {
        val b = borrador(pid)
        if (b.vacio) return@launch
        val (texto, objeto, imagen) = Triple(b.texto, b.objeto, b.imagen)
        val a = setOf(pid) + b.tambien
        b.vaciar()
        val fallidos = campanas.susurros.enviar(codigo, a, texto, objeto, imagen)
        if (fallidos.isEmpty()) return@launch
        // Si al primero sí le ha llegado, vuelve al borrador de uno de los que faltan: así no lo recibe dos veces
        val quien = if (pid in fallidos) pid else fallidos.first()
        borrador(quien).devolver(texto, objeto, imagen, fallidos - quien)
        onFallo(fallidos)
    }

    // ── Los PDF de la campaña ──

    /** Null mientras se leen. */
    fun documentos(codigo: String): Flow<List<Documento>?> = documentos.todos.map { l -> l?.filter { it.campana == codigo } }

    private fun documento(id: String) = documentos.todos.value?.firstOrNull { it.id == id }

    /** Guarda el PDF elegido en la campaña. [onFin]: false si no se puede abrir. */
    fun anadirPdf(codigo: String, archivo: ArchivoPdf, onFin: (Boolean) -> Unit) = hacer(onFin) {
        val pdf = checkNotNull(pdfs.importar(archivo))
        val nombre = pdfs.nombre(archivo)
        val d = documentos.crear(codigo, if (nombre.endsWith(".pdf", ignoreCase = true)) nombre.dropLast(4) else nombre, pdf, ahora())
        activar(d.id)
    }

    fun borrarDocumento(d: Documento) = viewModelScope.launch {
        // Antes de borrarlo: cerrar la pestaña lo guardaría
        abiertos.remove(d.id)
        documentos.borrar(d.id)
        // Lo que llevaba a sus páginas ya no lleva a ninguna parte
        val codigo = campana ?: return@launch
        documentos.ponerDm(codigo, quitar = documentos.mesa(codigo).first().indice.filter { it.documento == d.id }.map { it.id })
    }

    // ── Lo abierto ──

    /** Un documento en una pestaña. */
    class Abierto internal constructor(val id: String, val editor: EditorTinta) {
        /** Se está mirando si hay que traer su PDF. */
        var trayendo by mutableStateOf(false)
            internal set
        /** No está aquí, y no se ha podido traer. */
        var faltaPdf by mutableStateOf(false)
            internal set
    }

    private var campana: String? = null

    /** Las pestañas y los paneles abiertos; null mientras se leen. */
    var vista by mutableStateOf<VistaDm?>(null)
        private set

    /** Los documentos de las pestañas que ya se han leído, por su id. */
    private val abiertos = mutableStateMapOf<String, Abierto>()

    val abierto: Abierto? get() = vista?.activa?.let { abiertos[it] }

    /** La página por la que va [d], desde 0. */
    fun paginaDe(d: Documento): Int = abiertos[d.id]?.editor?.actual ?: vista?.paginas?.get(d.id) ?: d.ultima

    /** Deja las pestañas como estaban en este dispositivo; la primera vez, con el último PDF que se añadió. */
    fun entrar(codigo: String) {
        if (campana == codigo) return
        campana = codigo
        viewModelScope.launch {
            val antes = documentos.vista(codigo)
            val hay = documentos.todos.first { it != null }.orEmpty().filter { it.campana == codigo || it.campana == notasDe(codigo) }
            val nueva = if (antes == null) hay.lastOrNull { it.campana == codigo }?.let { VistaDm(listOf(it.id), it.id) } ?: VistaDm()
            else antes.soloCon { id -> if (id == VistaDm.BATALLA) CON_MAPA_DE_BATALLA else hay.any { it.id == id } }
            vista = nueva
            leerActiva()
        }
        // Un documento borrado, aquí o en otro dispositivo, se queda sin pestaña
        viewModelScope.launch {
            documentos.todos.filterNotNull().collect { l ->
                vista?.abiertos?.filter { id -> id != VistaDm.BATALLA && l.none { it.id == id } }?.forEach { abiertos.remove(it); quitarPestana(it) }
            }
        }
    }

    private fun cambiarVista(f: (VistaDm) -> VistaDm) {
        val codigo = campana ?: return
        val antes = vista ?: return
        val nueva = f(antes)
        if (nueva == antes) return
        vista = nueva
        viewModelScope.launch { documentos.recordarVista(codigo, vista ?: nueva) }
    }

    /** Abre la pestaña [id], o va a ella si ya estaba. */
    fun activar(id: String) {
        guardarDocumento()
        cambiarVista { it.copy(abiertos = if (id in it.abiertos) it.abiertos else it.abiertos + id, activa = id) }
        leerActiva()
    }

    fun cerrarPestana(id: String) {
        abiertos.remove(id)?.let { a -> dejar(a) }
        quitarPestana(id)
    }

    private fun quitarPestana(id: String) {
        cambiarVista { v ->
            val i = v.abiertos.indexOf(id)
            val quedan = v.abiertos - id
            v.copy(abiertos = quedan, activa = if (v.activa == id) quedan.getOrNull(i) ?: quedan.lastOrNull() else v.activa, paginas = v.paginas - id)
        }
        leerActiva()
    }

    /** Apunta en este dispositivo por dónde va, por si se cierra la app de golpe. */
    fun anotarPagina(id: String, pagina: Int) = cambiarVista { if (id in it.abiertos) it.copy(paginas = it.paginas + (id to pagina)) else it }

    /**
     * Los paneles abiertos, de más antiguo a más reciente: se ve el último de cada lado, o solo el último. Se recuerdan en este
     * dispositivo: al volver a la campaña siguen ahí.
     */
    val paneles: List<PanelDm> get() = vista?.paneles.orEmpty().mapNotNull { n -> PanelDm.entries.firstOrNull { it.name == n } }

    private fun ponerPaneles(l: List<PanelDm>) = cambiarVista { it.copy(paneles = l.map { p -> p.name }) }

    /** [aLosDos]: hay sitio para uno a cada lado. */
    fun abrirPanel(p: PanelDm, aLosDos: Boolean) = ponerPaneles(paneles.filter { aLosDos && it.izquierda != p.izquierda } + p)

    /** Con uno a cada lado, el otro se queda; si solo se ve uno, no asoma ninguno de debajo. */
    fun cerrarPanel(p: PanelDm, aLosDos: Boolean) = ponerPaneles(paneles.filter { aLosDos && it.izquierda != p.izquierda })

    fun cerrarPaneles() = ponerPaneles(emptyList())

    /** Los ids de las páginas de [d], en orden: el de una es donde lleva el índice. */
    fun paginasDe(d: Documento): List<String> = abiertos[d.id]?.editor?.hojas?.map { it.id } ?: d.hojas.map { it.id }

    private fun papelDe(d: Documento) = Papel.entries.firstOrNull { it.name == d.papel } ?: Papel.LISO

    private suspend fun abrirHojas(d: Documento): List<HojaAbierta> {
        val contenidos = documentos.contenidos(d)
        return withContext(Dispatchers.Default) { d.hojas.map { HojaAbierta.de(it, contenidos[it.id]) } }
            .ifEmpty { listOf(HojaAbierta(nuevoUidNota(), ALTO_PAGINA)) }
    }

    /** A dónde ir en cuanto esté abierto: el id de un documento y el de una de sus páginas. */
    private var destino: Pair<String, String>? = null

    private fun leerActiva() {
        val id = vista?.activa?.takeIf { it != VistaDm.BATALLA } ?: return
        val ya = abiertos[id]
        if (ya != null) {
            if (ya.faltaPdf) traerPdf(ya)
            return irAlDestino(ya)
        }
        viewModelScope.launch {
            val d = documento(id) ?: return@launch
            val hojas = abrirHojas(d)
            if (id in abiertos || vista?.abiertos?.contains(id) != true) return@launch
            // Se abre para leerlo: el dedo mueve hasta que se elija con qué escribir
            if (abiertos.isEmpty()) Estuche.herramienta = Herramienta.MANO
            val editor = EditorTinta(Nota(personajeId = 0, uid = d.id, titulo = d.titulo), 0, hojas, papelDe(d))
            editor.irAHoja((vista?.paginas?.get(id) ?: d.ultima).coerceIn(hojas.indices))
            val a = Abierto(id, editor)
            abiertos[id] = a
            irAlDestino(a)
            traerPdf(a)
        }
    }

    private fun irAlDestino(a: Abierto) {
        val (id, hoja) = destino ?: return
        if (id != a.id) return
        destino = null
        a.editor.hojas.indexOfFirst { it.id == hoja }.takeIf { it >= 0 }?.let(a.editor::irAHoja)
    }

    /** Las veces que se ha saltado a una página: en el móvil, el panel desde el que se salta deja sitio. */
    var saltos by mutableStateOf(0)
        private set

    /** Abre el documento por la página [hoja] (su id). */
    fun irA(id: String, hoja: String) {
        saltos++
        destino = id to hoja
        activar(id)
    }

    private fun traerPdf(a: Abierto) = viewModelScope.launch {
        a.faltaPdf = false
        val d = documento(a.id) ?: return@launch
        a.trayendo = true
        val bien = try { sincronizador.traer(d) } finally { a.trayendo = false }
        a.faltaPdf = !bien
    }

    fun guardarDocumento() { abierto?.let { a -> guardar(a) { f -> viewModelScope.launch { f() } } } }

    private fun guardar(a: Abierto, lanzar: (suspend () -> Unit) -> Unit) {
        val e = a.editor
        if (!e.sucio) return
        val cambios = e.cambiosDocumento()
        lanzar { e.alGuardar { documentos.guardar(a.id, cambios) } }
    }

    /** Se cierra: se guarda, y en la cuenta queda por qué página va. */
    private fun dejar(a: Abierto) {
        guardar(a) { sincronizador.alMargen(it) }
        val pagina = a.editor.actual
        sincronizador.alMargen { documentos.dejarEn(a.id, pagina) }
    }

    override fun onCleared() {
        abiertos.values.forEach(::dejar)
        val codigo = campana
        val v = vista
        if (codigo != null && v != null) sincronizador.alMargen {
            // Si se ha borrado la campaña no se apunta nada
            if (campanas.estado.value.campana(codigo) != null) documentos.recordarVista(codigo, v.copy(paginas = v.paginas - abiertos.keys.toSet()))
        }
        super.onCleared()
    }

    /** Pone la foto en la página que está abierta. */
    fun fotoEnDocumento(archivo: Archivo, alTerminar: (Boolean) -> Unit) = viewModelScope.launch {
        val e = abierto?.editor
        val foto = runCatching {
            prepararImagen(leerArchivo(getApplication(), archivo))?.let { ImagenNota(imagenes.guardar(it.bytes), it.ancho, it.alto) }
        }.getOrNull()
        if (foto != null) e?.insertarFoto(foto)
        alTerminar(foto != null)
    }

    // ── Lo que prepara para la campaña ──

    fun mesa(codigo: String): Flow<MesaDm> = documentos.mesa(codigo)

    fun poner(codigo: String, e: ElementoDm) = viewModelScope.launch { documentos.ponerDm(codigo, listOf(e)) }

    fun quitar(codigo: String, vararg ids: String) = viewModelScope.launch { documentos.ponerDm(codigo, quitar = ids.toList()) }

    internal val manual = BusquedaManual()

    /** Uno de los manuales pasa a la lista de la campaña, una sola vez: es una ficha de consulta. Si otro se llama igual, con un número detrás. */
    fun anadirEstandar(codigo: String, e: MonstruoEstandar) = viewModelScope.launch {
        anadiendo.withLock {
            val hay = documentos.mesa(codigo).first().monstruos
            if (hay.none { it.estandar == e.id }) documentos.ponerDm(codigo, listOf(e.paraLaCampana(nuevoUidNota(), nombreCopia(e.nombre, hay.map { it.nombre }))))
        }
    }

    /** Otro igual que [m], para hacer una variante. */
    fun duplicarMonstruo(codigo: String, m: Monstruo) = viewModelScope.launch {
        anadiendo.withLock {
            val hay = documentos.mesa(codigo).first().monstruos.map { it.nombre }
            documentos.ponerDm(codigo, listOf(m.copy(id = nuevoUidNota(), nombre = nombreCopia(m.nombre, hay))))
        }
    }

    /** Dos toques seguidos no ponen dos con el mismo nombre. */
    private val anadiendo = Mutex()

    fun sacarAEscena(codigo: String, m: Monstruo) = viewModelScope.launch {
        val hay = documentos.mesa(codigo).first().enEscena.map { it.nombre }
        documentos.ponerDm(codigo, listOf(EnEscena(nuevoUidNota(), m.id, nombreCopia(m.nombre, hay), m.pg, m.pg, ahora())))
    }

    /** Suma [cuanto] a los PG de un monstruo en escena: nunca más de los que tiene ni menos de 0. */
    fun cambiarPg(codigo: String, id: String, cuanto: Int) = viewModelScope.launch {
        documentos.cambiarDm(codigo, id) { if (it is EnEscena) it.copy(pg = (it.pg + cuanto).coerceIn(0, maxOf(it.pgMax, 0))) else it }
    }

    /** Quita de escena, y del mapa. */
    fun retirar(codigo: String, ids: List<String>) = viewModelScope.launch { documentos.ponerDm(codigo, quitar = ids + ids.map(::idFicha)) }

    /** Lo quita de la lista, y con él sus copias en escena. */
    fun borrarMonstruo(codigo: String, m: Monstruo) = viewModelScope.launch {
        // Mientras no se enseñan, las copias no se borran sin que se vea
        val copias = if (CON_EJEMPLARES) documentos.mesa(codigo).first().enEscena.filter { it.monstruo == m.id }.map { it.id } else emptyList()
        documentos.ponerDm(codigo, quitar = copias + copias.map(::idFicha) + m.id)
    }

    /** Una ficha del mapa por personaje o monstruo: su id sale del suyo, y dos dispositivos no ponen dos. */
    private fun idFicha(de: String) = "en$de"

    fun moverFicha(codigo: String, de: String, x: Int, y: Int) = poner(codigo, FichaMapa(idFicha(de), de, x, y))

    fun quitarDelMapa(codigo: String, de: String) = quitar(codigo, idFicha(de))

    fun notasAMano(codigo: String): Flow<List<Documento>> = documentos.todos.map { l -> l.orEmpty().filter { it.campana == notasDe(codigo) }.asReversed() }

    fun nuevasNotas(codigo: String) = viewModelScope.launch {
        val hora = ahora()
        activar(documentos.crearNotas(codigo, "Notas del ${formatoFechaHora(hora)}", hora).id)
        Estuche.elegir(Herramienta.PLUMA)
    }

    /** Guarda la imagen para enviarla cuando toque: hasta entonces solo la ve quien dirige. */
    fun dejarPreparada(codigo: String, titulo: String, imagen: ImagenLista, onFin: (Boolean) -> Unit) = hacer(onFin) {
        val hash = imagenes.guardar(imagen.bytes)
        documentos.ponerDm(codigo, listOf(ImagenPreparada(nuevoUidNota(), titulo.trim(), hash, imagen.ancho, imagen.alto, ahora())))
    }

    /** La envía a los jugadores; si sale bien, deja de estar entre las preparadas. */
    fun enviarPreparada(codigo: String, i: ImagenPreparada, onFin: (Boolean) -> Unit) = hacer(onFin) {
        campanas.enviar(codigo, i.titulo, ImagenLista(checkNotNull(imagenes.leer(i.hash)) { "Aún no ha llegado" }, i.ancho, i.alto))
        documentos.ponerDm(codigo, quitar = listOf(i.id))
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
