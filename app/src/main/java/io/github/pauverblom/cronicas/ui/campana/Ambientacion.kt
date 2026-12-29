package io.github.pauverblom.cronicas.ui.campana

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.pauverblom.cronicas.data.campana.Ambiente
import io.github.pauverblom.cronicas.ui.common.animacionesActivas
import io.github.pauverblom.cronicas.ui.theme.Tipos
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

/*
 * Los efectos de las ambientaciones ([Ambiente]). Cada uno tiene dos capas: un fondo, detrás de las ventanas, donde va lo
 * intenso, y un frente, encima de todo, que solo se nota en los bordes para que la ficha se siga leyendo.
 *
 * Todo sale de fórmulas del tiempo, sin estado: el movimiento no recompone nada, y sin animaciones queda un dibujo quieto.
 */

private const val TAU = (2 * PI).toFloat()

/** Un número fijo entre 0 y 1 para el elemento [i] y su propiedad [n]. */
private fun azar(i: Int, n: Int): Float {
    val v = sin(i * 127.1 + n * 311.7) * 43758.5453
    return (v - floor(v)).toFloat()
}

private fun frac(v: Float) = v - floor(v)

/** Mancha blanca de bordes suaves. Se tiñe y se estira: mucho más barato que un degradado nuevo por partícula. */
private val Mancha: ImageBitmap by lazy {
    val n = 64
    val r = n / 2f
    ImageBitmap(n, n).also {
        val pintura = Paint().apply {
            shader = RadialGradientShader(
                Offset(r, r), r,
                listOf(Color.White, Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0f)),
                listOf(0f, 0.3f, 0.65f, 1f)
            )
        }
        androidx.compose.ui.graphics.Canvas(it).drawRect(Rect(0f, 0f, n.toFloat(), n.toFloat()), pintura)
    }
}

private fun DrawScope.mancha(x: Float, y: Float, rx: Float, ry: Float, alfa: Float, tinte: ColorFilter, modo: BlendMode = BlendMode.SrcOver) {
    if (alfa <= 0.004f || rx <= 0f || ry <= 0f) return
    withTransform({
        translate(x - rx, y - ry)
        scale(2 * rx / Mancha.width, 2 * ry / Mancha.height, Offset.Zero)
    }) { drawImage(Mancha, alpha = alfa.coerceAtMost(1f), colorFilter = tinte, blendMode = modo) }
}

/** Colores ya preparados de una rampa, de 0 a 1. */
private class Rampa(colores: List<Color>) {
    private val tonos = List(PASOS) { i ->
        val p = i / (PASOS - 1f) * (colores.size - 1)
        val k = p.toInt().coerceAtMost(colores.size - 2)
        lerp(colores[k], colores[k + 1], p - k)
    }
    private val tintes = tonos.map { ColorFilter.tint(it) }
    private fun i(p: Float) = (p * (PASOS - 1)).toInt().coerceIn(0, PASOS - 1)
    fun color(p: Float) = tonos[i(p)]
    fun tinte(p: Float) = tintes[i(p)]

    private companion object {
        const val PASOS = 24
    }
}

/** Degradado del centro a las esquinas, en un espacio propio que [vineta] estira hasta la forma de la ventana. */
private fun vinetaDe(vararg paradas: Pair<Float, Color>) = Brush.radialGradient(*paradas, center = Offset.Zero, radius = 707f)

/** [zoom] mayor que 1 abre la viñeta; menor, la cierra. */
private fun DrawScope.vineta(brocha: Brush, alfa: Float, zoom: Float = 1f) = withTransform({
    translate(size.width / 2, size.height / 2)
    scale(size.width / 1000f * zoom, size.height / 1000f * zoom, Offset.Zero)
}) { drawRect(brocha, Offset(-1500f, -1500f), Size(3000f, 3000f), alpha = alfa.coerceIn(0f, 1f)) }

/** Tiempo en segundos, unas 30 veces por segundo; quieto si no hay animaciones. Solo se lee al pintar. */
@Composable
private fun reloj(): FloatState {
    val tiempo = remember { mutableFloatStateOf(8f) }
    if (animacionesActivas()) {
        LaunchedEffect(Unit) {
            var inicio = -1L
            var ultimo = 0L
            while (true) withFrameNanos { ahora ->
                if (inicio < 0) inicio = ahora - 8_000_000_000L
                // Algo menos de dos fotogramas a 60 Hz, para no saltarse uno por redondeo
                if (ahora - ultimo >= 30_000_000L) {
                    ultimo = ahora
                    tiempo.floatValue = (ahora - inicio) / 1e9f
                }
            }
        }
    }
    return tiempo
}

// ── Batalla ──

private val Fuego = Rampa(listOf(Color(0xFFFFE08A), Color(0xFFFFA136), Color(0xFFF0601A), Color(0xFFB3200E), Color(0xFF4A0A08)))
private val AscuaBorde = vinetaDe(0.5f to Color.Transparent, 0.8f to Color(0x59A81E08), 1f to Color(0xB3D63A0C))
private val CuerpoAscua = ColorFilter.tint(Color(0xFFFF7A22))

/**
 * Lenguas de fuego desde el borde de abajo, de hasta [alto] px. Cada lengua es una columna de manchas que suben, se
 * estrechan hacia su punta y se enfrían.
 */
private fun DrawScope.llamas(t: Float, alto: Float, fuerza: Float, semilla: Int) {
    val paso = maxOf(44 * density, size.width / 24)
    val lenguas = ceil(size.width / paso).toInt() + 1
    val porLengua = 12
    for (i in 0 until lenguas) {
        val k = i + semilla
        val fase = azar(k, 1) * TAU
        val centro = (i - 0.5f + azar(k, 2)) * paso
        // Cada lengua crece y mengua a su ritmo
        val h = alto * (0.6f + 0.25f * sin(t * (1.1f + azar(k, 3)) + fase) + 0.15f * sin(t * 3.7f + fase * 2))
        val ancho = paso * (0.55f + 0.35f * azar(k, 4))
        for (j in 0 until porLengua) {
            val m = k * 31 + j
            val p = frac(t * (0.55f + 0.35f * azar(m, 5)) + j / porLengua.toFloat() + azar(m, 6))
            val queda = 1f - p
            val x = centro + (azar(m, 7) - 0.5f) * ancho * 1.3f * queda + sin(t * 3.1f + fase - p * 4.5f) * ancho * 0.38f * p
            val r = ancho * (0.14f + 0.48f * queda)
            val alfa = (p * 9f).coerceAtMost(1f) * queda.pow(0.8f) * fuerza
            mancha(x, size.height + r * 0.4f - h * p, r, r * (1.35f + p), alfa, Fuego.tinte(p), BlendMode.Plus)
        }
    }
}

/** Chispas que saltan del fuego y suben serpenteando, con su estela. */
private fun DrawScope.chispas(t: Float, cuantas: Int, fuerza: Float, semilla: Int) {
    val ancho = size.width
    val alto = size.height
    for (i in 0 until cuantas) {
        val k = i + semilla
        val duracion = 1.8f + 2.6f * azar(k, 1)
        val reloj = t / duracion + azar(k, 2)
        val vuelta = floor(reloj).toInt()
        val p = frac(reloj)
        // Cada vez sale de otro sitio y llega a otra altura
        val m = k * 53 + vuelta % 997
        val x0 = azar(m, 3) * ancho
        val sube = alto * (0.35f + 0.65f * azar(m, 4))
        val lado = (azar(m, 5) - 0.5f) * 260 * density
        val mece = (10 + 26 * azar(m, 6)) * density
        val fase = azar(m, 7) * TAU
        fun punto(q: Float) = Offset(x0 + lado * q * q + sin(fase + q * 9f) * mece * q, alto - sube * (1f - (1f - q).pow(1.6f)))
        val aqui = punto(p)
        val parpadeo = 0.7f + 0.3f * sin(t * 17f + fase)
        val alfa = (p * 12f).coerceAtMost(1f) * (1f - p).pow(0.7f) * parpadeo * fuerza
        val r = (0.8f + 1.3f * azar(m, 8)) * density
        mancha(aqui.x, aqui.y, r * 6, r * 6, alfa * 0.45f, CuerpoAscua, BlendMode.Plus)
        drawLine(
            Fuego.color(p * 0.7f).copy(alpha = alfa.coerceIn(0f, 1f)), punto((p - 0.004f - 0.008f * azar(m, 9)).coerceAtLeast(0f)), aqui,
            strokeWidth = r * 1.6f, cap = StrokeCap.Round, blendMode = BlendMode.Plus
        )
    }
}

private fun DrawScope.batalla(t: Float, frente: Boolean) {
    val alto = minOf(size.height, size.width * 2)
    // Más anchura, más chispas, sin pasarse en un monitor
    val chispas = (size.width / (13 * density)).toInt().coerceIn(18, 80)
    val respira = 0.75f + 0.15f * sin(t * 1.7f) + 0.1f * sin(t * 4.3f)
    if (frente) {
        vineta(AscuaBorde, 0.6f * respira)
        llamas(t, alto * 0.13f, 0.34f, 500)
        chispas(t, chispas / 2, 0.9f, 900)
    } else {
        vineta(AscuaBorde, respira)
        llamas(t * 0.8f, alto * 0.42f, 0.4f, 0)
        chispas(t, chispas, 1f, 0)
    }
}

// ── Oscuridad ──

private val SombraFondo = vinetaDe(0f to Color(0x00000000), 0.4f to Color(0x4D000000), 0.75f to Color(0xCC000000), 1f to Color(0xFA000000))
/** La de encima no llega al negro: los botones de las esquinas se tienen que ver. */
private val SombraFrente = vinetaDe(0.5f to Color.Transparent, 0.75f to Color(0x40000003), 1f to Color(0x80000003))
private val Negrura = ColorFilter.tint(Color(0xFF020207))
private val Bruma = ColorFilter.tint(Color(0xFF8E96B4))

private fun DrawScope.oscuridad(t: Float, frente: Boolean) {
    // Respira despacio, con un temblor irregular como el de una vela que se acaba
    val respira = 1f + 0.075f * sin(t * 0.8f) + 0.02f * sin(t * 2.9f) + 0.015f * sin(t * 7.1f)
    val lado = size.minDimension
    if (!frente) {
        // Bruma pálida que cruza de lado a lado
        for (i in 0 until 9) {
            val x = frac(azar(i, 1) + t * (0.012f + 0.02f * azar(i, 2)) * if (i % 2 == 0) 1 else -1) * 1.6f - 0.3f
            val y = 0.1f + 0.85f * azar(i, 3) + 0.03f * sin(t * 0.4f + i)
            mancha(x * size.width, y * size.height, maxOf(size.width * 0.35f, lado * 0.5f), lado * (0.12f + 0.1f * azar(i, 4)), 0.24f + 0.08f * sin(t * 0.5f + i * 2), Bruma)
        }
    }
    vineta(if (frente) SombraFrente else SombraFondo, 1f, respira)
    // Jirones de sombra que entran desde los bordes y se retiran
    val jirones = 18
    for (i in 0 until jirones) {
        val a = (i + azar(i, 5)) / jirones * TAU + 0.12f * sin(t * 0.25f + i)
        val entra = 0.5f + 0.5f * sin(t * (0.35f + 0.4f * azar(i, 6)) + azar(i, 7) * TAU)
        // Sobre el borde de la ventana, sea cual sea su forma
        val dx = sin(a + TAU / 4)
        val dy = sin(a)
        val hasta = 0.5f / maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
        val d = hasta * (1.06f - 0.3f * entra)
        val r = lado * (0.16f + 0.14f * azar(i, 8))
        mancha(size.width * (0.5f + dx * d), size.height * (0.5f + dy * d), r * 1.5f, r, if (frente) 0.14f + 0.26f * entra else 0.8f, Negrura)
    }
}

// ── Bosque feérico ──

private val Claro = vinetaDe(0f to Color(0x2E58C48A), 0.6f to Color(0x1A2E8F6A), 1f to Color(0x00000000))
private val Fronda = vinetaDe(0.55f to Color.Transparent, 1f to Color(0x80041A12))
private val Niebla = ColorFilter.tint(Color(0xFFA9E6C6))
private val LuzVerde = ColorFilter.tint(Color(0xFFB6F25A))
private val LuzOro = ColorFilter.tint(Color(0xFFFFE27A))

private fun DrawScope.niebla(t: Float, cuantas: Int, alfa: Float, desde: Float, semilla: Int) {
    for (i in 0 until cuantas) {
        val k = i + semilla
        val x = frac(azar(k, 1) + t * (0.008f + 0.012f * azar(k, 2)) * if (k % 2 == 0) 1 else -1) * 1.8f - 0.4f
        val y = desde + (1.05f - desde) * azar(k, 3) + 0.015f * sin(t * 0.5f + k)
        val ola = 0.7f + 0.3f * sin(t * 0.3f + azar(k, 4) * TAU)
        mancha(x * size.width, y * size.height, maxOf(size.width * 0.38f, 190 * density), (50 + 60 * azar(k, 5)) * density, alfa * ola, Niebla)
    }
}

/** Cada luciérnaga vaga sin repetir el camino, y se enciende y se apaga a su ritmo. */
private fun DrawScope.luciernagas(t: Float, cuantas: Int, fuerza: Float, semilla: Int) {
    for (i in 0 until cuantas) {
        val k = i + semilla
        val f = azar(k, 1) * TAU
        val x = azar(k, 2) + 0.07f * sin(t * (0.21f + 0.2f * azar(k, 3)) + f) + 0.03f * sin(t * 0.83f + f * 3)
        val y = azar(k, 4) + 0.05f * sin(t * (0.27f + 0.2f * azar(k, 5)) + f * 2) + 0.02f * sin(t * 1.1f + f)
        val pulso = (0.5f + 0.5f * sin(t * (0.7f + 0.8f * azar(k, 6)) + f * 5)).pow(2.2f)
        val r = (1.1f + 1.2f * azar(k, 7)) * density
        val centro = Offset(frac(x) * size.width, frac(y) * size.height)
        val tinte = if (azar(k, 8) < 0.3f) LuzOro else LuzVerde
        mancha(centro.x, centro.y, r * 11, r * 11, pulso * 0.42f * fuerza, tinte, BlendMode.Plus)
        mancha(centro.x, centro.y, r * 2.2f, r * 2.2f, (0.12f + pulso) * fuerza, tinte, BlendMode.Plus)
    }
}

private fun DrawScope.bosque(t: Float, frente: Boolean) {
    val luces = (size.width * size.height / (15_000 * density * density)).toInt().coerceIn(14, 60)
    if (frente) {
        vineta(Fronda, 1f)
        niebla(t, 5, 0.1f, 0.8f, 40)
        luciernagas(t, luces / 2, 0.85f, 300)
    } else {
        vineta(Claro, 0.85f + 0.15f * sin(t * 0.5f), 1.2f)
        niebla(t, 10, 0.17f, 0.25f, 0)
        luciernagas(t, luces, 1f, 0)
    }
}

// ── En pantalla ──

@Composable
private fun Capa(ambiente: Ambiente, frente: Boolean, modifier: Modifier) {
    val t = reloj()
    Canvas(modifier.clipToBounds().graphicsLayer()) {
        when (ambiente) {
            Ambiente.BATALLA -> batalla(t.floatValue, frente)
            Ambiente.OSCURIDAD -> oscuridad(t.floatValue, frente)
            Ambiente.BOSQUE -> bosque(t.floatValue, frente)
        }
    }
}

/** Lo que va detrás de las ventanas. */
@Composable
fun FondoAmbiente(ambiente: Ambiente?, modifier: Modifier = Modifier) {
    if (ambiente != null) Capa(ambiente, frente = false, modifier)
}

/** Lo que va encima de todo; no recibe toques. */
@Composable
fun FrenteAmbiente(ambiente: Ambiente?, modifier: Modifier = Modifier) {
    if (ambiente != null) Capa(ambiente, frente = true, modifier)
}

/**
 * Pinta [contenido] con el ambiente que toca. Al cambiar, un velo tapa la pantalla con el nombre del nuevo y debajo se
 * hace el cambio de una vez: animar los colores recompondría la ficha entera en cada fotograma.
 */
@Composable
fun ConAmbiente(ambiente: Ambiente?, contenido: @Composable (Ambiente?) -> Unit) {
    var puesto by remember { mutableStateOf(ambiente) }
    var anuncio by remember { mutableStateOf<Ambiente?>(null) }
    val velo = remember { Animatable(0f) }
    val anima = animacionesActivas()
    LaunchedEffect(ambiente) {
        if (ambiente != puesto) {
            if (anima) {
                if (velo.value == 0f) anuncio = ambiente
                velo.animateTo(1f, tween(450))
                anuncio = ambiente
            }
            puesto = ambiente
        }
        // También si el cambio anterior se quedó a medias
        if (anima) velo.animateTo(0f, tween(1100, delayMillis = if (ambiente == null) 0 else 500)) else velo.snapTo(0f)
    }
    Box(Modifier.fillMaxSize()) {
        contenido(puesto)
        if (velo.value > 0f) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = velo.value }.background(Color(0xFF050308)), contentAlignment = Alignment.Center) {
                anuncio?.let {
                    Text(it.nombre, style = Tipos.tituloXl, color = Color(it.colores.acento), textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp))
                }
            }
        }
    }
}
