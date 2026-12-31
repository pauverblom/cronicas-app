package io.github.pauverblom.cronicas.ui.cronica

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.sharp.ArrowBack
import androidx.compose.material.icons.sharp.Add
import androidx.compose.material.icons.sharp.AutoStories
import androidx.compose.material.icons.sharp.Castle
import androidx.compose.material.icons.sharp.ChevronLeft
import androidx.compose.material.icons.sharp.ChevronRight
import androidx.compose.material.icons.sharp.Close
import androidx.compose.material.icons.sharp.CropFree
import androidx.compose.material.icons.sharp.Explore
import androidx.compose.material.icons.sharp.MoreVert
import androidx.compose.material.icons.sharp.Place
import androidx.compose.material.icons.sharp.Remove
import androidx.compose.material.icons.sharp.Search
import androidx.compose.material.icons.sharp.Shield
import androidx.compose.material.icons.sharp.Terrain
import androidx.compose.material.icons.sharp.UnfoldLess
import androidx.compose.material.icons.sharp.UnfoldMore
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.pauverblom.cronicas.data.cronica.Clase
import io.github.pauverblom.cronicas.data.cronica.Conjunto
import io.github.pauverblom.cronicas.data.cronica.Diario
import io.github.pauverblom.cronicas.data.cronica.Hex
import io.github.pauverblom.cronicas.data.cronica.LUGARES
import io.github.pauverblom.cronicas.data.cronica.Lugar
import io.github.pauverblom.cronicas.data.cronica.Mapa
import io.github.pauverblom.cronicas.data.cronica.Relato
import io.github.pauverblom.cronicas.data.cronica.buscarEnMapa
import io.github.pauverblom.cronicas.data.cronica.conjuntos
import io.github.pauverblom.cronicas.data.cronica.enMapa
import io.github.pauverblom.cronicas.data.cronica.paraBuscar
import io.github.pauverblom.cronicas.ui.common.ConfirmarDialog
import io.github.pauverblom.cronicas.ui.common.animacionesActivas
import io.github.pauverblom.cronicas.ui.common.esAmplia
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Cabecera
import io.github.pauverblom.cronicas.ui.hud.Campo
import io.github.pauverblom.cronicas.ui.hud.EstadoVacio
import io.github.pauverblom.cronicas.ui.hud.MenuHud
import io.github.pauverblom.cronicas.ui.hud.Orn
import io.github.pauverblom.cronicas.ui.hud.PestanasHoja
import io.github.pauverblom.cronicas.ui.hud.Pintura
import io.github.pauverblom.cronicas.ui.hud.Placa
import io.github.pauverblom.cronicas.ui.hud.TituloPantalla
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.hud.brocha
import io.github.pauverblom.cronicas.ui.hud.foco
import io.github.pauverblom.cronicas.ui.hud.formaPlaca
import io.github.pauverblom.cronicas.ui.hud.interior
import io.github.pauverblom.cronicas.ui.hud.marco
import io.github.pauverblom.cronicas.ui.plataforma.ManejarAtras
import io.github.pauverblom.cronicas.ui.plataforma.rememberAbrirArchivo
import io.github.pauverblom.cronicas.ui.plataforma.rememberAviso
import io.github.pauverblom.cronicas.ui.plataforma.rememberGuardarArchivo
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

/** Un botón sin adornos: lo que se toca es la fila entera. */
internal fun Modifier.tocable(onClick: () -> Unit): Modifier = composed {
    val interaccion = remember { MutableInteractionSource() }
    foco(interaccion).clickable(interaccion, null, role = Role.Button, onClick = onClick)
}

/**
 * El diario del grupo sobre los mapas de la Marca y de Vermigor. En una ventana ancha, la lista y el mapa están a la vez; en un móvil, en
 * dos pestañas, y lo que se toca en el mapa se lee en un panel que sube desde abajo.
 */
@Composable
fun CronicaScreen(onVolver: () -> Unit, vm: CronicaViewModel = viewModel()) {
    val diario by vm.diario.collectAsState()
    val cargando by vm.cargando.collectAsState()
    val scope = rememberCoroutineScope()
    val anima = animacionesActivas()
    val avisar = rememberAviso()
    LaunchedEffect(vm) { vm.fallos.collect { avisar(it, true) } }
    // Si las historias llegan con el mapa ya abierto, se encuadran entonces
    var esperaba by remember { mutableStateOf(cargando) }
    LaunchedEffect(cargando) {
        if (esperaba && !cargando && vm.hex == null && vm.colocando == null) vm.ponerseAlDia()
        esperaba = cargando
    }
    val amplia = esAmplia()
    val densidad = LocalDensity.current.density
    val relatos = remember(diario, vm.filtro) { vm.visibles(diario) }
    val enEsteMapa = remember(relatos, vm.mapa) { relatos.filter { it.hex.mapa == vm.mapa } }

    // Al volver de una historia, la lista sigue por donde iba
    val lista = rememberLazyListState()
    var buscando by rememberSaveable { mutableStateOf(false) }
    var consulta by rememberSaveable { mutableStateOf("") }
    var editando by remember { mutableStateOf<Relato?>(null) }
    var nuevaCampana by remember { mutableStateOf(false) }
    var copia by remember { mutableStateOf<CopiaLeida?>(null) }

    val importar = rememberAbrirArchivo(arrayOf("application/json", "*/*")) { archivo ->
        vm.leerCopia(archivo) { if (it == null) avisar("Ese archivo no es una copia del diario", true) else copia = it }
    }
    val exportar = rememberGuardarArchivo("application/json") { archivo ->
        vm.exportar(archivo) { bien -> avisar(if (bien) "Copia guardada" else "No se pudo guardar la copia") }
    }

    fun volarA(x: Float, y: Float, cerca: Boolean = true) =
        vm.camara.volar(scope, x, y, if (cerca) maxOf(vm.camara.escala, 0.7f * densidad) else 0.35f * densidad, anima)

    fun abrir(r: Relato) {
        vm.enLista = false
        buscando = false
        vm.abrir(r)
        volarA(r.hex.x, r.hex.y)
    }

    fun irA(l: Lugar) {
        vm.enLista = false
        buscando = false
        val h = diario.hexDe(l)
        vm.verMapa(h.mapa)
        if (l.region) vm.soltar() else vm.tocar(h)
        volarA(h.x, h.y, cerca = !l.region)
    }

    fun resaltar(que: Conjunto) {
        buscando = false
        vm.resaltar(que)
        // Si solo hay uno, no hace falta elegir
        if (que.clase == Clase.SITIO) que.hexes.singleOrNull()?.let { vm.tocar(it); volarA(it.x, it.y) }
    }

    ManejarAtras(vm.resaltado != null) { vm.resaltar(null) }
    ManejarAtras(vm.hex != null) { vm.cerrar() }
    ManejarAtras(vm.colocando != null) { vm.terminarColocar(false) }
    ManejarAtras(buscando) { buscando = false }

    val detalle = @Composable {
        val h = vm.hex
        val r = diario.relato(vm.abierto)
        if (r != null) RelatoAbierto(
            r, diario, onAbrir = ::abrir, onEditar = { editando = r }, onMover = { vm.colocar(Colocando.UnRelato(r)) },
            onBorrar = { vm.borrar(r) }, onEscribir = { editando = vm.nuevo(r.hex) }
        ) else if (h != null) HexagonoElegido(
            h, diario, relatos.filter { it.hex == h }, onAbrir = vm::abrir, onEscribir = { editando = vm.nuevo(h) },
            onRecolocar = { vm.colocar(Colocando.UnLugar(it)) }
        )
    }
    val mapa = @Composable { m: Modifier ->
        Box(m) {
            key(vm.mapa) {
                MapaMarca(vm.camara, enEsteMapa, diario.campanas, vm.destino ?: vm.hex, vm.resaltado, vm.naciones, vm::tocar, Modifier.fillMaxSize())
            }
            vm.resaltado?.let { que ->
                CartelResaltado(que, vm.hex, { vm.tocar(it); volarA(it.x, it.y) }, { vm.resaltar(null) }, Modifier.align(Alignment.TopCenter))
            }
            vm.colocando?.let { que ->
                CartelColocar(que, vm.destino?.let(diario::nombreDe), { vm.terminarColocar(true) }, { vm.terminarColocar(false) }, Modifier.align(Alignment.TopCenter))
            }
        }
    }
    val chips = @Composable {
        if (diario.campanas.size > 1) ChipsCampanas(diario, vm.filtro, amplia, vm::filtrar)
    }
    val vacio = @Composable { m: Modifier ->
        Box(m, contentAlignment = Alignment.Center) {
            if (cargando) EstadoVacio("Buscando las historias", "Sin conexión, aparecerán en cuanto vuelva.")
            else if (vm.filtro != null) EstadoVacio("Aún sin historias", "Toca el mapa para contar la primera de ${vm.filtro}.")
            else EstadoVacio("La crónica está en blanco", "Toca el mapa para contar qué pasó en un sitio, o trae las historias del diario de siempre.") {
                Boton("Importar copia", importar, variante = Variante.DORADO)
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Cabecera(
            navegacion = { BotonIcono(onVolver, "Volver al inicio") { Icon(Icons.AutoMirrored.Sharp.ArrowBack, null, Modifier.size(24.dp)) } },
            acciones = {
                if (!amplia) BotonIcono({ consulta = ""; buscando = !buscando }, "Buscar") { Icon(if (buscando) Icons.Sharp.Close else Icons.Sharp.Search, null, Modifier.size(24.dp)) }
                Box {
                    var abierto by remember { mutableStateOf(false) }
                    BotonIcono({ abierto = true }, "Más opciones") { Icon(Icons.Sharp.MoreVert, null, Modifier.size(24.dp)) }
                    MenuHud(abierto, { abierto = false }) {
                        @Composable
                        fun opcion(texto: String, f: () -> Unit) =
                            DropdownMenuItem({ Text(texto, style = Tipos.ui, color = Marca.colores.tinta) }, onClick = { abierto = false; f() })
                        opcion("Nueva campaña") { nuevaCampana = true }
                        opcion("Importar copia", importar)
                        if (!diario.vacio) opcion("Descargar copia") { exportar("diario-marca-copia.json") }
                    }
                }
            }
        ) { TituloPantalla("Crónica") }

        if (amplia) Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(460.dp).fillMaxHeight()) {
                if (vm.hex == null) {
                    Campo(consulta, { consulta = it }, null, Modifier.padding(horizontal = 16.dp), marcador = "Lugar, historia o «${vm.mapa.ejemplo}»")
                    if (consulta.isBlank()) {
                        chips()
                        if (relatos.isEmpty()) vacio(Modifier.fillMaxSize()) else ListaRelatos(diario, relatos, vm.abierto, lista, ::abrir, Modifier.weight(1f))
                    } else Resultados(consulta, vm.mapa, diario, ::irA, ::abrir, ::resaltar, Modifier.weight(1f))
                } else {
                    CabeceraDetalle(diario.nombreDe(vm.hex!!), vm::cerrar, volver = true)
                    key(vm.hex, vm.abierto) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) { detalle() }
                    }
                }
            }
            LaunchedEffect(vm.mapa) { vm.camara.tapado = 0f }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                mapa(Modifier.fillMaxSize())
                BotonesMapa(vm, scope, anima, enEsteMapa.isNotEmpty(), Modifier.align(Alignment.BottomEnd).padding(24.dp))
                Selectores(vm, Modifier.align(Alignment.BottomStart).padding(24.dp))
            }
        } else if (buscando) {
            Campo(consulta, { consulta = it }, null, Modifier.padding(horizontal = 16.dp), marcador = "Lugar, historia o «${vm.mapa.ejemplo}»", enfocarAlAbrir = true)
            Resultados(consulta, vm.mapa, diario, ::irA, ::abrir, ::resaltar, Modifier.weight(1f).imePadding())
        } else {
            PestanasHoja(listOf("Mapa", "Historias"), if (vm.enLista) 1 else 0, { vm.enLista = it == 1 })
            chips()
            if (vm.enLista) {
                if (relatos.isEmpty()) vacio(Modifier.fillMaxSize()) else ListaRelatos(diario, relatos, null, lista, ::abrir, Modifier.weight(1f))
            } else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val alto = maxHeight
                mapa(Modifier.fillMaxSize())
                val h = vm.hex
                if (h == null) {
                    LaunchedEffect(vm.mapa) { vm.camara.tapado = 0f }
                    BotonesMapa(vm, scope, anima, enEsteMapa.isNotEmpty(), Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp))
                    Column(
                        Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 16.dp, bottom = 16.dp, end = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (diario.vacio && !cargando && vm.colocando == null && vm.resaltado == null) Placa(Modifier, relleno = SolidColor(Marca.colores.vitela100)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Toca un hexágono para contar qué pasó allí, o trae las historias del diario de siempre.", style = Tipos.cuerpoSm, color = Marca.colores.tinta)
                                Boton("Importar copia", importar, variante = Variante.DORADO)
                            }
                        }
                        Selectores(vm, Modifier)
                    }
                } else {
                    var entero by remember { mutableStateOf(false) }
                    LaunchedEffect(h, vm.camara.tapado) { if (vm.camara.tapado > 0) vm.camara.destapar(scope, h, anima) }
                    PanelInferior(
                        Modifier.align(Alignment.BottomCenter).heightIn(max = if (entero) alto else alto * 0.6f)
                            .onSizeChanged { if (!entero) vm.camara.tapado = it.height.toFloat() }
                    ) {
                        CabeceraDetalle(diario.nombreDe(h), vm::cerrar, entero = entero, onEntero = { entero = !entero })
                        key(h, vm.abierto) {
                            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 16.dp).navigationBarsPadding()) { detalle() }
                        }
                    }
                }
            }
        }
    }

    editando?.let { r ->
        key(r.id) {
            EditarRelatoDialog(
                r, diario, vm::siguienteOrden, onGuardar = { editando = null; vm.guardar(it) },
                onNuevaCampana = { nuevaCampana = true }, onDismiss = { editando = null }
            )
        }
    }
    if (nuevaCampana) NuevaCampanaDialog(diario.campanas, vm::ponerCampana) { nuevaCampana = false }
    copia?.let { leida ->
        ConfirmarDialog("Importar copia", resumen(leida, diario), "Importar", destructivo = false, onDismiss = { copia = null }) {
            vm.importar(leida.diario)
            avisar("Copia importada")
        }
    }
}

private fun cuantas(n: Int, una: String, varias: String) = if (n == 1) "1 $una" else "$n $varias"

private fun resumen(leida: CopiaLeida, actual: Diario): String {
    val repetidas = leida.diario.relatos.count { actual.relato(it.id) != null }
    return buildString {
        append("Trae ${cuantas(leida.diario.relatos.size, "historia", "historias")} de ${cuantas(leida.diario.campanas.size, "campaña", "campañas")}.")
        if (repetidas > 0) append(" ${cuantas(repetidas, "ya está aquí y se sustituirá por la de la copia", "ya están aquí y se sustituirán por las de la copia")}.")
        if (leida.saltadas > 0) append(" Hay ${cuantas(leida.saltadas, "que no se entiende y se quedará fuera", "que no se entienden y se quedarán fuera")}.")
        if (!actual.vacio) append(" Lo demás que ya tienes se conserva.")
    }
}

// ── Piezas ──

@Composable
private fun PanelInferior(modifier: Modifier, contenido: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val c = Marca.colores
    Column(
        modifier.widthIn(max = 640.dp).fillMaxWidth()
            .background(c.vitela100)
            .drawBehind { drawRect(c.metalMedio, size = size.copy(height = 2.dp.toPx())) }
            // Lo que se toca en el panel no llega al mapa
            .clickable(remember { MutableInteractionSource() }, null) {},
        content = contenido
    )
}

@Composable
private fun CabeceraDetalle(titulo: String, onCerrar: () -> Unit, volver: Boolean = false, entero: Boolean = false, onEntero: (() -> Unit)? = null) {
    val c = Marca.colores
    Row(Modifier.fillMaxWidth().padding(start = if (volver) 4.dp else 20.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (volver) BotonIcono(onCerrar, "Volver") { Icon(Icons.AutoMirrored.Sharp.ArrowBack, null, Modifier.size(24.dp)) }
        Icon(Icons.Sharp.Place, null, Modifier.size(18.dp), tint = c.oro)
        Text(titulo, style = Tipos.ui, color = c.oro, modifier = Modifier.weight(1f).padding(start = 6.dp))
        if (onEntero != null) BotonIcono(onEntero, if (entero) "Encoger" else "Ver a toda la altura") {
            Icon(if (entero) Icons.Sharp.UnfoldLess else Icons.Sharp.UnfoldMore, null, Modifier.size(24.dp))
        }
        if (!volver) BotonIcono(onCerrar, "Cerrar") { Icon(Icons.Sharp.Close, null, Modifier.size(24.dp)) }
    }
}

@Composable
private fun CartelColocar(que: Colocando, destino: String?, onPoner: () -> Unit, onCancelar: () -> Unit, modifier: Modifier) {
    val c = Marca.colores
    Placa(modifier.padding(16.dp).widthIn(max = 520.dp), pintura = Pintura.Metal, relleno = SolidColor(c.vitela100)) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (destino == null) "Toca el hexágono en el que va «${que.nombre}»." else "«${que.nombre}» pasará a: $destino.",
                style = Tipos.ui, color = c.tinta
            )
            Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Boton("Cancelar", onCancelar, variante = Variante.DISCRETO)
                Boton("Mover", onPoner, variante = Variante.DORADO, activo = destino != null)
            }
        }
    }
}

@Composable
private fun BotonesMapa(vm: CronicaViewModel, scope: kotlinx.coroutines.CoroutineScope, anima: Boolean, hayHistorias: Boolean, modifier: Modifier) {
    val c = Marca.colores
    Column(modifier.clip(androidx.compose.foundation.shape.CutCornerShape(8.dp)).background(c.vitela100).padding(vertical = 2.dp)) {
        @Composable
        fun boton(icono: ImageVector, descripcion: String, f: () -> Unit) = BotonIcono(f, descripcion) { Icon(icono, null, Modifier.size(24.dp)) }
        boton(Icons.Sharp.Add, "Acercar") { vm.camara.ampliar(scope, 1.6f, anima) }
        boton(Icons.Sharp.Remove, "Alejar") { vm.camara.ampliar(scope, 1 / 1.6f, anima) }
        if (hayHistorias) boton(Icons.Sharp.CropFree, "Ver todas las historias", vm::encuadrar)
    }
}

/** Qué mapa se ve, y cómo: tal cual, o cada nación de un color. */
@Composable
private fun Selectores(vm: CronicaViewModel, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Un lugar no se muda a otro mapa
        if (vm.colocando !is Colocando.UnLugar) Selector(Mapa.entries.map { it.nombre to it }, vm.mapa, vm::verMapa)
        Selector(listOf("Mapa" to false, "Naciones" to true), vm.naciones) { vm.naciones = it }
    }
}

@Composable
private fun <T> Selector(opciones: List<Pair<String, T>>, elegido: T, onElegir: (T) -> Unit) {
    val c = Marca.colores
    Row(Modifier.clip(androidx.compose.foundation.shape.CutCornerShape(8.dp)).background(c.vitela100)) {
        for ((texto, valor) in opciones) {
            val elegida = valor == elegido
            Box(
                Modifier.heightIn(min = 48.dp).tocable { onElegir(valor) }.semantics { selected = elegida }
                    .drawBehind { if (elegida) drawRect(c.oro, topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - 3.dp.toPx()), size = size.copy(height = 3.dp.toPx())) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) { Text(texto, style = Tipos.ui, color = if (elegida) c.oro else c.tintaSuave) }
        }
    }
}

/** Qué campaña se ve: todas, o solo una. [enVarias]: en varias filas si hace falta, en vez de desplazarse. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipsCampanas(diario: Diario, elegida: String?, enVarias: Boolean, onElegir: (String?) -> Unit) {
    // Primero las que más tienen que contar: en un móvil no caben todas a la vez
    val campanas = remember(diario) { diario.campanas.toList().sortedByDescending { (nombre, _) -> diario.relatos.count { it.campana == nombre } } }
    val chips = @Composable {
        Chip("Todas", elegida == null) { onElegir(null) }
        campanas.forEach { (nombre, color) -> Chip(nombre, elegida == nombre, color) { onElegir(if (elegida == nombre) null else nombre) } }
    }
    if (enVarias) FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
    else Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
}

@Composable
private fun Chip(texto: String, elegido: Boolean, color: Int? = null, onClick: () -> Unit) {
    val c = Marca.colores
    Box(Modifier.heightIn(min = 48.dp).tocable(onClick).semantics { selected = elegido }, contentAlignment = Alignment.Center) {
        Row(
            Modifier.heightIn(min = 34.dp).drawBehind {
                interior(c, formaPlaca(0.7f), SolidColor(if (elegido) c.vitela200 else c.vitela300))
                marco(Orn.PLACA, (if (elegido) Pintura.Metal else Pintura.Hierro).brocha(c), 0.7f * density)
            }.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (color != null) PuntoCampana(color)
            Text(texto, style = Tipos.uiSm, color = if (elegido) c.oro else c.tintaSuave, modifier = Modifier.padding(vertical = 4.dp))
        }
    }
}

// ── Búsqueda ──

@Composable
private fun Resultados(consulta: String, mapa: Mapa, diario: Diario, onLugar: (Lugar) -> Unit, onRelato: (Relato) -> Unit, onConjunto: (Conjunto) -> Unit, modifier: Modifier) {
    val c = Marca.colores
    val q = paraBuscar(consulta.trim())
    // Primero lo que empieza por lo escrito, y lo de este mapa
    val lugares = remember(q, mapa) { LUGARES.filter { q in paraBuscar(it.nombre) }.sortedWith(compareBy({ !paraBuscar(it.nombre).startsWith(q) }, { it.mapa != mapa }, { it.nombre })) }
    val relatos = remember(q, diario) { if (q.isEmpty()) emptyList() else diario.de(null).filter { q in paraBuscar(it.titulo) || q in paraBuscar(it.texto) } }
    val conjuntos = remember(q, mapa) { buscarEnMapa(q, mapa) }
    fun con(detalle: String, m: Mapa) = listOfNotNull(detalle.ifEmpty { null }, m.nombre.takeIf { m != mapa }).joinToString(" · ")
    LazyColumn(modifier, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        if (q.isEmpty()) item { TiposDeSitio(mapa, onConjunto) }
        items(conjuntos, key = { "${it.mapa} ${it.clase} ${it.nombre}" }) { Resultado(iconoDe(it), it.nombre, con(detalleDe(it), it.mapa)) { onConjunto(it) } }
        items(relatos, key = { it.id }) { r -> Resultado(Icons.Sharp.AutoStories, r.titulo, "${r.campana}, sesión ${r.sesion}") { onRelato(r) } }
        items(lugares, key = { it.nombre }) { l -> Resultado(Icons.Sharp.Place, l.nombre, con(l.descripcion.ifEmpty { enMapa(l.hex)?.reino.orEmpty() }, l.mapa)) { onLugar(l) } }
        if (relatos.isEmpty() && lugares.isEmpty() && conjuntos.isEmpty()) item {
            Text("No hay nada en el mapa ni en las historias con «${consulta.trim()}».", style = Tipos.cuerpo, color = c.tintaSuave, modifier = Modifier.padding(vertical = 16.dp))
        }
        item { Box(Modifier.navigationBarsPadding()) }
    }
}

/** Los tipos de sitio que más hay, para descubrir que se pueden buscar. */
@Composable
private fun TiposDeSitio(mapa: Mapa, onElegir: (Conjunto) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        conjuntos(mapa).filter { it.clase == Clase.SITIO }.take(12).forEach { Chip(it.nombre, false) { onElegir(it) } }
    }
}

private fun iconoDe(c: Conjunto) = when (c.clase) {
    Clase.SITIO -> Icons.Sharp.Castle
    Clase.REINO -> Icons.Sharp.Shield
    Clase.TERRENO -> Icons.Sharp.Terrain
    Clase.VIA -> Icons.Sharp.Explore
}

private fun detalleDe(c: Conjunto): String = when (c.clase) {
    Clase.SITIO -> "${c.hexes.size} en el mapa"
    Clase.REINO -> "Reino o región"
    Clase.TERRENO -> "Terreno"
    Clase.VIA -> "Caminos y ríos"
}

/** Lo que se está resaltando. Los sitios se recorren uno a uno, empezando por el más cercano. */
@Composable
private fun CartelResaltado(que: Conjunto, elegido: Hex?, onIr: (Hex) -> Unit, onCerrar: () -> Unit, modifier: Modifier) {
    val c = Marca.colores
    var actual by remember(que) { mutableStateOf(-1) }
    fun ir(i: Int) {
        actual = (i + que.hexes.size) % que.hexes.size
        onIr(que.hexes[actual])
    }
    // Si se toca otro en el mapa, se sigue desde él
    LaunchedEffect(elegido) { que.hexes.indexOf(elegido).let { if (it >= 0) actual = it } }
    Placa(modifier.padding(12.dp).widthIn(max = 520.dp), pintura = Pintura.Metal, relleno = SolidColor(c.vitela100)) {
        Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f, fill = false).padding(end = 8.dp)) {
                Text(que.nombre, style = Tipos.ui, color = c.tinta)
                Text(if (que.clase == Clase.SITIO && actual >= 0) "${actual + 1} de ${que.hexes.size}" else detalleDe(que), style = Tipos.uiSm, color = c.tintaSuave)
            }
            if (que.clase == Clase.SITIO) {
                BotonIcono({ ir(if (actual < 0) -1 else actual - 1) }, "Anterior") { Icon(Icons.Sharp.ChevronLeft, null, Modifier.size(24.dp)) }
                BotonIcono({ ir(actual + 1) }, "Siguiente") { Icon(Icons.Sharp.ChevronRight, null, Modifier.size(24.dp)) }
            }
            BotonIcono(onCerrar, "Dejar de resaltar") { Icon(Icons.Sharp.Close, null, Modifier.size(24.dp)) }
        }
    }
}

@Composable
private fun Resultado(icono: ImageVector, titulo: String, detalle: String, onClick: () -> Unit) {
    val c = Marca.colores
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).tocable(onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icono, null, Modifier.size(20.dp), tint = c.oro)
        Column {
            Text(titulo, style = Tipos.ui, color = c.tinta)
            if (detalle.isNotEmpty()) Text(detalle, style = Tipos.uiSm, color = c.tintaSuave)
        }
    }
}
