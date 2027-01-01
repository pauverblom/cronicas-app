package io.github.pauverblom.cronicas.ui.campana

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.sharp.Close
import androidx.compose.material.icons.sharp.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.pauverblom.cronicas.data.campana.Susurro
import io.github.pauverblom.cronicas.data.campana.sinLeerDelDm
import io.github.pauverblom.cronicas.ui.hoja.HojaUi
import io.github.pauverblom.cronicas.ui.hoja.HojaViewModel
import io.github.pauverblom.cronicas.ui.hoja.bordeHoja
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Campo
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.hud.encogido
import io.github.pauverblom.cronicas.ui.hud.foco
import io.github.pauverblom.cronicas.ui.hud.fondoNoche
import io.github.pauverblom.cronicas.ui.plataforma.rememberAviso
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

/**
 * Lo que quien dirige le ha dicho en secreto al personaje. Al abrirse está todo tapado, por si alguien mira: cada mensaje se ve
 * solo mientras se mantiene el dedo encima. Cuando no queda nada sin leer se puede destapar la conversación entera.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SusurrosDelDm(ui: HojaUi, vm: HojaViewModel, lista: List<Susurro>, onCerrar: () -> Unit) {
    val c = Marca.colores
    // No se recuerda: al reabrir la hoja vuelve a estar todo tapado
    var descubierta by remember { mutableStateOf(false) }
    val sinLeer = lista.sinLeerDelDm.size
    ModalBottomSheet(
        onDismissRequest = onCerrar,
        modifier = Modifier.statusBarsPadding(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.noche,
        shape = CutCornerShape(topStart = 18.dp, topEnd = 18.dp),
        dragHandle = null
    ) {
        Column(Modifier.fondoNoche(c).bordeHoja().navigationBarsPadding().imePadding().padding(horizontal = 18.dp).padding(top = 14.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Susurros del DM", Modifier.weight(1f).semantics { heading() }.encogido(0.7f), style = Tipos.encabezado, color = c.oro)
                BotonIcono(onCerrar, "Cerrar los susurros", Modifier.size(40.dp)) { Icon(Icons.Sharp.Close, null, Modifier.size(22.dp), tint = c.tintaSuave) }
            }
            val estado = rememberLazyListState()
            LaunchedEffect(lista.lastOrNull()?.id) { estado.animateScrollToItem(0) }
            LazyColumn(
                Modifier.weight(1f, fill = false).fillMaxWidth(), estado, reverseLayout = true,
                contentPadding = PaddingValues(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(lista.asReversed(), key = { it.id }) { s -> Mensaje(s, descubierta && !(s.deDm && s.leido == null), ui, vm) }
            }
            Contestar(vm, sinLeer == 0, descubierta) { descubierta = it }
        }
    }
}

/** [abierto]: a la vista; si no, tapado, y se lee manteniéndolo. */
@Composable
private fun Mensaje(s: Susurro, abierto: Boolean, ui: HojaUi, vm: HojaViewModel) {
    val leido = !s.deDm || s.leido != null
    val pie = when {
        !s.deDm -> estadoSusurro(s)
        leido -> horaSusurro(s.creado)
        else -> "Sin leer"
    }
    Column {
        Burbuja(propia = !s.deDm, pie) {
            if (abierto) ContenidoSusurro(s)
            else Tapado(if (s.deDm) "Mantén el dedo para leer" else "Tu respuesta", alVer = { if (!leido) vm.leerSusurro(s) }) { ContenidoSusurro(s) }
        }
        if (s.deDm && leido) Acciones(s, ui, vm)
    }
}

/** Lo que se hace con lo que trae, una vez leído. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Acciones(s: Susurro, ui: HojaUi, vm: HojaViewModel) {
    val c = Marca.colores
    val aviso = rememberAviso()
    var enCurso by remember { mutableStateOf(false) }
    val objeto = remember(s.id) { s.objetoDado }
    if (objeto == null && s.imagen == null) return
    FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (objeto != null) {
            if (s.cogido != null) Hecho("En tu equipo")
            else Boton("Coger", {
                enCurso = true
                vm.cogerSusurro(s) { bien ->
                    enCurso = false
                    aviso(when (bien) { true -> "Está en tu equipo"; false -> "Ya lo habías cogido"; null -> SIN_CONEXION })
                }
            }, variante = Variante.DORADO, activo = !enCurso, margen = 24.dp, imagen = IconoObjeto)
        }
        if (s.imagen != null) {
            if (vm.susurroGuardado(s, ui.notas)) Hecho("Guardada en tus notas")
            else Boton("Guardar en mis notas", { vm.guardarSusurro(s) { bien -> if (!bien) aviso("No se pudo guardar la imagen") } }, margen = 20.dp)
        }
    }
}

@Composable
private fun Hecho(texto: String) = Box(Modifier.heightIn(min = 40.dp), contentAlignment = Alignment.Center) { Text(texto, style = Tipos.uiSm, color = Marca.colores.oro) }

/**
 * [contenido] tapado: se ve mientras se mantiene el dedo, el ratón o la barra espaciadora. Un lector de pantalla, que no puede
 * mantener, lo destapa y lo vuelve a tapar al activarlo. [alVer], cada vez que se destapa.
 */
@Composable
private fun Tapado(texto: String, alVer: () -> Unit, contenido: @Composable ColumnScope.() -> Unit) {
    val c = Marca.colores
    val interaccion = remember { MutableInteractionSource() }
    var pulsado by remember { mutableStateOf(false) }
    var tecla by remember { mutableStateOf(false) }
    var fijo by remember { mutableStateOf(false) }
    val visible = pulsado || tecla || fijo
    LaunchedEffect(visible) { if (visible) alVer() }
    Column(
        Modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    // Un toque corto, o el principio de un desplazamiento, no lo destapa
                    if (withTimeoutOrNull(160) { waitForUpOrCancellation(); true } != null) return@awaitEachGesture
                    pulsado = true
                    try {
                        // Mientras se lee, mover el dedo no desplaza la lista ni cierra la hoja
                        do {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            e.changes.forEach { it.consume() }
                        } while (e.changes.any { it.pressed })
                    } finally {
                        pulsado = false
                    }
                }
            }
            .onFocusChanged { if (!it.isFocused) tecla = false }
            .onKeyEvent { e ->
                (e.key == Key.Spacebar || e.key == Key.Enter).also { if (it) tecla = e.type == KeyEventType.KeyDown }
            }
            .foco(interaccion).focusable(interactionSource = interaccion)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                liveRegion = LiveRegionMode.Polite
                onClick(if (fijo) "Tapar" else "Leer") { fijo = !fijo; true }
            },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (visible) contenido()
        else Row(Modifier.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Sharp.VisibilityOff, null, Modifier.size(22.dp), tint = c.violetaArcano)
            Text(texto, style = Tipos.ui, color = c.tintaSuave)
        }
    }
}

/** El pie: contestar, y destapar la conversación cuando ya se ha leído todo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Contestar(vm: HojaViewModel, todoLeido: Boolean, descubierta: Boolean, onDescubrir: (Boolean) -> Unit) {
    val aviso = rememberAviso()
    var escribiendo by remember { mutableStateOf(false) }
    var texto by remember { mutableStateOf("") }
    if (escribiendo) Campo(
        texto, { texto = it.take(Susurro.TEXTO_MAXIMO) }, null, Modifier.heightIn(max = 168.dp).padding(bottom = 8.dp), unaLinea = false,
        marcador = "Solo lo leerá el DM", altoMinimo = 56.dp, enfocarAlAbrir = true
    )
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        if (descubierta) Boton("Tapar", { onDescubrir(false) }, variante = Variante.DISCRETO)
        else if (todoLeido) Boton("Ver la conversación", { onDescubrir(true) }, variante = Variante.DISCRETO)
        if (!escribiendo) Boton("Contestar en secreto", { escribiendo = true }, margen = 24.dp)
        else Boton("Enviar", {
            val enviado = texto
            texto = ""
            escribiendo = false
            vm.contestarSusurro(enviado) { bien ->
                if (!bien) {
                    texto = enviado
                    escribiendo = true
                    aviso(SIN_CONEXION)
                }
            }
        }, variante = Variante.DORADO, activo = texto.isNotBlank(), margen = 24.dp)
    }
}
