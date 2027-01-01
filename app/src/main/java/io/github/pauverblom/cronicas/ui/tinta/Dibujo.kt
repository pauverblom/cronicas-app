package io.github.pauverblom.cronicas.ui.tinta

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import io.github.pauverblom.cronicas.data.ANCHO_PAGINA
import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.ImagenNota
import io.github.pauverblom.cronicas.data.Nota
import io.github.pauverblom.cronicas.data.Papel
import io.github.pauverblom.cronicas.data.Tinta
import io.github.pauverblom.cronicas.data.Trazo
import io.github.pauverblom.cronicas.data.Util
import io.github.pauverblom.cronicas.data.paginar
import io.github.pauverblom.cronicas.data.listaImagenes
import io.github.pauverblom.cronicas.ui.hud.formaCortada
import io.github.pauverblom.cronicas.ui.plataforma.mallasDisponibles
import kotlin.math.roundToInt
import kotlin.math.sqrt
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/** El papel es siempre claro, también con los temas oscuros: así la tinta se ve igual en todos los dispositivos. */
internal val COLOR_PAPEL = Color(0xFFF6EDD6)
private val COLOR_PAUTA = Color(0x338A6B3D)
private val COLOR_FALTA = Color(0x228A6B3D)
private const val PAUTA = 40f

/** Un trazo con sus formas ya calculadas: se calculan una vez, no en cada fotograma. */
internal class TrazoPintado(val trazo: Trazo) {
    private val color = Color(trazo.color)

    /** El centro del trazo, con sus curvas de Bézier tal cual. */
    private val centro: Path by lazy {
        val c = trazo.curva
        Path().apply {
            moveTo(c[0], c[1])
            for (s in 0 until trazo.curvas) {
                val i = s * 6
                cubicTo(c[i + 2], c[i + 3], c[i + 4], c[i + 5], c[i + 6], c[i + 7])
            }
        }
    }
    private val borde: Path by lazy { contorno(trazo.puntos, trazo::radio) }
    private val toques: Grafito by lazy { grafito(trazo.puntos, trazo.grosor, trazo.color) }

    fun seVe(r: Rect): Boolean = trazo.limites.let { it[0] <= r.right && it[2] >= r.left && it[1] <= r.bottom && it[3] >= r.top }

    /** [escala]: píxeles por unidad de página. */
    fun DrawScope.pintar(escala: Float) {
        when (trazo.util) {
            Util.SUBRAYADOR ->
                if (trazo.curvas == 0) drawCircle(color.copy(alpha = alfaSubrayado(trazo.color)), trazo.grosor / 2, Offset(trazo.curva[0], trazo.curva[1]))
                else drawPath(centro, color.copy(alpha = alfaSubrayado(trazo.color)), style = Stroke(trazo.grosor, cap = StrokeCap.Round, join = StrokeJoin.Round))
            Util.PLUMA -> drawPath(borde, color)
            Util.LAPIZ -> if (conGrano(trazo.grosor, escala)) toques.pintar(drawContext.canvas) else drawPath(borde, color.copy(alpha = ALFA_LAPIZ_LISO))
        }
    }
}

private val COLOR_ESPERA = Color(0xFFE9E9EC)

/** La de lo subrayado hasta la 1.2.0, cuando no se podía cambiar. Esos trazos tienen un color opaco. */
private const val ALFA_DE_ANTES = 0.38f

/**
 * La opacidad de un subrayado va en su color, en el sitio de la transparencia. Las versiones hasta la 1.2.0 no la miran
 * (lo pintan con la suya), pero la conservan. Un color opaco es de los de entonces: se ve igual que se veía.
 */
internal fun alfaSubrayado(color: Int): Float = (color ushr 24).let { if (it == 0xFF) ALFA_DE_ANTES else it / 255f }
internal fun conOpacidad(color: Int, opacidad: Float): Int = (color and 0xFFFFFF) or ((opacidad * 255).roundToInt().coerceIn(1, 254) shl 24)
internal const val ALFA_LAPIZ_LISO = 0.65f

/**
 * Si el lápiz se pinta toque a toque. Más fino que un par de píxeles no se distingue el grano, y los toques, que no
 * tienen bordes suaves, dejarían una línea a trozos: ahí, y en los Android que no saben pintarlos, va liso.
 */
internal fun conGrano(grosor: Float, escala: Float): Boolean = mallasDisponibles && grosor * escala >= 1.8f

/**
 * La silueta de un trazo de ancho variable: una cinta a los dos lados del camino [p] (x, y, presión), con un círculo en
 * los extremos y en las esquinas cerradas. Todo gira en el mismo sentido: donde se cruza consigo mismo no quedan huecos.
 */
internal fun contorno(p: FloatArray, radio: (Float) -> Float): Path {
    val forma = Path()
    val n = p.size / 3
    fun circulo(i: Int) {
        val r = radio(p[i * 3 + 2])
        forma.addArc(Rect(p[i * 3] - r, p[i * 3 + 1] - r, p[i * 3] + r, p[i * 3 + 1] + r), 0f, 360f)
        forma.close()
    }
    if (n == 0) return forma
    circulo(0)
    if (n == 1) return forma
    circulo(n - 1)
    // Dirección de cada tramo
    val dx = FloatArray(n - 1)
    val dy = FloatArray(n - 1)
    for (i in 0 until n - 1) {
        val x = p[i * 3 + 3] - p[i * 3]
        val y = p[i * 3 + 4] - p[i * 3 + 1]
        val l = sqrt(x * x + y * y)
        if (l > 1e-4f) { dx[i] = x / l; dy[i] = y / l } else if (i > 0) { dx[i] = dx[i - 1]; dy[i] = dy[i - 1] }
    }
    // Un trazo ancho en una curva cerrada se dobla sobre sí mismo, y una cinta seguida dejaría huecos: tramo a tramo no
    if (radio(1f) > 12f) {
        var ultimo = 0
        for (i in 1 until n) {
            val x = p[i * 3] - p[ultimo * 3]
            val y = p[i * 3 + 1] - p[ultimo * 3 + 1]
            val l = sqrt(x * x + y * y)
            val r0 = radio(p[ultimo * 3 + 2])
            val r1 = radio(p[i * 3 + 2])
            if (l < r1 * 0.12f && i < n - 1) continue
            if (l > 1e-4f) {
                val nx = -y / l
                val ny = x / l
                forma.moveTo(p[ultimo * 3] - nx * r0, p[ultimo * 3 + 1] - ny * r0)
                forma.lineTo(p[i * 3] - nx * r1, p[i * 3 + 1] - ny * r1)
                forma.lineTo(p[i * 3] + nx * r1, p[i * 3 + 1] + ny * r1)
                forma.lineTo(p[ultimo * 3] + nx * r0, p[ultimo * 3 + 1] + ny * r0)
                forma.close()
            }
            circulo(i)
            ultimo = i
        }
        return forma
    }
    fun cinta(a: Int, b: Int) {
        val nx = FloatArray(b - a + 1)
        val ny = FloatArray(b - a + 1)
        for (i in a..b) {
            val u = if (i > a) i - 1 else i
            val v = if (i < b) i else i - 1
            val x = dx[u] + dx[v]
            val y = dy[u] + dy[v]
            val l = sqrt(x * x + y * y).coerceAtLeast(1e-4f)
            val r = radio(p[i * 3 + 2])
            nx[i - a] = -y / l * r
            ny[i - a] = x / l * r
        }
        // Mismo sentido que los círculos (horario en pantalla): ida por la izquierda y vuelta por la derecha
        forma.moveTo(p[a * 3] - nx[0], p[a * 3 + 1] - ny[0])
        for (i in a + 1..b) forma.lineTo(p[i * 3] - nx[i - a], p[i * 3 + 1] - ny[i - a])
        for (i in b downTo a) forma.lineTo(p[i * 3] + nx[i - a], p[i * 3 + 1] + ny[i - a])
        forma.close()
    }
    var desde = 0
    for (i in 1 until n - 1) {
        // Más de unos 40° de golpe: la cinta se corta y el círculo redondea la esquina
        if (dx[i - 1] * dx[i] + dy[i - 1] * dy[i] < 0.77f) {
            cinta(desde, i)
            circulo(i)
            desde = i
        }
    }
    cinta(desde, n - 1)
    return forma
}

/** El papel y las imágenes (ya [colocadas]), en unidades de página, hasta [alto]. Solo lo que cae dentro de [visible]. */
internal fun DrawScope.pintarFondo(
    papel: Papel, imagenes: List<ImagenNota>, pintores: Map<String, Painter?>, alto: Float, visible: Rect, esPdf: Boolean = false, pdf: ImageBitmap? = null
) {
    drawRect(if (esPdf) Color.White else COLOR_PAPEL, Offset.Zero, Size(ANCHO_PAGINA, alto))
    if (esPdf) {
        // En unidades de página, que ya lleva puestas la escala: el destino se redondea a unidades enteras
        if (pdf != null) drawImage(pdf, dstSize = IntSize(ANCHO_PAGINA.toInt(), alto.roundToInt()), filterQuality = FilterQuality.Medium)
        else pintarEspera(alto)
    } else pintarPauta(papel, alto, visible)
    pintarImagenes(imagenes, pintores, visible)
}

/** Mientras no está pintada una página de PDF: renglones pálidos, para que se sepa que falta y no que está en blanco. */
private fun DrawScope.pintarEspera(alto: Float) {
    val margen = ANCHO_PAGINA * 0.1f
    var y = margen * 1.4f
    var n = 0
    while (y < alto - margen * 1.4f) {
        // Cada cinco, uno corto: el final de un párrafo
        val fin = if (n % 5 == 4) ANCHO_PAGINA * 0.55f else ANCHO_PAGINA - margen
        drawLine(COLOR_ESPERA, Offset(margen, y), Offset(fin, y), 12f, StrokeCap.Round)
        y += if (n % 5 == 4) 60f else 34f
        n++
    }
}

private fun DrawScope.pintarPauta(papel: Papel, alto: Float, visible: Rect) {
    val desde = maxOf(0f, visible.top)
    val hasta = minOf(alto, visible.bottom)
    var y = ((desde / PAUTA).toInt() + 1) * PAUTA
    while (y < hasta && papel != Papel.LISO) {
        if (papel == Papel.PUNTOS) {
            var x = PAUTA
            while (x < ANCHO_PAGINA) { drawCircle(COLOR_PAUTA, 2.2f, Offset(x, y)); x += PAUTA }
        } else drawLine(COLOR_PAUTA, Offset(0f, y), Offset(ANCHO_PAGINA, y), 1.2f)
        y += PAUTA
    }
    if (papel == Papel.CUADRICULA && hasta > desde) {
        var x = PAUTA
        while (x < ANCHO_PAGINA) { drawLine(COLOR_PAUTA, Offset(x, desde), Offset(x, hasta), 1.2f); x += PAUTA }
    }
}

private fun DrawScope.pintarImagenes(imagenes: List<ImagenNota>, pintores: Map<String, Painter?>, visible: Rect) {
    for (imagen in imagenes) {
        val s = imagen.sitio ?: continue
        val l = imagen.limites
        if (l[1] > visible.bottom || l[3] < visible.top || l[0] > visible.right || l[2] < visible.left) continue
        val medida = Size(s.ancho, imagen.altoEnPagina)
        val pintor = pintores[imagen.hash]
        withTransform({
            translate(s.x - medida.width / 2, s.y - medida.height / 2)
            rotate(s.giro, Offset(medida.width / 2, medida.height / 2))
        }) {
            if (pintor != null) with(pintor) { draw(medida) } else drawRect(COLOR_FALTA, Offset.Zero, medida)
        }
    }
}

/** Los trazos: el subrayador siempre por debajo de lo escrito. */
internal fun DrawScope.pintarTrazos(trazos: List<TrazoPintado>, visible: Rect, escala: Float) {
    for (debajo in listOf(true, false)) {
        for (t in trazos) if ((t.trazo.util == Util.SUBRAYADOR) == debajo && t.seVe(visible)) with(t) { pintar(escala) }
    }
}

/** La marca de una notita, centrada en [p]: un papelito con la esquina doblada. */
internal fun DrawScope.pintarNotita(p: Offset, lado: Float) {
    val a = p - Offset(lado / 2, lado / 2)
    val doblez = lado * 0.32f
    val papel = Path().apply {
        moveTo(a.x, a.y); lineTo(a.x + lado, a.y); lineTo(a.x + lado, a.y + lado - doblez); lineTo(a.x + lado - doblez, a.y + lado); lineTo(a.x, a.y + lado); close()
    }
    drawPath(papel, Color(0xFFFFD54A))
    drawPath(papel, Color(0xFF7A5A12), style = Stroke(lado * 0.07f, join = StrokeJoin.Round))
    drawPath(Path().apply {
        moveTo(a.x + lado, a.y + lado - doblez); lineTo(a.x + lado - doblez, a.y + lado - doblez); lineTo(a.x + lado - doblez, a.y + lado); close()
    }, Color(0xFFC9972A))
    for (k in 1..2) drawLine(Color(0xFF7A5A12), a + Offset(lado * 0.2f, lado * 0.25f * k), a + Offset(lado * (1f - 0.2f * k), lado * 0.25f * k), lado * 0.07f)
}

/** Lo que pinta cada imagen, por su hash; null mientras no está (aún no ha llegado a este dispositivo o se está abriendo). */
@Composable
internal fun rememberPintores(imagenes: List<ImagenNota>, almacen: AlmacenImagenes, lado: Int): Map<String, Painter?> {
    val cambios by almacen.cambios.collectAsState()
    val contexto = LocalPlatformContext.current
    return imagenes.map { it.hash }.distinct().associateWith { hash ->
        key(hash) {
            val bytes by produceState<ByteArray?>(null, hash, cambios) { if (value == null) value = runCatching { almacen.leer(hash) }.getOrNull() }
            bytes?.let { b ->
                val pintor = rememberAsyncImagePainter(remember(b, lado) { ImageRequest.Builder(contexto).data(b).size(lado).build() })
                val estado by pintor.state.collectAsState()
                pintor.takeIf { estado is AsyncImagePainter.State.Success }
            }
        }
    }
}

/** Lo de arriba de la primera página de una nota, para su tarjeta. */
@Composable
internal fun MiniaturaPagina(nota: Nota, almacen: AlmacenImagenes, modifier: Modifier = Modifier) {
    val tinta = remember(nota.trazos) { Tinta.leer(nota.trazos) ?: Tinta() }
    val hoja = remember(tinta, nota.imagenes) { paginar(tinta, nota.listaImagenes).first() }
    val imagenes = hoja.imagenes
    val trazos = remember(hoja) { hoja.trazos.map(::TrazoPintado) }
    val pintores = rememberPintores(imagenes, almacen, 800)
    val alto = maxOf(imagenes.maxOfOrNull { it.limites[3] } ?: 0f, (hoja.trazos.maxOfOrNull { it.limites[3] } ?: 0f) + 30f).coerceIn(200f, 620f)
    Canvas(modifier.fillMaxWidth().aspectRatio(ANCHO_PAGINA / alto).clip(formaCortada(6.dp))) {
        val e = size.width / ANCHO_PAGINA
        val visible = Rect(0f, 0f, ANCHO_PAGINA, alto)
        scale(e, e, Offset.Zero) {
            pintarFondo(tinta.papel, imagenes, pintores, alto, visible)
            pintarTrazos(trazos, visible, e)
        }
        for (n in hoja.notitas) pintarNotita(Offset(n.x, n.y) * e, 16.dp.toPx())
    }
}
