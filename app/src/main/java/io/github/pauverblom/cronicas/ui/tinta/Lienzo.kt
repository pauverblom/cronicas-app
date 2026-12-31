package io.github.pauverblom.cronicas.ui.tinta

import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.sharp.ArrowBack
import androidx.compose.material.icons.automirrored.sharp.Redo
import androidx.compose.material.icons.automirrored.sharp.Undo
import androidx.compose.material.icons.sharp.AutoFixNormal
import androidx.compose.material.icons.sharp.BorderColor
import androidx.compose.material.icons.sharp.Check
import androidx.compose.material.icons.sharp.Create
import androidx.compose.material.icons.sharp.Delete
import androidx.compose.material.icons.sharp.FlipToBack
import androidx.compose.material.icons.sharp.FlipToFront
import androidx.compose.material.icons.automirrored.sharp.StickyNote2
import androidx.compose.material.icons.sharp.GridView
import androidx.compose.material.icons.sharp.Groups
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.pauverblom.cronicas.data.ANCHO_PAGINA
import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.Papel
import io.github.pauverblom.cronicas.data.documento.AlmacenDocumentos
import io.github.pauverblom.cronicas.data.Trazo
import io.github.pauverblom.cronicas.data.Util
import io.github.pauverblom.cronicas.ui.common.FormularioDialog
import io.github.pauverblom.cronicas.ui.hud.Aviso
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Campo
import io.github.pauverblom.cronicas.ui.hud.Glifo
import io.github.pauverblom.cronicas.ui.hud.MenuHud
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.plataforma.Archivo
import io.github.pauverblom.cronicas.ui.plataforma.leerPuntero
import io.github.pauverblom.cronicas.ui.plataforma.anchoVentanaDp
import io.github.pauverblom.cronicas.ui.plataforma.VentanaCompleta
import io.github.pauverblom.cronicas.ui.plataforma.propiedadesDialogo
import io.github.pauverblom.cronicas.ui.plataforma.rememberAbrirFoto
import io.github.pauverblom.cronicas.ui.plataforma.rememberAviso
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos
import kotlinx.coroutines.delay

internal val IconoDeshacer get() = Icons.AutoMirrored.Sharp.Undo
internal val IconoRehacer get() = Icons.AutoMirrored.Sharp.Redo

/** Lo que tiene de más el lienzo cuando lo abierto es un documento de una campaña. */
class ExtrasDocumento(
    val pdfs: AlmacenDocumentos,
    /** Cómo va el PDF, si hay algo que decir. */
    val aviso: String?,
    /** Cambia cuando llega un PDF que faltaba. */
    val cambios: Any?,
    /** Los datos de los jugadores, que se abren al lado de la página. */
    val personajes: @Composable () -> Unit
)

/**
 * Una nota a pantalla completa para escribir a mano. Se guarda sola: poco después de cada cambio, al dejar la app y al
 * cerrar. [onGuardar] solo se llama si hay algo nuevo.
 */
@Composable
fun LienzoDialog(
    editor: EditorTinta, almacen: AlmacenImagenes, onFoto: (Archivo, alTerminar: (Boolean) -> Unit) -> Unit, onGuardar: () -> Unit, onCerrar: () -> Unit,
    documento: ExtrasDocumento? = null
) {
    LaunchedEffect(editor.revision) {
        if (editor.sucio) {
            delay(2_000)
            onGuardar()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (editor.sucio) onGuardar() }
    val c = Marca.colores
    var texto by remember { mutableStateOf(false) }
    val aviso = rememberAviso()
    var cargando by remember { mutableStateOf(false) }
    var paginas by remember { mutableStateOf(false) }
    var personajes by remember { mutableStateOf(false) }
    var notita by remember { mutableStateOf<EditorTinta.SitioNotita?>(null) }
    var nueva by remember { mutableStateOf<Pair<Int, Offset>?>(null) }
    val elegirFoto = rememberAbrirFoto { archivo ->
        cargando = true
        onFoto(archivo) { bien ->
            cargando = false
            if (!bien) aviso("No se pudo leer esa imagen", largo = true)
        }
    }
    Dialog(onDismissRequest = onCerrar, properties = propiedadesDialogo()) {
        VentanaCompleta()
        Column(Modifier.fillMaxSize().background(c.noche)) {
            BarraArriba(editor, onGuardar, onCerrar, onTexto = { texto = true })
            val lienzo = @Composable { sitio: Modifier -> Box(sitio) {
                Pagina(editor, almacen, documento, onNotita = { notita = it }, onNueva = { nueva = it })
                val aviso = when {
                    editor.ilegible -> "Esta nota se escribió con una versión más nueva de la app. Actualízala para verla y editarla."
                    editor.lleno && editor.esDocumento -> "No cabe más escritura a mano en esta página. Borra algo o añade otra para seguir."
                    editor.lleno -> "No cabe más escritura a mano en este personaje. Borra algo aquí o en otra nota para seguir."
                    else -> documento?.aviso
                }
                if (aviso != null) Aviso(aviso, Modifier.padding(16.dp))
                Row(Modifier.align(Alignment.BottomEnd).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (documento != null) Pastilla(if (personajes) "Cerrar personajes" else "Personajes", Icons.Sharp.Groups) { personajes = !personajes }
                    if (!editor.ilegible) Pastilla("${editor.actual + 1} / ${editor.hojas.size}", Icons.Sharp.GridView, "Página ${editor.actual + 1} de ${editor.hojas.size}. Ver todas") { paginas = true }
                }
            } }
            val panel = documento?.personajes?.takeIf { personajes }
            // Al lado si hay sitio; si no, debajo
            if (panel != null && anchoVentanaDp() >= 840) Row(Modifier.weight(1f).fillMaxWidth()) {
                lienzo(Modifier.weight(1f).fillMaxHeight())
                Box(Modifier.width(360.dp).fillMaxHeight().background(c.noche)) { panel() }
            } else {
                lienzo(Modifier.weight(1f).fillMaxWidth())
                if (panel != null) Box(Modifier.weight(0.8f).fillMaxWidth().background(c.noche)) { panel() }
            }
            if (!editor.ilegible) BarraAbajo(editor, cargando, elegirFoto)
        }
    }
    if (paginas) PaginasDialog(editor, almacen, documento?.pdfs) { paginas = false }
    notita?.let { n ->
        NotitaDialog(editor.textoNotita(n), nueva = false, onDismiss = { notita = null }) { editor.cambiarNotita(n, it); notita = null }
    }
    nueva?.let { (hoja, donde) -> NotitaDialog("", nueva = true, onDismiss = { nueva = null }) { editor.ponerNotita(hoja, donde, it); nueva = null } }
    if (texto) {
        var titulo by remember { mutableStateOf(editor.nota.titulo) }
        var contenido by remember { mutableStateOf(editor.nota.contenido) }
        FormularioDialog(
            if (editor.esDocumento) "Nombre" else "Título y texto",
            onDismiss = { texto = false },
            onGuardar = { editor.ponerTexto(titulo, contenido); texto = false }
        ) {
            Campo(titulo, { titulo = it }, "Título")
            if (!editor.esDocumento) Campo(contenido, { contenido = it }, "Contenido", unaLinea = false, minLineas = 5)
        }
    }
}

/** Un botón pequeño sobre la página. */
@Composable
private fun Pastilla(texto: String, icono: ImageVector, descripcion: String = texto, onClick: () -> Unit) {
    val c = Marca.colores
    Row(
        Modifier.clip(CircleShape).background(c.vitela100.copy(alpha = 0.94f)).border(1.dp, c.dorado, CircleShape)
            .clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = descripcion }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icono, null, Modifier.size(20.dp), tint = c.oro)
        Text(texto, style = Tipos.ui, color = c.tinta)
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
        BotonIcono(onCerrar, if (editor.esDocumento) "Guardar y volver a la campaña" else "Guardar y volver a las notas") { Icon(Icons.AutoMirrored.Sharp.ArrowBack, null, Modifier.size(24.dp)) }
        Column(
            Modifier.weight(1f).clickable(onClickLabel = if (editor.esDocumento) "Cambiar el nombre" else "Cambiar título y texto", role = Role.Button, onClick = onTexto).padding(8.dp)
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
                opcion(if (editor.esDocumento) "Cambiar el nombre…" else "Título y texto…", alTocar = onTexto)
                opcion("Borrar lo escrito en esta página", color = c.sangre) { editor.vaciar() }
            }
        }
    }
}

private fun icono(h: Herramienta): ImageVector = when (h) {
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
private fun BarraAbajo(editor: EditorTinta, cargando: Boolean, onFoto: () -> Unit) {
    val c = Marca.colores
    val h = Estuche.herramienta
    Column(Modifier.fillMaxWidth().background(c.vitela100).navigationBarsPadding().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)), horizontalAlignment = Alignment.CenterHorizontally) {
        if (h == Herramienta.FOTO) OpcionesFoto(editor, cargando, onFoto)
        else if (h == Herramienta.NOTITA) Text(
            "Toca la página para poner una notita. Se abre al tocarla, con cualquier herramienta.",
            style = Tipos.caption, color = c.tintaSuave, textAlign = TextAlign.Center, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)
        )
        else if (h != Herramienta.MANO) OpcionesTrazo(h)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (x in Herramienta.entries) {
                val elegida = x == h
                BotonIcono(
                    {
                        Estuche.elegir(x)
                        // Sin ninguna foto, lo único que se puede hacer es añadir la primera
                        if (x == Herramienta.FOTO && editor.imagenes.isEmpty() && !cargando) onFoto()
                    }, x.etiqueta,
                    Modifier.semantics { selected = elegida }.then(if (elegida) Modifier.background(c.vitela300, CircleShape).border(1.5.dp, c.oro, CircleShape) else Modifier)
                ) { Icon(icono(x), null, Modifier.size(24.dp), tint = if (elegida) c.oro else c.tintaSuave) }
            }
        }
    }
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
private fun Pagina(
    editor: EditorTinta, almacen: AlmacenImagenes, documento: ExtrasDocumento?, onNotita: (EditorTinta.SitioNotita) -> Unit, onNueva: (Pair<Int, Offset>) -> Unit
) {
    // Solo las fotos de las páginas cercanas: una nota puede tener muchas
    val cerca by remember(editor) { derivedStateOf {
        if (editor.escala == 0f) 0..0 else (editor.hojaEn(editor.visible.top) - 1).coerceAtLeast(0)..(editor.hojaEn(editor.visible.bottom) + 1).coerceAtMost(editor.hojas.lastIndex)
    } }
    val imagenes = cerca.flatMap { editor.hojas.getOrNull(it)?.imagenes.orEmpty() }
    val pintores = rememberPintores(imagenes, almacen, if (imagenes.size > 3) 1200 else 2048)
    val pdfs = rememberPaginasPdf(editor, documento?.pdfs, documento?.cambios)
    val tiron = with(LocalDensity.current) { 110.dp.toPx() }
    LaunchedEffect(tiron) { editor.tiron = tiron }
    var giros by remember { mutableIntStateOf(0) }
    // Con la rueda no se suelta nada: el gesto acaba cuando deja de girar
    LaunchedEffect(giros) { if (giros > 0) { delay(400); giros = 0; editor.soltar() } }
    val alTocarNotita by rememberUpdatedState(onNotita)
    val alPonerNotita by rememberUpdatedState(onNueva)
    fun DrawScope.enPagina(pintar: DrawScope.() -> Unit) {
        if (editor.escala == 0f) return
        withTransform({
            translate(editor.desplazamiento.x, editor.desplazamiento.y)
            scale(editor.escala, editor.escala, Offset.Zero)
        }) { pintar() }
    }
    fun DrawScope.enHoja(i: Int, pintar: DrawScope.() -> Unit) = withTransform({
        translate(0f, editor.arriba(i))
        clipRect(0f, 0f, ANCHO_PAGINA, editor.hojas[i].alto)
    }) { pintar() }
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { editor.medir(it.toSize()) }
            .semantics { contentDescription = "Página para escribir a mano" }
            .pointerInput(editor) { awaitPointerEventScope { while (true) atender(editor, alRodar = { if (giros++ == 0) editor.empezarRueda() }, { alTocarNotita(it) }, { alPonerNotita(it) }) } }
    ) {
        // Lo ya escrito, en su propia capa: mientras se escribe solo se vuelve a pintar el trazo en curso, que va en otra
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; translationY = -editor.estirado * 0.5f }) {
            enPagina {
                val v = editor.visible
                for (i in editor.hojaEn(v.top)..editor.hojaEn(v.bottom)) {
                    val h = editor.hojas[i]
                    val visible = v.translate(0f, -editor.arriba(i))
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
            Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp).clip(CircleShape).background(Marca.colores.vitela100).padding(horizontal = 16.dp, vertical = 8.dp),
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
    val alfa = when (h.util) { Util.PLUMA -> 1f; Util.LAPIZ -> ALFA_LAPIZ_LISO; Util.SUBRAYADOR -> ALFA_SUBRAYADOR }
    drawPath(contorno(p, muestra::radio), Color(muestra.color).copy(alpha = alfa))
}

/** En medio de la página, el tamaño de verdad de lo que se está eligiendo en la barra. */
private fun DrawScope.pintarMuestra(h: Herramienta, escala: Float) {
    val radio = Estuche.grosor(h) / 2 * escala
    if (h.util != null) drawCircle(Color(Estuche.color(h)).copy(alpha = if (h == Herramienta.SUBRAYADOR) ALFA_SUBRAYADOR else 0.8f), radio)
    // Un aro claro y otro oscuro: se ve sobre cualquier cosa, y también uno diminuto se encuentra
    val aro = maxOf(radio, 6.dp.toPx()) + 2.dp.toPx()
    drawCircle(Color.White, aro, style = Stroke(3.dp.toPx()))
    drawCircle(Color(0xFF2B2118), aro, style = Stroke(1.dp.toPx()))
}

/** Un gesto entero: escribir, borrar, colocar una foto, o mover y ampliar la página. */
private suspend fun AwaitPointerEventScope.atender(
    editor: EditorTinta, alRodar: () -> Unit, onNotita: (EditorTinta.SitioNotita) -> Unit, onNueva: (Pair<Int, Offset>) -> Unit
) {
    var evento = awaitPointerEvent()
    if (evento.type == PointerEventType.Scroll) { alRodar(); return rueda(editor, evento) }
    while (true) {
        val abajo = evento.changes.firstOrNull { it.changedToDown() } ?: return
        val lectura = leerPuntero(evento, abajo)
        if (lectura.lapiz) Estuche.usarLapiz()
        val fotos = Estuche.herramienta == Herramienta.FOTO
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
        evento = moverPagina(editor, alTocar = {
            if (fotos) editor.elegirFoto(null)
            if (notitas) editor.sitioNotita(abajo.position)?.let(onNueva)
        }) ?: return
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
private fun rueda(editor: EditorTinta, e: PointerEvent) {
    val cambio = e.changes.firstOrNull() ?: return
    val d = cambio.scrollDelta
    if (e.keyboardModifiers.isCtrlPressed) editor.ampliar(if (d.y > 0) 1 / 1.12f else 1.12f, cambio.position)
    else editor.mover(Offset(-d.x, -d.y) * 48f)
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

/** Mueve y amplía con los dedos hasta que se levantan todos. Devuelve el evento si baja un lápiz. [alTocar]: no se movieron. */
private suspend fun AwaitPointerEventScope.moverPagina(editor: EditorTinta, alTocar: () -> Unit): PointerEvent? = try {
    moverHastaSoltar(editor, alTocar)
} finally {
    editor.soltar()
}

private suspend fun AwaitPointerEventScope.moverHastaSoltar(editor: EditorTinta, alTocar: () -> Unit): PointerEvent? {
    var movido = Offset.Zero
    var enMarcha = false
    while (true) {
        val e = awaitPointerEvent()
        if (e.changes.any { it.changedToDown() && leerPuntero(e, it).lapiz }) return e
        val dedos = e.changes.count { it.pressed }
        if (dedos == 0) {
            if (!enMarcha) alTocar()
            return null
        }
        val pan = e.calculatePan()
        movido += pan
        // La palma apoyada se mueve un poco: un solo dedo tiene que arrastrar de verdad
        if (dedos > 1 || movido.getDistance() > viewConfiguration.touchSlop) enMarcha = true
        if (enMarcha) {
            val zoom = e.calculateZoom()
            if (zoom != 1f) editor.ampliar(zoom, e.calculateCentroid(useCurrent = false))
            editor.mover(pan)
        }
        e.changes.forEach { it.consume() }
    }
}
