package io.github.pauverblom.cronicas.ui.campana

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.sharp.CheckCircle
import androidx.compose.material.icons.sharp.Close
import androidx.compose.material.icons.sharp.Image
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import coil3.compose.AsyncImage
import io.github.pauverblom.cronicas.data.Objeto
import io.github.pauverblom.cronicas.data.campana.Susurro
import io.github.pauverblom.cronicas.data.campana.sinLeerDelJugador
import io.github.pauverblom.cronicas.data.objetoDeCatalogo
import io.github.pauverblom.cronicas.ui.common.llamaDe
import io.github.pauverblom.cronicas.ui.hoja.CatalogoSheet
import io.github.pauverblom.cronicas.ui.hoja.ObjetoDialog
import io.github.pauverblom.cronicas.ui.hoja.bordeHoja
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Campo
import io.github.pauverblom.cronicas.ui.hud.FormaVentana
import io.github.pauverblom.cronicas.ui.hud.Orn
import io.github.pauverblom.cronicas.ui.hud.Pintura
import io.github.pauverblom.cronicas.ui.hud.Retrato
import io.github.pauverblom.cronicas.ui.hud.TipoTextura
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.hud.brocha
import io.github.pauverblom.cronicas.ui.hud.cristal
import io.github.pauverblom.cronicas.ui.hud.encogido
import io.github.pauverblom.cronicas.ui.hud.fondoNoche
import io.github.pauverblom.cronicas.ui.hud.interior
import io.github.pauverblom.cronicas.ui.hud.marco
import io.github.pauverblom.cronicas.ui.plataforma.ManejarAtras
import io.github.pauverblom.cronicas.ui.plataforma.modeloRetrato
import io.github.pauverblom.cronicas.ui.plataforma.rememberAbrirArchivo
import io.github.pauverblom.cronicas.ui.plataforma.rememberAviso
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

/** La conversación secreta con [f], colgada de su ficha de la cabecera ([ancla], en píxeles): lo demás se sigue pudiendo usar. */
@Composable
internal fun SusurroAnclado(f: FichaMesa, m: MesaAbierta, lista: List<Susurro>, ancla: Rect, onVerTodos: () -> Unit, onCerrar: () -> Unit) {
    val c = Marca.colores
    ManejarAtras(onAtras = onCerrar)
    BoxWithConstraints(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        val densidad = LocalDensity.current
        val centro = with(densidad) { ancla.center.x.toDp() }
        val arriba = with(densidad) { ancla.bottom.toDp() } + 9.dp
        val ancho = min(400.dp, maxWidth - 16.dp)
        val x = (centro - ancho / 2).coerceIn(8.dp, (maxWidth - ancho - 8.dp).coerceAtLeast(8.dp))
        Column(
            Modifier.offset(x, arriba).width(ancho).heightIn(max = min(maxHeight - arriba - 8.dp, 640.dp).coerceAtLeast(200.dp))
                // Lo que se toca aquí no llega al PDF que hay debajo
                .pointerInput(Unit) { detectTapGestures { } }
                .onPreviewKeyEvent { e -> (e.key == Key.Escape && e.type == KeyEventType.KeyDown).also { if (it) onCerrar() } }
                .drawBehind {
                    interior(c, FormaVentana, cristal(c), TipoTextura.VENTANA, sombra = true)
                    marco(Orn.PANEL, Pintura.Metal.brocha(c), density)
                }.padding(horizontal = 22.dp).padding(top = 12.dp, bottom = 20.dp)
        ) { Conversacion(f, m, lista, bajo = false, onVerTodos, onCerrar) }
        // El pico, que dice de quién es
        Canvas(Modifier.offset((centro - 9.dp).coerceIn(x + 20.dp, x + ancho - 38.dp), arriba - 7.dp).size(18.dp, 9.dp)) {
            drawPath(Path().apply { moveTo(0f, size.height); lineTo(size.width / 2, 0f); lineTo(size.width, size.height); close() }, Pintura.Metal.brocha(c))
        }
    }
}

/** Lo mismo en el móvil, que sale por debajo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SusurroSheet(f: FichaMesa, m: MesaAbierta, lista: List<Susurro>, bajo: Boolean, onVerTodos: () -> Unit, onCerrar: () -> Unit) {
    val c = Marca.colores
    ModalBottomSheet(
        onDismissRequest = onCerrar,
        modifier = Modifier.statusBarsPadding(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.noche,
        shape = CutCornerShape(topStart = 18.dp, topEnd = 18.dp),
        dragHandle = null
    ) {
        Column(Modifier.fondoNoche(c).bordeHoja().navigationBarsPadding().imePadding().padding(horizontal = 18.dp).padding(top = 14.dp, bottom = 12.dp)) {
            Conversacion(f, m, lista, bajo, onVerTodos, onCerrar)
        }
    }
}

/** [bajo]: con tan poco alto, lo de escribir se desplaza con los mensajes en vez de quedarse fijo debajo. */
@Composable
private fun ColumnScope.Conversacion(f: FichaMesa, m: MesaAbierta, lista: List<Susurro>, bajo: Boolean, onVerTodos: () -> Unit, onCerrar: () -> Unit) {
    val c = Marca.colores
    val pid = f.personaje.id
    val nombre = f.personaje.nombre
    // Lo que contesta se da por leído al verlo aquí
    val nuevos = lista.sinLeerDelJugador
    LaunchedEffect(nuevos.map { it.id }) { if (nuevos.isNotEmpty()) m.vm.leerSusurros(pid, nuevos) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Susurrar a $nombre", Modifier.weight(1f).semantics { heading() }.encogido(0.7f), style = Tipos.encabezado, color = c.oro)
        BotonIcono(onCerrar, "Cerrar los susurros", Modifier.size(40.dp)) { Icon(Icons.Sharp.Close, null, Modifier.size(22.dp), tint = c.tintaSuave) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Enlace("Ver ficha", "Ver la ficha de $nombre") { m.onVerFicha(f) }
        Enlace("Todos los personajes", null, onVerTodos)
    }
    val estado = rememberLazyListState()
    // Al enviar o recibir, lo último a la vista
    LaunchedEffect(lista.lastOrNull()?.id) { estado.animateScrollToItem(0) }
    val redactar = @Composable { Redactar(f, m) }
    LazyColumn(
        Modifier.weight(1f, fill = false).fillMaxWidth(), estado, reverseLayout = true,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (bajo) item("redactar") { redactar() }
        items(lista.asReversed(), key = { it.id }) { s ->
            val pie = if (!s.deDm) horaSusurro(s.creado) else listOfNotNull(
                estadoSusurro(s), if (s.objeto == null) null else if (s.cogido != null) "Cogido ${horaSusurro(s.cogido)}" else "Sin coger"
            ).joinToString(" · ")
            Burbuja(propia = s.deDm, pie) { ContenidoSusurro(s) }
        }
        if (lista.isEmpty()) item("vacio") { Text("Solo lo verá quien lleva a $nombre. A los demás no les sale nada.", style = Tipos.uiSm, color = c.tintaSuave) }
    }
    if (!bajo) redactar()
}

@Composable
private fun Enlace(texto: String, descripcion: String?, onClick: () -> Unit) = Box(
    Modifier.clickable(role = Role.Button, onClick = onClick).then(if (descripcion != null) Modifier.semantics { contentDescription = descripcion } else Modifier).heightIn(min = 40.dp),
    contentAlignment = Alignment.CenterStart
) { Text(texto, style = Tipos.uiSm, color = Marca.colores.oro) }

/** El campo, lo que va con él y a quién más se le manda. */
@Composable
private fun Redactar(f: FichaMesa, m: MesaAbierta) {
    val c = Marca.colores
    val aviso = rememberAviso()
    val pid = f.personaje.id
    val b = m.vm.borrador(pid)
    val otros = m.fichas.orEmpty().filter { it.personaje.id != pid }
    var catalogo by remember { mutableStateOf(false) }
    var editando by remember { mutableStateOf<Objeto?>(null) }
    var leyendo by remember { mutableStateOf(false) }
    val elegirImagen = rememberAbrirArchivo(arrayOf("image/*")) { archivo ->
        leyendo = true
        m.vm.preparar(archivo) { imagen ->
            leyendo = false
            if (imagen != null) b.imagen = imagen else aviso("No se pudo leer esa imagen")
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        b.objeto?.let { o -> Adjunto("Quitar el objeto", { b.objeto = null }) { TarjetaObjeto(o, Modifier.weight(1f).clickable(onClickLabel = "Cambiar el objeto", role = Role.Button) { editando = o }) } }
        b.imagen?.let { i ->
            Adjunto("Quitar la imagen", { b.imagen = null }) {
                AsyncImage(i.bytes, "La imagen que se va a enviar", Modifier.size(56.dp))
                Text("Imagen", Modifier.weight(1f), style = Tipos.uiSm, color = c.tintaSuave)
            }
        }
        Campo(
            b.texto, { b.texto = it.take(Susurro.TEXTO_MAXIMO) }, null, Modifier.heightIn(max = 168.dp), unaLinea = false, marcador = "Escribe un susurro", altoMinimo = 56.dp
        )
        if (otros.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("También a", style = Tipos.uiSm, color = c.tintaSuave)
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                for (o in otros) Tambien(o, o.personaje.id in b.tambien) { id -> b.tambien = if (id in b.tambien) b.tambien - id else b.tambien + id }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BotonIcono({ if (b.objeto == null) catalogo = true else editando = b.objeto }, "Dar un objeto") { Icon(IconoObjeto, null, Modifier.size(24.dp)) }
            BotonIcono(elegirImagen, "Poner una imagen", activo = !leyendo) { Icon(Icons.Sharp.Image, null, Modifier.size(24.dp)) }
            Spacer(Modifier.weight(1f))
            val cuantos = 1 + b.tambien.count { id -> otros.any { it.personaje.id == id } }
            Boton(if (cuantos == 1) "Enviar" else "Enviar a $cuantos", {
                m.vm.susurrar(m.codigo, pid) { fallidos ->
                    val a = m.fichas.orEmpty().filter { it.personaje.id in fallidos }.joinToString(", ") { it.personaje.nombre }
                    aviso("No se ha podido susurrar a $a. Lo que has escrito sigue en su ficha.", largo = true)
                }
            }, variante = Variante.DORADO, activo = !b.vacio && !leyendo, margen = 24.dp)
        }
    }
    if (catalogo) CatalogoSheet(
        tesoro = null, titulo = "Dar un objeto",
        onDismiss = { catalogo = false },
        onAnadir = { art, lotes, _, fin -> b.objeto = objetoDeCatalogo(0, art, lotes); catalogo = false; fin(true) },
        onPersonalizado = { catalogo = false; editando = Objeto(personajeId = 0, nombre = "") }
    )
    editando?.let { o ->
        ObjetoDialog(
            o, null, emptyList(), onDismiss = { editando = null }, onGuardar = { b.objeto = it; editando = null },
            onEliminar = {}, onGastar = {}, onCrearConjuro = { _, _ -> }
        )
    }
}

/** Lo que va con el mensaje, con su equis. */
@Composable
private fun Adjunto(quitar: String, onQuitar: () -> Unit, contenido: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
) {
    contenido()
    BotonIcono(onQuitar, quitar, Modifier.size(40.dp)) { Icon(Icons.Sharp.Close, null, Modifier.size(20.dp), tint = Marca.colores.tintaSuave) }
}

/** El retrato de otro del grupo: apagado, o con su marca si también lo recibe. */
@Composable
private fun Tambien(f: FichaMesa, elegido: Boolean, onTocar: (Long) -> Unit) {
    val c = Marca.colores
    Box(
        Modifier.size(48.dp).clickable(role = Role.Checkbox) { onTocar(f.personaje.id) }
            .semantics(mergeDescendants = true) { toggleableState = ToggleableState(elegido); contentDescription = f.personaje.nombre },
        contentAlignment = Alignment.Center
    ) {
        Retrato(
            remember(f.personaje.fotoPath) { modeloRetrato(f.personaje.fotoPath) }, f.personaje.nombre, llamaDe(f.personaje.claseId), 36.dp,
            Modifier.alpha(if (elegido) 1f else 0.5f)
        )
        if (elegido) Icon(Icons.Sharp.CheckCircle, null, Modifier.align(Alignment.BottomEnd).size(20.dp).drawBehind { drawCircle(c.noche) }, tint = c.violetaArcano)
    }
}
