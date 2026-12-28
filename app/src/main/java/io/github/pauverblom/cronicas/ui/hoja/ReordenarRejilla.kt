package io.github.pauverblom.cronicas.ui.hoja

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Arrastrar los elementos de una LazyVerticalGrid: para cambiarlos de orden entre ellos o para soltarlos en un
 * destino (una carpeta). Con el dedo o el lápiz se cogen manteniéndolos pulsados; con el ratón, arrastrando sin más.
 *
 * Las posiciones se comparan en el marco de [LazyGridState.layoutInfo] (relativo a la parte visible de la rejilla),
 * así que el relleno del contenido y el desplazamiento no les afectan. Los destinos ([destinoArrastre]) pueden estar
 * fuera de la rejilla: se comparan en coordenadas de la raíz. Lo arrastrado se dibuja en [CapaArrastre], por encima
 * de todo; los demás elementos se apartan con animateItem.
 */
@Stable
class ReordenarRejilla internal constructor(val rejilla: LazyGridState, internal val capa: GraphicsLayer, private val alcance: CoroutineScope) {

    internal var mover: (clave: Any, enLugarDe: Any) -> Unit = { _, _ -> }
    internal var alSoltar: () -> Unit = {}
    internal var alSoltarEn: (clave: Any, destino: Any) -> Unit = { _, _ -> }
    internal var intercambiables: (clave: Any, otra: Any) -> Boolean = { _, _ -> true }
    internal var admite: (clave: Any, destino: Any) -> Boolean = { _, _ -> false }
    internal var alEmpezar: () -> Unit = {}
    internal var alMover: () -> Unit = {}

    /** Clave del elemento que se está arrastrando, o null. */
    var arrastrada by mutableStateOf<Any?>(null)
        private set

    /** Destino sobre el que está el dedo: si se suelta ahora, el elemento va dentro. */
    var sobre by mutableStateOf<Any?>(null)
        private set

    /** Clave del elemento recién soltado, mientras vuelve a su sitio con [vuelta]. */
    var soltada by mutableStateOf<Any?>(null)
        private set

    /** Lo que le falta al elemento soltado para llegar a su sitio. */
    internal val vuelta = Animatable(Offset.Zero, Offset.VectorConverter)

    internal val destinos = mutableMapOf<Any, LayoutCoordinates>()

    /** Posición del elemento (marco de layoutInfo) al empezar a arrastrarlo. */
    private var origen by mutableStateOf(Offset.Zero)

    /** Lo que se ha movido el dedo desde que empezó el arrastre. */
    private var arrastre by mutableStateOf(Offset.Zero)

    /** El dedo al empezar, en coordenadas de la raíz. */
    private var inicio = Offset.Zero

    /** Dónde se cogió el elemento, relativo a su esquina. */
    internal var agarre = Offset.Zero
        private set

    /** El dedo, en coordenadas de la raíz. */
    internal val dedo: Offset get() = inicio + arrastre

    /** Índice que tendrá el elemento cuando la rejilla se recoloque tras el último cambio. */
    private var indiceEsperado = -1

    private val info: LazyGridItemInfo?
        get() = arrastrada?.let { k -> rejilla.layoutInfo.visibleItemsInfo.firstOrNull { it.key == k } }

    /** Desplazamiento del elemento arrastrado respecto a su hueco, para que siga al dedo. */
    private val traslacion: Offset
        get() = info?.let { origen + arrastre - it.offset.toOffset() } ?: Offset.Zero

    /** [donde]: el dedo dentro del elemento; [enRaiz]: el mismo punto en la raíz. */
    internal fun empezar(clave: Any, donde: Offset, enRaiz: Offset): Boolean {
        val i = rejilla.layoutInfo.visibleItemsInfo.firstOrNull { it.key == clave } ?: return false
        val volviendo = if (soltada == clave) vuelta.value else Offset.Zero
        if (soltada == clave) soltada = null
        arrastrada = clave
        sobre = null
        origen = i.offset.toOffset() + volviendo
        arrastre = Offset.Zero
        inicio = enRaiz
        agarre = donde
        indiceEsperado = i.index
        alEmpezar()
        return true
    }

    internal fun arrastrar(hasta: Offset) {
        arrastre = hasta - inicio
        comprobarDestino()
    }

    /** Si el dedo está en un destino, lo marca; si no, y el centro del elemento ha pasado el de otro, los cambia. */
    internal fun comprobarDestino() {
        val clave = arrastrada ?: return
        val debajo = destinos.entries.firstOrNull { (k, c) -> admite(clave, k) && c.isAttached && c.boundsInRoot().contains(dedo) }?.key
        if (debajo != sobre) {
            sobre = debajo
            if (debajo != null) alMover()
        }
        if (debajo != null) return

        val actual = info ?: return
        if (actual.index != indiceEsperado) return // la rejilla aún no se ha recolocado tras el último cambio
        val centro = origen + arrastre + Offset(actual.size.width / 2f, actual.size.height / 2f)
        val destino = rejilla.layoutInfo.visibleItemsInfo.firstOrNull { o ->
            if (o.key == actual.key || !intercambiables(clave, o.key)) return@firstOrNull false
            val x0 = o.offset.x.toFloat()
            val y0 = o.offset.y.toFloat()
            val dentro = centro.x in x0..x0 + o.size.width && centro.y in y0..y0 + o.size.height
            // Entre filas hay que pasar su centro en el sentido del movimiento, para que un elemento más alto o más
            // bajo que el arrastrado no vuelva a cambiarse con él en cuanto se recoloquen. En una misma fila todos
            // tienen el mismo ancho, y basta con estar encima.
            val pasado = o.row == actual.row || run {
                val medio = y0 + o.size.height / 2f
                if (o.index > actual.index) centro.y > medio else centro.y < medio
            }
            dentro && pasado
        } ?: return

        // La rejilla mantiene a la vista la clave del primer elemento visible: si es uno de los dos, se movería con él
        if (actual.index == rejilla.firstVisibleItemIndex || destino.index == rejilla.firstVisibleItemIndex) {
            rejilla.requestScrollToItem(rejilla.firstVisibleItemIndex, rejilla.firstVisibleItemScrollOffset)
        }
        indiceEsperado = destino.index
        mover(clave, destino.key)
        alMover()
    }

    /** Píxeles a desplazar la rejilla en este fotograma, si el dedo está cerca de un borde. */
    internal fun velocidadAuto(margen: Float, maxima: Float): Float {
        if (arrastrada == null || sobre != null) return 0f
        info?.let { if (it.index != indiceEsperado) return 0f }
        val y = (origen + arrastre + agarre).y
        val layout = rejilla.layoutInfo
        val arriba = y - layout.viewportStartOffset
        val abajo = layout.viewportEndOffset - y
        return when {
            abajo < margen -> maxima * ((margen - abajo) / margen).coerceAtMost(1f)
            arriba < margen -> -maxima * ((margen - arriba) / margen).coerceAtMost(1f)
            else -> 0f
        }
    }

    /** Con [cancelado] (el sistema se queda con el gesto) no entra en ningún destino. */
    internal fun soltar(cancelado: Boolean) {
        val clave = arrastrada ?: return
        val destino = sobre
        val resto = traslacion
        arrastrada = null
        sobre = null
        if (destino != null && !cancelado) return alSoltarEn(clave, destino)
        soltada = clave
        alcance.launch {
            vuelta.snapTo(resto)
            vuelta.animateTo(Offset.Zero, spring(stiffness = Spring.StiffnessMediumLow))
            if (soltada == clave) soltada = null
        }
        alSoltar()
    }
}

/**
 * [mover] pone un elemento de la lista mostrada en el lugar de otro mientras se arrastra, si son [intercambiables];
 * [alSoltar] se llama al soltarlo, para guardar el orden. Si se suelta en un destino que lo [admite], se llama en su
 * lugar a [alSoltarEn].
 */
@Composable
fun rememberReordenarRejilla(
    rejilla: LazyGridState,
    mover: (clave: Any, enLugarDe: Any) -> Unit,
    alSoltar: () -> Unit,
    intercambiables: (clave: Any, otra: Any) -> Boolean,
    admite: (clave: Any, destino: Any) -> Boolean,
    alSoltarEn: (clave: Any, destino: Any) -> Unit
): ReordenarRejilla {
    val alcance = rememberCoroutineScope()
    val capa = rememberGraphicsLayer()
    val estado = remember(rejilla, capa) { ReordenarRejilla(rejilla, capa, alcance) }
    val haptica = LocalHapticFeedback.current
    val moverActual by rememberUpdatedState(mover)
    val alSoltarActual by rememberUpdatedState(alSoltar)
    val intercambiablesActual by rememberUpdatedState(intercambiables)
    val admiteActual by rememberUpdatedState(admite)
    val alSoltarEnActual by rememberUpdatedState(alSoltarEn)
    estado.mover = { a, b -> moverActual(a, b) }
    estado.alSoltar = { alSoltarActual() }
    estado.intercambiables = { a, b -> intercambiablesActual(a, b) }
    estado.admite = { a, b -> admiteActual(a, b) }
    estado.alSoltarEn = { a, b -> alSoltarEnActual(a, b) }
    estado.alEmpezar = { haptica.performHapticFeedback(HapticFeedbackType.LongPress) }
    estado.alMover = { haptica.performHapticFeedback(HapticFeedbackType.TextHandleMove) }

    // Con el dedo cerca de un borde, la rejilla se desplaza sola mientras dura el arrastre
    val densidad = LocalDensity.current
    val margen = with(densidad) { 72.dp.toPx() }
    val maxima = with(densidad) { 14.dp.toPx() }
    LaunchedEffect(estado) {
        snapshotFlow { estado.arrastrada != null }.collectLatest { activo ->
            while (activo) {
                withFrameNanos { }
                val v = estado.velocidadAuto(margen, maxima)
                if (v != 0f && estado.rejilla.scrollBy(v) != 0f) estado.comprobarDestino()
            }
        }
    }
    return estado
}

/** Marca un sitio donde se puede soltar lo que se arrastra: una carpeta, o la barra que saca de ella. */
@Composable
fun Modifier.destinoArrastre(estado: ReordenarRejilla, clave: Any): Modifier {
    DisposableEffect(estado, clave) { onDispose { estado.destinos.remove(clave) } }
    return onGloballyPositioned { estado.destinos[clave] = it }
}

/**
 * Hace que el elemento de la rejilla con clave [clave] se pueda arrastrar. Mientras se arrastra deja su hueco vacío:
 * lo dibuja [CapaArrastre]. [quieto] es lo que lleva el resto del tiempo (animateItem).
 */
@Composable
fun Modifier.arrastrable(estado: ReordenarRejilla, clave: Any, quieto: Modifier): Modifier {
    val coordenadas = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val arrastrada = estado.arrastrada == clave
    // Al desplazar la rejilla con él en la mano puede quedar fuera de la vista: si dejara de componerse, se soltaría
    val ancla = LocalPinnableContainer.current
    DisposableEffect(ancla, arrastrada) {
        val sujeto = if (arrastrada) ancla?.pin() else null
        onDispose { sujeto?.release() }
    }
    return this
        .onGloballyPositioned { coordenadas[0] = it }
        .pointerInput(estado, clave) {
            // En coordenadas de la raíz: el elemento cambia de hueco mientras se arrastra
            fun enRaiz(p: Offset): Offset? = coordenadas[0]?.takeIf { it.isAttached }?.localToRoot(p)
            awaitEachGesture {
                val toque = awaitFirstDown(requireUnconsumed = false)
                val inicio = if (toque.type == PointerType.Mouse) {
                    awaitTouchSlopOrCancellation(toque.id) { cambio, _ -> cambio.consume() }?.let { toque }
                } else {
                    awaitLongPressOrCancellation(toque.id)
                } ?: return@awaitEachGesture
                val r = enRaiz(inicio.position) ?: return@awaitEachGesture
                if (!estado.empezar(clave, inicio.position, r)) return@awaitEachGesture
                var entero = false
                try {
                    entero = drag(inicio.id) { cambio ->
                        cambio.consume()
                        enRaiz(cambio.position)?.let(estado::arrastrar)
                    }
                    // Soltar no cuenta como tocar el elemento
                    currentEvent.changes.forEach { if (it.changedToUp()) it.consume() }
                } finally {
                    if (estado.arrastrada == clave) estado.soltar(cancelado = !entero)
                }
            }
        }
        .then(
            when {
                arrastrada -> Modifier.drawWithContent { estado.capa.record { this@drawWithContent.drawContent() } }
                estado.soltada == clave -> Modifier.zIndex(1f).graphicsLayer {
                    val t = estado.vuelta.value
                    translationX = t.x
                    translationY = t.y
                }
                else -> quieto
            }
        )
}

/** Lo que se está arrastrando, por encima de todo lo demás. Encoge hacia el dedo sobre un destino. */
@Composable
fun CapaArrastre(estado: ReordenarRejilla, modifier: Modifier = Modifier) {
    val escala by animateFloatAsState(if (estado.sobre != null) 0.45f else 1.03f, spring(stiffness = Spring.StiffnessMedium), label = "arrastre")
    val raiz = remember { mutableStateOf(Offset.Zero) }
    Spacer(
        modifier
            .onGloballyPositioned { raiz.value = it.positionInRoot() }
            .drawBehind {
                if (estado.arrastrada == null) return@drawBehind
                val esquina = estado.dedo - estado.agarre - raiz.value
                translate(esquina.x, esquina.y) {
                    scale(escala, escala, estado.agarre) { drawLayer(estado.capa) }
                }
            }
    )
}
