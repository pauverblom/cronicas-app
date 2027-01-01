package io.github.pauverblom.cronicas.ui.hoja

import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import io.github.pauverblom.cronicas.data.Tema
import io.github.pauverblom.cronicas.data.ColoresTema
import io.github.pauverblom.cronicas.data.conRetrato
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import io.github.pauverblom.cronicas.CronicasApp
import io.github.pauverblom.cronicas.data.Backup
import io.github.pauverblom.cronicas.data.Caracteristicas
import io.github.pauverblom.cronicas.data.Compania
import io.github.pauverblom.cronicas.data.Condicion
import io.github.pauverblom.cronicas.data.Conjuro
import io.github.pauverblom.cronicas.data.ConjuroConDetalle
import io.github.pauverblom.cronicas.data.ConjuroPersonaje
import io.github.pauverblom.cronicas.data.EspacioOverride
import io.github.pauverblom.cronicas.data.Estado
import io.github.pauverblom.cronicas.data.Habilidad
import io.github.pauverblom.cronicas.data.ImagenNota
import io.github.pauverblom.cronicas.data.Nota
import io.github.pauverblom.cronicas.data.prepararImagen
import io.github.pauverblom.cronicas.data.Objeto
import io.github.pauverblom.cronicas.data.Personaje
import io.github.pauverblom.cronicas.data.Tesoro
import io.github.pauverblom.cronicas.data.campana.Ambiente
import io.github.pauverblom.cronicas.data.campana.EstadoCampanas
import io.github.pauverblom.cronicas.data.campana.Susurro
import io.github.pauverblom.cronicas.rules.Hoja
import io.github.pauverblom.cronicas.rules.data.ArticuloDef
import io.github.pauverblom.cronicas.rules.data.Categoria
import io.github.pauverblom.cronicas.data.nuevoUidNota
import io.github.pauverblom.cronicas.ui.RutaHoja
import io.github.pauverblom.cronicas.ui.tinta.EditorTinta
import io.github.pauverblom.cronicas.ui.tinta.Estuche
import io.github.pauverblom.cronicas.ui.tinta.recordarEstuche
import io.github.pauverblom.cronicas.ui.tinta.Herramienta
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pauverblom.cronicas.ui.foto.Retratos
import io.github.pauverblom.cronicas.ui.plataforma.Archivo
import io.github.pauverblom.cronicas.ui.plataforma.ahora
import io.github.pauverblom.cronicas.ui.plataforma.escribirArchivo
import io.github.pauverblom.cronicas.ui.plataforma.leerArchivo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private data class Base(val p: Personaje?, val c: Caracteristicas?, val e: Estado?, val o: List<Objeto>, val t: Tesoro?)
private data class Extra(val h: List<Habilidad>, val cond: List<Condicion>, val comp: List<Compania>)
private data class Magia(val cj: List<ConjuroConDetalle>, val esp: List<EspacioOverride>, val notas: List<Nota>)

class HojaViewModel(app: Application, savedState: SavedStateHandle) : AndroidViewModel(app) {
    private val repo = (app as CronicasApp).repository
    val imagenes = (app as CronicasApp).imagenes
    val campanas = (app as CronicasApp).campanas
    private val cuenta = (app as CronicasApp).cuenta
    private val ajustesRepo = (app as CronicasApp).ajustes
    val copias = (app as CronicasApp).copias
    val conCuenta = cuenta.disponible
    private val gruposRepo = (app as CronicasApp).grupos
    val pid: Long = savedState.toRoute<RutaHoja>().personajeId
    /** La abre quien dirige su campaña. */
    val dm: Boolean = savedState.toRoute<RutaHoja>().dm

    /** Si se ha elegido que este personaje siga sin campaña. */
    val sinCampana = ajustesRepo.sinCampana.map { pid.toString() in it }
    fun seguirSinCampana() = lanzar { ajustesRepo.setSinCampana(pid) }

    fun asignarCampana(codigo: String) = lanzar {
        campanas.asignar(pid, codigo)
        gruposRepo.editar { it.sacar(pid) }
    }

    /** El personaje tal como estaba en la lista, para pintar la ficha mientras se carga (ver [VistaPrevia]). */
    val previa: Personaje? = VistaPrevia.de(pid)

    private val base: Flow<Base> = combine(
        repo.personaje(pid), repo.caracteristicas(pid), repo.estado(pid), repo.objetos(pid), repo.tesoro(pid), ::Base
    )
    private val extra: Flow<Extra> = combine(repo.habilidades(pid), repo.condiciones(pid), repo.companias(pid), ::Extra)
    private val magia: Flow<Magia> = combine(repo.conjurosDe(pid), repo.espaciosForzados(pid), repo.notas(pid), ::Magia)

    /** Null mientras carga, y otra vez si el personaje se borra. */
    val ui = combine(base, extra, magia) { b, x, m ->
        val p = b.p ?: return@combine null
        val c = b.c ?: Caracteristicas(pid)
        val e = b.e ?: Estado(pid)
        val t = b.t ?: Tesoro(pid)
        HojaUi(
            p, c, e, b.o, t, x.h.filter { !it.oculta }, x.cond, x.comp, m.cj, m.esp, m.notas,
            Hoja.calcular(p, c, e, b.o, t, x.comp, m.esp)
        )
    }
        // El cálculo de la ficha (reglas, cifras) fuera del hilo de la interfaz: no frena las animaciones
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private fun ambienteDe(mesa: String?, e: EstadoCampanas): Ambiente? = if (dm) null else Ambiente.de(e.campana(mesa)?.ambiente)

    /** La ambientación de su campaña. Quien dirige ve la ficha como siempre. */
    val ambiente: Flow<Ambiente?> = combine(repo.personaje(pid).map { it?.mesa }, campanas.estado, ::ambienteDe).distinctUntilChanged()

    /** La de ahora mismo, para que la ficha se abra ya con ella. */
    fun ambienteAhora(): Ambiente? = ambienteDe((ui.value?.personaje ?: previa)?.mesa, campanas.estado.value)

    // ── Los susurros del DM ──

    /** Vacía si no hay ninguno, si no tiene campaña o si la ficha la abre quien dirige. */
    val susurros = (if (dm) flowOf(emptyList()) else campanas.susurros.de(pid)).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun leerSusurro(s: Susurro) = campanas.susurros.leer(pid, listOf(s))

    fun contestarSusurro(texto: String, onFin: (Boolean) -> Unit) = lanzar { onFin(campanas.susurros.responder(pid, texto)) }

    /** [onFin]: false si ya se había cogido; null si no se ha podido. */
    fun cogerSusurro(s: Susurro, onFin: (Boolean?) -> Unit) = lanzar { onFin(runCatching { campanas.susurros.coger(pid, s) }.getOrNull()) }

    fun guardarSusurro(s: Susurro, onFin: (Boolean) -> Unit) = lanzar { onFin(runCatching { campanas.susurros.guardarEnNotas(pid, s) }.isSuccess) }

    /** Si su imagen ya está en las notas. */
    fun susurroGuardado(s: Susurro, notas: List<Nota>): Boolean = campanas.susurros.uidNota(s).let { uid -> notas.any { it.uid == uid } }

    val catalogoConjuros = repo.conjuros().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun lanzar(block: suspend () -> Unit) = viewModelScope.launch { block() }

    // ── Personaje ──
    fun actualizarPersonaje(f: (Personaje) -> Personaje) = lanzar {
        repo.getPersonaje(pid)?.let { repo.updatePersonaje(f(it)) }
    }

    fun setRetrato(archivo: Archivo) = lanzar {
        val p = repo.getPersonaje(pid) ?: return@lanzar
        val (path, colores) = runCatching { Retratos.guardar(getApplication(), pid, archivo, p.fotoPath) }.getOrNull() ?: return@lanzar
        repo.updatePersonaje(p.conRetrato(path, colores))
    }

    /** Tema propio de la ficha ([tema] null: el de la app); [colores] solo para el personalizado. */
    fun setTema(tema: Tema?, colores: ColoresTema?) = lanzar {
        val p = repo.getPersonaje(pid) ?: return@lanzar
        repo.updatePersonaje(p.copy(tema = tema?.name, colorAcento = colores?.acento, colorMarco = colores?.marco, colorFondo = colores?.fondo))
    }

    fun quitarRetrato() = lanzar {
        val p = repo.getPersonaje(pid) ?: return@lanzar
        p.fotoPath?.let { Retratos.borrar(it) }
        repo.updatePersonaje(p.conRetrato(null, null))
    }

    fun subirNivel(nuevoNivel: Int, pgGanados: Int) = lanzar { repo.subirNivel(pid, nuevoNivel, pgGanados) }

    /** La pantalla se cierra sola cuando deja de estar. */
    fun eliminar() = lanzar { repo.getPersonaje(pid)?.let { cuenta.eliminar(it) } }

    fun exportar(archivo: Archivo, onFin: (Boolean) -> Unit) = lanzar {
        val ok = runCatching {
            val json = Backup.exportar(repo, pid, imagenes)
            escribirArchivo(getApplication(), archivo, json.encodeToByteArray())
        }.isSuccess
        onFin(ok)
    }

    // ── Características y estado ──
    fun actualizarCaracteristicas(f: (Caracteristicas) -> Caracteristicas) = lanzar {
        val actual = ui.value?.caracteristicas ?: Caracteristicas(pid)
        repo.upsertCaracteristicas(f(actual))
    }

    fun actualizarEstado(f: (Estado) -> Estado) = lanzar {
        val actual = repo.getEstado(pid) ?: Estado(pid)
        repo.upsertEstado(f(actual))
    }

    /** Daño o curación normal. Al curar se recupera antes el daño normal y después el atenuado. */
    fun cambiarPg(delta: Int) = actualizarEstado {
        val pg = (it.pgActuales + delta).coerceIn(0, it.pgMaximos)
        it.copy(pgActuales = pg, danoAtenuado = it.danoAtenuado.coerceAtMost(it.pgMaximos - pg))
    }

    /** Un punto de daño atenuado: resta PG como el normal, pero se anota aparte. */
    fun golpeAtenuado() = actualizarEstado {
        if (it.pgActuales <= 0) it else it.copy(pgActuales = it.pgActuales - 1, danoAtenuado = it.danoAtenuado + 1)
    }

    /** Pasa un minuto: el daño atenuado devuelve 1 PG. */
    fun recuperarAtenuado() = actualizarEstado {
        if (it.danoAtenuado <= 0) it else it.copy(pgActuales = (it.pgActuales + 1).coerceAtMost(it.pgMaximos), danoAtenuado = it.danoAtenuado - 1)
    }

    fun setPgMax(max: Int) = actualizarEstado {
        val pg = it.pgActuales.coerceAtMost(max)
        it.copy(pgMaximos = max, pgActuales = pg, danoAtenuado = it.danoAtenuado.coerceIn(0, (max - pg).coerceAtLeast(0)))
    }

    // ── Objetos ──
    fun guardarObjeto(o: Objeto) = lanzar {
        if (o.id == 0L) repo.insertObjeto(o.copy(personajeId = pid)) else repo.updateObjeto(o)
        if (o.equipado) desequiparOtros(o)
    }

    fun eliminarObjeto(o: Objeto) = lanzar { repo.deleteObjeto(o) }

    /** El pergamino se consume al leerlo, salga bien o mal la tirada. */
    fun gastarPergamino(o: Objeto) = lanzar {
        if (o.cantidad > 1) repo.updateObjeto(o.copy(cantidad = o.cantidad - 1)) else repo.deleteObjeto(o)
    }

    /**
     * Suma [delta] a la cantidad de [o] (la munición, al gastarla o recogerla), sin bajar de 0: a 0 se queda en el
     * inventario para volver a llenarlo. Parte de la cantidad guardada, no de la de [o], por si se toca muy deprisa.
     */
    fun cambiarCantidad(o: Objeto, delta: Int) = lanzar {
        val actual = repo.objetos(pid).first().firstOrNull { it.id == o.id } ?: return@lanzar
        val nueva = (actual.cantidad + delta).coerceAtLeast(0)
        if (nueva != actual.cantidad) repo.updateObjeto(actual.copy(cantidad = nueva))
    }

    /** Solo se puede llevar puesta una armadura, un escudo y un casco a la vez. */
    fun alternarEquipado(o: Objeto) = lanzar {
        val nuevo = o.copy(equipado = !o.equipado, companiaId = if (!o.equipado) null else o.companiaId, contenedorId = if (!o.equipado) null else o.contenedorId)
        repo.updateObjeto(nuevo)
        if (nuevo.equipado) desequiparOtros(nuevo)
    }

    private suspend fun desequiparOtros(o: Objeto) {
        val cat = Categoria.of(o.categoria)
        if (cat !in setOf(Categoria.ARMADURA, Categoria.ESCUDO, Categoria.CASCO)) return
        repo.objetos(pid).first()
            .filter { it.id != o.id && it.equipado && Categoria.of(it.categoria) == cat }
            .forEach { repo.updateObjeto(it.copy(equipado = false)) }
    }

    fun anadirDeCatalogo(art: ArticuloDef, lotes: Int, comprar: Boolean, onFin: (Boolean) -> Unit) = lanzar {
        onFin(repo.anadirDeCatalogo(pid, art, lotes, comprar))
    }

    fun guardarTesoro(t: Tesoro) = lanzar { repo.upsertTesoro(t.copy(personajeId = pid)) }

    // ── Habilidades, condiciones, compañía ──
    fun guardarHabilidad(h: Habilidad) = lanzar {
        if (h.id == 0L) repo.insertHabilidad(h.copy(personajeId = pid)) else repo.updateHabilidad(h)
    }

    fun eliminarHabilidad(h: Habilidad) = lanzar { repo.deleteHabilidad(h) }

    fun guardarCondicion(c: Condicion) = lanzar {
        if (c.id == 0L) repo.insertCondicion(c.copy(personajeId = pid)) else repo.updateCondicion(c)
    }

    fun eliminarCondicion(c: Condicion) = lanzar { repo.deleteCondicion(c) }

    fun guardarCompania(c: Compania) = lanzar {
        if (c.id == 0L) repo.insertCompania(c.copy(personajeId = pid)) else repo.updateCompania(c)
    }

    fun eliminarCompania(c: Compania) = lanzar { repo.deleteCompania(c) }

    // ── Conjuros ──
    fun aprender(c: Conjuro, nivel: Int) = lanzar { repo.aprenderConjuro(pid, c.id, nivel) }
    fun olvidar(cid: Long) = lanzar { repo.olvidarConjuro(pid, cid) }

    fun preparar(cp: ConjuroPersonaje, delta: Int) = lanzar {
        val veces = (cp.preparadoVeces + delta).coerceAtLeast(0)
        repo.updateConjuroPersonaje(cp.copy(preparadoVeces = veces, usadoVeces = cp.usadoVeces.coerceAtMost(veces)))
    }

    fun setUsados(cp: ConjuroPersonaje, usados: Int) = lanzar {
        repo.updateConjuroPersonaje(cp.copy(usadoVeces = usados.coerceIn(0, cp.preparadoVeces)))
    }

    fun descansar() = lanzar { repo.descansar(pid) }
    fun forzarEspacios(nivel: Int, total: Int?) = lanzar { repo.forzarEspacios(pid, nivel, total) }

    fun crearConjuro(c: Conjuro, nivel: Int) = lanzar {
        val id = repo.insertConjuro(c.copy(esPropio = true))
        repo.aprenderConjuro(pid, id, nivel)
    }

    /** Conjuro propio que no se aprende, p. ej. el de un pergamino que da el Narrador. */
    fun crearConjuroPropio(c: Conjuro, onFin: (Long) -> Unit) = lanzar { onFin(repo.insertConjuro(c.copy(esPropio = true))) }

    fun importarCsv(archivo: Archivo, onFin: (Int) -> Unit) = lanzar {
        val n = runCatching {
            val texto = leerArchivo(getApplication(), archivo).decodeToString()
            repo.importConjurosFromCsv(texto)
        }.getOrDefault(0)
        onFin(n)
    }

    // ── Notas ──
    fun guardarNota(n: Nota) = lanzar { guardar(n) }

    /**
     * Por su uid y no por su id: si mientras se escribía llega la ficha de otro dispositivo, sus notas tienen ids nuevos.
     * Una nota de una versión anterior aún no tiene uid: se le pone aquí.
     */
    private suspend fun guardar(n: Nota) = when {
        n.uid.isNotEmpty() -> repo.guardarNota(n.copy(personajeId = pid, timestamp = ahora()))
        n.id == 0L -> { repo.insertNota(n.copy(personajeId = pid, uid = nuevoUidNota())); Unit }
        else -> repo.updateNota(n.copy(uid = nuevoUidNota(), timestamp = ahora()))
    }

    init {
        // La paleta y los grosores del lienzo: se leen al abrir la ficha y se guardan poco después de cada cambio
        lanzar { recordarEstuche(ajustesRepo) }
    }

    /** La nota abierta en el lienzo, si hay una. */
    var lienzo by mutableStateOf<EditorTinta?>(null)
        private set

    fun abrirLienzo(n: Nota) = lanzar {
        // Una nota antigua recibe su uid antes de abrirse; una nueva se guarda cuando tenga algo
        val nota = if (n.uid.isEmpty()) n.copy(personajeId = pid, uid = nuevoUidNota()) else n
        if (n.uid.isEmpty() && n.id != 0L) repo.updateNota(nota)
        val otras = ui.value?.notas.orEmpty().filter { it.id != n.id }.sumOf { it.trazos.length }
        // Una imagen se abre para mirarla: el dedo mueve hasta que se elija con qué escribir
        if (nota.imagenes.isNotEmpty() && nota.trazos.isEmpty()) Estuche.herramienta = Herramienta.MANO
        else if (Estuche.herramienta == Herramienta.FOTO || Estuche.herramienta == Herramienta.NOTITA) Estuche.herramienta = Estuche.ultima
        else if (Estuche.herramienta == Herramienta.MANO) Estuche.herramienta = Estuche.ultima
        lienzo = EditorTinta(nota, otras)
    }

    fun guardarLienzo() {
        val e = lienzo ?: return
        if (!e.sucio || (e.enBlanco && ui.value?.notas.orEmpty().none { it.uid == e.nota.uid })) return
        val nota = e.paraGuardar(ahora())
        lanzar { e.alGuardar { repo.guardarNota(nota) } }
    }

    fun cerrarLienzo() {
        guardarLienzo()
        lienzo = null
    }

    /** Reduce y guarda la foto elegida; null si no es una imagen. */
    private suspend fun guardarFoto(archivo: Archivo): ImagenNota? = runCatching {
        prepararImagen(leerArchivo(getApplication(), archivo))?.let { ImagenNota(imagenes.guardar(it.bytes), it.ancho, it.alto) }
    }.getOrNull()

    /** Una nota nueva con la foto, en la carpeta de uid [carpeta] si no está vacío. */
    fun notaConFoto(archivo: Archivo, carpeta: String, alTerminar: (Boolean) -> Unit) = lanzar {
        val foto = guardarFoto(archivo)
        if (foto != null) guardar(Nota(personajeId = pid, uid = nuevoUidNota(), carpeta = carpeta, imagenes = ImagenNota.escribir(listOf(foto))))
        alTerminar(foto != null)
    }

    /** Pone la foto en la página que está abierta. */
    fun fotoEnLienzo(archivo: Archivo, alTerminar: (Boolean) -> Unit) = lanzar {
        val e = lienzo
        val foto = guardarFoto(archivo)
        if (foto != null && e != null && lienzo === e) e.insertarFoto(foto)
        alTerminar(foto != null)
    }

    fun eliminarNota(id: Long) = lanzar { repo.deleteNota(id) }

    /** Guarda el orden de las notas tras arrastrar una: [ids], de arriba abajo. */
    fun ordenarNotas(ids: List<Long>) = lanzar { repo.ordenarNotas(ids) }

    // ── Carpetas de notas ──
    /** Crea una carpeta y, si se indica, mete en ella la nota [dentro]. */
    fun crearCarpeta(nombre: String, dentro: Nota? = null) = lanzar {
        val carpeta = Nota(personajeId = pid, titulo = nombre, uid = nuevoUidNota(), esCarpeta = true)
        repo.insertNota(carpeta)
        if (dentro != null) repo.moverNota(dentro, carpeta.uid)
    }

    fun renombrarCarpeta(c: Nota, nombre: String) = lanzar { repo.guardarNota(c.copy(titulo = nombre)) }

    /** Mete la nota [n] en la carpeta de uid [carpeta], o la saca de la suya si está vacío. */
    fun moverNota(n: Nota, carpeta: String) = lanzar { repo.moverNota(n, carpeta) }

    /** Elimina la carpeta y deja fuera sus notas. */
    fun eliminarCarpeta(c: Nota) = lanzar { repo.deleteCarpeta(c) }
}
