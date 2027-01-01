package io.github.pauverblom.cronicas.ui.tinta

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.sharp.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.rememberUpdatedState
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.pauverblom.cronicas.ui.common.SelectorColorDialog
import io.github.pauverblom.cronicas.ui.common.aHex
import io.github.pauverblom.cronicas.ui.common.formatoVe
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Dialogo
import io.github.pauverblom.cronicas.ui.hud.Glifo
import io.github.pauverblom.cronicas.ui.hud.IconoGlifo
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.plataforma.anchoVentanaDp
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

/** El grosor y los colores de lo que se tiene en la mano: juntos si caben, y si no, en dos filas. */
@Composable
internal fun OpcionesTrazo(h: Herramienta) {
    if (h.util == null) Grosor(h, Modifier.widthIn(max = 520.dp).padding(horizontal = 8.dp))
    else if (h == Herramienta.SUBRAYADOR) {
        if (anchoVentanaDp() >= 700) Row(Modifier.widthIn(max = 840.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Grosor(h, Modifier.weight(1f))
            Spacer(Modifier.size(16.dp))
            Opacidad(Modifier.weight(1f))
        } else {
            Grosor(h, Modifier.widthIn(max = 520.dp).padding(horizontal = 8.dp))
            Opacidad(Modifier.widthIn(max = 520.dp).padding(horizontal = 8.dp))
        }
        Colores(h, Modifier.padding(horizontal = 8.dp))
    } else if (anchoVentanaDp() >= 900) Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Grosor(h, Modifier.widthIn(max = 420.dp).weight(1f, fill = false))
        Spacer(Modifier.size(16.dp))
        Colores(h, Modifier.weight(1f, fill = false))
    } else {
        Grosor(h, Modifier.widthIn(max = 520.dp).padding(horizontal = 8.dp))
        Colores(h, Modifier.padding(horizontal = 8.dp))
    }
}

/** Una cuña de fino a grueso que se arrastra; a los lados, un poco menos y un poco más. */
@Composable
private fun Grosor(h: Herramienta, modifier: Modifier) {
    val grosor = Estuche.grosor(h)
    fun variar(factor: Float) {
        val nuevo = grosor * factor
        // Los más finos cambian menos de una décima al multiplicar: al menos esa décima
        Estuche.ponerGrosor(h, if (factor > 1) maxOf(nuevo, grosor + 0.1f) else minOf(nuevo, grosor - 0.1f))
    }
    Barra(
        "Grosor", if (grosor < 10) formatoVe(grosor) else "${(grosor + 0.5f).toInt()}", posicionGrosor(grosor), { Estuche.ponerGrosor(h, grosorEn(it)) },
        "Más fino", grosor > GROSOR_MINIMO, { variar(1 / 1.15f) }, "Más grueso", grosor < GROSOR_MAXIMO, { variar(1.15f) }, modifier, h
    )
}

/** Cuánto se nota lo subrayado: de casi nada a casi tapar lo de debajo. */
@Composable
private fun Opacidad(modifier: Modifier) {
    val o = Estuche.opacidad
    val tramo = OPACIDAD_MAXIMA - OPACIDAD_MINIMA
    Barra(
        "Opacidad", "${(o * 100).roundToInt()} %", (o - OPACIDAD_MINIMA) / tramo, { Estuche.ponerOpacidad(OPACIDAD_MINIMA + it.coerceIn(0f, 1f) * tramo) },
        "Más transparente", o > OPACIDAD_MINIMA, { Estuche.ponerOpacidad(o - 0.05f) }, "Más opaco", o < OPACIDAD_MAXIMA, { Estuche.ponerOpacidad(o + 0.05f) },
        modifier, Unit, tinta = Color(Estuche.color(Herramienta.SUBRAYADOR))
    )
}

/** [posicion] va de 0 a 1. Con [tinta], en vez de una cuña es una franja de ese color, cada vez menos transparente. */
@Composable
private fun Barra(
    nombre: String, valor: String, posicion: Float, onPosicion: (Float) -> Unit, menos: String, hayMenos: Boolean, onMenos: () -> Unit,
    mas: String, hayMas: Boolean, onMas: () -> Unit, modifier: Modifier, clave: Any, tinta: Color? = null
) {
    val c = Marca.colores
    val poner by rememberUpdatedState(onPosicion)
    DisposableEffect(clave) { onDispose { Estuche.ajustando = false } }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BotonIcono(onMenos, menos, activo = hayMenos) { IconoGlifo(Glifo.MENOS) }
        Canvas(
            Modifier
                .weight(1f)
                .height(48.dp)
                .semantics {
                    contentDescription = nombre
                    stateDescription = valor
                    progressBarRangeInfo = ProgressBarRangeInfo(posicion, 0f..1f)
                    setProgress { poner(it); true }
                }
                .pointerInput(clave) {
                    val margen = 12.dp.toPx()
                    fun en(x: Float) = poner((x - margen) / (size.width - 2 * margen))
                    awaitEachGesture {
                        val abajo = awaitFirstDown()
                        abajo.consume()
                        Estuche.ajustando = true
                        try {
                            en(abajo.position.x)
                            drag(abajo.id) { en(it.position.x); it.consume() }
                        } finally {
                            Estuche.ajustando = false
                        }
                    }
                }
        ) {
            val margen = 12.dp.toPx()
            val y = size.height / 2
            val fin = size.width - margen
            val x = margen + (fin - margen) * posicion
            fun cuna(hasta: Float): Path {
                val alto = 1.dp.toPx() + 9.dp.toPx() * (hasta - margen) / (fin - margen)
                return Path().apply {
                    moveTo(margen, y - 1.dp.toPx()); lineTo(hasta, y - alto); lineTo(hasta, y + alto); lineTo(margen, y + 1.dp.toPx()); close()
                }
            }
            if (tinta == null) {
                drawPath(cuna(fin), c.tintaSuave.copy(alpha = 0.35f))
                drawPath(cuna(x), c.oro)
            } else {
                val media = 10.dp.toPx()
                val arriba = Offset(margen, y - media)
                val franja = Size(fin - margen, 2 * media)
                drawRoundRect(COLOR_PAPEL, arriba, franja, CornerRadius(3.dp.toPx()))
                drawRoundRect(
                    Brush.horizontalGradient(listOf(tinta.copy(alpha = OPACIDAD_MINIMA), tinta.copy(alpha = OPACIDAD_MAXIMA)), margen, fin), arriba, franja, CornerRadius(3.dp.toPx())
                )
            }
            val ancho = 8.dp.toPx()
            val alto = 32.dp.toPx()
            val esquina = CornerRadius(3.dp.toPx())
            drawRoundRect(c.vitela100, Offset(x - ancho / 2 - 2.dp.toPx(), y - alto / 2), Size(ancho + 4.dp.toPx(), alto), esquina)
            drawRoundRect(c.oro, Offset(x - ancho / 2, y - alto / 2), Size(ancho, alto), esquina)
        }
        BotonIcono(onMas, mas, activo = hayMas) { IconoGlifo(Glifo.MAS) }
        Text(valor, Modifier.widthIn(min = if (tinta == null) 36.dp else 46.dp), style = Tipos.ui, color = c.tinta, textAlign = TextAlign.Center)
    }
}

/** La paleta. Tocar un color lo elige; tocar el que ya está elegido, o la paleta del final, sirve para cambiarlo. */
@Composable
private fun Colores(h: Herramienta, modifier: Modifier) {
    val c = Marca.colores
    val paleta = Estuche.paleta(h)
    val color = Estuche.color(h)
    var cambiando by remember(h) { mutableStateOf<Int?>(null) }
    var editando by remember(h) { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f, fill = false).horizontalScroll(rememberScrollState())) {
            paleta.forEachIndexed { i, argb ->
                val elegido = argb == color
                Muestra(
                    if (elegido) "Color ${nombreColor(argb)}, elegido. Tocar para cambiarlo" else "Color ${nombreColor(argb)}", elegido,
                    { if (elegido) cambiando = i else Estuche.ponerColor(h, argb) }
                ) { gota(argb) }
            }
        }
        BotonIcono({ editando = true }, "Cambiar los colores de la paleta") { Icon(Icons.Sharp.Palette, null, Modifier.size(24.dp), tint = c.oro) }
    }
    cambiando?.let { i ->
        SelectorColorDialog("Cambiar este color", paleta.getOrElse(i) { color }, onElegir = { Estuche.cambiarColor(h, i, it) }, onDismiss = { cambiando = null })
    }
    if (editando) PaletaDialog(h) { editando = false }
}

/** Cambiar, añadir y quitar los colores que salen en la barra. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaletaDialog(h: Herramienta, onCerrar: () -> Unit) {
    val c = Marca.colores
    val paleta = Estuche.paleta(h)
    var elegido by remember { mutableStateOf(paleta.indexOf(Estuche.color(h)).coerceAtLeast(0)) }
    var cambiando by remember { mutableStateOf(false) }
    var anadiendo by remember { mutableStateOf(false) }
    val i = elegido.coerceIn(paleta.indices)
    Dialogo(
        if (h == Herramienta.SUBRAYADOR) "Colores del subrayador" else "Colores de pluma y lápiz", onCerrar,
        acciones = { Boton("Listo", onCerrar, variante = Variante.DORADO) }
    ) {
        FlowRow {
            paleta.forEachIndexed { k, argb -> Muestra("Color ${nombreColor(argb)}", k == i, { elegido = k }) { gota(argb) } }
            if (paleta.size < COLORES_MAXIMOS) BotonIcono({ anadiendo = true }, "Añadir un color", Modifier.size(44.dp)) { IconoGlifo(Glifo.MAS, color = c.oro) }
        }
        Boton("Cambiar este color", { cambiando = true }, variante = Variante.FANTASMA, bloque = true)
        if (paleta.size > 1) Boton("Quitarlo de la paleta", { Estuche.quitarColor(h, i) }, variante = Variante.DISCRETO, bloque = true)
        Boton("Volver a los colores de siempre", { Estuche.restaurarPaleta(h); elegido = 0 }, variante = Variante.DISCRETO, bloque = true)
        Text("Lo que ya está escrito no cambia de color. La paleta se guarda en este dispositivo.", style = Tipos.caption, color = c.tintaSuave)
    }
    if (cambiando) SelectorColorDialog("Cambiar este color", paleta[i], onElegir = { Estuche.cambiarColor(h, i, it) }, onDismiss = { cambiando = false })
    if (anadiendo) SelectorColorDialog(
        "Añadir un color", paleta[i], onElegir = { Estuche.anadirColor(h, it); elegido = Estuche.paleta(h).indexOf(it) }, onDismiss = { anadiendo = false }
    )
}

private fun DrawScope.gota(argb: Int) {
    drawCircle(COLOR_PAPEL, 12.dp.toPx())
    drawCircle(Color(argb), 10.dp.toPx())
}

internal fun nombreColor(argb: Int): String = when (argb) {
    COLORES_TINTA[0] -> "sepia"
    COLORES_TINTA[1] -> "sangre"
    COLORES_TINTA[2] -> "azul"
    COLORES_TINTA[3], COLORES_SUBRAYADOR[1] -> "verde"
    COLORES_TINTA[4] -> "violeta"
    COLORES_TINTA[5] -> "cobre"
    COLORES_TINTA[6] -> "gris"
    COLORES_TINTA[7] -> "grafito"
    COLORES_SUBRAYADOR[0] -> "amarillo"
    COLORES_SUBRAYADOR[2] -> "celeste"
    COLORES_SUBRAYADOR[3] -> "rosa"
    COLORES_SUBRAYADOR[4] -> "naranja"
    else -> aHex(argb)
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
