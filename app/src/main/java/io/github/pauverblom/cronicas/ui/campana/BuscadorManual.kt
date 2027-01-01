package io.github.pauverblom.cronicas.ui.campana

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.sharp.ArrowBack
import androidx.compose.material.icons.sharp.Add
import androidx.compose.material.icons.sharp.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import io.github.pauverblom.cronicas.data.documento.MonstruoEstandar
import io.github.pauverblom.cronicas.data.documento.bestiarioDesdeJson
import io.github.pauverblom.cronicas.ui.common.Ilustraciones
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Dialogo
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.hud.VentanaArte
import io.github.pauverblom.cronicas.ui.plataforma.ManejarAtras
import io.github.pauverblom.cronicas.ui.plataforma.VentanaCompleta
import io.github.pauverblom.cronicas.ui.plataforma.propiedadesDialogo
import io.github.pauverblom.cronicas.ui.plataforma.rememberLectorTexto
import io.github.pauverblom.cronicas.ui.theme.ColoresFijos
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

/** Una vez leído, para no volver a leerlo cada vez que se abre. */
private var leido: List<MonstruoEstandar>? = null

/** Las criaturas de los manuales; null mientras se leen. */
@Composable
internal fun rememberBestiario(): List<MonstruoEstandar>? {
    val leer = rememberLectorTexto()
    return produceState(leido) {
        if (value == null) value = runCatching { bestiarioDesdeJson(leer("monstruos.json")) }.onFailure { println("Bestiario: $it") }.getOrDefault(emptyList()).also { if (it.isNotEmpty()) leido = it }
    }.value
}

/** Las de [todas] que se buscan: por su nombre, su grupo o su tipo. Delante, las que empiezan así. */
internal fun buscarEstandar(todas: List<MonstruoEstandar>, busca: String, origen: String?): List<MonstruoEstandar> {
    val b = busca.trim().sinTildes()
    return todas.filter { (origen == null || it.origen == origen) && coincide(busca, it.nombre, it.grupo.orEmpty(), it.tipo.orEmpty()) }
        .sortedWith(compareBy({ b.isNotEmpty() && !it.nombre.sinTildes().startsWith(b) }, { b.isNotEmpty() && b !in it.nombre.sinTildes() }))
}

/** Lo que se busca en los manuales. Vive con la campaña abierta: al girar la tablet el panel cambia de sitio, y esto sigue igual. */
internal class BusquedaManual {
    var abierta by mutableStateOf(false)
    var busca by mutableStateOf("")
    var origen by mutableStateOf<String?>(null)
    var vista by mutableStateOf<String?>(null)
    val lista = LazyListState()
}

/** El bestiario de los manuales, a pantalla completa: la lista, y al lado (o encima, en el móvil) la ficha de la que se toca. */
@Composable
internal fun BuscadorManual(manual: BusquedaManual, puestos: Set<String>, onAnadir: (MonstruoEstandar) -> Unit, onCerrar: () -> Unit) {
    val c = Marca.colores
    val todas = rememberBestiario()
    var busca by manual::busca
    var origen by manual::origen
    var vista by manual::vista
    val estado = manual.lista
    val lista = remember(todas, busca, origen) { buscarEstandar(todas.orEmpty(), busca, origen) }
    Dialog(onDismissRequest = onCerrar, properties = propiedadesDialogo()) {
        VentanaCompleta()
        BoxWithConstraints(Modifier.fillMaxSize().background(c.noche).safeDrawingPadding()) {
            val dos = maxWidth >= 840.dp
            // Al lado de la lista, siempre una de las que se ven: si no, se añadiría la de la búsqueda anterior
            val x = if (dos) lista.firstOrNull { it.id == vista } ?: lista.firstOrNull() else todas?.firstOrNull { it.id == vista }
            val ficha = !dos && x != null
            ManejarAtras(ficha) { vista = null }
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().background(c.vitela100).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    BotonIcono({ if (ficha) vista = null else onCerrar() }, if (ficha) "Volver a la lista" else "Volver a la campaña") {
                        Icon(Icons.AutoMirrored.Sharp.ArrowBack, null, Modifier.size(24.dp))
                    }
                    Text("Monstruos de los manuales", Modifier.weight(1f).padding(8.dp).semantics { heading() }, style = Tipos.encabezado, color = c.oro)
                }
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    if (!ficha) Column(if (dos) Modifier.width(440.dp).fillMaxHeight() else Modifier.fillMaxSize()) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Buscador(busca, { busca = it; estado.requestScrollToItem(0) }, "Nombre o tipo: dragón, animal…")
                            Selector(listOf(null, MonstruoEstandar.CRONICAS, MonstruoEstandar.CAJA_ROJA, MonstruoEstandar.VISIRTAN), origen, { if (it == MonstruoEstandar.CRONICAS) "Crónicas" else it ?: "Todos" }) { origen = it; estado.requestScrollToItem(0) }
                        }
                        if (todas != null && lista.isEmpty()) Text(
                            if (todas.isEmpty()) "No se ha podido leer el bestiario." else "Ninguno se llama así.", Modifier.padding(horizontal = 16.dp), style = Tipos.ui, color = c.tintaSuave
                        )
                        LazyColumn(Modifier.weight(1f).fillMaxWidth(), estado, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
                            items(lista, key = { it.id }) { m -> FilaEstandar(m, dos && m.id == x?.id, m.id in puestos, { vista = m.id }) { onAnadir(m) } }
                        }
                    }
                    if (dos) Box(Modifier.width(1.dp).fillMaxHeight().background(c.regla))
                    if (x != null) key(x.id) {
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            Column(
                                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) { FichaEstandar(x, Modifier.widthIn(max = 760.dp)) }
                            val puesto = x.id in puestos
                            Row(
                                Modifier.fillMaxWidth().background(c.vitela100).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
                            ) {
                                if (puesto) Text("Ya está en tu lista. Para hacer una variante, duplícalo allí.", Modifier.weight(1f), style = Tipos.ui, color = c.tintaSuave)
                                Boton(if (puesto) "Añadido" else "Añadir", { onAnadir(x) }, activo = !puesto, variante = Variante.DORADO, imagen = if (puesto) Icons.Sharp.Check else Icons.Sharp.Add)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilaEstandar(m: MonstruoEstandar, elegida: Boolean, puesto: Boolean, onVer: () -> Unit, onAnadir: () -> Unit) {
    val c = Marca.colores
    Column(Modifier.background(if (elegida) c.oro.copy(alpha = 0.14f) else Color.Transparent)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = "Ver la ficha", role = Role.Button, onClick = onVer).semantics { selected = elegida }.padding(start = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Miniatura(m, 60.dp)
            Column(Modifier.weight(1f)) {
                Text(m.nombre, style = cinzel(17), color = c.tinta)
                Text("CA ${m.ca} · PG ${m.pg} · DG ${m.dg}", style = Tipos.uiSm, color = c.tinta)
                Text(m.origen + if (puesto) " · en tu lista" else "", style = Tipos.uiSm, color = if (puesto) c.oro else c.tintaSuave)
            }
            BotonIcono(onAnadir, if (puesto) "Ya está en mi lista: ${m.nombre}" else "Añadir a mi lista: ${m.nombre}", Modifier.size(48.dp), activo = !puesto) {
                Icon(if (puesto) Icons.Sharp.Check else Icons.Sharp.Add, null, Modifier.size(24.dp), tint = if (puesto) c.tintaSuave else c.oro)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.regla))
    }
}

/** El dibujo sobre papel; si ningún libro lo trae, una huella. */
@Composable
private fun Miniatura(m: MonstruoEstandar, lado: Dp) {
    val c = Marca.colores
    val uri = m.dibujo?.let(Ilustraciones::monstruo)
    Box(Modifier.size(lado).background(if (uri != null) ColoresFijos.papelArte else c.vitela300), contentAlignment = Alignment.Center) {
        if (uri != null) AsyncImage(uri, null, Modifier.matchParentSize().padding(3.dp), colorFilter = ColorFilter.tint(ColoresFijos.papelArte, BlendMode.Multiply))
        else Icon(PanelDm.MONSTRUOS.icono, null, Modifier.size(lado * 0.45f), tint = c.tintaSuave.copy(alpha = 0.5f))
    }
}

/** Todo lo que dicen los manuales de una criatura. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FichaEstandar(m: MonstruoEstandar, modifier: Modifier = Modifier) {
    val c = Marca.colores
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val uri = m.dibujo?.let(Ilustraciones::monstruo)
            if (uri == null) Miniatura(m, 60.dp)
            Column(Modifier.weight(1f)) {
                Text(m.nombre, Modifier.semantics { heading() }, style = cinzel(26), color = c.tinta)
                Text(m.lugar, style = Tipos.uiSm, color = c.tintaSuave)
            }
            EscudoCa(m.ca, ancho = 46.dp)
        }
        m.dibujo?.let(Ilustraciones::monstruo)?.let { VentanaArte(it, m.nombre, 280.dp) }
        if (m.antiguo) Text(
            (if (m.origen == MonstruoEstandar.VISIRTAN) "Es de Visirtán, un suplemento del reglamento anterior" else "Es de la caja roja, un reglamento anterior") +
                ": puede que tengas que ajustar sus datos. Lo de «Especial» es un resumen nuestro de su texto.", style = Tipos.uiSm, color = c.oro)
        m.nota?.let { Text(it, style = Tipos.uiSm, color = c.oro) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((k, v) in listOf("PG" to "${m.pg}", "Ataques" to m.ataques, "Salvación" to m.salvacionEntera, "Moral" to m.moral) + m.otros) Column {
                Text(k.uppercase(), style = Tipos.etiquetaCaps, color = c.oro)
                Text(v, style = Tipos.ui, color = c.tinta)
            }
        }
        Column(Modifier.heightIn(min = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { for (p in m.texto) Text(p, style = Tipos.cuerpo, color = c.tinta) }
    }
}

/** La ficha de los manuales de un monstruo de la campaña que salió de ellos. */
@Composable
internal fun FichaEstandarDialog(id: String, onCerrar: () -> Unit) {
    val m = rememberBestiario()?.firstOrNull { it.id == id } ?: return
    Dialogo("En el manual", onCerrar, acciones = { Boton("Cerrar", onCerrar) }, ancho = 760.dp) { FichaEstandar(m) }
}
