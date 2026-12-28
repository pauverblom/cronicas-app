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
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.sharp.Create
import androidx.compose.material.icons.sharp.HistoryEdu
import androidx.compose.material.icons.sharp.MoreVert
import androidx.compose.material.icons.sharp.PanTool
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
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
import io.github.pauverblom.cronicas.ui.common.FormularioDialog
import io.github.pauverblom.cronicas.ui.common.SelectorColorDialog
import io.github.pauverblom.cronicas.ui.hud.Aviso
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Campo
import io.github.pauverblom.cronicas.ui.hud.MenuHud
import io.github.pauverblom.cronicas.ui.plataforma.leerPuntero
import io.github.pauverblom.cronicas.ui.plataforma.VentanaCompleta
import io.github.pauverblom.cronicas.ui.plataforma.propiedadesDialogo
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos
import kotlinx.coroutines.delay

/**
 * Una nota a pantalla completa para escribir a mano. Se guarda sola: poco después de cada cambio, al dejar la app y al
 * cerrar. [onGuardar] solo se llama si hay algo nuevo.
 */
@Composable
fun LienzoDialog(editor: EditorTinta, almacen: AlmacenImagenes, onGuardar: () -> Unit, onCerrar: () -> Unit) {
    LaunchedEffect(editor.revision) {
        if (editor.sucio) {
            delay(2_000)
            onGuardar()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (editor.sucio) onGuardar() }
    val c = Marca.colores
    var texto by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onCerrar, properties = propiedadesDialogo()) {
        VentanaCompleta()
        Column(Modifier.fillMaxSize().background(c.noche)) {
            BarraArriba(editor, onCerrar, onTexto = { texto = true })
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Pagina(editor, almacen)
                val aviso = when {
                    editor.ilegible -> "Esta nota se escribió con una versión más nueva de la app. Actualízala para verla y editarla."
                    editor.lleno -> "No cabe más escritura a mano en este personaje. Borra algo aquí o en otra nota para seguir."
                    else -> null
                }
                if (aviso != null) Aviso(aviso, Modifier.padding(16.dp))
            }
            if (!editor.ilegible) BarraAbajo()
        }
    }
    if (texto) {
        var titulo by remember { mutableStateOf(editor.nota.titulo) }
        var contenido by remember { mutableStateOf(editor.nota.contenido) }
        FormularioDialog(
            "Título y texto",
            onDismiss = { texto = false },
            onGuardar = { editor.ponerTexto(titulo, contenido); texto = false }
        ) {
            Campo(titulo, { titulo = it }, "Título")
            Campo(contenido, { contenido = it }, "Contenido", unaLinea = false, minLineas = 5)
        }
    }
}

@Composable
private fun BarraArriba(editor: EditorTinta, onCerrar: () -> Unit, onTexto: () -> Unit) {
    val c = Marca.colores
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().background(c.vitela100).statusBarsPadding().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        BotonIcono(onCerrar, "Guardar y volver a las notas") { Icon(Icons.AutoMirrored.Sharp.ArrowBack, null, Modifier.size(24.dp)) }
        Column(
            Modifier.weight(1f).clickable(onClickLabel = "Cambiar título y texto", role = Role.Button, onClick = onTexto).padding(8.dp)
        ) {
            Text(
                editor.nota.titulo.ifBlank { "Sin título" }, style = Tipos.encabezado,
                color = if (editor.nota.titulo.isBlank()) c.tintaSuave else c.oro, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (editor.nota.contenido.isNotBlank()) {
                Text(editor.nota.contenido, style = Tipos.caption, color = c.tintaSuave, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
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
                opcion("Borrar todo lo escrito", color = c.sangre) { editor.vaciar() }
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
}

/** Herramientas y, encima, los colores y grosores de la elegida. */
@Composable
private fun BarraAbajo() {
    val c = Marca.colores
    val h = Estuche.herramienta
    var eligiendo by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(c.vitela100).navigationBarsPadding().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)), horizontalAlignment = Alignment.CenterHorizontally) {
        if (h != Herramienta.MANO) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val color = Estuche.color(h)
            for (nivel in 0..2) {
                Muestra("Grosor ${nivel + 1} de 3", Estuche.nivelGrosor(h) == nivel, { Estuche.ponerGrosor(h, nivel) }) {
                    drawCircle(if (h == Herramienta.GOMA) c.tintaSuave else c.tinta, (3 + nivel * 3).dp.toPx())
                }
            }
            if (h.util != null) {
                Spacer(Modifier.size(12.dp))
                val lista = if (h == Herramienta.SUBRAYADOR) COLORES_SUBRAYADOR else COLORES_TINTA
                for (argb in lista) Muestra("Color ${nombreColor(argb)}", argb == color, { Estuche.ponerColor(h, argb) }) { gota(argb) }
                Muestra("Otro color", color !in lista, { eligiendo = true }) {
                    if (color in lista) {
                        val r = 11.dp.toPx()
                        drawCircle(c.oro, r, style = Stroke(1.5.dp.toPx()))
                        drawLine(c.oro, center - Offset(r / 2, 0f), center + Offset(r / 2, 0f), 2.dp.toPx())
                        drawLine(c.oro, center - Offset(0f, r / 2), center + Offset(0f, r / 2), 2.dp.toPx())
                    } else gota(color)
                }
            }
        }
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (x in Herramienta.entries) {
                val elegida = x == h
                BotonIcono(
                    { Estuche.elegir(x) }, x.etiqueta,
                    Modifier.semantics { selected = elegida }.then(if (elegida) Modifier.background(c.vitela300, CircleShape).border(1.5.dp, c.oro, CircleShape) else Modifier)
                ) { Icon(icono(x), null, Modifier.size(24.dp), tint = if (elegida) c.oro else c.tintaSuave) }
            }
        }
    }
    if (eligiendo) {
        SelectorColorDialog("Color de ${h.etiqueta.lowercase()}", Estuche.color(h), onElegir = { Estuche.ponerColor(h, it) }, onDismiss = { eligiendo = false })
    }
}

private fun DrawScope.gota(argb: Int) {
    drawCircle(COLOR_PAPEL, 12.dp.toPx())
    drawCircle(Color(argb), 10.dp.toPx())
}

private fun nombreColor(argb: Int): String = when (argb) {
    COLORES_TINTA[0] -> "sepia"
    COLORES_TINTA[1] -> "sangre"
    COLORES_TINTA[2] -> "azul"
    COLORES_TINTA[3], COLORES_SUBRAYADOR[1] -> "verde"
    COLORES_TINTA[4] -> "violeta"
    COLORES_TINTA[5] -> "cobre"
    COLORES_TINTA[6] -> "gris"
    COLORES_SUBRAYADOR[0] -> "amarillo"
    COLORES_SUBRAYADOR[2] -> "celeste"
    COLORES_SUBRAYADOR[3] -> "rosa"
    else -> "naranja"
}

@Composable
private fun Muestra(descripcion: String, elegida: Boolean, onClick: () -> Unit, dibujo: DrawScope.() -> Unit) {
    val c = Marca.colores
    Canvas(
        Modifier.size(44.dp).clickable(role = Role.RadioButton, onClick = onClick).semantics { contentDescription = descripcion; selected = elegida }
    ) {
        dibujo()
        if (elegida) drawCircle(c.oro, 16.dp.toPx(), style = Stroke(2.dp.toPx()))
    }
}

// ── La página ──

@Composable
private fun Pagina(editor: EditorTinta, almacen: AlmacenImagenes) {
    val pintores = rememberPintores(editor.imagenes, almacen, 2048)
    fun DrawScope.enPagina(pintar: DrawScope.() -> Unit) {
        if (editor.escala == 0f) return
        withTransform({
            translate(editor.desplazamiento.x, editor.desplazamiento.y)
            scale(editor.escala, editor.escala, Offset.Zero)
            clipRect(0f, 0f, ANCHO_PAGINA, editor.alto)
        }) { pintar() }
    }
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { editor.medir(it.toSize()) }
            .semantics { contentDescription = "Página para escribir a mano" }
            .pointerInput(editor) { awaitPointerEventScope { while (true) atender(editor) } }
    ) {
        // Lo ya escrito, en su propia capa: mientras se escribe solo se vuelve a pintar el trazo en curso, que va en otra
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            enPagina {
                pintarFondo(editor.papel, editor.imagenes, pintores, editor.alto, editor.visible)
                pintarTrazos(editor.trazos, editor.visible)
            }
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            editor.pulsoVivo
            val h = editor.enCurso ?: return@Canvas
            enPagina { pintarVivo(h, editor.puntosVivos, editor.escala) }
        }
    }
}

private fun DrawScope.pintarVivo(h: Herramienta, p: FloatArray, escala: Float) {
    if (p.isEmpty()) return
    val grosor = Estuche.grosor(h)
    if (h.util == null) {
        drawCircle(Color(0x66000000), grosor, Offset(p[0], p[1]), style = Stroke(1.5f / escala))
        return
    }
    val muestra = Trazo(h.util, Estuche.color(h), grosor, floatArrayOf(p[0], p[1]), floatArrayOf(p[2]))
    val alfa = when (h.util) { Util.PLUMA -> 1f; Util.LAPIZ -> 0.65f; Util.SUBRAYADOR -> ALFA_SUBRAYADOR }
    drawPath(contorno(p, muestra::radio), Color(muestra.color).copy(alpha = alfa))
}

/** Un gesto entero: escribir, borrar, o mover y ampliar la página. */
private suspend fun AwaitPointerEventScope.atender(editor: EditorTinta) {
    var evento = awaitPointerEvent()
    if (evento.type == PointerEventType.Scroll) return rueda(editor, evento)
    while (true) {
        val abajo = evento.changes.firstOrNull { it.changedToDown() } ?: return
        val lectura = leerPuntero(evento, abajo)
        if (lectura.lapiz) Estuche.usarLapiz()
        val dibuja = lectura.lapiz || ((lectura.raton || Estuche.dedoDibuja) && Estuche.herramienta != Herramienta.MANO)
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
        evento = moverPagina(editor) ?: return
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

/** Mueve y amplía con los dedos hasta que se levantan todos. Devuelve el evento si baja un lápiz. */
private suspend fun AwaitPointerEventScope.moverPagina(editor: EditorTinta): PointerEvent? {
    var movido = Offset.Zero
    var enMarcha = false
    while (true) {
        val e = awaitPointerEvent()
        if (e.changes.any { it.changedToDown() && leerPuntero(e, it).lapiz }) return e
        val dedos = e.changes.count { it.pressed }
        if (dedos == 0) return null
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
