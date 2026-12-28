package io.github.pauverblom.cronicas.ui.common

import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import io.github.pauverblom.cronicas.ui.plataforma.anchoVentanaDp

/** Ventana de ordenador (o tablet tumbada): hay sitio para repartir la pantalla en columnas y tarjetas grandes. */
const val ANCHO_AMPLIA = 1000

@Composable
fun esAmplia(): Boolean = anchoVentanaDp() >= ANCHO_AMPLIA

/**
 * En cuántas columnas repartir [cuantos] elementos cuando caben [caben] en una fila, para que las filas queden
 * parejas: nueve elementos donde caben siete van en dos filas de cinco y cuatro, no de siete y dos.
 */
fun columnasParejas(cuantos: Int, caben: Int): Int {
    if (cuantos <= 0 || caben <= 1) return 1
    val filas = (cuantos + caben - 1) / caben
    return (cuantos + filas - 1) / filas
}

/** Reparto de tarjetas grandes en una ventana ancha: cuántas por fila y cuánto margen a cada lado para centrarlas. */
class RejillaGrande(val columnas: Int, val lado: Dp)

/** Para [cuantas] tarjetas en la fila más llena: crecen hasta [maximo] y, si aun así sobra sitio, quedan centradas. */
fun rejillaGrande(ancho: Dp, cuantas: Int, minimo: Dp = 300.dp, maximo: Dp = 420.dp, hueco: Dp = 16.dp, borde: Dp = 32.dp): RejillaGrande {
    val util = ancho - borde * 2
    val columnas = columnasParejas(cuantas, ((util + hueco) / (minimo + hueco)).toInt())
    val celda = min(maximo, (util - hueco * (columnas - 1)) / columnas)
    return RejillaGrande(columnas, (ancho - celda * columnas - hueco * (columnas - 1)) / 2)
}

/** Un campo que en [RejillaCampos] ocupa las dos columnas: los textos largos. */
fun Modifier.dosColumnas(): Modifier = layoutId(DosColumnas)

private object DosColumnas

/** Los campos de un formulario largo: uno debajo de otro, o de dos en dos si hay ancho. */
@Composable
fun RejillaCampos(modifier: Modifier = Modifier, contenido: @Composable () -> Unit) {
    Layout(contenido, modifier.fillMaxWidth()) { medibles, limites ->
        val hueco = 12.dp.roundToPx()
        val entre = 20.dp.roundToPx()
        val ancho = limites.maxWidth
        val enDos = ancho >= 520.dp.roundToPx()
        val media = (ancho - entre) / 2
        class Puesto(val pieza: Placeable, val x: Int, val y: Int)
        val puestos = mutableListOf<Puesto>()
        var y = 0
        var altoFila = 0
        var segunda = false
        for (m in medibles) {
            val entera = !enDos || m.layoutId === DosColumnas
            val pieza = m.measure(Constraints(maxWidth = if (entera) ancho else media))
            if (entera || !segunda) {
                if (altoFila > 0) y += altoFila + hueco
                altoFila = pieza.height
                puestos += Puesto(pieza, 0, y)
                segunda = !entera
            } else {
                altoFila = maxOf(altoFila, pieza.height)
                puestos += Puesto(pieza, media + entre, y)
                segunda = false
            }
        }
        layout(ancho, y + altoFila) { puestos.forEach { it.pieza.place(it.x, it.y) } }
    }
}
