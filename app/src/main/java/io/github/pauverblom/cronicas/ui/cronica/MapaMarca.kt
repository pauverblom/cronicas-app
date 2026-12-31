package io.github.pauverblom.cronicas.ui.cronica

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.pauverblom.cronicas.data.cronica.Clase
import io.github.pauverblom.cronicas.data.cronica.Conjunto
import io.github.pauverblom.cronicas.data.cronica.ESCUDOS
import io.github.pauverblom.cronicas.data.cronica.Hex
import io.github.pauverblom.cronicas.data.cronica.Mapa
import io.github.pauverblom.cronicas.data.cronica.Relato
import io.github.pauverblom.cronicas.data.cronica.distancia2
import io.github.pauverblom.cronicas.data.cronica.existe
import io.github.pauverblom.cronicas.ui.common.animacionesActivas
import io.github.pauverblom.cronicas.ui.plataforma.ahora
import io.github.pauverblom.cronicas.ui.plataforma.rememberLectorMapa
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Paleta
import io.github.pauverblom.cronicas.ui.theme.Tipos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

// ── La cámara ──

/** Qué parte de [mapa] se ve. [x] e [y] son el punto del mapa que queda en el centro; [escala], píxeles por unidad. */
class Camara(val mapa: Mapa) {
    var x by mutableFloatStateOf(mapa.ancho / 2)
        private set
    var y by mutableFloatStateOf(mapa.alto / 2)
        private set
    var escala by mutableFloatStateOf(0f)
        private set
    var tamano by mutableStateOf(IntSize.Zero)
        private set

    /** Píxeles de abajo que tapa el panel: lo que se busca se centra en lo que queda libre. */
    var tapado by mutableFloatStateOf(0f)

    /** Ya se ha colocado la primera vez; después se queda donde la deje el usuario. */
    var colocada = false
        private set

    private var densidad = 1f
    private var tarea: Job? = null

    private val minima: Float
        get() {
            val ancho = tamano.width / mapa.ancho
            val alto = tamano.height / mapa.alto
            // El mapa entero; en un móvil de pie sería una tira muy fina, y se queda a la mitad de llenarlo
            return maxOf(minOf(ancho, alto), maxOf(ancho, alto) / 2)
        }
    private val maxima: Float get() = 1.5f * densidad

    fun medir(t: IntSize, d: Float) {
        tamano = t
        densidad = d
        if (colocada) poner(x, y, escala)
    }

    /** Va a ocupar el sitio de [otra], así que mide lo mismo. */
    fun medirComo(otra: Camara) {
        medir(otra.tamano, otra.densidad)
        tapado = otra.tapado
    }

    fun aPantalla(mx: Float, my: Float) = Offset((mx - x) * escala + tamano.width / 2f, (my - y) * escala + tamano.height / 2f)
    fun aMapa(p: Offset) = Offset((p.x - tamano.width / 2f) / escala + x, (p.y - tamano.height / 2f) / escala + y)

    private fun poner(nx: Float, ny: Float, e: Float) {
        escala = e.coerceIn(minima, maxOf(minima, maxima))
        val medioX = tamano.width / 2f / escala
        val medioY = tamano.height / 2f / escala
        x = if (medioX * 2 >= mapa.ancho) mapa.ancho / 2 else nx.coerceIn(medioX, mapa.ancho - medioX)
        val abajo = tapado / escala
        y = if (medioY * 2 >= mapa.alto + abajo) mapa.alto / 2 else ny.coerceIn(minOf(medioY, mapa.alto / 2), maxOf(mapa.alto - medioY + abajo, mapa.alto / 2))
    }

    /** Arrastra [pan] píxeles y amplía [zoom] veces sin que se mueva lo que hay en [centro]. */
    fun mover(centro: Offset, pan: Offset, zoom: Float) {
        val antes = aMapa(centro)
        val e = (escala * zoom).coerceIn(minima, maxOf(minima, maxima))
        poner(antes.x - (centro.x + pan.x - tamano.width / 2f) / e, antes.y - (centro.y + pan.y - tamano.height / 2f) / e, e)
    }

    fun parar() {
        tarea?.cancel()
    }

    /** Si el panel tapa este sitio, lo saca de debajo. */
    fun destapar(scope: CoroutineScope, h: Hex, anima: Boolean) {
        val margen = 32 * densidad
        if (tarea?.isActive != true && aPantalla(h.x, h.y).y !in margen..tamano.height - tapado - margen) volar(scope, h.x, h.y, anima = anima)
    }

    /** Se desplaza hasta dejar el punto en el centro de lo que no tapa el panel. */
    fun volar(scope: CoroutineScope, mx: Float, my: Float, e: Float = escala, anima: Boolean = true) {
        parar()
        if (escala == 0f) return
        val fin = e.coerceIn(minima, maxOf(minima, maxima))
        val (x0, y0, e0) = Triple(x, y, escala)
        tarea = scope.launch {
            // Lo que tapa el panel puede cambiar durante el vuelo, según se abre
            fun paso(t: Float) {
                val es = exp(ln(e0) + (ln(fin) - ln(e0)) * t)
                // El centro avanza según la escala: si no, al ampliar lo buscado se saldría antes de llegar
                val u = if (abs(fin - e0) < 0.001f) t else ((1 / e0 - 1 / es) / (1 / e0 - 1 / fin))
                poner(x0 + (mx - x0) * u, y0 + (my + tapado / 2 / fin - y0) * u, es)
            }
            if (anima) Animatable(0f).animateTo(1f, tween(550, easing = FastOutSlowInEasing)) { paso(value) } else paso(1f)
        }
    }

    fun ampliar(scope: CoroutineScope, veces: Float, anima: Boolean, centro: Offset? = null) {
        val c = aMapa(centro ?: Offset(tamano.width / 2f, (tamano.height - tapado) / 2f))
        val e = (escala * veces).coerceIn(minima, maxOf(minima, maxima))
        parar()
        val e0 = escala
        val (x0, y0) = x to y
        tarea = scope.launch {
            fun paso(t: Float) {
                val es = exp(ln(e0) + (ln(e) - ln(e0)) * t)
                poner(c.x + (x0 - c.x) * e0 / es, c.y + (y0 - c.y) * e0 / es, es)
            }
            if (anima) Animatable(0f).animateTo(1f, tween(260)) { paso(value) } else paso(1f)
        }
    }

    fun lanzar(scope: CoroutineScope, velocidad: Offset) {
        if (velocidad.getDistance() < 80f * densidad) return
        tarea = scope.launch {
            var antes = 0f
            AnimationState(0f, 1f).animateDecay(exponentialDecay(1.6f)) {
                val d = value - antes
                antes = value
                mover(Offset.Zero, velocidad * d, 1f)
            }
        }
    }

    /** Encuadra estos hexágonos. */
    fun encuadrar(hexes: List<Hex>) {
        if (tamano == IntSize.Zero) return
        colocada = true
        // Sin nada que encuadrar, la Marca del Este; los demás mapas, enteros
        if (hexes.isEmpty()) return if (mapa == Mapa.MARCA) poner(4400f, 2850f, 0.35f * densidad) else poner(mapa.ancho / 2, mapa.alto / 2, 0f)
        val (x0, x1) = hexes.minOf { it.x } to hexes.maxOf { it.x }
        val (y0, y1) = hexes.minOf { it.y } to hexes.maxOf { it.y }
        val e = minOf(tamano.width / (x1 - x0 + 700f), tamano.height / (y1 - y0 + 700f), 0.6f * densidad)
        poner((x0 + x1) / 2, (y0 + y1) / 2, e)
    }
}

// ── Las teselas ──

private const val LADO_TESELA = 512
private const val MAX_TESELAS = 80

private data class Tesela(val mapa: Mapa, val nivel: Int, val col: Int, val fila: Int) {
    val archivo: String get() = mapa.teselas + if (nivel == 0) "0" else "${nivel}_${col}_$fila"
    val detalle: Float get() = mapa.detalle[nivel]
    val lado: Float get() = LADO_TESELA / detalle
}

private fun entera(mapa: Mapa) = Tesela(mapa, 0, 0, 0)

private fun visibles(cam: Camara): Set<Tesela> {
    if (cam.escala == 0f) return emptySet()
    val entera = entera(cam.mapa)
    // Ampliar un poco un nivel no se nota, y ahorra bajar el siguiente
    val nivel = cam.mapa.detalle.indexOfFirst { cam.escala <= it * 1.2f }.let { if (it < 0) cam.mapa.detalle.lastIndex else it }
    if (nivel == 0) return setOf(entera)
    val lado = LADO_TESELA / cam.mapa.detalle[nivel]
    val a = cam.aMapa(Offset.Zero)
    val b = cam.aMapa(Offset(cam.tamano.width.toFloat(), cam.tamano.height.toFloat()))
    fun rango(desde: Float, hasta: Float, total: Float) =
        (desde.coerceAtLeast(0f) / lado).toInt()..(hasta.coerceAtMost(total - 2f) / lado).toInt()
    return rango(a.x, b.x, cam.mapa.ancho).flatMap { c ->
        rango(a.y, b.y, cam.mapa.alto).map { Tesela(cam.mapa, nivel, c, it) }
    }.toSet() + entera
}

private fun DrawScope.tesela(cam: Camara, t: Tesela, imagen: ImageBitmap) {
    val a = cam.aPantalla(t.col * t.lado, t.fila * t.lado)
    val b = if (t.nivel == 0) cam.aPantalla(t.mapa.ancho, t.mapa.alto)
    else cam.aPantalla(t.col * t.lado + imagen.width / t.detalle, t.fila * t.lado + imagen.height / t.detalle)
    // En píxeles enteros: si no, entre teselas se ve una raya
    val desde = IntOffset(a.x.roundToInt(), a.y.roundToInt())
    val tam = IntSize(b.x.roundToInt() - desde.x, b.y.roundToInt() - desde.y)
    drawImage(imagen, IntOffset.Zero, IntSize(imagen.width, imagen.height), desde, tam, filterQuality = FilterQuality.Medium)
}

// ── Las marcas ──

/** Las historias que a esta escala caen en el mismo sitio de la pantalla. */
private class Marcador(val x: Float, val y: Float, val hexes: List<Hex>, val colores: List<Color>, val cuantas: Int)

private fun agrupar(relatos: List<Relato>, colores: Map<String, Int>, separacion: Float): List<Marcador> {
    val grupos = mutableListOf<MutableList<Relato>>()
    for (r in relatos) {
        val cerca = grupos.firstOrNull { g -> distancia2(g[0].hex.x, g[0].hex.y, r.hex.x, r.hex.y) < separacion * separacion }
        if (cerca != null) cerca += r else grupos += mutableListOf(r)
    }
    return grupos.map { g ->
        val hexes = g.map { it.hex }.distinct()
        Marcador(
            hexes.map { it.x }.average().toFloat(), hexes.map { it.y }.average().toFloat(), hexes,
            g.map { it.campana }.distinct().map { Color(colores[it] ?: 0xFF8A8F99.toInt()) }, g.size
        )
    }
}

private const val RADIO_MARCA = 15

private fun DrawScope.marca(cam: Camara, m: Marcador, elegida: Boolean, c: Paleta, medidor: TextMeasurer) {
    val centro = cam.aPantalla(m.x, m.y)
    val radio = (if (elegida) RADIO_MARCA + 4 else RADIO_MARCA).dp.toPx()
    if (centro.x < -radio || centro.y < -radio || centro.x > size.width + radio || centro.y > size.height + radio) return
    drawCircle(Color.Black.copy(alpha = 0.35f), radio + 3.dp.toPx(), centro + Offset(0f, 2.dp.toPx()))
    val porcion = 360f / m.colores.size
    m.colores.forEachIndexed { i, color ->
        drawArc(color, -90f + porcion * i, porcion, true, centro - Offset(radio, radio), Size(radio * 2, radio * 2))
    }
    // Un filo oscuro y el metal por fuera: se distingue sobre el mapa sea del color que sea la campaña
    drawCircle(Color(0xFF1A0F04), radio, centro, style = Stroke(4.dp.toPx()))
    drawCircle(if (elegida) c.metalAlto else c.metalMedio, radio, centro, style = Stroke(2.dp.toPx()))
    val claro = m.colores.map { it.luminance() }.average() > 0.4
    val texto = medidor.measure(m.cuantas.toString(), Tipos.etiquetaCaps.copy(letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified, color = if (claro) Color(0xFF1A0F04) else Color.White))
    drawText(texto, topLeft = centro - Offset(texto.size.width / 2f, texto.size.height / 2f))
}

internal val PUNTAS = listOf(Hex.RADIO to 0f, 14f to Hex.APOTEMA, -14f to Hex.APOTEMA, -Hex.RADIO to 0f, -14f to -Hex.APOTEMA, 14f to -Hex.APOTEMA)

private fun hexagono(cam: Camara, h: Hex): Path = Path().apply {
    PUNTAS.forEachIndexed { i, (dx, dy) ->
        val p = cam.aPantalla(h.x + dx, h.y + dy)
        if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
    }
    close()
}

// ── Lo resaltado ──

/** Un sitio: el hexágono, o un aro que se vea bien desde lejos. */
private fun DrawScope.aro(cam: Camara, h: Hex) {
    val centro = cam.aPantalla(h.x, h.y)
    val radio = maxOf(Hex.RADIO * cam.escala, 8.dp.toPx())
    if (centro.x < -radio || centro.y < -radio || centro.x > size.width + radio || centro.y > size.height + radio) return
    drawCircle(Oro.copy(alpha = 0.35f), radio, centro)
    drawCircle(Tinta, radio, centro, style = Stroke(5.dp.toPx()))
    drawCircle(Oro, radio, centro, style = Stroke(2.5.dp.toPx()))
}

// ── El mapa ──

/**
 * El mapa de [camara] con sus historias. Se arrastra, se amplía con dos dedos, con la rueda o tocando dos veces. Las marcas se juntan
 * al alejarse; tocar una que reúne varios sitios se acerca a ellos.
 *
 * [relatos], en orden: si son de una sola campaña, una línea une los sitios por los que ha pasado. [resaltado]: lo que se
 * ha buscado por tipo. [naciones]: pinta cada reino de un color, con su nombre y su escudo.
 */
@Composable
fun MapaMarca(
    camara: Camara,
    relatos: List<Relato>,
    colores: Map<String, Int>,
    elegido: Hex?,
    resaltado: Conjunto?,
    naciones: Boolean,
    onHex: (Hex) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Marca.colores
    val scope = rememberCoroutineScope()
    val densidad = LocalDensity.current
    val anima = animacionesActivas()
    val medidor = rememberTextMeasurer()
    val leer = rememberLectorMapa()
    val teselas = remember { mutableStateMapOf<Tesela, ImageBitmap>() }
    LaunchedEffect(Unit) {
        snapshotFlow { visibles(camara) }.collectLatest { hacen ->
            val sobran = teselas.keys.filter { it !in hacen }
            if (teselas.size > MAX_TESELAS) sobran.take(teselas.size - MAX_TESELAS).forEach(teselas::remove)
            // La entera primero, y luego del centro hacia fuera
            val faltan = hacen.filter { it !in teselas }.sortedBy {
                if (it.nivel == 0) -1f else distancia2((it.col + 0.5f) * it.lado, (it.fila + 0.5f) * it.lado, camara.x, camara.y)
            }
            for (t in faltan) leer(t.archivo)?.let { teselas[t] = it }
        }
    }

    // Las marcas se reagrupan a saltos de escala, no en cada fotograma
    val salto by remember { derivedStateOf { if (camara.escala == 0f) 0 else (ln(camara.escala) * 4).roundToInt() } }
    val marcadores = remember(relatos, colores, salto, densidad.density) {
        agrupar(relatos, colores, 34 * densidad.density / exp(salto / 4f))
    }
    val ruta = remember(relatos) { if (relatos.distinctBy { it.campana }.size == 1) relatos.map { it.hex } else emptyList() }

    val mancha = remember(resaltado) { resaltado?.takeIf { it.clase != Clase.SITIO }?.let { Mancha(listOf(Oro.copy(alpha = 0.3f) to it.hexes), Oro) } }
    // Se preparan fuera del hilo de la pantalla la primera vez que se ven
    val vista by produceState<Naciones?>(null, naciones) { value = if (naciones) withContext(Dispatchers.Default) { Naciones(camara.mapa) } else null }
    val escudos = remember { mutableStateMapOf<String, ImageBitmap>() }
    LaunchedEffect(naciones) { if (naciones && camara.mapa == Mapa.MARCA) for ((reino, archivo) in ESCUDOS) if (reino !in escudos) leer("escudo_$archivo")?.let { escudos[reino] = it } }
    val nombres = remember(vista, medidor) { vista?.medir(medidor).orEmpty() }

    val tocar by rememberUpdatedState { p: Offset ->
        val radio = 24 * densidad.density
        val m = marcadores.minByOrNull { (camara.aPantalla(it.x, it.y) - p).getDistance() }
            ?.takeIf { (camara.aPantalla(it.x, it.y) - p).getDistance() < radio }
        val punto = camara.aMapa(p)
        when {
            m != null && m.hexes.size == 1 -> onHex(m.hexes[0])
            m != null -> camara.volar(scope, m.x, m.y, camara.escala * 2.5f, anima)
            !camara.mapa.contiene(punto.x, punto.y) || !Hex.en(punto.x, punto.y, camara.mapa).existe -> Unit
            // Tan de lejos no se acierta con un hexágono: primero se acerca
            Hex.RADIO * camara.escala < 7 * densidad.density -> camara.volar(scope, punto.x, punto.y, 0.45f * densidad.density, anima)
            else -> onHex(Hex.en(punto.x, punto.y, camara.mapa))
        }
    }

    Canvas(
        modifier
            .clipToBounds()
            .semantics { contentDescription = "Mapa de ${camara.mapa.nombre} con ${relatos.size} historias. También están en la lista." }
            .onSizeChanged {
                camara.medir(it, densidad.density)
                if (!camara.colocada) camara.encuadrar(resaltado?.hexes ?: relatos.map { r -> r.hex })
            }
            .pointerInput(camara) {
                var ultimoToque = 0L
                var ultimoSitio = Offset.Zero
                awaitEachGesture {
                    val abajo = awaitFirstDown(requireUnconsumed = false)
                    camara.parar()
                    val velocidad = VelocityTracker()
                    var movido = false
                    var cancelado = false
                    var unDedo = true
                    var recorrido = Offset.Zero
                    var zoomTotal = 1f
                    do {
                        val e = awaitPointerEvent()
                        // El sistema se queda el gesto (volver deslizando desde el borde): llega como un levantar ya consumido
                        if (e.changes.any { !it.pressed && it.isConsumed }) cancelado = true
                        val zoom = e.calculateZoom()
                        val pan = e.calculatePan()
                        if (e.changes.count { it.pressed } > 1) unDedo = false
                        if (!movido) {
                            recorrido += pan
                            zoomTotal *= zoom
                            movido = recorrido.getDistance() > viewConfiguration.touchSlop ||
                                abs(1 - zoomTotal) * e.calculateCentroidSize(useCurrent = false) > viewConfiguration.touchSlop
                        }
                        if (movido) {
                            val centro = e.calculateCentroid(useCurrent = false)
                            if (centro != Offset.Unspecified) camara.mover(centro, pan, zoom)
                            e.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                        e.changes.firstOrNull { it.id == abajo.id }?.let { velocidad.addPosition(it.uptimeMillis, it.position) }
                    } while (e.changes.any { it.pressed })
                    when {
                        cancelado -> Unit
                        movido -> if (unDedo && anima) velocidad.calculateVelocity().let { camara.lanzar(scope, Offset(it.x, it.y)) }
                        !unDedo -> Unit
                        // El primer toque elige sin esperar a ver si hay un segundo
                        ahora() - ultimoToque < 300 && (abajo.position - ultimoSitio).getDistance() < 40.dp.toPx() -> {
                            ultimoToque = 0
                            camara.ampliar(scope, 2f, anima, abajo.position)
                        }
                        else -> {
                            ultimoToque = ahora()
                            ultimoSitio = abajo.position
                            tocar(abajo.position)
                        }
                    }
                }
            }
            .pointerInput(camara) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        if (e.type != PointerEventType.Scroll) continue
                        val p = e.changes.first()
                        val dy = p.scrollDelta.y
                        // Según el navegador, una muesca de la rueda es 1 o son 100
                        val paso = (if (abs(dy) < 4f) dy * 0.12f else dy * 0.002f).coerceIn(-0.3f, 0.3f)
                        camara.parar()
                        camara.mover(p.position, Offset.Zero, 2f.pow(-paso * 1.6f))
                        p.consume()
                    }
                }
            }
    ) {
        if (camara.escala == 0f) return@Canvas
        // Debajo, lo borroso: así no quedan huecos mientras llega el detalle
        val hacen = visibles(camara)
        entera(camara.mapa).let { t -> teselas[t]?.let { tesela(camara, t, it) } }
        for (t in hacen) if (t.nivel > 0) teselas[t]?.let { tesela(camara, t, it) }

        vista?.let {
            mancha(camara, it.mancha)
            rotulos(camara, it, nombres, escudos)
        }
        if (mancha != null) mancha(camara, mancha) else resaltado?.hexes?.forEach { aro(camara, it) }

        val radioHex = Hex.RADIO * camara.escala
        if (radioHex > 9.dp.toPx()) {
            relatos.groupBy { it.hex }.forEach { (h, l) ->
                val camino = hexagono(camara, h)
                drawPath(camino, Color(colores[l[0].campana] ?: 0).copy(alpha = 0.45f))
                drawPath(camino, Color(0xFF1A0F04), style = Stroke(1.5.dp.toPx()))
            }
        }
        if (ruta.size > 1) {
            val linea = Path().apply {
                ruta.forEachIndexed { i, h -> camara.aPantalla(h.x, h.y).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
            }
            drawPath(linea, Color(0xB31A0F04), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(
                linea, Color(0xFFF6D382),
                style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 6.dp.toPx())))
            )
        }
        for (m in marcadores) if (elegido !in m.hexes) marca(camara, m, false, c, medidor)
        if (elegido != null) {
            val camino = hexagono(camara, elegido)
            drawPath(camino, Color(0xFF1A0F04), style = Stroke(6.dp.toPx(), join = StrokeJoin.Round))
            drawPath(camino, Color(0xFFF6D382), style = Stroke(3.dp.toPx(), join = StrokeJoin.Round))
        }
        for (m in marcadores) if (elegido != null && elegido in m.hexes) marca(camara, m, true, c, medidor)
    }
}
