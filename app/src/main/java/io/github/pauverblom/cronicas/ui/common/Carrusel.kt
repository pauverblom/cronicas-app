package io.github.pauverblom.cronicas.ui.common

import io.github.pauverblom.cronicas.ui.plataforma.anchoVentanaDp
import kotlinx.coroutines.launch
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.Icon
import androidx.compose.material.icons.sharp.ChevronRight
import androidx.compose.material.icons.sharp.ChevronLeft
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import io.github.pauverblom.cronicas.ui.hud.VentanaArte
import io.github.pauverblom.cronicas.ui.hud.foco
import io.github.pauverblom.cronicas.ui.hud.marcoEleccion
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

/** Verdadero mientras el carrusel mide sus tarjetas fuera de pantalla: las ilustraciones no cargan la imagen. */
private val LocalMidiendo = staticCompositionLocalOf { false }

/** Ancho de las tarjetas del carrusel. */
private val AnchoTarjeta = 280.dp

/**
 * Ilustración del reglamento sobre papel. Si no hay imagen y se indica [archivoFaltante], muestra el aviso
 * «MISSING PICTURE» con el archivo que falta; si no, una «?» (opciones personalizadas).
 */
@Composable
fun Ilustracion(uri: String?, nombre: String, alto: Dp, modifier: Modifier = Modifier, archivoFaltante: String? = null) {
    VentanaArte(uri, nombre, alto, modifier, archivoFaltante, medir = LocalMidiendo.current)
}

/**
 * Carrusel de tarjetas de elección de una en una; las vecinas asoman por los lados.
 * [seleccionada] marca la tarjeta elegida; tocar una tarjeta la elige.
 * Con [llama], la tarjeta elegida arde: el fuego recorre su marco, respira, se eleva, suelta chispas y vibra.
 * Todas las tarjetas miden lo que la más alta, así el carrusel no cambia de alto al deslizar.
 */
@Composable
fun <T> Carrusel(
    estado: PagerState,
    elementos: List<T>,
    seleccionada: (T) -> Boolean,
    onElegir: (T) -> Unit,
    modifier: Modifier = Modifier,
    clave: ((T) -> Any)? = null,
    llama: ((T) -> Llama)? = null,
    contenido: @Composable ColumnScope.(T) -> Unit
) {
    val c = Marca.colores
    Column(modifier) {
        // El pager solo compone las páginas visibles y toma el alto de la mayor de ellas; medimos antes todas
        // las tarjetas al ancho de página para fijar un alto común.
        val medicion = @Composable {
            CompositionLocalProvider(LocalMidiendo provides true) {
                elementos.forEach { Tarjeta(it, elegida = false, onElegir = {}, Modifier, contenido) }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val margen = max((maxWidth - AnchoTarjeta) / 2, 24.dp)
            val ancho = maxWidth - margen * 2
            val pager = @Composable { alto: Dp ->
                HorizontalPager(
                    state = estado,
                    modifier = Modifier.height(alto),
                    pageSize = PageSize.Fixed(ancho),
                    contentPadding = PaddingValues(horizontal = margen),
                    pageSpacing = 12.dp,
                    key = clave?.let { k -> { i: Int -> k(elementos[i]) } }
                ) { i ->
                    val e = elementos[i]
                    Tarjeta(e, seleccionada(e), onElegir, Modifier.fillMaxHeight(), contenido, llama?.invoke(e))
                }
            }
            SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
                val px = ancho.roundToPx()
                val alto = subcompose("medicion", medicion)
                    .maxOfOrNull { it.measure(Constraints(minWidth = px, maxWidth = px)).height } ?: 0
                val colocable = subcompose("pager") { pager(alto.toDp()) }.first().measure(constraints.copy(minHeight = 0))
                layout(colocable.width, colocable.height) { colocable.place(0, 0) }
            }
        }
        // En pantallas anchas, flechas junto al contador: con ratón no se puede deslizar
        val flechas = anchoVentanaDp() >= 600
        val scope = rememberCoroutineScope()
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (flechas) {
                BotonIcono({ scope.launch { estado.animateScrollToPage(estado.currentPage - 1) } }, "Anterior", activo = estado.currentPage > 0) {
                    Icon(Icons.Sharp.ChevronLeft, null, Modifier.size(28.dp))
                }
            }
            Text("${estado.currentPage + 1} / ${elementos.size}", style = Tipos.etiquetaCaps, color = c.tintaSuave)
            if (flechas) {
                BotonIcono({ scope.launch { estado.animateScrollToPage(estado.currentPage + 1) } }, "Siguiente", activo = estado.currentPage < elementos.lastIndex) {
                    Icon(Icons.Sharp.ChevronRight, null, Modifier.size(28.dp))
                }
            }
        }
    }
}

/**
 * Las mismas tarjetas, todas a la vista en filas centradas: para ventanas anchas, donde deslizar de una en una deja
 * la mayor parte vacía. Las de una fila miden lo que la más alta.
 */
@Composable
fun <T> RejillaTarjetas(
    elementos: List<T>,
    seleccionada: (T) -> Boolean,
    onElegir: (T) -> Unit,
    modifier: Modifier = Modifier,
    llama: ((T) -> Llama)? = null,
    contenido: @Composable ColumnScope.(T) -> Unit
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val r = rejillaTarjetas(maxWidth, elementos.size)
        Column {
            elementos.chunked(r.columnas).forEach { FilaTarjetas(it, r, seleccionada, onElegir, llama, contenido) }
        }
    }
}

fun rejillaTarjetas(ancho: Dp, cuantas: Int) = rejillaGrande(ancho, cuantas, minimo = 280.dp, maximo = 400.dp, borde = 0.dp)

/** Una fila de [RejillaTarjetas]. La última, si no está llena, también va centrada. */
@Composable
fun <T> FilaTarjetas(
    fila: List<T>,
    r: RejillaGrande,
    seleccionada: (T) -> Boolean,
    onElegir: (T) -> Unit,
    llama: ((T) -> Llama)? = null,
    contenido: @Composable ColumnScope.(T) -> Unit
) {
    SubcomposeLayout(Modifier.fillMaxWidth()) { limites ->
        val hueco = 16.dp.roundToPx()
        val celda = (limites.maxWidth - r.lado.roundToPx() * 2 - hueco * (r.columnas - 1)) / r.columnas
        val deCelda = Constraints(minWidth = celda, maxWidth = celda)
        val alto = subcompose("medicion") {
            CompositionLocalProvider(LocalMidiendo provides true) {
                fila.forEach { Tarjeta(it, elegida = false, onElegir = {}, Modifier, contenido) }
            }
        }.maxOf { it.measure(deCelda).height }
        val tarjetas = subcompose("tarjetas") {
            fila.forEach { Tarjeta(it, seleccionada(it), onElegir, Modifier.fillMaxHeight(), contenido, llama?.invoke(it)) }
        }.map { it.measure(Constraints.fixed(celda, alto)) }
        val inicio = (limites.maxWidth - celda * fila.size - hueco * (fila.size - 1)) / 2
        layout(limites.maxWidth, alto) {
            tarjetas.forEachIndexed { i, t -> t.place(inicio + i * (celda + hueco), 0) }
        }
    }
}

@Composable
private fun <T> Tarjeta(
    elemento: T,
    elegida: Boolean,
    onElegir: (T) -> Unit,
    modifier: Modifier,
    contenido: @Composable ColumnScope.(T) -> Unit,
    llama: Llama? = null
) {
    if (llama != null) {
        val haptica = LocalHapticFeedback.current
        val previa = remember { booleanArrayOf(elegida) }
        LaunchedEffect(elegida) {
            val recienElegida = elegida && !previa[0]
            previa[0] = elegida
            if (recienElegida) haptica.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    val interaccion = remember { MutableInteractionSource() }
    // Margen arriba para la cresta y la elevación, abajo para la clave que cuelga
    Box(modifier.fillMaxWidth().padding(top = 14.dp, bottom = 20.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .marcoEleccion(elegida, llama)
                .foco(interaccion)
                .clickable(interaccion, null, role = Role.Button) { onElegir(elemento) }
                .semantics { selected = elegida }
                // A los lados, sitio para el triple marco y los picos: el texto no toca los ornamentos
                .padding(start = 26.dp, end = 26.dp, top = 18.dp, bottom = 34.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) { contenido(elemento) }
        if (llama != null) Estallido(elegida, llama, Modifier.matchParentSize())
    }
}
