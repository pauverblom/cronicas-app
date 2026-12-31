package io.github.pauverblom.cronicas.ui.cronica

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.github.pauverblom.cronicas.data.cronica.Clase
import io.github.pauverblom.cronicas.data.cronica.Hex
import io.github.pauverblom.cronicas.data.cronica.Mapa
import io.github.pauverblom.cronicas.data.cronica.conjuntos
import io.github.pauverblom.cronicas.data.cronica.distancia2
import io.github.pauverblom.cronicas.ui.theme.Tipos
import kotlin.math.roundToInt

// ── Superficies de color ──

internal val Oro = Color(0xFFF6D382)
internal val Tinta = Color(0xFF1A0F04)

/** Hexágonos seguidos de una columna. */
private class Tramo(val color: Color, val primero: Hex, val ultimo: Hex)

/**
 * Conjuntos de hexágonos, cada uno de su color, preparados para dibujarlos muchas veces: miles de hexágonos sueltos irían
 * a tirones. [linea]: el color de los bordes, por dentro de un filo oscuro; sin ella, solo el filo.
 */
internal class Mancha(partes: List<Pair<Color, List<Hex>>>, val linea: Color?) {
    private val tramos: List<Tramo> = partes.flatMap { (color, hexes) ->
        hexes.groupBy { it.k }.values.flatMap { l ->
            buildList {
                val filas = l.sortedBy { it.r }
                var desde = filas[0]
                for ((a, b) in filas.zipWithNext()) if (b.r != a.r + 1) {
                    add(Tramo(color, desde, a))
                    desde = b
                }
                add(Tramo(color, desde, filas.last()))
            }
        }
    }

    /** Los lados que dan a un hexágono de otra parte o de ninguna, de dos en dos puntos del mapa. */
    private val borde: FloatArray = buildList {
        val parteDe = HashMap<Hex, Int>()
        partes.forEachIndexed { i, (_, hexes) -> hexes.forEach { parteDe[it] = i } }
        for ((h, parte) in parteDe) for (i in PUNTAS.indices) {
            val otra = parteDe[h.vecino(i)]
            // El lado que comparten dos partes se dibuja una vez
            if (otra == parte || otra != null && otra < parte) continue
            val (ax, ay) = PUNTAS[i]
            val (bx, by) = PUNTAS[(i + 1) % PUNTAS.size]
            add(h.x + ax)
            add(h.y + ay)
            add(h.x + bx)
            add(h.y + by)
        }
    }.toFloatArray()

    private val x0 = partes.minOf { (_, l) -> l.minOf { it.x } } - 2 * Hex.RADIO
    private val y0 = partes.minOf { (_, l) -> l.minOf { it.y } } - 2 * Hex.RADIO

    private val ancho = ((partes.maxOf { (_, l) -> l.maxOf { it.x } } + 2 * Hex.RADIO - x0) * DETALLE).roundToInt()
    private val alto = ((partes.maxOf { (_, l) -> l.maxOf { it.y } } + 2 * Hex.RADIO - y0) * DETALLE).roundToInt()

    /** Solo el color. De cerca se estira, y los bordes, que se dibujan aparte, tapan lo borroso. */
    private val relleno: List<ImageBitmap> = pintar { px, py ->
        for (t in tramos) figura(t, px, py)?.let { drawPath(it, t.color) }
    }

    /** De lejos se ven miles de lados a la vez: aquí ya van dibujados. */
    private val conBordes: List<ImageBitmap> = relleno.indices.map { i ->
        pintar(i) { px, py ->
            drawImage(relleno[i])
            bordes(px, py, DETALLE, 2.5f)
        }
    }

    private val columnas get() = (ancho + LADO - 1) / LADO
    private val filas get() = (alto + LADO - 1) / LADO

    /** En teselas, como el mapa: de una imagen grande de la que se ve un trozo, Android sube ese trozo en cada fotograma. */
    private fun pintar(que: DrawScope.(Float, Float) -> Unit): List<ImageBitmap> = (0..<columnas * filas).map { pintar(it, que) }

    /** [que] recibe el punto del mapa que cae en la esquina de la tesela. */
    private fun pintar(i: Int, que: DrawScope.(Float, Float) -> Unit): ImageBitmap = ImageBitmap(LADO, LADO).also { img ->
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), Size(LADO.toFloat(), LADO.toFloat())) {
            que(x0 + i % columnas * LADO / DETALLE, y0 + i / columnas * LADO / DETALLE)
        }
    }

    /** El contorno de los hexágonos seguidos, en la tesela que empieza en ([px], [py]); null si no la toca. */
    private fun figura(t: Tramo, px: Float, py: Float): Path? {
        val lado = LADO / DETALLE
        if (t.primero.x + Hex.RADIO < px || t.primero.x - Hex.RADIO > px + lado || t.ultimo.y + Hex.APOTEMA < py || t.primero.y - Hex.APOTEMA > py + lado) return null
        return Path().apply {
            fun punto(h: Hex, dx: Float, dy: Float) {
                val x = (h.x + dx - px) * DETALLE
                val y = (h.y + dy - py) * DETALLE
                if (isEmpty) moveTo(x, y) else lineTo(x, y)
            }
            val filas = t.primero.r..t.ultimo.r
            for (r in filas) Hex(t.primero.k, r).let { punto(it, 14f, -Hex.APOTEMA); punto(it, Hex.RADIO, 0f) }
            punto(t.ultimo, 14f, Hex.APOTEMA)
            for (r in filas.reversed()) Hex(t.primero.k, r).let { punto(it, -14f, Hex.APOTEMA); punto(it, -Hex.RADIO, 0f) }
            punto(t.primero, -14f, -Hex.APOTEMA)
            close()
        }
    }

    fun DrawScope.dibujar(cam: Camara) {
        val escala = cam.escala
        val cerca = Hex.RADIO * escala > 9.dp.toPx()
        val lado = LADO * escala / DETALLE
        val origen = cam.aPantalla(x0, y0)
        (if (cerca) relleno else conBordes).forEachIndexed { i, img ->
            // En píxeles enteros: si no, entre teselas se ve una raya
            val x = (origen.x + i % columnas * lado).roundToInt()
            val y = (origen.y + i / columnas * lado).roundToInt()
            val tam = IntSize((origen.x + (i % columnas + 1) * lado).roundToInt() - x, (origen.y + (i / columnas + 1) * lado).roundToInt() - y)
            if (x < size.width && y < size.height && x + tam.width > 0 && y + tam.height > 0)
                drawImage(img, IntOffset.Zero, IntSize(LADO, LADO), IntOffset(x, y), tam, filterQuality = FilterQuality.Medium)
        }
        if (cerca) cam.aMapa(Offset.Zero).let { bordes(it.x, it.y, escala, 3.dp.toPx()) }
    }

    /** ([px], [py]): el punto del mapa que cae en la esquina de arriba. Solo lo que se ve. */
    private fun DrawScope.bordes(px: Float, py: Float, escala: Float, grosor: Float) {
        val fx = px + size.width / escala
        val fy = py + size.height / escala
        val lados = ArrayList<Offset>()
        for (i in borde.indices step 4) {
            val x = borde[i]
            val y = borde[i + 1]
            if (x < px - 2 * Hex.RADIO || y < py - 2 * Hex.RADIO || x > fx + 2 * Hex.RADIO || y > fy + 2 * Hex.RADIO) continue
            lados += Offset((x - px) * escala, (y - py) * escala)
            lados += Offset((borde[i + 2] - px) * escala, (borde[i + 3] - py) * escala)
        }
        // Con las puntas redondas, Android dibuja cada raya como una figura aparte y va a tirones
        drawPoints(lados, PointMode.Lines, Tinta, if (linea == null) grosor * 0.7f else grosor, StrokeCap.Square)
        if (linea != null) drawPoints(lados, PointMode.Lines, linea, grosor / 2, StrokeCap.Square)
    }

    private companion object {
        /** Píxeles por unidad de las imágenes. */
        const val DETALLE = 0.25f
        const val LADO = 512
    }
}

internal fun DrawScope.mancha(cam: Camara, m: Mancha) = with(m) { dibujar(cam) }

// ── Las naciones ──

/** [centro]: lo más adentro que se puede estar, donde mejor cabe el nombre. */
internal class Nacion(val nombre: String, val hexes: List<Hex>) {
    val centro: Hex = run {
        val dentro = hexes.toHashSet()
        val x = hexes.map { it.x }.average().toFloat()
        val y = hexes.map { it.y }.average().toFloat()
        // Se van quitando capas desde el borde hasta que no queda nada
        var quedan: Set<Hex> = dentro
        while (true) {
            val siguiente = quedan.filterTo(HashSet()) { h -> (0..5).all { h.vecino(it) in quedan } }
            if (siguiente.isEmpty()) break
            quedan = siguiente
        }
        quedan.minBy { distancia2(it.x, it.y, x, y) }
    }
}

/** Todo lo que hace falta para ver un mapa por naciones. Tarda en prepararse. */
internal class Naciones(mapa: Mapa) {
    /** De la mayor a la menor. */
    val todas: List<Nacion> = conjuntos(mapa).filter { it.clase == Clase.REINO }.map { Nacion(it.nombre, it.hexes) }
    val mancha: Mancha = Mancha(colorear(todas).map { (n, color) -> color.copy(alpha = 0.62f) to n.hexes }, null)

    fun medir(medidor: TextMeasurer): Map<String, TextLayoutResult> = todas.associate {
        it.nombre to medidor.measure(
            it.nombre, Tipos.etiquetaCaps.copy(
                letterSpacing = TextUnit.Unspecified, color = Color.White, textAlign = TextAlign.Center, shadow = Shadow(Color.Black, blurRadius = 8f)
            ), constraints = Constraints(maxWidth = (medidor.measure("Praderas de los", Tipos.etiquetaCaps).size.width))
        )
    }
}

private val COLORES = listOf(
    0xFFC0392B, 0xFF2E86C1, 0xFFD4AC0D, 0xFF7D3C98, 0xFF239B56, 0xFFCA6F1E,
    0xFF148F9C, 0xFFC2478A, 0xFF7E8B1F, 0xFF4A5FB8, 0xFF8D5B3A, 0xFF6C7A89
).map { Color(it) }

/** Dos naciones vecinas nunca comparten color, y las que lo repiten quedan lo más lejos posible. */
internal fun colorear(naciones: List<Nacion>): List<Pair<Nacion, Color>> {
    val duena = HashMap<Hex, Nacion>()
    for (n in naciones) for (h in n.hexes) duena[h] = n
    val color = LinkedHashMap<Nacion, Color>()
    for (n in naciones) {
        val vecinas = n.hexes.flatMap { h -> (0..5).mapNotNull { duena[h.vecino(it)] } }.toSet() - n
        val vetados = vecinas.mapNotNull { color[it] }.toSet()
        color[n] = COLORES.filter { it !in vetados }.maxBy { c ->
            color.filterValues { it == c }.keys.minOfOrNull { distancia2(it.centro.x, it.centro.y, n.centro.x, n.centro.y) } ?: Float.MAX_VALUE
        }
    }
    return color.toList()
}

/** Los nombres que caben sin pisarse, primero los de las naciones mayores; al acercarse van saliendo los demás. */
internal fun DrawScope.rotulos(cam: Camara, naciones: Naciones, nombres: Map<String, TextLayoutResult>, escudos: Map<String, ImageBitmap>) {
    val ocupado = mutableListOf<Rect>()
    val hueco = 4.dp.toPx()
    for (n in naciones.todas) {
        val texto = nombres[n.nombre] ?: continue
        val c = cam.aPantalla(n.centro.x, n.centro.y)
        val ancho = texto.size.width.toFloat()
        val alto = texto.size.height.toFloat()
        val escudo = escudos[n.nombre]
        val altoEscudo = 40.dp.toPx()
        val conEscudo = Rect(c.x - ancho / 2, c.y - (alto + altoEscudo + hueco) / 2, c.x + ancho / 2, c.y + (alto + altoEscudo + hueco) / 2)
        val solo = Rect(c.x - ancho / 2, c.y - alto / 2, c.x + ancho / 2, c.y + alto / 2)
        // Una nación mucho menor que su nombre no se sabría cuál es
        if (n.hexes.size * Hex.ANCHO * 2 * Hex.APOTEMA * cam.escala * cam.escala < ancho * alto) continue
        val sitio = listOfNotNull(conEscudo.takeIf { escudo != null }, solo).firstOrNull { s -> ocupado.none { it.overlaps(s.inflate(hueco)) } } ?: continue
        ocupado += sitio
        if (sitio.right < 0 || sitio.bottom < 0 || sitio.left > size.width || sitio.top > size.height) continue
        if (escudo != null && sitio === conEscudo) {
            val w = altoEscudo * escudo.width / escudo.height
            drawImage(
                escudo, IntOffset.Zero, IntSize(escudo.width, escudo.height), IntOffset((c.x - w / 2).roundToInt(), sitio.top.roundToInt()),
                IntSize(w.roundToInt(), altoEscudo.roundToInt()), filterQuality = FilterQuality.High
            )
        }
        drawText(texto, topLeft = Offset(sitio.left, sitio.bottom - alto))
    }
}
