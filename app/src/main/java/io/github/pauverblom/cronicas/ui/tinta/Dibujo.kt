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
import io.github.pauverblom.cronicas.data.colocadas
import io.github.pauverblom.cronicas.data.listaImagenes
import io.github.pauverblom.cronicas.ui.hud.formaCortada
import io.github.pauverblom.cronicas.ui.plataforma.mallasDisponibles
import kotlin.math.sqrt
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
                if (trazo.curvas == 0) drawCircle(color.copy(alpha = ALFA_SUBRAYADOR), trazo.grosor / 2, Offset(trazo.curva[0], trazo.curva[1]))
                else drawPath(centro, color.copy(alpha = ALFA_SUBRAYADOR), style = Stroke(trazo.grosor, cap = StrokeCap.Round, join = StrokeJoin.Round))
            Util.PLUMA -> drawPath(borde, color)
            Util.LAPIZ -> if (conGrano(trazo.grosor, escala)) toques.pintar(drawContext.canvas) else drawPath(borde, color.copy(alpha = ALFA_LAPIZ_LISO))
        }
    }
}

internal const val ALFA_SUBRAYADOR = 0.38f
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
internal fun DrawScope.pintarFondo(papel: Papel, imagenes: List<ImagenNota>, pintores: Map<String, Painter?>, alto: Float, visible: Rect) {
    drawRect(COLOR_PAPEL, Offset.Zero, Size(ANCHO_PAGINA, alto))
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

/** Lo de arriba de la página de una nota, para su tarjeta. */
@Composable
internal fun MiniaturaPagina(nota: Nota, almacen: AlmacenImagenes, modifier: Modifier = Modifier) {
    val imagenes = remember(nota.imagenes) { nota.listaImagenes.colocadas() }
    val tinta = remember(nota.trazos) { Tinta.leer(nota.trazos) ?: Tinta() }
    val trazos = remember(tinta) { tinta.trazos.map(::TrazoPintado) }
    val pintores = rememberPintores(imagenes, almacen, 800)
    val alto = maxOf(imagenes.maxOfOrNull { it.limites[3] } ?: 0f, tinta.fondo + 30f).coerceIn(200f, 620f)
    Canvas(modifier.fillMaxWidth().aspectRatio(ANCHO_PAGINA / alto).clip(formaCortada(6.dp))) {
        val e = size.width / ANCHO_PAGINA
        val visible = Rect(0f, 0f, ANCHO_PAGINA, alto)
        scale(e, e, Offset.Zero) {
            pintarFondo(tinta.papel, imagenes, pintores, alto, visible)
            pintarTrazos(trazos, visible, e)
        }
    }
}
