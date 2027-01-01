package io.github.pauverblom.cronicas.ui.home

import io.github.pauverblom.cronicas.ui.hud.EntradaGrande
import io.github.pauverblom.cronicas.ui.common.rejillaGrande
import io.github.pauverblom.cronicas.ui.common.esAmplia
import androidx.compose.ui.BiasAlignment
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.layout.BoxWithConstraints
import io.github.pauverblom.cronicas.ui.hoja.VistaPrevia
import io.github.pauverblom.cronicas.ui.theme.CronicasMarcaTheme
import io.github.pauverblom.cronicas.data.AjustesApp
import io.github.pauverblom.cronicas.ui.plataforma.modeloRetrato
import io.github.pauverblom.cronicas.ui.plataforma.rememberAbrirArchivo
import io.github.pauverblom.cronicas.ui.plataforma.rememberAviso
import io.github.pauverblom.cronicas.ui.plataforma.rememberGuardarArchivo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.sharp.ArrowBack
import androidx.compose.material.icons.sharp.ExpandLess
import androidx.compose.material.icons.sharp.ExpandMore
import androidx.compose.material.icons.sharp.FileOpen
import io.github.pauverblom.cronicas.ui.hud.MenuHud
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.pauverblom.cronicas.data.DatosGrupos
import io.github.pauverblom.cronicas.data.GrupoLocal
import io.github.pauverblom.cronicas.data.campana.Campana
import io.github.pauverblom.cronicas.data.campana.EstadoCampanas
import io.github.pauverblom.cronicas.ui.campana.ElegirCampanaDialog
import io.github.pauverblom.cronicas.ui.campana.EscudoCampana
import io.github.pauverblom.cronicas.ui.hud.IconoGlifo
import io.github.pauverblom.cronicas.data.Personaje
import io.github.pauverblom.cronicas.data.ResumenPersonaje
import io.github.pauverblom.cronicas.data.sync.Codigos
import io.github.pauverblom.cronicas.rules.data.Clases
import io.github.pauverblom.cronicas.rules.data.Especies
import io.github.pauverblom.cronicas.ui.common.ConfirmarDialog
import io.github.pauverblom.cronicas.ui.common.llamaDe
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Cabecera
import io.github.pauverblom.cronicas.ui.hud.Cargando
import io.github.pauverblom.cronicas.ui.hud.EntradaLista
import io.github.pauverblom.cronicas.ui.hud.EstadoVacio
import io.github.pauverblom.cronicas.ui.hud.Glifo
import io.github.pauverblom.cronicas.ui.hud.PlacaTitulo
import io.github.pauverblom.cronicas.ui.hud.TituloPantalla
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

@Composable
fun HomeScreen(
    onAbrir: (Long) -> Unit,
    onNuevo: () -> Unit,
    onVolver: () -> Unit,
    ajustes: AjustesApp = AjustesApp(),
    vm: HomeViewModel = viewModel()
) {
    val personajes by vm.personajes.collectAsState()
    val estado by vm.campanas.estado.collectAsState()
    val grupos by vm.grupos.collectAsState()
    val aviso = rememberAviso()
    var exportando by remember { mutableStateOf<Personaje?>(null) }
    var borrando by remember { mutableStateOf<Personaje?>(null) }
    var moviendo by remember { mutableStateOf<Personaje?>(null) }
    var olvidando by remember { mutableStateOf<Campana?>(null) }

    val exportar = rememberGuardarArchivo("application/json") { archivo ->
        val p = exportando ?: return@rememberGuardarArchivo
        exportando = null
        vm.exportar(p.id, archivo) { ok -> aviso(if (ok) "Personaje exportado" else "No se pudo exportar") }
    }
    val importar = rememberAbrirArchivo(arrayOf("application/json", "application/octet-stream", "*/*")) { archivo ->
        vm.importar(archivo) { id ->
            if (id != null) onAbrir(id) else aviso("El archivo no es un personaje válido", largo = true)
        }
    }

    val amplia = esAmplia()
    Column(Modifier.fillMaxSize()) {
        Cabecera(
            navegacion = { BotonIcono(onVolver, "Volver al inicio") { Icon(Icons.AutoMirrored.Sharp.ArrowBack, null, Modifier.size(24.dp)) } },
            acciones = {
                if (amplia && !personajes.isNullOrEmpty()) Boton("Nuevo personaje", onNuevo, variante = Variante.DORADO, icono = Glifo.MAS)
                BotonIcono(importar, "Importar personaje") { Icon(Icons.Sharp.FileOpen, null, Modifier.size(24.dp)) }
            }
        ) { TituloPantalla("Mis personajes") }
        val lista = personajes
        val datos = grupos
        when {
            lista == null || datos == null -> Cargando()
            lista.isEmpty() -> SinPersonajes(onNuevo, importar)
            else -> {
                if (!amplia) Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 560.dp).align(Alignment.CenterHorizontally)) {
                    Boton("Nuevo personaje", onNuevo, variante = Variante.DORADO, icono = Glifo.MAS, bloque = true)
                }
                val secciones = agrupar(lista, estado, datos)
                RejillaPersonajes(amplia, secciones.filter { !it.plegada }.maxOfOrNull { it.personajes.size } ?: 1) {
                    val conCabeceras = secciones.any { it.campana != null || it.grupo != null }
                    for (g in secciones) {
                        if (conCabeceras) {
                            item(key = "seccion_${g.clave}", span = { GridItemSpan(maxLineSpan) }) {
                                CabeceraSeccion(
                                    g,
                                    onPlegar = when {
                                        g.campana != null -> ({ vm.plegarCampana(g.campana.codigo, !g.plegada) })
                                        g.grupo != null -> ({ vm.plegarGrupo(g.grupo.id, !g.plegada) })
                                        else -> null
                                    },
                                    // Mientras tenga personajes, la campaña hace falta
                                    onOlvidar = g.campana?.takeIf { g.personajes.isEmpty() }?.let { k -> { olvidando = k } }
                                )
                            }
                        }
                        if (!g.plegada) items(g.personajes, key = { it.personaje.id }) { r ->
                            // Cada tarjeta con el tema de su ficha
                            CronicasMarcaTheme(ajustes.paraPersonaje(r.personaje)) {
                                TarjetaPersonaje(
                                    r, grande = amplia,
                                    onClick = {
                                        VistaPrevia.poner(r.personaje)
                                        onAbrir(r.personaje.id)
                                    }
                                ) { cerrar ->
                                    @Composable
                                    fun Accion(texto: String, peligro: Boolean = false, accion: () -> Unit) = DropdownMenuItem(
                                        text = { Text(texto, style = Tipos.ui, color = if (peligro) Marca.colores.sangre else Marca.colores.tinta) },
                                        onClick = { cerrar(); accion() }
                                    )
                                    if (vm.conCuenta) Accion("Campaña…") { moviendo = r.personaje }
                                    Accion("Exportar") {
                                        exportando = r.personaje
                                        exportar("${r.personaje.nombre.ifBlank { "personaje" }}.cronicas.json")
                                    }
                                    Accion("Eliminar", peligro = true) { borrando = r.personaje }
                                }
                            }
                        }
                    }
                    item { Box(Modifier.navigationBarsPadding()) }
                }
            }
        }
    }

    borrando?.let { p ->
        ConfirmarDialog(
            titulo = "Eliminar personaje",
            texto = textoEliminar(p.nombre, vm.conCuenta),
            onDismiss = { borrando = null },
            onConfirm = { vm.eliminar(p) }
        )
    }

    moviendo?.let { p ->
        ElegirCampanaDialog(
            titulo = "Campaña de ${p.nombre}",
            texto = null,
            campanas = vm.campanas,
            conocidas = estado.campanas,
            actual = p.mesa,
            onElegir = { vm.asignarCampana(p.id, it.codigo); moviendo = null },
            onDismiss = { moviendo = null }
        )
    }

    olvidando?.let { k ->
        ConfirmarDialog(
            titulo = "Quitar campaña",
            texto = "«${k.nombre}» deja de aparecer en este dispositivo. Con su código puedes volver a unirte.",
            confirmar = "Quitar",
            onDismiss = { olvidando = null },
            onConfirm = { vm.olvidarCampana(k.codigo) }
        )
    }
}

/**
 * Rejilla de tarjetas a pantalla completa. En una ventana [amplia] son grandes y van centradas, tantas por fila como
 * pida la sección más llena ([cuantas]); si sobra alto, quedan hacia el centro.
 */
@Composable
internal fun RejillaPersonajes(amplia: Boolean, cuantas: Int, modifier: Modifier = Modifier, contenido: LazyGridScope.() -> Unit) {
    if (!amplia) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(340.dp),
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = contenido
        )
        return
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val r = rejillaGrande(maxWidth, cuantas)
        LazyVerticalGrid(
            columns = GridCells.Fixed(r.columnas),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = r.lado, end = r.lado, top = 16.dp, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, BiasAlignment.Vertical(-0.35f)),
            content = contenido
        )
    }
}

/** Una sección de la lista: una campaña, un grupo de antes de las campañas, o los personajes sin ninguno. */
private class Seccion(
    val campana: Campana?,
    val grupo: GrupoLocal?,
    val personajes: List<ResumenPersonaje>,
    val plegada: Boolean
) {
    val clave: String get() = campana?.codigo ?: grupo?.let { "grupo_${it.id}" } ?: "sin"
    val titulo: String get() = campana?.nombre ?: grupo?.nombre ?: "Sin campaña"
}

/**
 * Primero las campañas, en el orden en que se conocieron; luego los personajes que aún no tienen, en los grupos que
 * tuvieran. Las campañas que se dirigen sin jugar en ellas solo salen en la vista de DM.
 */
private fun agrupar(lista: List<ResumenPersonaje>, estado: EstadoCampanas, grupos: DatosGrupos): List<Seccion> {
    val porCampana = lista.groupBy { it.personaje.mesa }
    // De una campaña que aún no se ha podido leer solo se sabe el código
    val desconocidas = porCampana.keys.filterNotNull().filter { estado.campana(it) == null }.map { Campana(it, "Campaña ${Codigos.formatear(it)}") }
    val campanas = (estado.campanas + desconocidas).mapNotNull { k ->
        val suyos = porCampana[k.codigo].orEmpty()
        if (suyos.isEmpty() && k.dirigida) null else Seccion(k, null, suyos, k.codigo in estado.plegadas)
    }
    val porGrupo = porCampana[null].orEmpty().groupBy { grupos.grupoDe(it.personaje.id) }
    val sueltos = grupos.campanas.mapNotNull { g -> porGrupo[g]?.let { Seccion(null, g, it, g.id in grupos.plegadas) } } +
        listOfNotNull(porGrupo[null]?.let { Seccion(null, null, it, false) })
    return campanas + sueltos
}

/** Cabecera de sección: icono, nombre y número de personajes; se pliega al tocarla. */
@Composable
private fun CabeceraSeccion(s: Seccion, onPlegar: (() -> Unit)?, onOlvidar: (() -> Unit)?) {
    val c = Marca.colores
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onPlegar != null) Modifier.clickable(onClick = onPlegar) else Modifier)
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (s.campana != null) EscudoCampana(s.campana, 40.dp)
        // El título se lleva todo el espacio libre que necesite; los botones quedan a la derecha
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlacaTitulo(s.titulo, Modifier.weight(1f, fill = false))
            Text("${s.personajes.size}", style = Tipos.uiSm, color = c.tintaSuave)
        }
        if (onOlvidar != null) {
            BotonIcono(onOlvidar, "Quitar la campaña ${s.titulo}") { IconoGlifo(Glifo.CERRAR, tamano = 14.dp, color = c.tintaSuave) }
        } else if (onPlegar != null) {
            Icon(
                if (s.plegada) Icons.Sharp.ExpandMore else Icons.Sharp.ExpandLess,
                contentDescription = if (s.plegada) "Desplegar" else "Plegar",
                tint = c.oro
            )
        }
    }
}

/** Lo que se avisa antes de eliminar un personaje. */
internal fun textoEliminar(nombre: String, conCuenta: Boolean): String =
    if (conCuenta) "¿Eliminar a $nombre? Se borrará su ficha de tu cuenta y de todos tus dispositivos. En este dispositivo queda una copia de seguridad, sin el retrato, en Ajustes."
    else "¿Eliminar a $nombre? Se borrará toda su ficha. En este dispositivo queda una copia de seguridad, sin el retrato, en Ajustes."

@Composable
private fun SinPersonajes(onNuevo: () -> Unit, onImportar: () -> Unit) {
    Box(Modifier.fillMaxSize().navigationBarsPadding(), contentAlignment = Alignment.Center) {
        EstadoVacio(
            "Bienvenido a la Marca del Este",
            "Crea tu primer aventurero para empezar su ficha."
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Boton("Crear personaje", onNuevo, variante = Variante.DORADO)
                Boton("Importar personaje", onImportar)
            }
        }
    }
}

/** La tarjeta de un personaje, con su menú: [menu] recibe la función que lo cierra. [grande]: para ventanas anchas. */
@Composable
fun TarjetaPersonaje(
    r: ResumenPersonaje,
    onClick: () -> Unit,
    conJugador: Boolean = false,
    grande: Boolean = false,
    menu: @Composable (cerrar: () -> Unit) -> Unit
) {
    val p = r.personaje
    var abierto by remember { mutableStateOf(false) }
    val clase = Clases.porId(p.claseId)?.nombre ?: p.claseNombre.ifBlank { null }
    val especie = Especies.porId(p.especieId)?.nombre ?: p.especieNombre
    // Igual que en la cabecera de la ficha: «Druida · Semiorco · NV 1»
    val linea = listOfNotNull(p.jugador.takeIf { conJugador && it.isNotBlank() }, clase ?: "Sin clase", especie.ifBlank { null }, "NV ${p.nivel}").joinToString(" · ")
    Box {
        if (grande) EntradaGrande(
            nombre = p.nombre,
            retrato = remember(p.fotoPath) { modeloRetrato(p.fotoPath) },
            linea = linea,
            pg = r.estado?.pgActuales,
            pgMax = r.estado?.pgMaximos,
            llama = llamaDe(p.claseId),
            onClick = onClick,
            onMenu = { abierto = true },
            clave = p.id.toString()
        ) else EntradaLista(
            nombre = p.nombre,
            retrato = remember(p.fotoPath) { modeloRetrato(p.fotoPath) },
            linea = linea,
            pg = r.estado?.pgActuales,
            pgMax = r.estado?.pgMaximos,
            llama = llamaDe(p.claseId),
            onClick = onClick,
            onClickLargo = { abierto = true },
            onMenu = { abierto = true },
            clave = p.id.toString()
        )
        // El menú sale junto a los tres puntos, en la esquina de la tarjeta
        Box(Modifier.align(Alignment.TopEnd).padding(top = 48.dp, end = 16.dp)) {
            MenuHud(expanded = abierto, onDismissRequest = { abierto = false }) { menu { abierto = false } }
        }
    }
}
