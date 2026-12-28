package io.github.pauverblom.cronicas.ui.hud

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.runtime.SideEffect
import io.github.pauverblom.cronicas.ui.plataforma.pintarBarraSistema
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.DisposableEffect
import io.github.pauverblom.cronicas.ui.plataforma.VentanaCompleta
import io.github.pauverblom.cronicas.ui.plataforma.propiedadesDialogo
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.pauverblom.cronicas.ui.common.Llama
import io.github.pauverblom.cronicas.ui.common.animacionesActivas
import io.github.pauverblom.cronicas.ui.common.llamaDe
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Paleta
import io.github.pauverblom.cronicas.ui.theme.Tipos
import kotlin.random.Random

// ── Página ──

/**
 * Una mota de la noche. Posición en fracciones de la pantalla; [vx] y [vy] son su deriva en fracciones por
 * segundo, y [fase] y [ritmo] su parpadeo (radianes y radianes por segundo).
 */
private class Mota(val x: Float, val y: Float, val radio: Float, val vx: Float, val vy: Float, val fase: Float, val ritmo: Float, val brillante: Boolean)

/** Siempre las mismas motas, para que no bailen al recomponer. */
private val Motas: List<Mota> = Random(11).let { r ->
    List(90) {
        Mota(
            x = r.nextFloat(), y = r.nextFloat(),
            radio = 0.5f + r.nextFloat() * 0.8f,
            // Todas derivan despacio hacia arriba a la izquierda, cada una a su paso (minutos en cruzar la pantalla)
            vx = -(0.002f + r.nextFloat() * 0.004f), vy = -(0.001f + r.nextFloat() * 0.003f),
            fase = r.nextFloat() * 6.28f,
            ritmo = 0.6f + r.nextFloat() * 1.8f,
            brillante = r.nextFloat() < 0.12f
        )
    }
}

/** Fondo de toda la app: la noche con dos manchas de bruma y, si [estrellas], las motas quietas. */
fun Modifier.fondoNoche(c: Paleta, estrellas: Boolean = true): Modifier = this.drawWithCache {
    val bruma1 = Brush.radialGradient(listOf(c.bruma, Color.Transparent), Offset(size.width * 0.12f, size.height * 0.18f), size.maxDimension * 0.5f)
    val bruma2 = Brush.radialGradient(listOf(c.bruma, Color.Transparent), Offset(size.width * 0.92f, size.height * 0.88f), size.maxDimension * 0.48f)
    onDrawBehind {
        drawRect(c.noche)
        drawRect(bruma1)
        drawRect(bruma2)
        if (estrellas) motas(c, 0f)
    }
}

private fun frac(v: Float) = v - kotlin.math.floor(v)

/** Las motas en el instante [t] (segundos): cada una deriva, da la vuelta por el borde contrario y parpadea. */
private fun DrawScope.motas(c: Paleta, t: Float) {
    for (m in Motas) {
        val centro = Offset(frac(m.x + m.vx * t) * size.width, frac(m.y + m.vy * t) * size.height)
        val parpadeo = 0.5f + 0.5f * kotlin.math.sin(m.fase + m.ritmo * t)
        val alfa = if (m.brillante) 0.35f + 0.65f * parpadeo else 0.2f + 0.5f * parpadeo
        val r = m.radio * density
        if (m.brillante) drawCircle(c.estrella.copy(alpha = alfa * 0.25f), r * 3.5f, centro)
        drawCircle(c.estrella.copy(alpha = alfa), r, centro)
    }
}

/**
 * Estrellas que parpadean y derivan despacio. Van en su propia capa, encima de la noche cacheada: el tiempo se
 * lee solo al pintar (nada se recompone) y se avanza unas 30 veces por segundo. Sin animaciones, quietas.
 */
@Composable
private fun EstrellasVivas(c: Paleta, modifier: Modifier) {
    val anima = animacionesActivas()
    val tiempo = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    if (anima) {
        LaunchedEffect(Unit) {
            var inicio = -1L
            var ultimo = 0L
            while (true) {
                withFrameNanos { ahora ->
                    if (inicio < 0) inicio = ahora
                    if (ahora - ultimo >= 33_000_000L) {
                        ultimo = ahora
                        tiempo.floatValue = (ahora - inicio) / 1e9f
                    }
                }
            }
        }
    }
    Canvas(modifier) { motas(c, tiempo.floatValue) }
}

// ── Ventana (Panel) ──

/** Las piezas que lleva toda ventana: un pico en cada lado y la clave colgando abajo. */
internal fun DrawScope.kitVentana(brocha: Brush) {
    val d = density
    ornamento(Orn.PICO, brocha, Rect(Offset(-6 * d, size.height / 2 - 28 * d), Size(14 * d, 56 * d)))
    ornamento(Orn.PICO, brocha, Rect(Offset(size.width - 8 * d, size.height / 2 - 28 * d), Size(14 * d, 56 * d)))
    ornamento(Orn.CLAVE, brocha, Rect(Offset(size.width / 2 - 20 * d, size.height - 3 * d), Size(40 * d, 22 * d)))
}

/** Cristal, textura y marco de una ventana, con su kit. [pintura] es oro, o el fuego de una tarjeta elegida. */
internal fun Modifier.marcoVentana(c: Paleta, pintura: Pintura = Pintura.Metal): Modifier = this.drawBehind {
    interior(c, FormaVentana, cristal(c), TipoTextura.VENTANA, sombra = true)
    val brocha = pintura.brocha(c)
    marco(Orn.PANEL, brocha, density)
    kitVentana(brocha)
}

/**
 * La ventana del HUD: cristal oscuro en un triple marco de oro con esquinas escalonadas, picos en los lados, una
 * clave colgando y el título sobre una placa que monta el borde de arriba. No se anidan ventanas.
 */
@Composable
fun Ventana(
    titulo: String?,
    modifier: Modifier = Modifier,
    accion: (@Composable () -> Unit)? = null,
    contenido: @Composable ColumnScope.() -> Unit
) {
    val c = Marca.colores
    // La capa abarca lo que sobresale: picos a los lados, la clave abajo y la placa del título arriba
    Box(modifier.fillMaxWidth().padding(top = if (titulo != null) 16.dp else 0.dp).capa(lado = 8.dp, arriba = 16.dp, abajo = 20.dp)) {
        EnCapa {
            Column(
                Modifier
                    .fillMaxWidth()
                    .marcoVentana(c)
                    .padding(start = 30.dp, end = 30.dp, bottom = 34.dp, top = if (accion != null) 56.dp else if (titulo != null) 38.dp else 32.dp),
                content = contenido
            )
            if (titulo != null) PlacaTitulo(titulo, Modifier.align(Alignment.TopCenter).offset(y = (-15).dp))
            if (accion != null) Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 14.dp)) { accion() }
        }
    }
}

/** Placa del título de una ventana (escala 0,625 del marco de placa). */
@Composable
fun PlacaTitulo(titulo: String, modifier: Modifier = Modifier) {
    val c = Marca.colores
    val s = 0.625f
    Box(
        modifier
            .heightIn(min = 30.dp)
            .drawBehind {
                interior(c, formaPlaca(s), SolidColor(c.vitela300))
                marco(Orn.PLACA, Pintura.Metal.brocha(c), s * density)
            }
            .padding(horizontal = 24.dp)
            .semantics { heading() },
        contentAlignment = Alignment.Center
    ) {
        Text(titulo.uppercase(), style = Tipos.encabezado.copy(fontSize = 14.sp, letterSpacing = 0.16.em), color = c.oro, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 5.dp).encogido(0.7f))
    }
}

/**
 * Placa escalonada: el segundo nivel del HUD (filas de la lista, ataques, notas, la bandeja de monedas).
 * [pintura] es oro para lo elegido o en uso, hierro para lo demás.
 */
@Composable
fun Placa(
    modifier: Modifier = Modifier,
    pintura: Pintura = Pintura.Hierro,
    relleno: Brush? = null,
    textura: Boolean = true,
    onClick: (() -> Unit)? = null,
    onClickLargo: (() -> Unit)? = null,
    contenido: @Composable ColumnScope.() -> Unit
) {
    val c = Marca.colores
    val interaccion = remember { MutableInteractionSource() }
    Column(
        modifier
            .capa(lado = 4.dp, arriba = 4.dp, abajo = 4.dp)
            .then(
                when {
                    onClickLargo != null -> Modifier.foco(interaccion).combinedClickableSinIndicacion(interaccion, onClick ?: {}, onClickLargo)
                    onClick != null -> Modifier.foco(interaccion).clickable(interaccion, null, role = Role.Button, onClick = onClick)
                    else -> Modifier
                }
            )
            .drawBehind {
                interior(c, FormaPlaca, relleno ?: cristal(c), if (textura) TipoTextura.PLACA else null)
                marco(Orn.CHAFLAN, pintura.brocha(c), 16f / 18f * density)
            },
    ) { EnCapa { contenido() } }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableSinIndicacion(interaccion: MutableInteractionSource, onClick: () -> Unit, onLargo: () -> Unit) =
    combinedClickable(interactionSource = interaccion, indication = null, role = Role.Button, onLongClick = onLargo, onClick = onClick)

// ── Separador (Divider) ──

/** Filete dorado que se desvanece hacia los lados hasta un medallón de rombo: cambio de tema dentro de una ventana. */
@Composable
fun Separador(modifier: Modifier = Modifier, compacto: Boolean = false) {
    val c = Marca.colores
    val ancho = if (compacto) 60.dp else 80.dp
    val alto = if (compacto) 15.dp else 20.dp
    Canvas(
        modifier
            .fillMaxWidth()
            .padding(vertical = if (compacto) 4.dp else 12.dp)
            .height(alto)
    ) {
        val wm = ancho.toPx()
        val y = size.height / 2f
        val izq = (size.width - wm) / 2f
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, c.dorado), 0f, izq), Offset(0f, y - 0.5f), Size(izq, 1.dp.toPx()))
        drawRect(Brush.horizontalGradient(listOf(c.dorado, Color.Transparent), izq + wm, size.width), Offset(izq + wm, y - 0.5f), Size(izq, 1.dp.toPx()))
        ornamento(Orn.MEDALLON, Pintura.Metal.brocha(c), Rect(Offset(izq, 0f), Size(wm, size.height)))
    }
}

/** Filete fino entre filas de una lista (la regla que se desvanece en los extremos). */
@Composable
fun Filete(modifier: Modifier = Modifier) {
    val c = Marca.colores
    Canvas(modifier.fillMaxWidth().height(1.dp)) {
        drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.15f to c.regla, 0.85f to c.regla, 1f to Color.Transparent))
    }
}

/** Subtítulo dentro de una ventana: versalitas de oro, pequeñas. */
@Composable
fun Subtitulo(texto: String, modifier: Modifier = Modifier) {
    Text(
        texto.uppercase(),
        style = Tipos.etiquetaCaps,
        color = Marca.colores.oro,
        modifier = modifier.semantics { heading() }.encogido()
    )
}

// ── Diálogo ──

/**
 * Ventana modal para confirmaciones y formularios: marco de ventana con su cresta, título centrado sobre un
 * separador, el cuerpo (desplazable) y las acciones abajo a la derecha, con [extra] a la izquierda.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Dialogo(
    titulo: String,
    onDismiss: () -> Unit,
    acciones: @Composable RowScope.() -> Unit,
    extra: (@Composable () -> Unit)? = null,
    /** Ancho máximo: más de lo normal para los que tienen mucho que leer o que rellenar. */
    ancho: Dp = 420.dp,
    contenido: @Composable ColumnScope.() -> Unit
) {
    val c = Marca.colores
    // La ventana del diálogo ocupa la pantalla y se aparta del teclado: el cuerpo se desplaza y los botones
    // quedan siempre a la vista. Tocar fuera de la tarjeta lo cierra, como en un diálogo normal (solo al tocar:
    // un clickable también respondería a la barra espaciadora que sube desde los campos de texto con teclado físico).
    Dialog(onDismissRequest = onDismiss, properties = propiedadesDialogo()) {
        VentanaCompleta()
        val todo = rememberScrollState()
        val cuerpo = rememberScrollState()
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
                .safeDrawingPadding()
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            // Con poco alto (el teclado abierto en un móvil pequeño, o tumbado) el título y los botones no dejarían
            // sitio al cuerpo: se desplaza la ventana entera
            val bajo = maxHeight < 460.dp
            Box(Modifier.padding(vertical = if (bajo) 14.dp else 28.dp).widthIn(max = ancho).fillMaxWidth().pointerInput(Unit) { detectTapGestures { } }) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .marcoVentana(c)
                        .then(if (bajo) Modifier.padding(vertical = 14.dp).verticalScroll(todo) else Modifier)
                        .padding(start = 30.dp, end = 30.dp, top = if (bajo) 14.dp else 40.dp, bottom = if (bajo) 12.dp else 36.dp)
                ) {
                    Text(
                        titulo,
                        style = Tipos.tituloLg.copy(fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = 0.06.em),
                        color = c.tinta,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().semantics { heading() }.encogido()
                    )
                    Separador(compacto = true)
                    Column(
                        Modifier
                            .then(if (bajo) Modifier else Modifier.weight(1f, fill = false).verticalScroll(cuerpo))
                            .padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.material3.LocalTextStyle provides Tipos.cuerpo.copy(color = c.tinta),
                            androidx.compose.material3.LocalContentColor provides c.tinta
                        ) { contenido() }
                    }
                    // Las acciones bajan de línea en pantallas estrechas; la principal queda la última
                    FlowRow(
                        Modifier.fillMaxWidth().padding(top = if (bajo) 14.dp else 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (extra != null) {
                            extra()
                            Spacer(Modifier.weight(1f))
                        }
                        acciones()
                    }
                }
                Canvas(Modifier.align(Alignment.TopCenter).offset(y = (-13).dp).size(80.dp, 28.dp)) {
                    ornamento(Orn.CRESTA, Pintura.Metal.brocha(c))
                }
            }
        }
    }
}

// ── Aviso ──

/** Aviso de regla generado por la app: placa en color de aviso con el triángulo en un engaste. No se descarta. */
@Composable
fun Aviso(texto: String, modifier: Modifier = Modifier, titulo: String? = null, peligro: Boolean = false) {
    val c = Marca.colores
    val tono = if (peligro) c.sangre else c.alerta
    Row(
        modifier
            .fillMaxWidth()
            .drawBehind {
                interior(c, FormaPlaca, SolidColor(if (peligro) c.peligroSuave else c.alertaSuave))
                marco(Orn.CHAFLAN, Pintura.Plana(tono).brocha(c), 16f / 18f * density)
            }
            .padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(40.dp).drawBehind {
            halo(androidx.compose.ui.graphics.Path().apply {
                moveTo(size.width / 2, 0f); lineTo(size.width, size.height / 2); lineTo(size.width / 2, size.height); lineTo(0f, size.height / 2); close()
            }, tono.copy(alpha = 0.35f), 5.dp.toPx())
            ornamento(Orn.ENGASTE, SolidColor(tono))
        }, contentAlignment = Alignment.Center) {
            IconoGlifo(Glifo.AVISO, tamano = 18.dp, color = tono)
        }
        Column(Modifier.weight(1f)) {
            if (titulo != null) {
                Text(titulo.uppercase(), style = Tipos.etiquetaCaps, color = tono, modifier = Modifier.padding(bottom = 2.dp).encogido(0.7f))
            }
            Text(texto, style = Tipos.cuerpoSm, color = c.tinta)
        }
    }
}

// ── Sigilo, llama y estado vacío ──

/** Círculo arcano en metal a media fuerza que gira una vez cada 90 s. Solo de fondo; uno por pantalla. */
@Composable
fun Sigilo(tamano: Dp, modifier: Modifier = Modifier, llama: Llama? = null, gira: Boolean = true, alfa: Float = 0.55f) {
    val c = Marca.colores
    val anima = gira && animacionesActivas()
    val angulo = if (anima) {
        rememberInfiniteTransition(label = "sigilo").animateFloat(0f, 360f, infiniteRepeatable(tween(90_000, easing = LinearEasing)), label = "giro")
    } else null
    Canvas(modifier.size(tamano)) {
        llama?.let {
            drawCircle(Brush.radialGradient(listOf(it.brillo.copy(alpha = 0.5f), Color.Transparent), center, size.minDimension * 0.28f), size.minDimension * 0.28f)
        }
        rotate(angulo?.value ?: 0f) {
            ornamento(Orn.SIGILO, Pintura.Metal.brocha(c), alfa = alfa)
        }
    }
}

/** Llama que parpadea, del color de [llama]. */
@Composable
fun LlamaViva(llama: Llama, tamano: Dp = 40.dp, modifier: Modifier = Modifier) {
    val anima = animacionesActivas()
    val t = if (anima) {
        rememberInfiniteTransition(label = "llama").animateFloat(0f, 1f, infiniteRepeatable(tween(2400), RepeatMode.Reverse), label = "t")
    } else null
    Box(
        modifier
            .size(tamano * 1.6f)
            .drawBehind {
                drawCircle(Brush.radialGradient(listOf(llama.brillo.copy(alpha = 0.45f), Color.Transparent), center, size.minDimension / 2f))
            },
        contentAlignment = Alignment.Center
    ) {
        IconoGlifo(Glifo.LLAMA, Modifier.graphicsLayer {
            // Se lee en la capa: el parpadeo no recompone
            val v = t?.value ?: 0.5f
            val escala = 0.92f + 0.16f * v
            scaleX = escala; scaleY = escala; alpha = 0.75f + 0.25f * v
        }, tamano = tamano, color = llama.brillo)
    }
}

/** Estado vacío: la llama dentro del sigilo, un título y una línea de lore; opcionalmente una acción. */
@Composable
fun EstadoVacio(titulo: String?, cuerpo: String?, modifier: Modifier = Modifier, llama: Llama = llamaDe(null), accion: (@Composable () -> Unit)? = null) {
    val c = Marca.colores
    Column(
        modifier.padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(bottom = 8.dp)) {
            Sigilo(132.dp)
            LlamaViva(llama)
        }
        if (titulo != null) {
            Text(titulo, style = Tipos.tituloXl.copy(fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = 0.04.em), color = c.tinta, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 340.dp))
        }
        if (cuerpo != null) {
            Text(cuerpo, style = Tipos.lore, color = c.tintaSuave, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 320.dp).padding(bottom = 12.dp))
        }
        accion?.invoke()
    }
}

/** Mientras carga: una llama que late lenta dentro de un sigilo que gira, en el centro. */
@Composable
fun Cargando(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Sigilo(132.dp)
        LlamaViva(llamaDe(null), 32.dp)
    }
}

// ── Pestañas de la ficha (SheetTabs) ──

/** Fila de pestañas con muescas sobre un raíl de oro. La activa es de oro, más alta y brilla desde abajo. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PestanasHoja(pestanas: List<String>, activa: Int, onElegir: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = Marca.colores
    BoxWithConstraints(modifier.fillMaxWidth().capa()) {
        val minimo = (maxWidth - 16.dp - 4.dp * (pestanas.size - 1)) / pestanas.size
        Row(
            Modifier
                .fillMaxWidth()
                // El raíl va encima de las pestañas: una barra de oro biselada de lado a lado con un filo oscuro
                // debajo, que separa las pestañas de lo que se desplaza por debajo
                .drawWithContent {
                    drawContent()
                    val alto = 3.dp.toPx()
                    val filo = 1.5.dp.toPx()
                    val y = size.height - alto - filo
                    drawRect(
                        Brush.verticalGradient(listOf(c.metalAlto, c.metalMedio, c.metalBajo), y, y + alto),
                        Offset(0f, y), Size(size.width, alto)
                    )
                    // Brillo en el centro que se apaga hacia los lados
                    drawRect(
                        Brush.horizontalGradient(0f to Color.Transparent, 0.5f to c.oroBrillo.copy(alpha = 0.7f), 1f to Color.Transparent),
                        Offset(0f, y), Size(size.width, alto / 2f)
                    )
                    drawRect(c.vitela300, Offset(0f, y + alto), Size(size.width, filo))
                }
                .horizontalScroll(rememberScrollState())
                .padding(start = 8.dp, end = 8.dp, top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            pestanas.forEachIndexed { i, t ->
                val sel = i == activa
                val interaccion = remember { MutableInteractionSource() }
                // Si no caben todas, la elegida se desplaza hasta verse entera, con un trozo de sus vecinas
                val aLaVista = remember { BringIntoViewRequester() }
                var ancho by remember { mutableIntStateOf(0) }
                val vecina = with(LocalDensity.current) { 40.dp.toPx() }
                LaunchedEffect(sel, ancho) { if (sel && ancho > 0) aLaVista.bringIntoView(Rect(-vecina, 0f, ancho + vecina, 1f)) }
                Box(
                    Modifier
                        .bringIntoViewRequester(aLaVista)
                        .onSizeChanged { ancho = it.width }
                        .widthIn(min = minimo)
                        .heightIn(min = if (sel) 50.dp else 42.dp)
                        .foco(interaccion)
                        .clickable(interaccion, null, role = Role.Tab) { onElegir(i) }
                        .semantics { selected = sel; role = Role.Tab }
                        .drawBehind {
                            val contorno = FormaPestana.contorno(this)
                            if (sel) {
                                drawPath(contorno, cristal(c))
                                drawPath(contorno, Brush.radialGradient(listOf(c.bruma, Color.Transparent), Offset(size.width / 2, size.height), size.width * 0.75f))
                            } else drawPath(contorno, c.vitela300)
                            marco(Orn.PESTANA, (if (sel) Pintura.Metal else Pintura.Hierro).brocha(c), density)
                        }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        t.uppercase(),
                        style = Tipos.etiquetaCaps.copy(
                            fontSize = 10.5.sp,
                            letterSpacing = 0.08.em,
                            shadow = if (sel) Shadow(c.metalBajo, blurRadius = 20f) else null
                        ),
                        color = if (sel) c.oro else c.tintaSuave,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

// ── Cabecera de pantalla ──

/**
 * Cabecera de las pantallas: botón de volver o cerrar a la izquierda, el contenido en medio y acciones a la
 * derecha, sobre un degradado del cristal que se funde con la noche.
 */
@Composable
fun Cabecera(
    modifier: Modifier = Modifier,
    navegacion: (@Composable () -> Unit)? = null,
    acciones: @Composable RowScope.() -> Unit = {},
    contenido: @Composable RowScope.() -> Unit
) {
    val c = Marca.colores
    Row(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(c.vitela100, Color.Transparent)))
            .statusBarsPadding()
            .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (navegacion != null) navegacion() else Spacer(Modifier.size(12.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), content = contenido)
        acciones()
    }
}

/** Título de pantalla en la cabecera. */
@Composable
fun TituloPantalla(titulo: String, subtitulo: String? = null) {
    val c = Marca.colores
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            titulo,
            style = Tipos.tituloLg.copy(fontSize = 22.sp, lineHeight = 28.sp),
            color = c.tinta,
            modifier = Modifier.semantics { heading() }.encogido()
        )
        if (subtitulo != null) Text(subtitulo, style = Tipos.uiSm, color = c.tintaSuave)
    }
}

/** Contenedor que pinta el fondo de la noche y deja el contenido encima. */
/** Una [Noche] en pantalla con su color; la última de [capasNoche] es la más interior. */
private class CapaNoche(var color: Int)

private val capasNoche = mutableListOf<CapaNoche>()

private fun pintarCima() {
    capasNoche.lastOrNull()?.let { pintarBarraSistema(it.color) }
}

@Composable
fun Noche(modifier: Modifier = Modifier, contenido: @Composable BoxScope.() -> Unit) {
    val c = Marca.colores
    // En la web, la franja de la barra de estado sigue a la noche más interior en pantalla (la ficha puede tener
    // su tema, dentro de la noche de toda la app); al salir de la ficha vuelve la de fuera
    val argb = c.noche.toArgb()
    val capa = remember { CapaNoche(argb) }
    DisposableEffect(capa) {
        capasNoche.add(capa)
        pintarCima()
        onDispose {
            capasNoche.remove(capa)
            pintarCima()
        }
    }
    SideEffect {
        if (capa.color != argb) {
            capa.color = argb
            pintarCima()
        }
    }
    Box(modifier.fillMaxSize()) {
        // La noche en su propia capa: se pinta una vez y no en cada fotograma al desplazar lo de encima
        Box(Modifier.matchParentSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.fondoNoche(c, estrellas = false))
        EstrellasVivas(c, Modifier.matchParentSize().graphicsLayer())
        contenido()
    }
}

// ── Menú (desplegables y pulsación larga) ──

/** Menú desplegable del HUD: el cristal de las ventanas con esquinas cortadas y un filete de oro. */
@Composable
fun MenuHud(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: androidx.compose.ui.unit.DpOffset = androidx.compose.ui.unit.DpOffset(0.dp, 0.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val c = Marca.colores
    androidx.compose.material3.DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        offset = offset,
        shape = androidx.compose.foundation.shape.CutCornerShape(8.dp),
        containerColor = c.vitela100,
        border = androidx.compose.foundation.BorderStroke(1.dp, c.dorado),
        content = content
    )
}
