package io.github.pauverblom.cronicas.ui.hoja

import io.github.pauverblom.cronicas.ui.hud.foco
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import io.github.pauverblom.cronicas.data.campana.sinLeerDelDm
import io.github.pauverblom.cronicas.ui.campana.PuntoSusurro
import io.github.pauverblom.cronicas.ui.campana.SusurrosDelDm
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.ui.graphics.graphicsLayer
import io.github.pauverblom.cronicas.ui.hud.rememberEntradaTerminada
import io.github.pauverblom.cronicas.ui.common.animacionesActivas
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedVisibility
import io.github.pauverblom.cronicas.ui.hud.textoCompartido
import io.github.pauverblom.cronicas.ui.hud.compartido
import androidx.compose.runtime.LaunchedEffect
import io.github.pauverblom.cronicas.ui.common.FormularioDialog
import io.github.pauverblom.cronicas.ui.ajustes.ListaTemas
import io.github.pauverblom.cronicas.data.coloresRetrato
import io.github.pauverblom.cronicas.data.coloresPropios
import io.github.pauverblom.cronicas.data.ColoresTema
import io.github.pauverblom.cronicas.data.Personaje
import io.github.pauverblom.cronicas.ui.plataforma.rememberGuardarArchivo
import io.github.pauverblom.cronicas.ui.plataforma.rememberAviso
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.sharp.ArrowBack
import androidx.compose.material.icons.sharp.MoreVert
import io.github.pauverblom.cronicas.ui.hud.MenuHud
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import io.github.pauverblom.cronicas.ui.ajustes.CopiasDialog
import io.github.pauverblom.cronicas.ui.campana.ConAmbiente
import io.github.pauverblom.cronicas.ui.campana.ElegirCampanaDialog
import io.github.pauverblom.cronicas.ui.campana.FondoAmbiente
import io.github.pauverblom.cronicas.ui.campana.FrenteAmbiente
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import io.github.pauverblom.cronicas.ui.hud.encogido
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.pauverblom.cronicas.data.AjustesApp
import io.github.pauverblom.cronicas.data.Tema
import io.github.pauverblom.cronicas.ui.common.ConfirmarDialog
import io.github.pauverblom.cronicas.ui.common.LocalAnimacionesVisibles
import io.github.pauverblom.cronicas.ui.foto.RetratoAvatar
import io.github.pauverblom.cronicas.ui.home.textoEliminar
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Cabecera
import io.github.pauverblom.cronicas.ui.hud.Cargando
import io.github.pauverblom.cronicas.ui.hud.Noche
import io.github.pauverblom.cronicas.ui.hud.PestanasHoja
import io.github.pauverblom.cronicas.ui.theme.CronicasMarcaTheme
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos
import kotlinx.coroutines.launch

enum class Pestana(val titulo: String) { RESUMEN("Resumen"), PERSONAJE("Personaje"), EQUIPO("Equipo"), MAGIA("Magia"), NOTAS("Notas") }

@Composable
fun HojaScreen(ajustes: AjustesApp, onVolver: () -> Unit, vm: HojaViewModel = viewModel()) {
    val ui by vm.ui.collectAsState()
    // La ficha se pinta con su propio tema (o el de la app); mientras se elige, con el que se está probando
    var previa by remember { mutableStateOf<Personaje?>(null) }
    // Al guardarse el tema, la ficha ya trae el nuevo: se deja de probar (sin parpadeo entre medias)
    LaunchedEffect(ui?.personaje) { previa = null }
    // Si el personaje se borra, aquí o en otro dispositivo, no queda ficha que enseñar
    var cargada by remember { mutableStateOf(false) }
    LaunchedEffect(ui == null) { if (ui != null) cargada = true else if (cargada) onVolver() }
    // Antes de cargar, el tema del personaje tal como venía de la lista: así la ficha no cambia de color al cargarse
    val propios = ajustes.paraPersonaje(previa ?: ui?.personaje ?: vm.previa)
    val ambiente by remember(vm) { vm.ambiente }.collectAsState(vm.ambienteAhora())
    // La ambientación que ponga quien dirige sustituye al tema, menos mientras se elige uno
    ConAmbiente(ambiente.takeIf { previa == null }) { puesto ->
        CronicasMarcaTheme(puesto?.ajustes(propios) ?: propios) {
            Noche {
                FondoAmbiente(puesto, Modifier.matchParentSize())
                HojaContenido(ui, vm, ajustes, onPrevia = { previa = it }, onVolver)
                FrenteAmbiente(puesto, Modifier.matchParentSize())
            }
        }
    }
}

@Composable
private fun HojaContenido(ui: HojaUi?, vm: HojaViewModel, ajustes: AjustesApp, onPrevia: (Personaje?) -> Unit, onVolver: () -> Unit) {
    val aviso = rememberAviso()
    val c = Marca.colores
    var menu by remember { mutableStateOf(false) }
    var borrar by remember { mutableStateOf(false) }
    var tema by remember { mutableStateOf(false) }
    var copias by remember { mutableStateOf(false) }
    // Lo que le ha dicho en secreto quien dirige: solo lo dice un punto en el retrato
    val susurros by vm.susurros.collectAsState()
    var leyendo by remember { mutableStateOf(false) }
    val toque = remember { MutableInteractionSource() }
    val exportar = rememberGuardarArchivo("application/json") { archivo ->
        vm.exportar(archivo) { ok -> aviso(if (ok) "Personaje exportado" else "No se pudo exportar") }
    }
    // Las notas son del jugador: quien dirige no las ve
    val pestanas = Pestana.entries.filter { (it != Pestana.MAGIA || ui?.muestraMagia == true) && (it != Pestana.NOTAS || !vm.dm) }
    val pager = rememberPagerState { pestanas.size }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize()) {
        Cabecera(
            navegacion = {
                BotonIcono(onVolver, if (vm.dm) "Volver a la campaña" else "Volver a la lista de personajes") { Icon(Icons.AutoMirrored.Sharp.ArrowBack, null, Modifier.size(24.dp)) }
            },
            acciones = {
                Box {
                    BotonIcono({ menu = true }, "Más acciones: tema, exportar, copias o eliminar") { Icon(Icons.Sharp.MoreVert, null, Modifier.size(24.dp)) }
                    MenuHud(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Tema de la ficha…", style = Tipos.ui, color = c.tinta) }, onClick = {
                            menu = false
                            tema = true
                        })
                        DropdownMenuItem(text = { Text("Exportar", style = Tipos.ui, color = c.tinta) }, onClick = {
                            menu = false
                            exportar("${ui?.personaje?.nombre ?: "personaje"}.cronicas.json")
                        })
                        if (!vm.dm) DropdownMenuItem(text = { Text("Copias de seguridad…", style = Tipos.ui, color = c.tinta) }, onClick = {
                            menu = false
                            copias = true
                        })
                        if (!vm.dm) DropdownMenuItem(text = { Text("Eliminar", style = Tipos.ui, color = c.sangre) }, onClick = {
                            menu = false
                            borrar = true
                        })
                    }
                }
            }
        ) {
            // Mientras se carga, la cabecera ya se pinta con el personaje de la lista (el destino de la transición)
            val p = ui?.personaje ?: vm.previa
            if (p != null) {
                val sinLeer = susurros.sinLeerDelDm.isNotEmpty()
                Box(
                    if (susurros.isEmpty()) Modifier else Modifier.foco(toque).clickable(toque, null, onClickLabel = "Ver los susurros del DM", role = Role.Button) { leyendo = true }
                        .semantics { if (sinLeer) stateDescription = "Hay un susurro sin leer" }
                ) {
                    RetratoAvatar(p.fotoPath, p.nombre, 52.dp, Modifier.compartido("retrato-${p.id}"), claseId = p.claseId)
                    if (sinLeer) PuntoSusurro(Modifier.align(Alignment.TopEnd))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        p.nombre,
                        style = Tipos.tituloXl.copy(fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = 0.04.em),
                        color = c.tinta,
                        modifier = Modifier.textoCompartido("nombre-${p.id}").encogido(0.7f)
                    )
                    Text(
                        ui?.let { "${it.hoja.nombreClase} · ${it.hoja.nombreEspecie} · NV ${it.hoja.nivel}" } ?: "",
                        style = Tipos.uiSm,
                        color = c.tintaSuave
                    )
                }
            }
        }
        // Las pestañas y su contenido se construyen al terminar la animación de entrada, y aparecen fundiéndose:
        // construirlos en mitad de la animación la congelaría
        val entrada = rememberEntradaTerminada()
        if (!entrada) return@Column
        if (ui == null) {
            Cargando()
            return@Column
        }
        // Las demás pestañas se componen de una en una, en reposo, después de la primera. Así deslizar entre
        // pestañas nunca tiene que construir una (antes la siguiente se construía justo al terminar el deslizamiento)
        var vecinas by remember { mutableIntStateOf(0) }
        LaunchedEffect(pestanas.size) {
            while (vecinas < pestanas.size - 1) {
                delay(if (vecinas == 0) 600 else 250)
                vecinas++
            }
        }
        // El contenido de cada pestaña, creado una sola vez: si se rehiciera en cada recomposición de la ficha (al
        // cambiar el número de pestañas compuestas, por ejemplo), el pager volvería a componer todas las pestañas.
        // Por lo mismo, cada pestaña sabe si es la visible con un estado propio, que solo leen sus animaciones
        val uiActual = rememberUpdatedState(ui)
        val pagina: @Composable PagerScope.(Int) -> Unit = remember(pestanas, pager, vm) {
            { page ->
                val visible = remember(page) { derivedStateOf { pager.settledPage == page } }
                // Cada pestaña en su propia capa: al deslizar solo se mueve lo ya dibujado, sin volver a dibujar
                // en cada fotograma todos sus marcos y adornos
                Box(Modifier.fillMaxSize().graphicsLayer()) {
                    CompositionLocalProvider(LocalAnimacionesVisibles provides visible) {
                        uiActual.value?.let { u ->
                            when (pestanas[page]) {
                                Pestana.RESUMEN -> ResumenTab(u, vm)
                                Pestana.PERSONAJE -> PersonajeTab(u, vm)
                                Pestana.EQUIPO -> EquipoTab(u, vm)
                                Pestana.MAGIA -> MagiaTab(u, vm)
                                Pestana.NOTAS -> NotasTab(u, vm)
                            }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            remember { MutableTransitionState(false) }.apply { targetState = true },
            Modifier.weight(1f),
            enter = if (animacionesActivas()) fadeIn(tween(220)) else EnterTransition.None
        ) {
            Column(Modifier.fillMaxSize()) {
                PestanasHoja(
                    pestanas.map { it.titulo },
                    pager.currentPage.coerceAtMost(pestanas.lastIndex),
                    onElegir = { i -> scope.launch { pager.animateScrollToPage(i) } }
                )
                Box(Modifier.weight(1f)) {
                    HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = vecinas, pageContent = pagina)
                    // Sombra bajo el raíl: lo que sube se funde con la noche al pasar por debajo de las pestañas
                    Spacer(
                        Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .background(Brush.verticalGradient(0f to c.noche, 0.35f to c.noche.copy(alpha = 0.75f), 1f to c.noche.copy(alpha = 0f)))
                    )
                }
            }
        }
    }

    // Si se queda sin campaña con la hoja abierta, no hay nada que enseñar
    if (leyendo && ui != null) {
        if (susurros.isEmpty()) LaunchedEffect(Unit) { leyendo = false }
        else SusurrosDelDm(ui, vm, susurros) { leyendo = false }
    }

    if (tema && ui != null) {
        TemaFichaDialog(
            ui.personaje, ajustes,
            onPrevia = onPrevia,
            onGuardar = { t, colores -> vm.setTema(t, colores); tema = false },
            onDismiss = { tema = false; onPrevia(null) }
        )
    }

    // A los que no tienen campaña se les ofrece al abrirlos, hasta que se elige seguir sin ella
    var masTarde by rememberSaveable { mutableStateOf(false) }
    val sinCampana by vm.sinCampana.collectAsState(true)
    if (ui != null && ui.personaje.mesa == null && !sinCampana && !vm.dm && !masTarde && vm.campanas.disponible) {
        val estado by vm.campanas.estado.collectAsState()
        ElegirCampanaDialog(
            titulo = "¿A qué campaña pertenece?",
            texto = "${ui.personaje.nombre} no tiene campaña. Elige una, o pide su código a quien dirige la partida.",
            campanas = vm.campanas,
            conocidas = estado.campanas,
            actual = null,
            cerrar = "Continuar sin campaña",
            onElegir = { vm.asignarCampana(it.codigo) },
            onDismiss = { masTarde = true },
            onCerrar = { masTarde = true; vm.seguirSinCampana() }
        )
    }

    if (copias) CopiasDialog(vm.copias, vm.pid) { copias = false }

    if (borrar && ui != null) {
        ConfirmarDialog(
            titulo = "Eliminar personaje",
            texto = textoEliminar(ui.personaje.nombre, vm.conCuenta),
            onDismiss = { borrar = false },
            onConfirm = { vm.eliminar() }
        )
    }
}

/**
 * El tema de esta ficha: el de la app, uno de los temas, uno personalizado o los colores del retrato.
 * Mientras se elige, la ficha se ve con el tema que se está probando ([onPrevia]); [onGuardar] cierra el diálogo.
 */
@Composable
private fun TemaFichaDialog(
    p: Personaje,
    ajustes: AjustesApp,
    onPrevia: (Personaje?) -> Unit,
    onGuardar: (Tema?, ColoresTema?) -> Unit,
    onDismiss: () -> Unit
) {
    var elegido by remember { mutableStateOf(p.tema?.let { n -> Tema.entries.firstOrNull { it.name == n } }) }
    var colores by remember { mutableStateOf(p.coloresPropios() ?: ajustes.colores) }
    fun probar() = onPrevia(p.copy(tema = elegido?.name, colorAcento = colores.acento, colorMarco = colores.marco, colorFondo = colores.fondo))
    FormularioDialog("Tema de la ficha", onDismiss = onDismiss, onGuardar = {
        onGuardar(elegido, colores.takeIf { elegido == Tema.PERSONALIZADO })
    }) {
        ListaTemas(
            opciones = listOf<Tema?>(null) + Tema.entries,
            elegido = elegido,
            onElegir = { elegido = it; probar() },
            colores = colores,
            onColores = { colores = it; probar() },
            coloresRetrato = p.coloresRetrato(),
            descripcionApp = "El tema elegido en Ajustes (${ajustes.tema.etiqueta})"
        )
    }
}
