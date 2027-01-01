package io.github.pauverblom.cronicas.ui.tinta

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.sharp.ArrowBack
import androidx.compose.material.icons.automirrored.sharp.Redo
import androidx.compose.material.icons.automirrored.sharp.StickyNote2
import androidx.compose.material.icons.automirrored.sharp.Undo
import androidx.compose.material.icons.sharp.AutoFixNormal
import androidx.compose.material.icons.sharp.BorderColor
import androidx.compose.material.icons.sharp.Check
import androidx.compose.material.icons.sharp.Create
import androidx.compose.material.icons.sharp.Delete
import androidx.compose.material.icons.sharp.FlipToBack
import androidx.compose.material.icons.sharp.FlipToFront
import androidx.compose.material.icons.sharp.GridView
import androidx.compose.material.icons.sharp.HistoryEdu
import androidx.compose.material.icons.sharp.MoreVert
import androidx.compose.material.icons.sharp.PanTool
import androidx.compose.material.icons.sharp.Photo
import androidx.compose.material.icons.sharp.Rotate90DegreesCw
import androidx.compose.material.icons.sharp.Save
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.pauverblom.cronicas.data.ANCHO_PAGINA
import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.Papel
import io.github.pauverblom.cronicas.data.Trazo
import io.github.pauverblom.cronicas.data.Util
import io.github.pauverblom.cronicas.data.documento.AlmacenDocumentos
import io.github.pauverblom.cronicas.ui.common.FormularioDialog
import io.github.pauverblom.cronicas.ui.common.animacionesActivas
import io.github.pauverblom.cronicas.ui.hud.Aviso
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Campo
import io.github.pauverblom.cronicas.ui.hud.Glifo
import io.github.pauverblom.cronicas.ui.hud.MenuHud
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.plataforma.Archivo
import io.github.pauverblom.cronicas.ui.plataforma.PUNTOS_POR_RUEDA
import io.github.pauverblom.cronicas.ui.plataforma.VentanaCompleta
import io.github.pauverblom.cronicas.ui.plataforma.anchoVentanaDp
import io.github.pauverblom.cronicas.ui.plataforma.leerPuntero
import io.github.pauverblom.cronicas.ui.plataforma.propiedadesDialogo
import io.github.pauverblom.cronicas.ui.plataforma.rememberAbrirFoto
import io.github.pauverblom.cronicas.ui.plataforma.rememberAviso
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos
import kotlin.math.abs
import kotlin.math.exp
import kotlinx.coroutines.delay

internal val IconoDeshacer get() = Icons.AutoMirrored.Sharp.Undo
internal val IconoRehacer get() = Icons.AutoMirrored.Sharp.Redo

/** Lo que tiene de más el lienzo cuando lo abierto es un documento de una campaña. */
class ExtrasDocumento(
    val pdfs: AlmacenDocumentos,
    /** Cómo va el PDF, si hay algo que decir. */
    val aviso: String?,
    /** Cambia cuando llega un PDF que faltaba. */
    val cambios: Any?
)

/**
 * Una nota a pantalla completa para escribir a mano. Se guarda sola: poco después de cada cambio, al dejar la app y al
 * cerrar. [onGuardar] solo se llama si hay algo nuevo.
 */
@Composable
fun LienzoDialog(
    editor: EditorTinta, almacen: AlmacenImagenes, onFoto: (Archivo, alTerminar: (Boolean) -> Unit) -> Unit, onGuardar: () -> Unit, onCerrar: () -> Unit
) {
    GuardarSolo(editor, onGuardar)
    val c = Marca.colores
    var texto by remember { mutableStateOf(false) }
    var paginas by remember { mutableStateOf(false) }
    val foto = rememberFotoLienzo(onFoto)
    Dialog(onDismissRequest = onCerrar, properties = propiedadesDialogo()) {
        VentanaCompleta()
        Column(Modifier.fillMaxSize().background(c.noche)) {
            BarraArriba(editor, onGuardar, onCerrar, onTexto = { texto = true })
            Box(Modifier.weight(1f).fillMaxWidth()) {
                PaginaConNotitas(editor, almacen, null)
                AvisoLienzo(editor, null)
                if (!editor.ilegible) Contador(editor, Modifier.align(Alignment.BottomEnd).padding(12.dp)) { paginas = true }
            }
            if (!editor.ilegible) BarraAbajo(editor, foto)
        }
    }
    if (paginas) PaginasDialog(editor, almacen, null) { paginas = false }
    if (texto) {
        var titulo by remember { mutableStateOf(editor.nota.titulo) }
        var contenido by remember { mutableStateOf(editor.nota.contenido) }
        FormularioDialog("Título y texto", onDismiss = { texto = false }, onGuardar = { editor.ponerTexto(titulo, contenido); texto = false }) {
            Campo(titulo, { titulo = it }, "Título")
            Campo(contenido, { contenido = it }, "Contenido", unaLinea = false, minLineas = 5)
        }
    }
}

/** Guarda poco después de cada cambio, y al dejar la app. */
@Composable
internal fun GuardarSolo(editor: EditorTinta, onGuardar: () -> Unit) {
    LaunchedEffect(editor, editor.revision) {
        if (editor.sucio) {
            delay(2_000)
            onGuardar()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (editor.sucio) onGuardar() }
}

/** Elegir una foto para la página. */
internal class FotoLienzo(val cargando: Boolean, val elegir: () -> Unit)

@Composable
internal fun rememberFotoLienzo(onFoto: (Archivo, alTerminar: (Boolean) -> Unit) -> Unit): FotoLienzo {
    val aviso = rememberAviso()
    var cargando by remember { mutableStateOf(false) }
    val elegir = rememberAbrirFoto { archivo ->
        cargando = true
        onFoto(archivo) { bien ->
            cargando = false
            if (!bien) aviso("No se pudo leer esa imagen", largo = true)
        }
    }
    return FotoLienzo(cargando, elegir)
}

/** Las páginas, y lo que se abre al tocar una notita o al poner otra. */
@Composable
internal fun PaginaConNotitas(editor: EditorTinta, almacen: AlmacenImagenes, documento: ExtrasDocumento?, anchoDoble: Dp = Dp.Infinity) {
    var notita by remember(editor) { mutableStateOf<EditorTinta.SitioNotita?>(null) }
    var nueva by remember(editor) { mutableStateOf<Pair<Int, Offset>?>(null) }
    Pagina(editor, almacen, documento, { notita = it }, { nueva = it }, anchoDoble)
    notita?.let { n ->
        NotitaDialog(editor.textoNotita(n), nueva = false, onDismiss = { notita = null }) { editor.cambiarNotita(n, it); notita = null }
    }
    nueva?.let { (hoja, donde) -> NotitaDialog("", nueva = true, onDismiss = { nueva = null }) { editor.ponerNotita(hoja, donde, it); nueva = null } }
}

@Composable
internal fun AvisoLienzo(editor: EditorTinta, otro: String?) {
    val aviso = when {
        editor.ilegible -> "Esta nota se escribió con una versión más nueva de la app. Actualízala para verla y editarla."
        editor.lleno && editor.esDocumento -> "No cabe más escritura a mano en esta página. Borra algo o añade otra para seguir."
        editor.lleno -> "No cabe más escritura a mano en este personaje. Borra algo aquí o en otra nota para seguir."
        else -> otro
    }
    if (aviso != null) Aviso(aviso, Modifier.padding(16.dp))
}

/** En qué página se está; al tocarlo se ven todas. */
@Composable
private fun Contador(editor: EditorTinta, modifier: Modifier, onClick: () -> Unit) {
    val c = Marca.colores
    Row(
        modifier.clip(CircleShape).background(c.vitela100.copy(alpha = 0.94f)).border(1.dp, c.dorado, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "Página ${editor.actual + 1} de ${editor.hojas.size}. Ver todas" }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Sharp.GridView, null, Modifier.size(20.dp), tint = c.oro)
        Text("${editor.actual + 1} / ${editor.hojas.size}", style = Tipos.ui, color = c.tinta)
    }
}

@Composable
private fun NotitaDialog(texto: String, nueva: Boolean, onDismiss: () -> Unit, onGuardar: (String) -> Unit) {
    var valor by remember { mutableStateOf(texto) }
    FormularioDialog(
        "Notita", onDismiss = onDismiss, onGuardar = { onGuardar(valor) }, ancho = 560.dp, guardarActivo = !nueva || valor.isNotBlank(),
        extraBoton = if (nueva) null else ({ Boton("Quitar", { onGuardar("") }, variante = Variante.DISCRETO) })
    ) { Campo(valor, { valor = it }, "Texto", unaLinea = false, minLineas = 6) }
}

@Composable
private fun BarraArriba(editor: EditorTinta, onGuardar: () -> Unit, onCerrar: () -> Unit, onTexto: () -> Unit) {
    val c = Marca.colores
    var menu by remember { mutableStateOf(false) }
    val guardado = editor.guardado
    val estrecha = anchoVentanaDp() < 600
    Row(Modifier.fillMaxWidth().background(c.vitela100).statusBarsPadding().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        BotonIcono(onCerrar, "Guardar y volver a las notas") { Icon(Icons.AutoMirrored.Sharp.ArrowBack, null, Modifier.size(24.dp)) }
        Column(
            Modifier.weight(1f).clickable(onClickLabel = "Cambiar título y texto", role = Role.Button, onClick = onTexto).padding(8.dp)
        ) {
            Text(
                editor.nota.titulo.ifBlank { "Sin título" }, style = Tipos.encabezado,
                color = if (editor.nota.titulo.isBlank()) c.tintaSuave else c.oro, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            // En el móvil no cabe el botón con su texto: el estado va aquí, y el botón es solo el icono
            if (estrecha && !editor.ilegible) Text(
                guardado.etiqueta, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Tipos.caption,
                color = if (guardado == Guardado.FALLO) c.sangre else c.tintaSuave
            )
            if (editor.nota.contenido.isNotBlank()) {
                Text(editor.nota.contenido, style = Tipos.caption, color = c.tintaSuave, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        // Se guarda solo, pero así se ve que lo escrito ya está a salvo, y se puede guardar sin esperar
        if (!editor.ilegible) {
            val activo = (guardado == Guardado.FALTA && editor.porGuardar) || guardado == Guardado.FALLO
            if (estrecha) BotonIcono(onGuardar, "Guardar", activo = activo) {
                Icon(if (guardado == Guardado.HECHO) Icons.Sharp.Check else Icons.Sharp.Save, null, Modifier.size(24.dp))
            } else Boton(
                if (guardado == Guardado.FALTA) "Guardar" else guardado.etiqueta, onGuardar,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, variante = Variante.DISCRETO,
                icono = if (guardado == Guardado.HECHO) Glifo.VISTO else if (guardado == Guardado.FALLO) Glifo.AVISO else null, activo = activo
            )
        }
        BotonIcono({ editor.deshacer() }, "Deshacer", activo = editor.puedeDeshacer) { Icon(Icons.AutoMirrored.Sharp.Undo, null, Modifier.size(24.dp)) }
        BotonIcono({ editor.rehacer() }, "Rehacer", activo = editor.puedeRehacer) { Icon(Icons.AutoMirrored.Sharp.Redo, null, Modifier.size(24.dp)) }
        Box {
            BotonIcono({ menu = true }, "Papel y opciones") { Icon(Icons.Sharp.MoreVert, null, Modifier.size(24.dp)) }
            MenuHud(expanded = menu, onDismissRequest = { menu = false }) {
                @Composable
                fun opcion(t: String, elegida: Boolean = false, color: Color = c.tinta, alTocar: () -> Unit) = DropdownMenuItem(
                    text = { Text(t, style = Tipos.ui, color = if (elegida) c.oro else color) },
                    onClick = { menu = false; alTocar() },
                    modifier = Modifier.semantics { selected = elegida }
                )
                Papel.entries.forEach { p -> opcion("Papel: ${p.etiqueta.lowercase()}", elegida = p == editor.papel) { editor.ponerPapel(p) } }
                opcion(if (Estuche.dedoDibuja) "Dibujar solo con el lápiz" else "Dibujar también con el dedo") { Estuche.dedoDibuja = !Estuche.dedoDibuja }
                opcion("Título y texto…", alTocar = onTexto)
                opcion("Borrar lo escrito en esta página", color = c.sangre) { editor.vaciar() }
            }
        }
    }
}

internal fun icono(h: Herramienta): ImageVector = when (h) {
    Herramienta.MANO -> Icons.Sharp.PanTool
    Herramienta.PLUMA -> Icons.Sharp.HistoryEdu
    Herramienta.LAPIZ -> Icons.Sharp.Create
    Herramienta.SUBRAYADOR -> Icons.Sharp.BorderColor
    Herramienta.GOMA -> Icons.Sharp.AutoFixNormal
    Herramienta.FOTO -> Icons.Sharp.Photo
    Herramienta.NOTITA -> Icons.AutoMirrored.Sharp.StickyNote2
}

/** Herramientas y, encima, los colores y grosores de la elegida. */
@Composable
private fun BarraAbajo(editor: EditorTinta, foto: FotoLienzo) {
    val c = Marca.colores
    val h = Estuche.herramienta
    Column(Modifier.fillMaxWidth().background(c.vitela100).navigationBarsPadding().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)), horizontalAlignment = Alignment.CenterHorizontally) {
        OpcionesHerramienta(editor, h, foto)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (x in Herramienta.entries) {
                BotonHerramienta(x, editor, foto)
            }
        }
    }
}

@Composable
internal fun BotonHerramienta(x: Herramienta, editor: EditorTinta, foto: FotoLienzo, modifier: Modifier = Modifier, alElegir: () -> Unit = {}) {
    val c = Marca.colores
    val elegida = x == Estuche.herramienta
    BotonIcono(
        {
            Estuche.elegir(x)
            alElegir()
            // Sin ninguna foto, lo único que se puede hacer es añadir la primera
            if (x == Herramienta.FOTO && editor.imagenes.isEmpty() && !foto.cargando) foto.elegir()
        }, x.etiqueta,
        modifier.semantics { selected = elegida }.then(if (elegida) Modifier.background(c.vitela300, CircleShape).border(1.5.dp, c.oro, CircleShape) else Modifier)
    ) { Icon(icono(x), null, Modifier.size(24.dp), tint = if (elegida) c.oro else c.tintaSuave) }
}

/** Lo que se puede cambiar de la herramienta elegida. */
@Composable
internal fun OpcionesHerramienta(editor: EditorTinta, h: Herramienta, foto: FotoLienzo) {
    val c = Marca.colores
    if (h == Herramienta.FOTO) OpcionesFoto(editor, foto.cargando, foto.elegir)
    else if (h == Herramienta.NOTITA) Text(
        "Toca la página para poner una notita. Se abre al tocarla, con cualquier herramienta.",
        style = Tipos.caption, color = c.tintaSuave, textAlign = TextAlign.Center, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)
    )
    else if (h != Herramienta.MANO) OpcionesTrazo(h)
}

/** Añadir una foto y lo que se puede hacer con la elegida; moverla, girarla y ampliarla se hace sobre la página. */
@Composable
private fun OpcionesFoto(editor: EditorTinta, cargando: Boolean, onFoto: () -> Unit) {
    val c = Marca.colores
    if (editor.elegida == null) Text(
        if (editor.imagenes.isEmpty()) "Añade una foto para colocarla en la página." else "Toca una foto para moverla, girarla o cambiar su tamaño.",
        style = Tipos.caption, color = c.tintaSuave, textAlign = TextAlign.Center, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)
    )
    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Boton(if (cargando) "Añadiendo…" else "Añadir foto", onFoto, Modifier.weight(1f, fill = false), variante = Variante.DISCRETO, activo = !cargando)
        if (editor.elegida != null) {
            BotonIcono({ editor.girarFoto() }, "Girar la foto un cuarto de vuelta") { Icon(Icons.Sharp.Rotate90DegreesCw, null, Modifier.size(24.dp)) }
            if (editor.imagenes.size > 1) {
                BotonIcono({ editor.ordenarFoto(true) }, "Poner la foto delante de las demás") { Icon(Icons.Sharp.FlipToFront, null, Modifier.size(24.dp)) }
                BotonIcono({ editor.ordenarFoto(false) }, "Poner la foto detrás de las demás") { Icon(Icons.Sharp.FlipToBack, null, Modifier.size(24.dp)) }
            }
            BotonIcono({ editor.quitarFoto() }, "Quitar la foto de la nota") { Icon(Icons.Sharp.Delete, null, Modifier.size(24.dp), tint = c.sangre) }
        }
    }
}

// ── La página ──

@Composable
internal fun Pagina(
    editor: EditorTinta, almacen: AlmacenImagenes, documento: ExtrasDocumento?, onNotita: (EditorTinta.SitioNotita) -> Unit, onNueva: (Pair<Int, Offset>) -> Unit,
    /** Desde qué ancho se ven las páginas de dos en dos. */
    anchoDoble: Dp = Dp.Infinity
) {
    // Solo las fotos de las páginas cercanas: una nota puede tener muchas
    val cerca by remember(editor) { derivedStateOf {
        editor.aLaVista.let { (it.first - 1).coerceAtLeast(0)..(it.last + 1).coerceAtMost(editor.hojas.lastIndex) }
    } }
    val imagenes = cerca.flatMap { editor.hojas.getOrNull(it)?.imagenes.orEmpty() }
    val pintores = rememberPintores(imagenes, almacen, if (imagenes.size > 3) 1200 else 2048)
    val pdfs = rememberPaginasPdf(editor, documento?.pdfs, documento?.cambios)
    val tiron = with(LocalDensity.current) { 110.dp.toPx() }
    val dobleDesde = with(LocalDensity.current) { if (anchoDoble == Dp.Infinity) Float.MAX_VALUE else anchoDoble.toPx() }
    LaunchedEffect(tiron) { editor.tiron = tiron }
    var giros by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val densidad = LocalDensity.current.density
    val movimiento = remember(editor, scope, densidad) { Movimiento(editor, scope, densidad) }
    movimiento.anima = animacionesActivas()
    // Al quitar el lienzo de la pantalla, que no se quede a medio camino
    DisposableEffect(movimiento) { onDispose { movimiento.acabar() } }
    val alTocarNotita by rememberUpdatedState(onNotita)
    val alPonerNotita by rememberUpdatedState(onNueva)
    // Con la rueda no se suelta nada: el gesto acaba cuando deja de girar
    LaunchedEffect(giros) { if (giros > 0) { delay(400); giros = 0; editor.soltar(); movimiento.asentar() } }
    fun DrawScope.enPagina(pintar: DrawScope.() -> Unit) {
        if (editor.escala == 0f) return
        withTransform({
            translate(editor.desplazamiento.x, editor.desplazamiento.y)
            scale(editor.escala, editor.escala, Offset.Zero)
        }) { pintar() }
    }
    fun DrawScope.enHoja(i: Int, pintar: DrawScope.() -> Unit) = withTransform({
        translate(editor.izquierda(i), editor.arriba(i))
        clipRect(0f, 0f, ANCHO_PAGINA, editor.hojas[i].alto)
    }) { pintar() }
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { editor.medir(it.toSize(), it.width >= dobleDesde && it.width > it.height && editor.hojas.size > 1) }
            .semantics { contentDescription = "Página para escribir a mano" }
            .pointerInput(editor, movimiento) { val toques = Toques(); awaitPointerEventScope { while (true) atender(editor, movimiento, toques, alRodar = { if (giros++ == 0) editor.empezarRueda() }, { alTocarNotita(it) }, { alPonerNotita(it) }) } }
    ) {
        // Lo ya escrito, en su propia capa: mientras se escribe solo se vuelve a pintar el trazo en curso, que va en otra
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; translationY = -editor.estirado * 0.5f }) {
            enPagina {
                val v = editor.visible
                for (i in editor.aLaVista) {
                    val h = editor.hojas[i]
                    val visible = v.translate(-editor.izquierda(i), -editor.arriba(i))
                    enHoja(i) {
                        pintarFondo(editor.papel, h.imagenes, pintores, h.alto, visible, h.pdf != null, h.pdf?.let { pdfs[it] })
                        pintarTrazos(h.trazos, visible, editor.escala)
                    }
                }
            }
            // Del mismo tamaño por mucho que se amplíe la página
            for (p in editor.marcasNotitas()) pintarNotita(p, LADO_NOTITA.toPx())
        }
        if (editor.estirado > 8f) Text(
            if (editor.anadira) "Suelta para añadir una página" else "Sigue tirando para añadir una página",
            Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp).clip(CircleShape).background(Marca.colores.vitela100).padding(horizontal = 16.dp, vertical = 8.dp),
            style = Tipos.ui, color = if (editor.anadira) Marca.colores.oro else Marca.colores.tintaSuave
        )
        if (Estuche.herramienta == Herramienta.FOTO && editor.elegida != null) Canvas(Modifier.fillMaxSize()) { pintarTiradores(editor) }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            editor.pulsoVivo
            val h = editor.enCurso ?: return@Canvas
            enPagina { if (h == Herramienta.GOMA) pintarVivo(h, editor) else enHoja(editor.hojaViva) { pintarVivo(h, editor) } }
        }
        if (Estuche.ajustando) Canvas(Modifier.fillMaxSize()) { pintarMuestra(Estuche.herramienta, editor.escala) }
    }
}

/** A qué distancia de la foto está el tirador de girar, y cuánto se puede fallar al tocar uno. */
private val DISTANCIA_GIRO = 36.dp
private val RADIO_TOQUE = 24.dp
private val LADO_NOTITA = 28.dp

private fun DrawScope.pintarTiradores(editor: EditorTinta) {
    val l = editor.tiradores(DISTANCIA_GIRO.toPx())
    if (l.isEmpty()) return
    val marca = Color(0xFF2848A8)
    for (i in 0..3) drawLine(marca, l[i], l[(i + 1) % 4], 2.dp.toPx())
    drawLine(marca, (l[2] + l[3]) / 2f, l[GIRAR], 2.dp.toPx())
    for ((i, p) in l.withIndex()) {
        drawCircle(if (i == GIRAR) marca else Color.White, 9.dp.toPx(), p)
        drawCircle(if (i == GIRAR) Color.White else marca, 9.dp.toPx(), p, style = Stroke(2.dp.toPx()))
    }
}

private fun DrawScope.pintarVivo(h: Herramienta, editor: EditorTinta) {
    val grafito = editor.grafitoVivo
    if (grafito != null && conGrano(Estuche.grosor(h), editor.escala)) return grafito.pintar(drawContext.canvas)
    val p = editor.puntosVivos
    if (p.isEmpty()) return
    val grosor = Estuche.grosor(h)
    if (h.util == null) {
        drawCircle(Color(0x66000000), grosor / 2, Offset(p[0], p[1]), style = Stroke(1.5f / editor.escala))
        return
    }
    val muestra = Trazo(h.util, Estuche.color(h), grosor, floatArrayOf(p[0], p[1]), floatArrayOf(p[2]))
    val alfa = when (h.util) { Util.PLUMA -> 1f; Util.LAPIZ -> ALFA_LAPIZ_LISO; Util.SUBRAYADOR -> Estuche.opacidad }
    drawPath(contorno(p, muestra::radio), Color(muestra.color).copy(alpha = alfa))
}

/** En medio de la página, el tamaño de verdad de lo que se está eligiendo en la barra. */
private fun DrawScope.pintarMuestra(h: Herramienta, escala: Float) {
    val radio = Estuche.grosor(h) / 2 * escala
    if (h.util != null) drawCircle(Color(Estuche.color(h)).copy(alpha = if (h == Herramienta.SUBRAYADOR) Estuche.opacidad else 0.8f), radio)
    // Un aro claro y otro oscuro: se ve sobre cualquier cosa, y también uno diminuto se encuentra
    val aro = maxOf(radio, 6.dp.toPx()) + 2.dp.toPx()
    drawCircle(Color.White, aro, style = Stroke(3.dp.toPx()))
    drawCircle(Color(0xFF2B2118), aro, style = Stroke(1.dp.toPx()))
}

/** Un gesto entero: escribir, borrar, colocar una foto, o mover y ampliar la página. */
private suspend fun AwaitPointerEventScope.atender(
    editor: EditorTinta, movimiento: Movimiento, toques: Toques, alRodar: () -> Unit, onNotita: (EditorTinta.SitioNotita) -> Unit, onNueva: (Pair<Int, Offset>) -> Unit
) {
    var evento = awaitPointerEvent()
    if (evento.type == PointerEventType.Scroll) { alRodar(); return rueda(editor, movimiento, evento) }
    while (true) {
        val abajo = evento.changes.firstOrNull { it.changedToDown() } ?: return
        val lectura = leerPuntero(evento, abajo)
        if (lectura.lapiz) Estuche.usarLapiz()
        // Tocar la página mientras va lanzada es pararla; con el lápiz, además se escribe
        if (movimiento.lanzada && !lectura.lapiz) {
            evento = moverPagina(editor, movimiento, abajo) {} ?: return
            continue
        }
        val fotos = Estuche.herramienta == Herramienta.FOTO
        val conMano = Estuche.herramienta == Herramienta.MANO
        // Si estaba volviendo a su sitio, que llegue ya: lo que se escriba o se toque no puede moverse debajo del dedo
        if (!conMano || lectura.lapiz) movimiento.acabar()
        if (fotos && moverFoto(editor, abajo)) return
        val notitas = Estuche.herramienta == Herramienta.NOTITA
        editor.notitaEn(abajo.position, LADO_NOTITA.toPx() * 0.7f)?.let { n ->
            when (tocarNotita(editor, n, abajo, mover = notitas)) {
                true -> { onNotita(n); return }
                false -> return
                // Era un trazo, o el principio de mover la página
                null -> Unit
            }
        }
        val dibuja = !fotos && !notitas && (lectura.lapiz || ((lectura.raton || Estuche.dedoDibuja) && Estuche.herramienta != Herramienta.MANO))
        if (dibuja) {
            val h = when {
                lectura.goma -> Herramienta.GOMA
                Estuche.herramienta == Herramienta.MANO -> Estuche.ultima
                else -> Estuche.herramienta
            }
            // Un segundo dedo nada más empezar: no se quería escribir, sino mover la página
            if (!dibujar(editor, h, evento, abajo, lectura.lapiz)) return
        }
        // Si mientras los dedos (o la palma) tocan la página baja el lápiz, manda el lápiz
        evento = moverPagina(editor, movimiento, abajo) {
            if (conMano && toques.esSegundo(abajo, 400, 40.dp.toPx())) movimiento.ajustarAlAncho(abajo.position)
            if (fotos) editor.elegirFoto(null)
            if (notitas) editor.sitioNotita(abajo.position)?.let(onNueva)
        } ?: return
    }
}

/** El último toque, para saber si el siguiente es el segundo de dos. */
private class Toques {
    private var cuando = -1L
    private var donde = Offset.Zero

    fun esSegundo(p: PointerInputChange, ms: Long, margen: Float): Boolean {
        val si = cuando >= 0 && p.uptimeMillis - cuando < ms && (p.position - donde).getDistance() < margen
        cuando = if (si) -1 else p.uptimeMillis
        donde = p.position
        return si
    }
}

/** True si solo se ha tocado; false si se ha arrastrado a otro sitio ([mover]); null si el gesto no era para ella. */
private suspend fun AwaitPointerEventScope.tocarNotita(editor: EditorTinta, n: EditorTinta.SitioNotita, abajo: PointerInputChange, mover: Boolean): Boolean? {
    abajo.consume()
    var arrastrando = false
    try {
        while (true) {
            val e = awaitPointerEvent()
            if (e.changes.count { it.pressed } > 1) return if (arrastrando) false else null
            val p = e.changes.firstOrNull { it.id == abajo.id } ?: return false
            if (!p.pressed) { p.consume(); return !arrastrando }
            if ((p.position - abajo.position).getDistance() > viewConfiguration.touchSlop) {
                if (!mover) return null
                arrastrando = true
            }
            if (arrastrando) editor.llevarNotita(n, p.position)
            p.consume()
        }
    } finally {
        editor.soltarNotita()
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun AwaitPointerEventScope.rueda(editor: EditorTinta, movimiento: Movimiento, e: PointerEvent) {
    val cambio = e.changes.firstOrNull() ?: return
    val d = cambio.scrollDelta * PUNTOS_POR_RUEDA
    movimiento.parar()
    // Pellizcar en un panel táctil llega como la rueda con Ctrl, en muchos pasos pequeños: cada uno amplía lo suyo
    if (e.keyboardModifiers.isCtrlPressed) editor.pellizcar(cambio.position, Offset.Zero, factorDeRueda(d.y))
    else editor.mover(Offset(-d.x, -d.y) * density)
    cambio.consume()
}

/** Sigue al puntero de [abajo] hasta que se levanta. Devuelve true si el gesto ha resultado ser con dos dedos. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private suspend fun AwaitPointerEventScope.dibujar(
    editor: EditorTinta, h: Herramienta, primero: PointerEvent, abajo: PointerInputChange, lapiz: Boolean
): Boolean {
    var acabado = false
    try {
        editor.empezar(h, abajo.position, abajo.uptimeMillis, leerPuntero(primero, abajo).presion)
        abajo.consume()
        while (true) {
            val e = awaitPointerEvent()
            val p = e.changes.firstOrNull { it.id == abajo.id } ?: break
            if (!lapiz && e.changes.count { it.pressed } > 1 && p.uptimeMillis - abajo.uptimeMillis < 250) {
                editor.cancelar()
                acabado = true
                return true
            }
            // El sistema retira el toque (era la palma, o un gesto suyo)
            if (p.isConsumed && p.changedToUpIgnoreConsumed()) {
                editor.cancelar()
                acabado = true
                return false
            }
            if (p.changedToUpIgnoreConsumed()) break
            val presion = leerPuntero(e, p).presion
            // Los puntos intermedios que el sistema junta en un solo evento también cuentan
            p.historical.forEach { editor.seguir(it.position, it.uptimeMillis, presion) }
            editor.seguir(p.position, p.uptimeMillis, presion)
            p.consume()
        }
        return false
    } finally {
        if (!acabado) editor.terminar()
    }
}

/**
 * Coloca la foto que se toca: con un dedo (o el ratón, o el lápiz) se mueve; con dos, además, se gira y se amplía; desde
 * sus tiradores, también con uno. Devuelve false si el gesto no era para una foto, sino para la página.
 */
private suspend fun AwaitPointerEventScope.moverFoto(editor: EditorTinta, abajo: PointerInputChange): Boolean {
    if (editor.ilegible) return false
    val tirador = editor.tiradorEn(abajo.position, DISTANCIA_GIRO.toPx(), RADIO_TOQUE.toPx())
    val foto = (if (tirador != null) editor.elegida else editor.fotoEn(abajo.position)) ?: return false
    abajo.consume()
    if (foto != editor.elegida) {
        // Sin elegir todavía: dos dedos son para la página; un toque o un arrastre, para la foto
        while (true) {
            val e = awaitPointerEvent()
            if (e.changes.count { it.pressed } > 1) return false
            val p = e.changes.firstOrNull { it.id == abajo.id } ?: return true
            p.consume()
            if (!p.pressed) { editor.elegirFoto(foto); return true }
            if ((p.position - abajo.position).getDistance() > viewConfiguration.touchSlop) break
        }
        editor.elegirFoto(foto)
    }
    editor.empezarFoto(abajo.position, tirador)
    try {
        var movido = Offset.Zero
        var enMarcha = false
        while (true) {
            val e = awaitPointerEvent()
            val dedos = e.changes.count { it.pressed }
            if (dedos == 0) return true
            if (tirador != null) {
                val p = e.changes.firstOrNull { it.id == abajo.id && it.pressed } ?: return true
                if ((p.position - abajo.position).getDistance() > 2f) enMarcha = true
                if (enMarcha) editor.tirarDeFoto(tirador, p.position)
            } else {
                val pan = e.calculatePan()
                movido += pan
                if (dedos > 1 || movido.getDistance() > viewConfiguration.touchSlop) enMarcha = true
                if (enMarcha) {
                    val centro = e.calculateCentroid(useCurrent = false)
                    if (centro != Offset.Unspecified) editor.transformarFoto(pan, e.calculateZoom(), e.calculateRotation(), centro)
                }
            }
            e.changes.forEach { it.consume() }
        }
    } finally {
        editor.terminarFoto()
    }
}

/**
 * Mueve y amplía con los dedos hasta que se levantan todos; si iba deprisa, sigue sola. Devuelve el evento si baja un
 * lápiz. [alTocar]: no se movieron.
 */
private suspend fun AwaitPointerEventScope.moverPagina(editor: EditorTinta, movimiento: Movimiento, abajo: PointerInputChange, alTocar: () -> Unit): PointerEvent? {
    movimiento.parar()
    val g = GestoPagina(editor, viewConfiguration.touchSlop)
    g.empezar(abajo.uptimeMillis)
    var lapiz: PointerEvent? = null
    var entero = false
    try {
        while (true) {
            val e = awaitPointerEvent()
            if (e.changes.any { it.changedToDown() && leerPuntero(e, it).lapiz }) { lapiz = e; break }
            // El sistema se queda el gesto (volver deslizando desde el borde): llega como un levantar ya consumido
            if (e.changes.any { !it.pressed && it.isConsumed }) break
            val dedos = e.changes.count { it.pressed }
            if (dedos == 0) { entero = true; break }
            g.seguir(dedos, e.calculatePan(), e.calculateZoom(), e.calculateCentroid(useCurrent = false), e.calculateCentroidSize(useCurrent = false), e.changes.maxOf { it.uptimeMillis })
            e.changes.forEach { it.consume() }
        }
    } finally {
        val anade = editor.anadira
        editor.soltar()
        if (lapiz != null) { movimiento.asentar(); movimiento.acabar() }
        else if (editor.desplazamiento != editor.reposo()) movimiento.asentar()
        else if (entero && g.enMarcha && !g.ampliando && !anade) movimiento.lanzar(g.velocidad(currentEvent.changes.maxOfOrNull { it.uptimeMillis } ?: 0L))
    }
    if (entero && !g.enMarcha) alTocar()
    return lapiz
}

/** Cuánto amplía un paso de la rueda de [puntos] píxeles independientes: una muesca del ratón, un 12 %. */
internal fun factorDeRueda(puntos: Float): Float = exp((-puntos * 0.01f).coerceIn(-0.113f, 0.113f))

/**
 * Lo que hacen los dedos con la página, sin la parte de recibirlos. Dos dedos la mueven; para ampliarla hay que separarlos o
 * juntarlos de verdad, porque al arrastrar con dos siempre cambia un poco la distancia entre ellos.
 */
internal class GestoPagina(private val editor: EditorTinta, private val umbral: Float) {
    /** Ya no es un toque. */
    var enMarcha = false
        private set
    /** Se ha ampliado: la página va suelta hasta que acaba el gesto. */
    var ampliando = false
        private set
    /** Estaba volviendo a su sitio cuando se la ha vuelto a tocar: sigue suelta, para que no dé un salto. */
    private val suelta = editor.desplazamiento != editor.reposo()
    private var movido = Offset.Zero
    private var zoomTotal = 1f
    private var dedosAntes = 1
    /** Al levantar uno de los dos dedos, el otro no mueve nada hasta que arrastra de verdad: nunca se levantan a la vez. */
    private var enEspera = false
    private var deEspera = Offset.Zero
    private val rastro = VelocityTracker()
    private var sitio = Offset.Zero
    private var ultimo = 0L

    fun empezar(ms: Long) { rastro.addPosition(ms, sitio); ultimo = ms }

    fun seguir(dedos: Int, pan: Offset, zoom: Float, centro: Offset, radio: Float, ms: Long) {
        if (dedos == 1 && dedosAntes > 1) { enEspera = true; deEspera = Offset.Zero }
        if (dedos > 1) enEspera = false
        if (dedosAntes == 1 && dedos > 1) zoomTotal = 1f
        dedosAntes = dedos
        if (enEspera) {
            deEspera += pan
            if (deEspera.getDistance() <= umbral) return
            enEspera = false
            rastro.resetTracking()
        }
        movido += pan
        // La palma apoyada se mueve un poco: un solo dedo tiene que arrastrar de verdad
        if (dedos > 1 || movido.getDistance() > umbral) enMarcha = true
        if (!enMarcha) return
        sitio += pan
        rastro.addPosition(ms, sitio)
        ultimo = ms
        var factor = zoom
        if (!ampliando) {
            zoomTotal *= zoom
            factor = 1f
            // Si ya se estaba arrastrando, algo más: es más fácil que sea sin querer
            ampliando = dedos > 1 && abs(1 - zoomTotal) * radio > umbral * if (movido.getDistance() > umbral * 3) 1.6f else 1f
        }
        if ((ampliando || suelta) && centro != Offset.Unspecified) editor.pellizcar(centro, pan, factor) else editor.mover(pan)
    }

    /** A la que iba al soltarla en el instante [ms]; cero si se había parado antes. */
    fun velocidad(ms: Long): Offset = if (ms - ultimo > 60) Offset.Zero else rastro.calculateVelocity().let { Offset(it.x, it.y) }
}
