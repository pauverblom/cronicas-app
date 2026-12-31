package io.github.pauverblom.cronicas.ui.campana

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.sharp.Add
import androidx.compose.material.icons.sharp.Close
import androidx.compose.material.icons.sharp.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.pauverblom.cronicas.data.documento.Mapa
import io.github.pauverblom.cronicas.ui.common.llamaDe
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Etiqueta
import io.github.pauverblom.cronicas.ui.hud.LetraFija
import io.github.pauverblom.cronicas.ui.hud.Retrato
import io.github.pauverblom.cronicas.ui.hud.Tono
import io.github.pauverblom.cronicas.ui.hud.colorEstadoPg
import io.github.pauverblom.cronicas.ui.plataforma.modeloRetrato
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos
import kotlin.math.floor
import kotlin.math.roundToInt

/** Un personaje o un monstruo en escena: lo que se puede poner en el mapa. */
private class Pieza(val id: String, val nombre: String, val ficha: FichaMesa?, val pg: Int, val pgMax: Int)

/**
 * El mapa de batalla: una cuadrícula que solo ve quien dirige. Las fichas se arrastran, y al tocar una se ve lo lejos que
 * está de cada una de las demás.
 */
@Composable
internal fun MapaBatalla(m: MesaAbierta, modifier: Modifier = Modifier) {
    val c = Marca.colores
    val densidad = LocalDensity.current
    val codigos by m.vm.campanas.codigos.collectAsState()
    val piezas = m.fichas.orEmpty().mapNotNull { f -> codigos[f.personaje.id]?.let { Pieza(it, f.personaje.nombre, f, f.estado.pgActuales, f.estado.pgMaximos) } } +
        m.datos.enEscena.map { Pieza(it.id, it.nombre, null, it.pg, it.pgMax) }
    val puestas = piezas.mapNotNull { p -> m.datos.fichas[p.id]?.let { p to it } }
    val fuera = piezas.filter { it.id !in m.datos.fichas }
    var elegida by rememberSaveable { mutableStateOf<String?>(null) }

    var ventana by remember { mutableStateOf(IntSize.Zero) }
    // Píxeles por casilla; 0 hasta saber cuánto sitio hay
    var celda by remember { mutableFloatStateOf(0f) }
    var origen by remember { mutableStateOf(Offset.Zero) }
    // Lo que se está arrastrando, y cuánto
    var arrastrada by remember { mutableStateOf<String?>(null) }
    var arrastre by remember { mutableStateOf(Offset.Zero) }

    fun minima() = minOf(ventana.width / Mapa.ANCHO.toFloat(), ventana.height / Mapa.ALTO.toFloat())
    fun limitado(o: Offset): Offset {
        val w = Mapa.ANCHO * celda
        val h = Mapa.ALTO * celda
        return Offset(
            if (w <= ventana.width) (ventana.width - w) / 2 else o.x.coerceIn(ventana.width - w, 0f),
            if (h <= ventana.height) (ventana.height - h) / 2 else o.y.coerceIn(ventana.height - h, 0f)
        )
    }
    fun ampliar(cuanto: Float, centro: Offset) {
        val nueva = (celda * cuanto).coerceIn(minima(), with(densidad) { maxOf(120.dp.toPx(), minima()) })
        origen = centro - (centro - origen) * (nueva / celda)
        celda = nueva
        origen = limitado(origen)
    }
    fun casillaDe(id: String): Pair<Int, Int>? {
        val f = m.datos.fichas[id] ?: return null
        if (id != arrastrada) return f.x to f.y
        return (f.x + (arrastre.x / celda).roundToInt()).coerceIn(0, Mapa.ANCHO - 1) to (f.y + (arrastre.y / celda).roundToInt()).coerceIn(0, Mapa.ALTO - 1)
    }
    fun soltar(id: String, x: Int, y: Int) {
        val (a, b) = Mapa.libre(x, y, puestas.filter { it.first.id != id }.map { it.second.x to it.second.y }.toSet())
        m.vm.moverFicha(m.codigo, id, a, b)
    }

    Column(modifier) {
        Box(
            Modifier.weight(1f).fillMaxWidth().clipToBounds().background(lerp(c.noche, Color.Black, 0.3f))
                .onSizeChanged {
                    ventana = it
                    celda = if (celda == 0f) maxOf(minima(), with(densidad) { 44.dp.toPx() }) else celda.coerceAtLeast(minima())
                    if (origen == Offset.Zero) origen = Offset((it.width - Mapa.ANCHO * celda) / 2, (it.height - Mapa.ALTO * celda) / 2)
                    origen = limitado(origen)
                }
                .pointerInput(Unit) { detectTapGestures { elegida = null } }
                .pointerInput(Unit) {
                    detectTransformGestures { centro, paso, zoom, _ ->
                        origen += paso
                        ampliar(zoom, centro)
                    }
                }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent()
                            if (e.type != PointerEventType.Scroll) continue
                            val p = e.changes.first()
                            ampliar(if (p.scrollDelta.y > 0) 1 / 1.12f else 1.12f, p.position)
                            p.consume()
                        }
                    }
                }
                .semantics { contentDescription = "Mapa de batalla" }
                .drawBehind {
                    if (celda == 0f) return@drawBehind
                    val fin = Offset(origen.x + Mapa.ANCHO * celda, origen.y + Mapa.ALTO * celda)
                    drawRect(c.vitela100, origen, Size(fin.x - origen.x, fin.y - origen.y))
                    for (i in 0..Mapa.ANCHO) origen.x.plus(i * celda).let { x -> drawLine(if (i % 5 == 0) c.dorado.copy(alpha = 0.55f) else c.regla, Offset(x, origen.y), Offset(x, fin.y), 1f * density) }
                    for (i in 0..Mapa.ALTO) origen.y.plus(i * celda).let { y -> drawLine(if (i % 5 == 0) c.dorado.copy(alpha = 0.55f) else c.regla, Offset(origen.x, y), Offset(fin.x, y), 1f * density) }
                    fun centro(p: Pair<Int, Int>) = origen + Offset((p.first + 0.5f) * celda, (p.second + 0.5f) * celda)
                    val movida = arrastrada
                    if (movida != null) {
                        // De dónde sale
                        val f = m.datos.fichas[movida]
                        val hasta = casillaDe(movida)
                        if (f != null && hasta != null) {
                            drawRect(c.oro.copy(alpha = 0.18f), centro(hasta) - Offset(celda, celda) / 2f, Size(celda, celda))
                            drawLine(c.oro, centro(f.x to f.y), centro(hasta), 2f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f * density, 5f * density)))
                        }
                    }
                }
        ) {
            if (celda > 0f) for ((p, f) in puestas) key(p.id) {
                val movida = p.id == arrastrada
                val sitio by rememberUpdatedState(f)
                val lado = with(densidad) { celda.toDp() }
                val desde = elegida?.let(::casillaDe)
                val aqui = casillaDe(p.id)
                val lejos = if (elegida != p.id && desde != null && aqui != null) Mapa.distancia(aqui.first - desde.first, aqui.second - desde.second) else null
                Box(
                    Modifier.zIndex(if (movida) 2f else 1f)
                        .offset {
                            val d = origen + Offset(f.x * celda, f.y * celda) + if (movida) arrastre else Offset.Zero
                            IntOffset(d.x.roundToInt(), d.y.roundToInt())
                        }
                        .size(lado)
                        .pointerInput(p.id) { detectTapGestures { elegida = if (elegida == p.id) null else p.id } }
                        .pointerInput(p.id) {
                            detectDragGestures(
                                onDragStart = { arrastrada = p.id; arrastre = Offset.Zero; elegida = p.id },
                                onDragCancel = { arrastrada = null },
                                onDragEnd = {
                                    val (x, y) = casillaDe(p.id) ?: (sitio.x to sitio.y)
                                    arrastrada = null
                                    if (x != sitio.x || y != sitio.y) soltar(p.id, x, y)
                                }
                            ) { cambio, paso -> cambio.consume(); arrastre += paso }
                        }
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            selected = elegida == p.id
                            contentDescription = "${p.nombre}, columna ${f.x + 1}, fila ${f.y + 1}" + (lejos?.let { ", a $it" } ?: "")
                            onClick { elegida = if (elegida == p.id) null else p.id; true }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Disco(p, lado * 0.84f, elegida == p.id)
                    LetraFija {
                        // Debajo de la ficha: el nombre, o lo lejos que está de la elegida
                        if (lejos != null || lado >= 40.dp) Text(
                            lejos ?: if (p.ficha != null) p.nombre.substringBefore(' ') else p.nombre,
                            Modifier.align(Alignment.BottomCenter).offset(y = 13.dp).anchoLibre().widthIn(max = maxOf(lado * 1.9f, 84.dp)).background(c.noche.copy(alpha = 0.88f)).padding(horizontal = 4.dp),
                            style = Tipos.caption, color = if (lejos != null) c.oro else c.tinta, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Column(Modifier.align(Alignment.TopEnd).padding(10.dp).background(c.vitela100.copy(alpha = 0.94f)).border(1.dp, c.dorado)) {
                val centro = Offset(ventana.width / 2f, ventana.height / 2f)
                BotonIcono({ ampliar(1.3f, centro) }, "Acercar", Modifier.size(44.dp)) { Icon(Icons.Sharp.Add, null, Modifier.size(22.dp), tint = c.oro) }
                BotonIcono({ ampliar(1 / 1.3f, centro) }, "Alejar", Modifier.size(44.dp)) { Icon(Icons.Sharp.Remove, null, Modifier.size(22.dp), tint = c.oro) }
            }
        }
        Column(Modifier.fillMaxWidth().background(c.vitela100).padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val e = puestas.firstOrNull { it.first.id == elegida }
            if (e != null) Row(verticalAlignment = Alignment.CenterVertically) {
                val (p, f) = e
                val hasta = casillaDe(p.id)
                val mueve = if (arrastrada == p.id && hasta != null) "se mueve ${Mapa.distancia(hasta.first - f.x, hasta.second - f.y)}" else null
                val movimiento = p.ficha?.let { "movimiento ${it.hoja.movimiento} m" }
                Text(listOfNotNull("${p.nombre}: ${p.pg}/${p.pgMax} PG", movimiento, mueve).joinToString(", "), Modifier.weight(1f), style = Tipos.ui, color = c.tinta)
                Row(
                    Modifier.clickable(role = Role.Button) { m.vm.quitarDelMapa(m.codigo, p.id); elegida = null }.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Sharp.Close, null, Modifier.size(18.dp), tint = c.oro)
                    Text("Quitar del mapa", style = Tipos.uiSm, color = c.oro)
                }
            } else Text(
                when {
                    piezas.isEmpty() -> "Aquí aparecerán los personajes de la campaña y los monstruos que saques a escena."
                    puestas.isEmpty() -> "Toca un nombre para ponerlo en el mapa. Solo lo ves tú."
                    else -> "Arrastra las fichas. Toca una para ver a qué distancia está de las demás. Cada casilla son 1,5 m."
                }, style = Tipos.uiSm, color = c.tintaSuave
            )
            if (fuera.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Sin colocar", style = Tipos.uiSm, color = c.tintaSuave)
                for (p in fuera) key(p.id) {
                    Etiqueta(p.nombre, tono = if (p.ficha != null) Tono.ORO else Tono.PELIGRO, onClick = {
                        // En medio de lo que se ve: los personajes abajo y los monstruos arriba
                        val x = floor((ventana.width / 2f - origen.x) / celda).toInt()
                        val y = floor((ventana.height * (if (p.ficha != null) 0.66f else 0.33f) - origen.y) / celda).toInt()
                        // Con un hueco alrededor, para que se lean los nombres
                        val cerca = puestas.flatMap { (_, f) -> (-1..1).flatMap { i -> (-1..1).map { j -> f.x + i to f.y + j } } }.toSet()
                        val (a, b) = Mapa.libre(x, y, cerca)
                        soltar(p.id, a, b)
                    })
                }
            }
        }
    }
}

/** Deja que el texto sea más ancho que la casilla, centrado en ella. */
private fun Modifier.anchoLibre() = wrapContentWidth(Alignment.CenterHorizontally, unbounded = true)

@Composable
private fun Disco(p: Pieza, lado: androidx.compose.ui.unit.Dp, elegida: Boolean) {
    val c = Marca.colores
    Box(contentAlignment = Alignment.Center) {
        if (elegida) Box(Modifier.size(lado * 1.14f).border(3.dp, c.oro, CircleShape))
        if (p.ficha != null) Retrato(remember(p.ficha.personaje.fotoPath) { modeloRetrato(p.ficha.personaje.fotoPath) }, p.nombre, llamaDe(p.ficha.personaje.claseId), lado)
        else Box(
            Modifier.size(lado).background(lerp(c.sangre, Color.Black, if (p.pg > 0) 0.6f else 0.85f), CircleShape).border(2.dp, if (p.pg > 0) colorEstadoPg(c, p.pg, p.pgMax) else c.tintaSuave, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            // La inicial, y el número si hay varios iguales
            val numero = p.nombre.substringAfterLast(' ', "").takeIf { it.isNotEmpty() && it.all(Char::isDigit) }.orEmpty()
            LetraFija { Text(p.nombre.take(1).uppercase() + numero, style = cinzel((lado.value * 0.36f).roundToInt().coerceIn(8, 40)), color = c.tinta, textAlign = TextAlign.Center) }
        }
    }
}
