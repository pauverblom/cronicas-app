package io.github.pauverblom.cronicas.ui.hoja

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Reordenar los elementos de una LazyVerticalGrid manteniéndolos pulsados y arrastrándolos.
 *
 * Las posiciones se comparan en el marco de [LazyGridState.layoutInfo] (relativo a la parte visible de la rejilla),
 * así que el relleno del contenido y el desplazamiento no les afectan. El elemento arrastrado sigue al dedo con
 * [traslacion] (en un graphicsLayer); los demás se apartan con animateItem.
 */
@Stable
class ReordenarRejilla internal constructor(val rejilla: LazyGridState, private val alcance: CoroutineScope) {

    internal var mover: (desde: Int, hasta: Int) -> Unit = { _, _ -> }
    internal var alSoltar: () -> Unit = {}
    internal var alEmpezar: () -> Unit = {}
    internal var alMover: () -> Unit = {}

    /** Clave del elemento que se está arrastrando, o null. */
    var arrastrada by mutableStateOf<Any?>(null)
        private set

    /** Clave del elemento recién soltado, mientras vuelve a su sitio con [vuelta]. */
    var soltada by mutableStateOf<Any?>(null)
        private set

    /** Lo que le falta al elemento soltado para llegar a su sitio. */
    internal val vuelta = Animatable(Offset.Zero, Offset.VectorConverter)

    /** Posición del elemento (marco de layoutInfo) al empezar a arrastrarlo. */
    private var origen by mutableStateOf(Offset.Zero)

    /** Lo que se ha movido el dedo desde que empezó el arrastre. */
    private var arrastre by mutableStateOf(Offset.Zero)

    /** Dónde se cogió el elemento, relativo a su esquina. */
    private var agarre = Offset.Zero

    /** Índice que tendrá el elemento cuando la rejilla se recoloque tras el último cambio. */
    private var indiceEsperado = -1

    private val info: LazyGridItemInfo?
        get() = arrastrada?.let { k -> rejilla.layoutInfo.visibleItemsInfo.firstOrNull { it.key == k } }

    /** Desplazamiento del elemento arrastrado respecto a su hueco, para que siga al dedo. */
    val traslacion: Offset
        get() = info?.let { origen + arrastre - it.offset.toOffset() } ?: Offset.Zero

    internal fun empezar(clave: Any, donde: Offset): Boolean {
        val i = rejilla.layoutInfo.visibleItemsInfo.firstOrNull { it.key == clave } ?: return false
        val volviendo = if (soltada == clave) vuelta.value else Offset.Zero
        if (soltada == clave) soltada = null
        arrastrada = clave
        origen = i.offset.toOffset() + volviendo
        arrastre = Offset.Zero
        agarre = donde
        indiceEsperado = i.index
        alEmpezar()
        return true
    }

    internal fun arrastrar(total: Offset) {
        arrastre = total
        comprobarDestino()
    }

    /** Si el centro del elemento arrastrado ha pasado el centro de otro, lo pone en su lugar. */
    internal fun comprobarDestino() {
        val actual = info ?: return
        if (actual.index != indiceEsperado) return // la rejilla aún no se ha recolocado tras el último cambio
        val centro = origen + arrastre + Offset(actual.size.width / 2f, actual.size.height / 2f)
        val destino = rejilla.layoutInfo.visibleItemsInfo.firstOrNull { o ->
            if (o.key == actual.key) return@firstOrNull false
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
        mover(actual.index, destino.index)
        alMover()
    }

    /** Píxeles a desplazar la rejilla en este fotograma, si el dedo está cerca de un borde. */
    internal fun velocidadAuto(margen: Float, maxima: Float): Float {
        val actual = info ?: return 0f
        if (actual.index != indiceEsperado) return 0f
        val dedo = (origen + arrastre + agarre).y
        val layout = rejilla.layoutInfo
        val arriba = dedo - layout.viewportStartOffset
        val abajo = layout.viewportEndOffset - dedo
        return when {
            abajo < margen -> maxima * ((margen - abajo) / margen).coerceAtMost(1f)
            arriba < margen -> -maxima * ((margen - arriba) / margen).coerceAtMost(1f)
            else -> 0f
        }
    }

    internal fun soltar() {
        val clave = arrastrada ?: return
        val resto = traslacion
        arrastrada = null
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
 * [mover] cambia de sitio un elemento de la lista mostrada mientras se arrastra; [alSoltar] se llama al soltarlo,
 * para guardar el orden.
 */
@Composable
fun rememberReordenarRejilla(rejilla: LazyGridState, mover: (desde: Int, hasta: Int) -> Unit, alSoltar: () -> Unit): ReordenarRejilla {
    val alcance = rememberCoroutineScope()
    val estado = remember(rejilla) { ReordenarRejilla(rejilla, alcance) }
    val haptica = LocalHapticFeedback.current
    val moverActual by rememberUpdatedState(mover)
    val alSoltarActual by rememberUpdatedState(alSoltar)
    estado.mover = { a, b -> moverActual(a, b) }
    estado.alSoltar = { alSoltarActual() }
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

/**
 * Mantener pulsado el elemento con clave [clave] y arrastrarlo lo cambia de sitio. Va antes que el graphicsLayer
 * que lo traslada, para que el arrastre no se mida en un marco que se mueve con él.
 */
@Composable
fun Modifier.arrastrarParaOrdenar(estado: ReordenarRejilla, clave: Any): Modifier {
    val coordenadas = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return this
        .onGloballyPositioned { coordenadas[0] = it }
        .pointerInput(estado, clave) {
            var inicio = Offset.Zero
            // En coordenadas de la raíz: el elemento cambia de hueco mientras se arrastra
            fun enRaiz(p: Offset): Offset? = coordenadas[0]?.takeIf { it.isAttached }?.localToRoot(p)
            detectDragGesturesAfterLongPress(
                onDragStart = { p ->
                    val r = enRaiz(p)
                    if (r != null && estado.empezar(clave, p)) inicio = r
                },
                onDrag = { cambio, _ ->
                    if (estado.arrastrada == clave) {
                        cambio.consume()
                        enRaiz(cambio.position)?.let { estado.arrastrar(it - inicio) }
                    }
                },
                onDragEnd = { if (estado.arrastrada == clave) estado.soltar() },
                onDragCancel = { if (estado.arrastrada == clave) estado.soltar() }
            )
        }
}
