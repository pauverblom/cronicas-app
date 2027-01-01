package io.github.pauverblom.cronicas.ui.campana

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.sharp.ArrowBack
import androidx.compose.material.icons.sharp.Add
import androidx.compose.material.icons.sharp.Draw
import androidx.compose.material.icons.sharp.MoreVert
import androidx.compose.material.icons.sharp.UploadFile
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.pauverblom.cronicas.data.AjustesApp
import io.github.pauverblom.cronicas.data.campana.Campana
import io.github.pauverblom.cronicas.data.campana.sinLeerDelJugador
import io.github.pauverblom.cronicas.data.documento.CON_EJEMPLARES
import io.github.pauverblom.cronicas.data.documento.CON_MAPA_DE_BATALLA
import io.github.pauverblom.cronicas.data.documento.Documento
import io.github.pauverblom.cronicas.data.documento.MesaDm
import io.github.pauverblom.cronicas.data.documento.VistaDm
import io.github.pauverblom.cronicas.ui.common.ConfirmarDialog
import io.github.pauverblom.cronicas.ui.common.llamaDe
import io.github.pauverblom.cronicas.ui.hoja.VistaPrevia
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.FormaPlaca
import io.github.pauverblom.cronicas.ui.hud.LetraFija
import io.github.pauverblom.cronicas.ui.hud.MenuHud
import io.github.pauverblom.cronicas.ui.hud.Orn
import io.github.pauverblom.cronicas.ui.hud.Pintura
import io.github.pauverblom.cronicas.ui.hud.Retrato
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.hud.brocha
import io.github.pauverblom.cronicas.ui.hud.cristal
import io.github.pauverblom.cronicas.ui.hud.encogido
import io.github.pauverblom.cronicas.ui.hud.foco
import io.github.pauverblom.cronicas.ui.hud.interior
import io.github.pauverblom.cronicas.ui.hud.marco
import io.github.pauverblom.cronicas.ui.plataforma.ManejarAtras
import io.github.pauverblom.cronicas.ui.plataforma.modeloRetrato
import io.github.pauverblom.cronicas.ui.plataforma.rememberAviso
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos
import io.github.pauverblom.cronicas.ui.tinta.ExtrasDocumento
import io.github.pauverblom.cronicas.ui.tinta.LienzoMesa
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt

/** Cómo se reparte la pantalla. */
private enum class Reparto {
    /** Los paneles a los dos lados a la vez: el ordenador. */
    DOS_LADOS,
    /** Un panel, al lado del PDF: la tableta tumbada. */
    UN_LADO,
    /** El panel sale por debajo, y las pestañas van en una barra: la tableta de pie. */
    DEBAJO,
    /** El panel ocupa el sitio del PDF: el móvil. */
    ENCIMA;

    val carriles get() = this == DOS_LADOS || this == UN_LADO
}

private fun repartoDe(ancho: Dp, alto: Dp) = when {
    ancho >= 1400.dp -> Reparto.DOS_LADOS
    ancho >= 840.dp && ancho > alto -> Reparto.UN_LADO
    ancho >= 600.dp && alto >= 840.dp -> Reparto.DEBAJO
    else -> Reparto.ENCIMA
}

/**
 * El centro de control de una campaña. En medio, sus PDF, en los que se puede escribir, y el mapa de batalla; a los lados, los
 * paneles con lo demás, que se abren junto al PDF sin taparlo; arriba, siempre a la vista, el grupo.
 */
@Composable
fun CampanaScreen(codigo: String, @Suppress("UNUSED_PARAMETER") ajustes: AjustesApp, onVolver: () -> Unit, onAbrir: (pid: Long) -> Unit, vm: DmViewModel = viewModel()) {
    val estado by vm.campanas.estado.collectAsState()
    val campana = estado.campana(codigo)
    if (campana == null) {
        // Borrada: aquí, o desde otra pestaña
        LaunchedEffect(Unit) { onVolver() }
        return
    }
    val aviso = rememberAviso()
    var cargados by remember { mutableStateOf(false) }
    LaunchedEffect(codigo) { vm.campanas.seguirPersonajes(codigo) { cargados = true } }
    var fallo by remember { mutableStateOf(false) }
    val enviadas by remember(codigo) { vm.enviadas(codigo) { fallo = true } }.collectAsState(null)
    val documentos by remember(codigo) { vm.documentos(codigo) }.collectAsState(null)
    val notas by remember(codigo) { vm.notasAMano(codigo) }.collectAsState(emptyList())
    val datos by remember(codigo) { vm.mesa(codigo) }.collectAsState(MesaDm())
    val fichas by remember(codigo) { vm.fichas(codigo) }.collectAsState(null)
    val susurros by remember(codigo) { vm.susurros(codigo) }.collectAsState(emptyMap())
    // A quién se le está susurrando, y dónde está su ficha de la cabecera
    var susurrando by rememberSaveable { mutableStateOf<Long?>(null) }
    val anclas = remember { mutableStateMapOf<Long, Rect>() }
    var borrando by remember { mutableStateOf(false) }
    var editando by remember { mutableStateOf(false) }
    var enBorrado by remember { mutableStateOf(false) }
    val mesa = MesaAbierta(campana, vm, datos, documentos, notas, fichas, cargados, enviadas, fallo) { f ->
        vm.guardarDocumento()
        VistaPrevia.poner(f.personaje)
        onAbrir(f.personaje.id)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val reparto = repartoDe(maxWidth, maxHeight)
        val alto = maxHeight
        LaunchedEffect(codigo) { vm.entrar(codigo) }
        val dos = reparto == Reparto.DOS_LADOS
        val vistos = if (dos) listOfNotNull(vm.paneles.lastOrNull { it.izquierda }, vm.paneles.lastOrNull { !it.izquierda }) else listOfNotNull(vm.paneles.lastOrNull())
        val cerrar = { p: PanelDm -> vm.cerrarPanel(p, dos) }
        val tocar = { p: PanelDm -> if (p in vistos) cerrar(p) else vm.abrirPanel(p, dos) }
        val enBatalla = vm.vista?.activa == VistaDm.BATALLA
        // El panel tapa el centro: ir a algo del centro lo cierra
        val tapado = reparto == Reparto.ENCIMA && vistos.isNotEmpty()
        val batalla = {
            if (enBatalla && !tapado) vm.cerrarPestana(VistaDm.BATALLA) else {
                if (tapado) vm.cerrarPaneles()
                vm.activar(VistaDm.BATALLA)
            }
        }
        // Al lado del PDF, los paneles son parte de la pantalla: atrás sale de la campaña, y al volver siguen abiertos
        ManejarAtras(tapado) { vm.cerrarPaneles() }
        if (reparto == Reparto.ENCIMA) {
            // Hasta que no se ha leído lo que había abierto no hay ningún salto
            vm.vista?.let { v ->
                val donde = v.activa to vm.saltos
                var antes by remember { mutableStateOf(donde) }
                LaunchedEffect(donde) {
                    if (donde != antes) vm.cerrarPaneles()
                    antes = donde
                }
            }
        }
        val panel = @Composable { p: PanelDm, sitio: Modifier ->
            key(p) { Panel(p, mesa, Hueco(sitio) { cerrar(p) }) }
        }
        val pestana = @Composable { p: PanelDm, sitio: Modifier ->
            PestanaCarril(p.etiqueta, p.icono, p in vistos, sitio, if (CON_EJEMPLARES && p == PanelDm.MONSTRUOS) datos.enEscena.size else 0) { tocar(p) }
        }
        Column(Modifier.fillMaxSize()) {
            CabeceraMesa(
                campana, fichas.orEmpty(), vacio = cargados && fichas?.isEmpty() == true, enBorrado, reparto, onVolver, onCodigo = { if (PanelDm.CAMPANA !in vistos) tocar(PanelDm.CAMPANA) },
                chip = { f, sitio ->
                    val id = f.personaje.id
                    ChipPersonaje(f, sitio.onGloballyPositioned { anclas[id] = it.boundsInRoot() }, abierto = susurrando == id, conRespuesta = susurros[id].orEmpty().sinLeerDelJugador.isNotEmpty()) {
                        susurrando = if (susurrando == id) null else id
                    }
                },
                onEditar = { editando = true }, onBorrar = { borrando = true }
            )
            if (reparto.carriles) Row(Modifier.weight(1f).fillMaxWidth()) {
                Carril(rayaDerecha = true) {
                    for (p in PanelDm.entries.filter { it.izquierda && it.conPestana }) pestana(p, Modifier.fillMaxWidth().height(76.dp))
                    if (CON_MAPA_DE_BATALLA) PestanaCarril("Batalla", IconoBatalla, enBatalla, Modifier.fillMaxWidth().height(76.dp), onClick = batalla)
                }
                val sitio = Modifier.width(if (dos) 364.dp else 352.dp).fillMaxHeight().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 12.dp)
                vistos.firstOrNull { it.izquierda }?.let { panel(it, sitio) }
                Centro(mesa, Modifier.weight(1f).fillMaxHeight().navigationBarsPadding())
                vistos.firstOrNull { !it.izquierda }?.let { panel(it, sitio) }
                Carril(rayaDerecha = false) { for (p in PanelDm.entries.filter { !it.izquierda }) pestana(p, Modifier.fillMaxWidth().height(76.dp)) }
            } else {
                if (!tapado) Centro(mesa, Modifier.weight(1f).fillMaxWidth())
                vistos.firstOrNull()?.let {
                    panel(it, (if (tapado) Modifier.weight(1f) else Modifier.height((alto * 0.34f).coerceIn(340.dp, 480.dp))).fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp))
                }
                val c = Marca.colores
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.dorado.copy(alpha = 0.6f)))
                BoxWithConstraints(Modifier.fillMaxWidth().background(c.noche.copy(alpha = 0.8f)).navigationBarsPadding()) {
                    // Todas si caben; si no, se desliza
                    val ancho = (maxWidth - 8.dp) / (PanelDm.entries.count { it.conPestana } + if (CON_MAPA_DE_BATALLA) 1 else 0)
                    val una = Modifier.width(ancho.coerceAtLeast(74.dp)).height(66.dp)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(4.dp)) {
                        for (p in PanelDm.entries.filter { it.izquierda && it.conPestana }) pestana(p, una)
                        if (CON_MAPA_DE_BATALLA) PestanaCarril("Batalla", IconoBatalla, enBatalla && !tapado, una, onClick = batalla)
                        for (p in PanelDm.entries.filter { !it.izquierda }) pestana(p, una)
                    }
                }
            }
        }
        fichas?.firstOrNull { it.personaje.id == susurrando }?.let { f ->
            val lista = susurros[f.personaje.id].orEmpty()
            val cerrarlo = { susurrando = null }
            val verTodos = { cerrarlo(); if (PanelDm.PERSONAJES !in vistos) tocar(PanelDm.PERSONAJES) }
            key(f.personaje.id) {
                if (reparto == Reparto.ENCIMA) SusurroSheet(f, mesa, lista, bajo = alto < 600.dp, verTodos, cerrarlo)
                else anclas[f.personaje.id]?.let { SusurroAnclado(f, mesa, lista, it, verTodos, cerrarlo) }
            }
        }
    }

    if (editando) EditarCampanaDialog(campana, vm.campanas, onGuardada = { editando = false }, onDismiss = { editando = false })
    if (borrando) {
        ConfirmarDialog(
            "Borrar campaña",
            "Se borran «${campana.nombre}», sus imágenes, sus PDF y todo lo que has preparado para ella (monstruos, índice y notas), y no se puede deshacer. " +
                "Los jugadores conservan sus personajes, sin campaña, y las imágenes de sus notas.",
            confirmar = "Borrar",
            onDismiss = { borrando = false }
        ) {
            enBorrado = true
            vm.borrar(codigo) { ok -> enBorrado = false; if (!ok) aviso(SIN_CONEXION, largo = true) }
        }
    }
}

@Composable
private fun Carril(rayaDerecha: Boolean, contenido: @Composable () -> Unit) {
    val c = Marca.colores
    Column(
        Modifier.width(84.dp).fillMaxHeight().background(c.noche.copy(alpha = 0.6f)).drawBehind {
            val x = if (rayaDerecha) size.width - density / 2 else density / 2
            drawLine(c.dorado.copy(alpha = 0.4f), Offset(x, 0f), Offset(x, size.height), density)
        }.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 6.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) { contenido() }
}

/** El nombre de la campaña y el grupo. Si no caben en una línea, el grupo va debajo. */
@Composable
private fun CabeceraMesa(
    campana: Campana, fichas: List<FichaMesa>, vacio: Boolean, enBorrado: Boolean, reparto: Reparto, onVolver: () -> Unit, onCodigo: () -> Unit,
    chip: @Composable (FichaMesa, Modifier) -> Unit,
    onEditar: () -> Unit, onBorrar: () -> Unit
) {
    val c = Marca.colores
    var menu by remember { mutableStateOf(false) }
    val grupo = @Composable { sitio: Modifier ->
        BoxWithConstraints(sitio, contentAlignment = Alignment.CenterEnd) {
            val n = fichas.size.coerceAtLeast(1)
            val una = ((maxWidth - 8.dp * (n - 1)) / n).coerceIn(168.dp, if (reparto.carriles) 200.dp else 400.dp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (f in fichas) key(f.personaje.id) { chip(f, Modifier.width(una)) }
            }
        }
    }
    Column(Modifier.fillMaxWidth().background(c.noche.copy(alpha = 0.8f)).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BotonIcono(onVolver, "Volver a mis campañas") { Icon(Icons.AutoMirrored.Sharp.ArrowBack, null, Modifier.size(24.dp), tint = c.oro) }
            EscudoCampana(campana, 38.dp)
            Text(
                if (enBorrado) "Borrando…" else campana.nombre,
                (if (reparto.carriles && fichas.isNotEmpty()) Modifier.widthIn(max = 380.dp) else Modifier.weight(1f)).semantics { heading() }.encogido(0.7f),
                style = cinzel(19), color = c.tinta
            )
            if (reparto.carriles && fichas.isNotEmpty()) grupo(Modifier.weight(1f).padding(start = 8.dp))
            if (reparto.carriles && vacio) SinGrupo(onCodigo, Modifier.widthIn(max = 560.dp))
            Box {
                BotonIcono({ menu = true }, "Opciones de la campaña") { Icon(Icons.Sharp.MoreVert, null, Modifier.size(24.dp), tint = c.oro) }
                MenuHud(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Editar campaña…", style = Tipos.ui, color = c.tinta) }, onClick = { menu = false; onEditar() })
                    DropdownMenuItem(text = { Text("Borrar campaña", style = Tipos.ui, color = c.sangre) }, onClick = { menu = false; onBorrar() })
                }
            }
        }
        if (!reparto.carriles && fichas.isNotEmpty()) grupo(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp))
        if (!reparto.carriles && vacio) SinGrupo(onCodigo, Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.dorado.copy(alpha = 0.6f)))
    }
}

/** Donde irá el grupo, mientras no se ha unido nadie: cómo se unen. */
@Composable
private fun SinGrupo(onCodigo: () -> Unit, modifier: Modifier) {
    val c = Marca.colores
    Row(
        modifier.heightIn(min = 48.dp).clickable(onClickLabel = "Ver el código de la campaña", role = Role.Button, onClick = onCodigo).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(PanelDm.CAMPANA.icono, null, Modifier.size(22.dp), tint = c.oro)
        Text("Todavía no se ha unido ningún personaje. Comparte el código de la campaña.", Modifier.weight(1f, fill = false), style = Tipos.uiSm, color = c.tintaSuave)
    }
}

/** Lo imprescindible de un personaje. Al tocarlo se le susurra; con un punto si ha contestado. */
@Composable
private fun ChipPersonaje(f: FichaMesa, modifier: Modifier, abierto: Boolean, conRespuesta: Boolean, onClick: () -> Unit) {
    val c = Marca.colores
    val interaccion = remember { MutableInteractionSource() }
    LetraFija {
        Row(
            modifier.height(52.dp).foco(interaccion).clickable(interaccion, null, onClickLabel = if (abierto) "Cerrar los susurros" else "Susurrar a ${f.personaje.nombre}", role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) { if (conRespuesta) stateDescription = "Ha contestado en secreto" }
                .drawBehind {
                    interior(c, FormaPlaca, cristal(c))
                    marco(Orn.CHAFLAN, (if (abierto) Pintura.Metal else Pintura.Hierro).brocha(c), 16f / 18f * density)
                }.padding(start = 9.dp, end = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box {
                Retrato(remember(f.personaje.fotoPath) { modeloRetrato(f.personaje.fotoPath) }, f.personaje.nombre, llamaDe(f.personaje.claseId), 32.dp)
                if (conRespuesta) PuntoSusurro(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(f.personaje.nombre, Modifier.encogido(0.6f), style = cinzel(13), color = c.tinta)
                BarraPg(f.estado.pgActuales, f.estado.pgMaximos, letra = 13)
            }
            EscudoCa("${f.hoja.ca.total}", ancho = 33.dp)
        }
    }
}

/** Las pestañas de lo abierto y, debajo, la que se está mirando. */
@Composable
private fun Centro(m: MesaAbierta, modifier: Modifier) {
    val c = Marca.colores
    val vm = m.vm
    val vista = vm.vista
    val (anadiendo, anadir) = rememberAnadirPdf(m.codigo, vm)
    val todos: List<Documento> = m.documentos.orEmpty() + m.notasAMano
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 50.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp).padding(top = 6.dp),
            verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (id in vista?.abiertos.orEmpty()) key(id) {
                val elegida = id == vista?.activa
                if (id == VistaDm.BATALLA) PestanaAbierta("Mapa de batalla", IconoBatalla, elegida, { vm.activar(id) }) { vm.cerrarPestana(id) }
                else todos.firstOrNull { it.id == id }?.let { d ->
                    PestanaAbierta(d.titulo, if (m.documento(id) != null) IconoDocumento else Icons.Sharp.Draw, elegida, { vm.activar(id) }) { vm.cerrarPestana(id) }
                }
            }
            if (vista != null) Box {
                var menu by remember { mutableStateOf(false) }
                BotonIcono({ menu = true }, "Abrir otra pestaña", Modifier.size(42.dp)) { Icon(Icons.Sharp.Add, null, Modifier.size(24.dp), tint = c.oro) }
                MenuHud(expanded = menu, onDismissRequest = { menu = false }) {
                    @Composable
                    fun opcion(t: String, icono: androidx.compose.ui.graphics.vector.ImageVector, activa: Boolean = true, alTocar: () -> Unit) = DropdownMenuItem(
                        text = { Text(t, style = Tipos.ui, color = c.tinta) }, leadingIcon = { Icon(icono, null, Modifier.size(20.dp), tint = c.oro) },
                        onClick = { menu = false; alTocar() }, enabled = activa
                    )
                    for (d in m.documentos.orEmpty().filter { it.id !in vista.abiertos }) opcion(d.titulo.ifBlank { "Sin nombre" }, IconoDocumento) { vm.activar(d.id) }
                    if (CON_MAPA_DE_BATALLA && VistaDm.BATALLA !in vista.abiertos) opcion("Mapa de batalla", IconoBatalla) { vm.activar(VistaDm.BATALLA) }
                    opcion("Notas a mano nuevas", Icons.Sharp.Draw) { vm.nuevasNotas(m.codigo) }
                    opcion(if (anadiendo) "Añadiendo…" else "Añadir PDF…", Icons.Sharp.UploadFile, !anadiendo, anadir)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.dorado))
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            val abierto = vm.abierto
            when {
                vista == null -> {}
                vista.activa == VistaDm.BATALLA -> MapaBatalla(m, Modifier.fillMaxSize())
                abierto != null -> key(abierto.id) { Hojas(m, abierto) }
                vista.activa != null -> Text("Abriendo…", Modifier.align(Alignment.Center), style = Tipos.ui, color = c.tintaSuave)
                m.documentos != null -> Column(
                    Modifier.align(Alignment.Center).widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(if (m.documentos.isEmpty()) "Pon aquí el módulo de la campaña" else "Nada abierto", style = Tipos.tituloLg, color = c.oro, textAlign = TextAlign.Center)
                    Text(
                        "Tendrás el PDF siempre delante, para subrayarlo y escribir encima, y lo demás a los lados. Solo lo ves tú.",
                        style = Tipos.ui, color = c.tintaSuave, textAlign = TextAlign.Center
                    )
                    for (d in m.documentos) Boton(d.titulo.ifBlank { "Sin nombre" }, { vm.activar(d.id) }, imagen = IconoDocumento, bloque = true)
                    Boton(if (anadiendo) "Añadiendo…" else "Añadir PDF", anadir, variante = Variante.DORADO, imagen = Icons.Sharp.UploadFile, activo = !anadiendo, bloque = true)
                }
            }
        }
    }
}

@Composable
private fun Hojas(m: MesaAbierta, a: DmViewModel.Abierto) {
    val vm = m.vm
    val avances by vm.sincronizador.avances.collectAsState()
    val hashes = remember(a) { a.editor.pdfs }
    val avance = hashes.firstNotNullOfOrNull { avances[it] }
    LaunchedEffect(a) {
        snapshotFlow { a.editor.actual }.collectLatest {
            delay(600)
            vm.anotarPagina(a.id, it)
        }
    }
    LienzoMesa(
        a.editor, vm.imagenes,
        ExtrasDocumento(
            vm.pdfs,
            aviso = when {
                a.trayendo && avance != null -> "Descargando el PDF… ${(avance * 100).roundToInt()} %"
                a.faltaPdf -> "El PDF no está en este dispositivo. Si lo acabas de añadir en otro, espera a que termine de subir y vuelve a abrirlo."
                else -> null
            },
            cambios = a.trayendo
        ),
        onFoto = { archivo, fin -> vm.fotoEnDocumento(archivo, fin) }, onGuardar = vm::guardarDocumento, modifier = Modifier.fillMaxSize()
    )
}
