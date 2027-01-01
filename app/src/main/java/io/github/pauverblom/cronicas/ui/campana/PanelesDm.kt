package io.github.pauverblom.cronicas.ui.campana

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.sharp.Send
import androidx.compose.material.icons.sharp.Add
import androidx.compose.material.icons.sharp.AddPhotoAlternate
import androidx.compose.material.icons.sharp.Bookmark
import androidx.compose.material.icons.sharp.Close
import androidx.compose.material.icons.sharp.ContentCopy
import androidx.compose.material.icons.sharp.Delete
import androidx.compose.material.icons.sharp.Draw
import androidx.compose.material.icons.sharp.Edit
import androidx.compose.material.icons.sharp.LocationOn
import androidx.compose.material.icons.sharp.MoreVert
import androidx.compose.material.icons.sharp.Person
import androidx.compose.material.icons.sharp.Remove
import androidx.compose.material.icons.sharp.Search
import androidx.compose.material.icons.sharp.Share
import androidx.compose.material.icons.sharp.UploadFile
import androidx.compose.material.icons.sharp.Visibility
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.pauverblom.cronicas.data.campana.Ambiente
import io.github.pauverblom.cronicas.data.campana.Campana
import io.github.pauverblom.cronicas.data.sync.Codigos
import io.github.pauverblom.cronicas.data.campana.ImagenCampana
import io.github.pauverblom.cronicas.data.documento.Documento
import io.github.pauverblom.cronicas.data.documento.CON_EJEMPLARES
import io.github.pauverblom.cronicas.data.documento.EnEscena
import io.github.pauverblom.cronicas.data.documento.MonstruoEstandar
import io.github.pauverblom.cronicas.data.documento.ficha
import io.github.pauverblom.cronicas.data.documento.EntradaIndice
import io.github.pauverblom.cronicas.data.documento.ImagenPreparada
import io.github.pauverblom.cronicas.data.documento.MesaDm
import io.github.pauverblom.cronicas.data.documento.Monstruo
import io.github.pauverblom.cronicas.data.documento.NotaDm
import io.github.pauverblom.cronicas.data.documento.TipoEntrada
import io.github.pauverblom.cronicas.data.documento.paginaPdf
import io.github.pauverblom.cronicas.data.nuevoUidNota
import io.github.pauverblom.cronicas.ui.common.CampoNumero
import io.github.pauverblom.cronicas.ui.common.ConfirmarDialog
import io.github.pauverblom.cronicas.ui.common.Desplegable
import io.github.pauverblom.cronicas.ui.common.DesplegableEditable
import io.github.pauverblom.cronicas.ui.common.FormularioDialog
import io.github.pauverblom.cronicas.ui.common.RejillaCampos
import io.github.pauverblom.cronicas.ui.common.dosColumnas
import io.github.pauverblom.cronicas.ui.common.llamaDe
import io.github.pauverblom.cronicas.ui.common.signo
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Campo
import io.github.pauverblom.cronicas.ui.hud.Dialogo
import io.github.pauverblom.cronicas.ui.hud.Etiqueta
import io.github.pauverblom.cronicas.ui.hud.MenuHud
import io.github.pauverblom.cronicas.ui.hud.Pintura
import io.github.pauverblom.cronicas.ui.hud.Placa
import io.github.pauverblom.cronicas.ui.hud.Retrato
import io.github.pauverblom.cronicas.ui.hud.Tono
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.hud.colorEstadoPg
import io.github.pauverblom.cronicas.ui.hud.encogido
import io.github.pauverblom.cronicas.data.ImagenLista
import io.github.pauverblom.cronicas.ui.plataforma.ahora
import io.github.pauverblom.cronicas.ui.plataforma.formatoFechaHora
import io.github.pauverblom.cronicas.ui.plataforma.modeloRetrato
import io.github.pauverblom.cronicas.ui.plataforma.rememberAbrirArchivo
import io.github.pauverblom.cronicas.ui.plataforma.rememberAbrirPdf
import io.github.pauverblom.cronicas.ui.plataforma.rememberAviso
import io.github.pauverblom.cronicas.ui.plataforma.rememberCompartirTexto
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos
import io.github.pauverblom.cronicas.ui.tinta.miniaturaPdf
import kotlin.math.roundToInt

/** Lo que comparten los paneles: la campaña, lo que se sabe de ella y dónde se pinta cada uno. */
internal class MesaAbierta(
    val campana: Campana, val vm: DmViewModel, val datos: MesaDm, val documentos: List<Documento>?, val notasAMano: List<Documento>,
    val fichas: List<FichaMesa>?, val cargados: Boolean, val enviadas: List<ImagenCampana>?, val falloEnviadas: Boolean,
    val onVerFicha: (FichaMesa) -> Unit
) {
    val codigo get() = campana.codigo
    fun documento(id: String?) = id?.let { documentos?.firstOrNull { d -> d.id == it } }
}

/** El hueco de un panel en la pantalla. */
internal class Hueco(val modifier: Modifier, val onCerrar: () -> Unit)

@Composable
private fun Hueco.Marco(panel: PanelDm, pie: (@Composable () -> Unit)? = null, contenido: @Composable ColumnScope.() -> Unit) =
    MarcoPanel(panel, onCerrar, modifier, pie, contenido)

@Composable
internal fun Panel(panel: PanelDm, m: MesaAbierta, hueco: Hueco) = when (panel) {
    PanelDm.PERSONAJES -> PanelPersonajes(m, hueco)
    PanelDm.MONSTRUOS -> PanelMonstruos(m, hueco)
    PanelDm.INDICE -> PanelIndice(m, hueco)
    PanelDm.NOTAS -> PanelNotas(m, hueco)
    PanelDm.PDF -> PanelPdf(m, hueco)
    PanelDm.IMAGENES -> PanelImagenes(m, hueco)
    PanelDm.AMBIENTE -> PanelAmbiente(m, hueco)
    PanelDm.CAMPANA -> PanelCampana(m, hueco)
}

@Composable
private fun Seccion(texto: String) = Text(texto.uppercase(), Modifier.padding(top = 4.dp).semantics { heading() }, style = Tipos.etiquetaCaps, color = Marca.colores.oro)

@Composable
private fun Explicacion(texto: String, error: Boolean = false) = Text(texto, style = Tipos.uiSm, color = if (error) Marca.colores.sangre else Marca.colores.tintaSuave)

/** Una fila de lista con su raya debajo. */
@Composable
private fun Fila(onClick: (() -> Unit)?, etiqueta: String? = null, elegida: Boolean = false, contenido: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val c = Marca.colores
    Column(Modifier.background(if (elegida) c.oro.copy(alpha = 0.14f) else Color.Transparent)) {
        Row(
            Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClickLabel = etiqueta, role = Role.Button, onClick = onClick) else Modifier)
                .heightIn(min = 46.dp).semantics { selected = elegida }.padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = contenido
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.regla))
    }
}

@Composable
private fun Accion(icono: ImageVector, descripcion: String, color: Color = Marca.colores.oro, activo: Boolean = true, onClick: () -> Unit) =
    BotonIcono(onClick, descripcion, Modifier.size(42.dp), activo = activo) { Icon(icono, null, Modifier.size(20.dp), tint = color) }

// ── Personajes ──

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PanelPersonajes(m: MesaAbierta, hueco: Hueco) = hueco.Marco(PanelDm.PERSONAJES) {
    val c = Marca.colores
    val fichas = m.fichas.orEmpty()
    if (fichas.isEmpty()) Explicacion(if (m.cargados) "Todavía no se ha unido ningún personaje. Pasa a los jugadores el código, que está en Campaña." else "Buscando personajes…")
    Tarjetas(fichas, { it.personaje.id }) { f, sitio ->
        val h = f.hoja
        Placa(sitio) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Retrato(remember(f.personaje.fotoPath) { modeloRetrato(f.personaje.fotoPath) }, f.personaje.nombre, llamaDe(f.personaje.claseId), 44.dp)
                    Column(Modifier.weight(1f)) {
                        Text(f.personaje.nombre, Modifier.encogido(0.7f), style = cinzel(17), color = c.tinta)
                        Text(
                            listOf(h.nombreClase.ifBlank { "Sin clase" }, h.nombreEspecie, "NV ${h.nivel}").filter { it.isNotBlank() }.joinToString(" · "),
                            style = Tipos.uiSm, color = c.tintaSuave
                        )
                    }
                    EscudoCa("${h.ca.total}")
                }
                BarraPg(f.estado.pgActuales, f.estado.pgMaximos)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Dato("BA", signo(h.ba))
                        Dato("MOV", "${h.movimiento} m")
                        for (x in f.condiciones) Etiqueta(x.nombre, tono = Tono.PELIGRO)
                    }
                    Box(Modifier.clickable(role = Role.Button) { m.onVerFicha(f) }.semantics { contentDescription = "Ver la ficha de ${f.personaje.nombre}" }.heightIn(min = 40.dp).padding(start = 10.dp), contentAlignment = Alignment.Center) {
                        Text("Ver ficha", style = Tipos.ui, color = c.oro)
                    }
                }
            }
        }
    }
}

// ── Monstruos ──

@Composable
private fun PanelMonstruos(m: MesaAbierta, hueco: Hueco) {
    val c = Marca.colores
    var busca by rememberSaveable { mutableStateOf("") }
    var editando by remember { mutableStateOf<Monstruo?>(null) }
    var pgDe by remember { mutableStateOf<EnEscena?>(null) }
    var vaciando by remember { mutableStateOf(false) }
    val manuales = rememberBestiario()
    // La que enseña también lo demás: moral, salvación, notas…
    var abierta by rememberSaveable { mutableStateOf<String?>(null) }
    // El que se ve entero: el primero, hasta que se toca otro
    var tocado by rememberSaveable { mutableStateOf<String?>(null) }
    val manual = m.vm.manual
    hueco.Marco(PanelDm.MONSTRUOS, pie = {
        // En una fila, que el panel de una tablet en vertical es bajo; con los nombres enteros donde caben
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val ancho = maxWidth >= 560.dp
            Row(horizontalArrangement = Arrangement.spacedBy(if (ancho) 12.dp else 4.dp)) {
                Boton(
                    if (ancho) "Buscar en los manuales" else "Manuales", { manual.abierta = true }, Modifier.weight(if (ancho) 1f else 1.08f), imagen = Icons.Sharp.Search, bloque = true,
                    variante = Variante.DORADO, margen = 14.dp, descripcion = "Buscar en los manuales"
                )
                Boton(
                    if (ancho) "Nuevo monstruo" else "A mano", {
                        val a = m.vm.abierto?.takeIf { d -> m.documento(d.id) != null }
                        editando = Monstruo(nuevoUidNota(), "", documento = a?.id, pagina = a?.editor?.actual?.plus(1))
                    }, Modifier.weight(1f), imagen = Icons.Sharp.Add, bloque = true, margen = 14.dp, descripcion = "Nuevo monstruo a mano"
                )
            }
        }
    }) {
        Buscador(busca, { busca = it }, "Buscar en mis monstruos")
        val escena = if (CON_EJEMPLARES) m.datos.enEscena else emptyList()
        if (escena.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Seccion("En escena") }
                if (escena.size > 1) Text("Quitar todos", Modifier.clickable(role = Role.Button) { vaciando = true }.padding(6.dp), style = Tipos.uiSm, color = c.tintaSuave)
            }
            val abierto = tocado ?: escena.first().id
            Tarjetas(escena, { it.id }) { e, sitio ->
                TarjetaEscena(m, e, e.id == abierto, sitio, onTocar = { tocado = if (e.id == abierto) "" else e.id }, onPg = { pgDe = e })
            }
        }
        if (CON_EJEMPLARES) Seccion("Mis monstruos")
        val lista = m.datos.monstruos.filter { coincide(busca, it.nombre, it.especial.orEmpty(), it.notas) }
        if (lista.isEmpty()) Explicacion(
            if (m.datos.monstruos.isEmpty()) "Búscalos en los manuales, que ya traen sus datos, o apúntalos a mano. Solo los ves tú." else "Ninguno se llama así."
        )
        Tarjetas(lista, { it.id }) { x, sitio ->
            TarjetaMonstruo(m, x, manuales?.firstOrNull { it.id == x.estandar }, x.id == abierta, sitio, onTocar = { abierta = if (x.id == abierta) null else x.id }, onEditar = { editando = x })
        }
    }
    editando?.let { x ->
        MonstruoDialog(
            x, m, manuales?.firstOrNull { it.id == x.estandar }, nuevo = m.datos.monstruo(x.id) == null, onDismiss = { editando = null },
            onGuardar = { m.vm.poner(m.codigo, it); editando = null }, onBorrar = { m.vm.borrarMonstruo(m.codigo, x); editando = null }
        )
    }
    if (manual.abierta) BuscadorManual(
        manual, m.datos.monstruos.mapNotNull { it.estandar }.toSet(), { m.vm.anadirEstandar(m.codigo, it) }, onCerrar = { manual.abierta = false }
    )
    pgDe?.let { e ->
        var cuanto by remember(e) { mutableStateOf("") }
        val n = cuanto.toIntOrNull() ?: 0
        fun cambiar(x: Int) { m.vm.cambiarPg(m.codigo, e.id, x); pgDe = null }
        Dialogo(e.nombre, { pgDe = null }, acciones = {
            Boton("Dañar", { cambiar(-n) }, variante = Variante.PELIGRO, activo = n > 0)
            Boton("Curar", { cambiar(n) }, variante = Variante.DORADO, activo = n > 0)
        }) { CampoNumero(cuanto, { cuanto = it }, "Puntos de golpe", maxLength = 4, enfocarAlAbrir = true) }
    }
    if (vaciando) ConfirmarDialog("Quitar todos de escena", "Siguen en «Mis monstruos». Los PG de cada uno se pierden.", "Quitar", onDismiss = { vaciando = false }) {
        m.vm.retirar(m.codigo, m.datos.enEscena.map { it.id })
    }
}

/** La ficha de consulta de un monstruo: lo que hace falta en el combate, siempre a la vista; al tocarla, lo demás. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TarjetaMonstruo(m: MesaAbierta, x: Monstruo, manual: MonstruoEstandar?, abierta: Boolean, sitio: Modifier, onTocar: () -> Unit, onEditar: () -> Unit) {
    val c = Marca.colores
    val f = remember(x, manual) { x.ficha(manual) }
    var enManual by remember { mutableStateOf(false) }
    @Composable fun Linea(etiqueta: String, valor: String) = Text(
        buildAnnotatedString {
            withStyle(Tipos.etiquetaCaps.toSpanStyle().copy(color = c.oro)) { append(etiqueta.uppercase() + "  ") }
            append(valor)
        }, style = Tipos.ui, color = c.tinta
    )
    @Composable fun Enlace(texto: String, onClick: () -> Unit) =
        Text(texto, Modifier.clickable(role = Role.Button, onClick = onClick).padding(vertical = 10.dp), style = Tipos.ui, color = c.oro)
    Placa(sitio, pintura = if (abierta) Pintura.Metal else Pintura.Hierro, onClick = onTocar) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(x.nombre, style = cinzel(17), color = c.tinta)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("PG ${if (x.pg > 0) "${x.pg}" else "–"}", style = cinzel(16), color = c.oro)
                        if (f.dg.isNotBlank()) Text("DG ${f.dg}", Modifier.weight(1f), style = Tipos.uiSm, color = c.tintaSuave)
                    }
                }
                EscudoCa(x.ca, ancho = 40.dp)
            }
            val ataque = listOf(x.ataques, x.dano).filter { it.isNotBlank() }.joinToString(" · ")
            if (ataque.isNotEmpty()) Linea("Ataque", ataque)
            if (f.especial.isNotBlank()) Linea("Especial", f.especial)
            else if (f.enElTexto) Enlace("Sus habilidades, en el texto del manual") { enManual = true }
            if (abierta) {
                if (x.moral.isNotBlank()) Linea("Moral", x.moral)
                if (x.salvacion.isNotBlank()) Linea("Salvación", x.salvacion)
                if (f.notas.isNotBlank()) Explicacion(f.notas)
                m.documento(x.documento)?.let { d ->
                    Enlace(d.titulo + (x.pagina?.let { ", pág. $it" } ?: "")) {
                        val hoja = x.pagina?.let { m.vm.paginasDe(d).getOrNull(it - 1) }
                        if (hoja != null) m.vm.irA(d.id, hoja) else m.vm.activar(d.id)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    if (manual != null) Enlace("Ver en el manual") { enManual = true }
                    Enlace("Editar", onEditar)
                    Enlace("Duplicar") { m.vm.duplicarMonstruo(m.codigo, x) }
                }
            }
        }
    }
    if (enManual && manual != null) FichaEstandarDialog(manual.id) { enManual = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TarjetaEscena(m: MesaAbierta, e: EnEscena, abierta: Boolean, sitio: Modifier, onTocar: () -> Unit, onPg: () -> Unit) {
    val c = Marca.colores
    val x = m.datos.monstruo(e.monstruo)
    Placa(sitio, pintura = if (abierta) Pintura.Metal else Pintura.Hierro, onClick = onTocar) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(e.nombre, Modifier.encogido(0.7f), style = cinzel(17), color = if (e.pg > 0) c.tinta else c.tintaSuave)
                    val d = m.documento(x?.documento)
                    val pagina = x?.pagina
                    if (abierta && d != null) Text(
                        d.titulo + (pagina?.let { ", pág. $it" } ?: ""),
                        Modifier.clickable(onClickLabel = "Ir a la página", role = Role.Button) {
                            val hojas = m.vm.paginasDe(d)
                            val hoja = pagina?.let { hojas.getOrNull(it - 1) }
                            if (hoja != null) m.vm.irA(d.id, hoja) else m.vm.activar(d.id)
                        }.padding(vertical = 4.dp),
                        style = Tipos.uiSm, color = c.tintaSuave
                    )
                }
                EscudoCa(x?.ca.orEmpty(), ancho = if (abierta) 42.dp else 36.dp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Puntos de golpe", Modifier.weight(1f), style = Tipos.ui, color = c.tinta)
                Redondo(Icons.Sharp.Remove, "Quitar un PG a ${e.nombre}", e.pg > 0) { m.vm.cambiarPg(m.codigo, e.id, -1) }
                Text(
                    "${e.pg}/${e.pgMax}", Modifier.clickable(onClickLabel = "Dañar o curar varios", role = Role.Button, onClick = onPg).padding(horizontal = 10.dp, vertical = 8.dp),
                    style = cinzel(18), color = colorEstadoPg(c, e.pg, e.pgMax), textAlign = TextAlign.Center
                )
                Redondo(Icons.Sharp.Add, "Devolver un PG a ${e.nombre}", e.pg < e.pgMax) { m.vm.cambiarPg(m.codigo, e.id, 1) }
            }
            if (abierta) {
                if (x != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((k, v) in listOf("Ataque" to x.ataques, "Daño" to x.dano, "Moral" to x.moral, "Salva" to x.salvacion).filter { (k, v) -> v.isNotBlank() || k != "Daño" }) Column {
                        Text(k.uppercase(), style = Tipos.etiquetaCaps, color = c.oro)
                        Text(v.ifBlank { "–" }, style = if (v.length > 24) Tipos.ui else cinzel(17), color = c.tinta)
                    }
                }
                if (!x?.notas.isNullOrBlank()) Explicacion(x!!.notas)
                x?.estandar?.let { id ->
                    var enManual by remember { mutableStateOf(false) }
                    Text("Ver en el manual", Modifier.clickable(role = Role.Button) { enManual = true }.padding(vertical = 6.dp), style = Tipos.uiSm, color = c.oro)
                    if (enManual) FichaEstandarDialog(id) { enManual = false }
                }
                Text("Quitar de escena", Modifier.clickable(role = Role.Button) { m.vm.retirar(m.codigo, listOf(e.id)) }.padding(vertical = 6.dp), style = Tipos.uiSm, color = c.oro)
            }
        }
    }
}

@Composable
private fun Redondo(icono: ImageVector, descripcion: String, activo: Boolean, onClick: () -> Unit) {
    val c = Marca.colores
    BotonIcono(
        onClick, descripcion, Modifier.size(40.dp).background(c.vitela300, androidx.compose.foundation.shape.CircleShape).border(1.dp, c.dorado, androidx.compose.foundation.shape.CircleShape),
        activo = activo
    ) { Icon(icono, null, Modifier.size(20.dp), tint = if (activo) c.oro else c.tintaSuave) }
}

@Composable
private fun MonstruoDialog(x: Monstruo, m: MesaAbierta, manual: MonstruoEstandar?, nuevo: Boolean, onDismiss: () -> Unit, onGuardar: (Monstruo) -> Unit, onBorrar: () -> Unit) {
    // Los DG y lo especial, en su campo aunque vengan de las notas de la 1.2.2; no cambia nada hasta que se guarda
    var e by remember { mutableStateOf(x.ficha(manual).let { x.copy(dg = it.dg, especial = it.especial, notas = it.notas) }) }
    var pg by remember { mutableStateOf(if (nuevo) "" else "${x.pg}") }
    var pagina by remember { mutableStateOf(x.pagina?.toString().orEmpty()) }
    var borrando by remember { mutableStateOf(false) }
    FormularioDialog(
        if (nuevo) "Nuevo monstruo" else "Monstruo", onDismiss, ancho = 720.dp, guardarActivo = e.nombre.isNotBlank(),
        extraBoton = if (nuevo) null else ({ Boton("Borrar", { borrando = true }, variante = Variante.PELIGRO) }),
        onGuardar = { onGuardar(e.copy(nombre = e.nombre.trim(), pg = pg.toIntOrNull() ?: 0, pagina = pagina.toIntOrNull()?.takeIf { it > 0 && e.documento != null })) }
    ) {
        x.estandar?.let { id ->
            var enManual by remember { mutableStateOf(false) }
            Boton("Ver en el manual", { enManual = true }, compacto = true)
            if (enManual) FichaEstandarDialog(id) { enManual = false }
        }
        RejillaCampos {
            Campo(e.nombre, { e = e.copy(nombre = it.take(80)) }, "Nombre", Modifier.dosColumnas(), enfocarAlAbrir = nuevo)
            Campo(e.ca, { e = e.copy(ca = it.take(12)) }, "CA")
            CampoNumero(pg, { pg = it }, "Puntos de golpe", maxLength = 5)
            Campo(e.dg.orEmpty(), { e = e.copy(dg = it.take(40)) }, "Dados de golpe", marcador = "4 (d8)")
            Campo(e.moral, { e = e.copy(moral = it.take(40)) }, "Moral")
            Campo(e.ataques, { e = e.copy(ataques = it.take(200)) }, "Ataques", marcador = "2 garras, 1 mordisco")
            Campo(e.dano, { e = e.copy(dano = it.take(200)) }, "Daño", marcador = "1d6 / 1d6 / 1d8")
            Campo(e.especial.orEmpty(), { e = e.copy(especial = it.take(1000)) }, "Habilidades especiales", Modifier.dosColumnas(), unaLinea = false, minLineas = 2, marcador = "Veneno, infravisión…")
            Campo(e.salvacion, { e = e.copy(salvacion = it.take(80)) }, "Salvación", Modifier.dosColumnas(), marcador = "Guerrero 2")
            Campo(e.notas, { e = e.copy(notas = it.take(4000)) }, "Notas", Modifier.dosColumnas(), unaLinea = false, minLineas = 3)
            val docs = m.documentos.orEmpty()
            if (docs.isNotEmpty()) {
                Desplegable("PDF", listOf<Documento?>(null) + docs, m.documento(e.documento), { it?.titulo ?: "Ninguno" }, { e = e.copy(documento = it?.id) })
                if (m.documento(e.documento) != null) CampoNumero(pagina, { pagina = it }, "Página", maxLength = 4)
            }
        }
    }
    if (borrando) ConfirmarDialog("Borrar monstruo", if (CON_EJEMPLARES) "Se borra «${x.nombre}» de tu lista, y también sus copias en escena." else "Se borra «${x.nombre}» de tu lista.", "Borrar", onDismiss = { borrando = false }, onConfirm = onBorrar)
}

// ── Índice ──

@Composable
private fun PanelIndice(m: MesaAbierta, hueco: Hueco) {
    val c = Marca.colores
    var tipo by rememberSaveable { mutableStateOf(TipoEntrada.LUGAR) }
    var busca by rememberSaveable { mutableStateOf("") }
    var editando by remember { mutableStateOf<EntradaIndice?>(null) }
    val abierto = m.vm.abierto?.takeIf { m.documento(it.id) != null }
    val hojaActual = abierto?.editor?.let { it.hojas.getOrNull(it.actual)?.id }
    hueco.Marco(PanelDm.INDICE, pie = {
        Boton("Marcar esta página", { if (abierto != null && hojaActual != null) editando = EntradaIndice(nuevoUidNota(), tipo, "", "", abierto.id, hojaActual) },
            imagen = Icons.Sharp.Bookmark, activo = hojaActual != null, bloque = true)
    }) {
        Selector(TipoEntrada.entries, tipo, { it.etiqueta }) { tipo = it }
        Buscador(busca, { busca = it }, "Buscar en el índice")
        val paginas = m.documentos.orEmpty().associate { it.id to m.vm.paginasDe(it) }
        class Sitio(val e: EntradaIndice, val pagina: Int)
        // Al buscar se mira en los tres
        val lista = m.datos.indice.filter { if (busca.isBlank()) it.tipo == tipo else coincide(busca, it.nombre, it.grupo) }
            .map { e -> Sitio(e, paginas[e.documento]?.indexOf(e.hoja) ?: -1) }
            .sortedWith(compareBy({ s -> m.documentos.orEmpty().indexOfFirst { it.id == s.e.documento } }, { it.pagina }, { it.e.nombre.lowercase() }))
        if (lista.isEmpty()) Explicacion(
            when {
                busca.isNotBlank() -> "No hay nada con ese nombre."
                m.documentos.isNullOrEmpty() -> "Añade un PDF y marca sus páginas para volver a ellas de un toque."
                else -> "Ve a una página y toca «Marcar esta página»: aquí quedará para volver de un toque."
            }
        )
        val varios = lista.map { it.e.documento }.distinct().size > 1
        for ((grupo, entradas) in lista.groupBy { it.e.grupo.ifBlank { if (varios) m.documento(it.e.documento)?.titulo.orEmpty() else "" } }) {
            if (grupo.isNotBlank()) Seccion(grupo)
            Column {
                for (s in entradas) key(s.e.id) {
                    Fila({ m.vm.irA(s.e.documento, s.e.hoja) }, "Ir a la página", elegida = s.e.documento == abierto?.id && s.e.hoja == hojaActual) {
                        Icon(when (s.e.tipo) { TipoEntrada.LUGAR -> Icons.Sharp.LocationOn; TipoEntrada.PNJ -> Icons.Sharp.Person; TipoEntrada.MARCA -> Icons.Sharp.Bookmark }, null, Modifier.size(20.dp), tint = c.oro)
                        Text(s.e.nombre, Modifier.weight(1f).padding(vertical = 6.dp), style = Tipos.ui, color = c.tinta)
                        Text(if (s.pagina >= 0) "pág. ${s.pagina + 1}" else "sin página", style = Tipos.uiSm, color = c.tintaSuave)
                        Accion(Icons.Sharp.Edit, "Editar ${s.e.nombre}", c.tintaSuave) { editando = s.e }
                    }
                }
            }
        }
    }
    editando?.let { x ->
        val nueva = m.datos.indice.none { it.id == x.id }
        var e by remember(x.id) { mutableStateOf(x) }
        FormularioDialog(
            if (nueva) "Marcar página ${(m.documento(x.documento)?.let(m.vm::paginasDe)?.indexOf(x.hoja) ?: 0) + 1}" else "Entrada del índice", { editando = null },
            guardarActivo = e.nombre.isNotBlank(),
            extraBoton = if (nueva) null else ({ Boton("Borrar", { m.vm.quitar(m.codigo, x.id); editando = null }, variante = Variante.PELIGRO) }),
            onGuardar = { m.vm.poner(m.codigo, e.copy(nombre = e.nombre.trim(), grupo = e.grupo.trim())); tipo = e.tipo; editando = null }
        ) {
            Selector(TipoEntrada.entries, e.tipo, { it.uno }) { e = e.copy(tipo = it) }
            Campo(e.nombre, { e = e.copy(nombre = it.take(80)) }, "Nombre", enfocarAlAbrir = nueva)
            DesplegableEditable("Grupo (opcional)", e.grupo, m.datos.indice.map { it.grupo }.filter { it.isNotBlank() }.distinct().sorted(), { e = e.copy(grupo = it.take(60)) })
        }
    }
}

// ── Notas ──

@Composable
private fun PanelNotas(m: MesaAbierta, hueco: Hueco) {
    val c = Marca.colores
    var busca by rememberSaveable { mutableStateOf("") }
    var editando by remember { mutableStateOf<NotaDm?>(null) }
    var borrando by remember { mutableStateOf<Documento?>(null) }
    hueco.Marco(PanelDm.NOTAS, pie = {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Boton("Escribir", { editando = NotaDm(nuevoUidNota(), "", "") }, Modifier.weight(1f), imagen = Icons.Sharp.Edit, bloque = true, margen = 12.dp)
            Boton("A mano", { m.vm.nuevasNotas(m.codigo) }, Modifier.weight(1f), imagen = Icons.Sharp.Draw, bloque = true, margen = 12.dp)
        }
    }) {
        Buscador(busca, { busca = it }, "Buscar en mis notas")
        val notas = m.datos.notas.filter { coincide(busca, it.titulo, it.texto) }
        val aMano = m.notasAMano.filter { coincide(busca, it.titulo) }
        if (notas.isEmpty() && aMano.isEmpty()) Explicacion(if (busca.isBlank()) "Tus notas para dirigir. Los jugadores no las ven." else "No hay ninguna nota con eso.")
        Tarjetas(notas.map { it.id to it } + aMano.map { it.id to it }, { it.first }) { (_, x), sitio ->
            when (x) {
                is NotaDm -> TarjetaNota(x.titulo.ifBlank { "Sin título" }, if (x.fijada) "Fijada" else "", sitio, { editando = x }) {
                    if (x.texto.isNotBlank()) Text(x.texto, style = Tipos.cuerpo, color = c.tinta)
                }
                is Documento -> TarjetaNota(x.titulo, "A mano", sitio, { m.vm.activar(x.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (x.hojas.size == 1) "1 página" else "${x.hojas.size} páginas", Modifier.weight(1f), style = Tipos.uiSm, color = c.tintaSuave)
                        Accion(Icons.Sharp.Delete, "Borrar ${x.titulo}", c.tintaSuave) { borrando = x }
                    }
                }
            }
        }
    }
    editando?.let { x ->
        val nueva = m.datos.notas.none { it.id == x.id }
        var e by remember(x.id) { mutableStateOf(x) }
        FormularioDialog(
            if (nueva) "Nueva nota" else "Nota", { editando = null }, ancho = 620.dp, guardarActivo = e.titulo.isNotBlank() || e.texto.isNotBlank(),
            extraBoton = if (nueva) null else ({ Boton("Borrar", { m.vm.quitar(m.codigo, x.id); editando = null }, variante = Variante.PELIGRO) }),
            onGuardar = { m.vm.poner(m.codigo, e.copy(titulo = e.titulo.trim(), texto = e.texto.trim(), cambiada = ahora())); editando = null }
        ) {
            Campo(e.titulo, { e = e.copy(titulo = it.take(80)) }, "Título", enfocarAlAbrir = nueva)
            Campo(e.texto, { e = e.copy(texto = it.take(20_000)) }, "Texto", unaLinea = false, minLineas = 6)
            Etiqueta(if (e.fijada) "Fijada arriba" else "Fijar arriba", tono = if (e.fijada) Tono.ORO else Tono.LISO, onClick = { e = e.copy(fijada = !e.fijada) })
        }
    }
    borrando?.let { d ->
        ConfirmarDialog("Borrar notas", "Se borra «${d.titulo}», de este y de tus otros dispositivos. No se puede deshacer.", "Borrar", onDismiss = { borrando = null }) { m.vm.borrarDocumento(d) }
    }
}

@Composable
private fun TarjetaNota(titulo: String, lado: String, sitio: Modifier, onClick: () -> Unit, contenido: @Composable () -> Unit) {
    val c = Marca.colores
    Placa(sitio, onClick = onClick) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(titulo.uppercase(), Modifier.weight(1f), style = Tipos.etiquetaCaps, color = c.oro)
                if (lado.isNotEmpty()) Text(lado, style = Tipos.uiSm, color = c.tintaSuave)
            }
            contenido()
        }
    }
}

// ── PDF ──

private const val SOLO_AQUI = "Solo en este dispositivo: es demasiado grande para tu cuenta"

/** Elegir un PDF y añadirlo; [Pair.first]: se está añadiendo. */
@Composable
internal fun rememberAnadirPdf(codigo: String, vm: DmViewModel): Pair<Boolean, () -> Unit> {
    val aviso = rememberAviso()
    var anadiendo by remember { mutableStateOf(false) }
    val elegir = rememberAbrirPdf { archivo ->
        anadiendo = true
        vm.anadirPdf(codigo, archivo) { bien ->
            anadiendo = false
            if (!bien) aviso("No se pudo abrir ese PDF. ¿Tiene contraseña?", largo = true)
        }
    }
    return anadiendo to elegir
}

@Composable
private fun PanelPdf(m: MesaAbierta, hueco: Hueco) {
    val c = Marca.colores
    val avances by m.vm.sincronizador.avances.collectAsState()
    val soloAqui by m.vm.sincronizador.soloAqui.collectAsState(emptySet())
    var borrando by remember { mutableStateOf<Documento?>(null) }
    val (anadiendo, anadir) = rememberAnadirPdf(m.codigo, m.vm)
    hueco.Marco(PanelDm.PDF, pie = { Boton(if (anadiendo) "Añadiendo…" else "Añadir PDF", anadir, imagen = Icons.Sharp.UploadFile, activo = !anadiendo, bloque = true) }) {
        if (m.documentos?.isEmpty() == true) Explicacion("Añade los módulos de la campaña para subrayarlos, escribir encima y dejar notitas. Solo los ves tú, en todos tus dispositivos.")
        Tarjetas(m.documentos.orEmpty(), { it.id }) { d, sitio ->
            val pdf = d.hojas.firstOrNull { it.pdf.isNotEmpty() }?.pdf
            val abierto = m.vm.vista?.abiertos?.contains(d.id) == true
            Placa(sitio, pintura = if (m.vm.vista?.activa == d.id) Pintura.Metal else Pintura.Hierro, onClick = { m.vm.activar(d.id) }) {
                Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(62.dp, 88.dp).background(Color.White)) {
                        miniaturaPdf(d.hojas.firstOrNull()?.paginaPdf, m.vm.pdfs, avances.keys)?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(d.titulo.ifBlank { "Sin nombre" }, style = cinzel(16), color = c.tinta)
                        val avance = avances[pdf]
                        Explicacion("${d.hojas.size} páginas, por la ${m.vm.paginaDe(d) + 1}")
                        if (avance != null) Explicacion("${(avance * 100).roundToInt()} % sincronizado") else if (pdf in soloAqui) Explicacion(SOLO_AQUI)
                        if (abierto) Etiqueta("Abierto", tono = Tono.ORO)
                    }
                    Accion(Icons.Sharp.Delete, "Borrar ${d.titulo}", c.tintaSuave) { borrando = d }
                }
            }
        }
        if (!m.documentos.isNullOrEmpty()) Explicacion("Cada PDF recuerda su página, lo que has escrito y sus notitas.")
    }
    borrando?.let { d ->
        ConfirmarDialog(
            "Borrar PDF", "Se borra «${d.titulo}» con todo lo que has escrito en él y sus marcas del índice, de este y de tus otros dispositivos. No se puede deshacer.",
            confirmar = "Borrar", onDismiss = { borrando = null }
        ) { m.vm.borrarDocumento(d) }
    }
}

// ── Imágenes ──

@Composable
private fun PanelImagenes(m: MesaAbierta, hueco: Hueco) {
    val c = Marca.colores
    val aviso = rememberAviso()
    var leyendo by remember { mutableStateOf(false) }
    var nueva by remember { mutableStateOf<ImagenLista?>(null) }
    var elegida by rememberSaveable { mutableStateOf<String?>(null) }
    var enviando by remember { mutableStateOf<String?>(null) }
    var quitando by remember { mutableStateOf<ImagenCampana?>(null) }
    var viendo by remember { mutableStateOf<ImagenCampana?>(null) }
    val subir = rememberAbrirArchivo(arrayOf("image/*")) { archivo ->
        leyendo = true
        m.vm.preparar(archivo) { imagen ->
            leyendo = false
            if (imagen == null) aviso("No se pudo leer esa imagen", largo = true) else nueva = imagen
        }
    }
    fun enviar(i: ImagenPreparada) {
        enviando = i.id
        m.vm.enviarPreparada(m.codigo, i) { ok -> enviando = null; aviso(if (ok) "Imagen enviada" else SIN_CONEXION, largo = !ok) }
    }
    hueco.Marco(PanelDm.IMAGENES, pie = { Boton(if (leyendo) "Leyendo…" else "Subir imagen", subir, imagen = Icons.Sharp.AddPhotoAlternate, activo = !leyendo, bloque = true) }) {
        Explicacion("Prepáralas antes de la partida y envíalas en el momento.")
        val preparadas = m.datos.imagenes
        if (preparadas.isNotEmpty()) {
            Seccion("Preparadas")
            for (fila in preparadas.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (i in fila) key(i.id) {
                    val titulo = i.titulo.ifBlank { "Sin título" }
                    Column(Modifier.weight(1f)) {
                        ImagenGuardada(
                            i.hash, m.vm.imagenes, titulo,
                            Modifier.fillMaxWidth().aspectRatio(1.43f).clickable(role = Role.Button) { elegida = if (elegida == i.id) null else i.id }
                                .semantics { selected = elegida == i.id }.border(if (elegida == i.id) 2.dp else 1.dp, if (elegida == i.id) c.oro else c.regla)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(titulo, Modifier.weight(1f), style = Tipos.ui, color = c.tinta)
                            Accion(Icons.AutoMirrored.Sharp.Send, "Enviar $titulo a los jugadores", activo = enviando == null) { enviar(i) }
                        }
                    }
                }
                if (fila.size == 1) Box(Modifier.weight(1f))
            }
            preparadas.firstOrNull { it.id == elegida }?.let { i ->
                Boton(if (enviando == i.id) "Enviando…" else "Enviar ${i.titulo.ifBlank { "la imagen" }}", { enviar(i) }, variante = Variante.DORADO, imagen = Icons.AutoMirrored.Sharp.Send, activo = enviando == null, bloque = true, margen = 20.dp)
                Boton("Quitar de las preparadas", { m.vm.quitar(m.codigo, i.id) }, variante = Variante.DISCRETO, bloque = true)
            }
        }
        Seccion("Enviadas")
        val enviadas = m.enviadas
        when {
            m.falloEnviadas -> Explicacion("No se pueden ver las imágenes enviadas. ¿Hay conexión a internet?", error = true)
            enviadas == null -> Explicacion("Cargando…")
            enviadas.isEmpty() -> Explicacion("A quien tenga la app abierta le aparecen al momento; a los demás, al abrirla. Se guardan en sus notas.")
            else -> Column {
                for (i in enviadas.asReversed()) key(i.id) {
                    val titulo = i.titulo.ifBlank { "Sin título" }
                    Fila({ viendo = i }, "Ver") {
                        Icon(Icons.Sharp.Visibility, null, Modifier.size(22.dp), tint = c.oro)
                        Text(titulo, Modifier.weight(1f).padding(vertical = 6.dp), style = Tipos.ui, color = c.tinta)
                        Text(formatoFechaHora(i.creado / 1000), style = Tipos.caption, color = c.tintaSuave)
                        Accion(Icons.Sharp.Close, "Quitar de la campaña $titulo", c.tintaSuave) { quitando = i }
                    }
                }
            }
        }
    }
    nueva?.let { imagen ->
        var titulo by remember(imagen) { mutableStateOf("") }
        var enCurso by remember(imagen) { mutableStateOf(false) }
        fun fin(ok: Boolean, bien: String) { enCurso = false; if (ok) { nueva = null; aviso(bien) } else aviso(SIN_CONEXION, largo = true) }
        Dialogo("Subir imagen", { nueva = null }, ancho = 520.dp, acciones = {
            Boton("Enviar ya", { enCurso = true; m.vm.enviar(m.codigo, titulo.trim(), imagen) { fin(it, "Imagen enviada") } }, activo = !enCurso, margen = 24.dp)
            Boton("Preparar", { enCurso = true; m.vm.dejarPreparada(m.codigo, titulo, imagen) { fin(it, "Lista para enviar: los jugadores aún no la ven") } }, variante = Variante.DORADO, activo = !enCurso, margen = 24.dp)
        }) {
            AsyncImage(imagen.bytes, "Imagen elegida", Modifier.fillMaxWidth().heightIn(max = 260.dp), contentScale = ContentScale.Fit)
            Campo(titulo, { titulo = it.take(80) }, "Título (opcional)", marcador = "Las puertas de Robleda")
        }
    }
    viendo?.let { i ->
        Dialogo(i.titulo.ifBlank { "Imagen enviada" }, { viendo = null }, ancho = 900.dp, acciones = { Boton("Cerrar", { viendo = null }, variante = Variante.DORADO) }) {
            AsyncImage(i.bytes, i.titulo, Modifier.fillMaxWidth().heightIn(max = 560.dp), contentScale = ContentScale.Fit)
        }
    }
    quitando?.let { i ->
        ConfirmarDialog(
            "Quitar imagen", "Se quita de la campaña: quien se una después no la verá. Quien ya la recibió la conserva en sus notas.",
            confirmar = "Quitar", onDismiss = { quitando = null }
        ) { m.vm.borrarImagen(m.codigo, i) { ok -> if (!ok) aviso(SIN_CONEXION, largo = true) } }
    }
}

// ── Ambientación ──

@Composable
private fun PanelAmbiente(m: MesaAbierta, hueco: Hueco) {
    val aviso = rememberAviso()
    var enCurso by remember { mutableStateOf(false) }
    val actual = Ambiente.de(m.campana.ambiente)
    fun poner(a: Ambiente?) {
        enCurso = true
        m.vm.ambientar(m.codigo, a) { ok -> enCurso = false; if (!ok) aviso(SIN_CONEXION, largo = true) }
    }
    hueco.Marco(PanelDm.AMBIENTE, pie = { Boton("Quitar ambientación", { poner(null) }, imagen = Icons.Sharp.Close, activo = actual != null && !enCurso, bloque = true, margen = 20.dp) }) {
        Explicacion("Cambia las fichas de todos los jugadores.")
        RuedaAmbiente(actual, enCurso, ::poner, Modifier.fillMaxWidth())
    }
}

// ── Campaña ──

@Composable
private fun PanelCampana(m: MesaAbierta, hueco: Hueco) {
    val c = Marca.colores
    val aviso = rememberAviso()
    val portapapeles = LocalClipboardManager.current
    val compartir = rememberCompartirTexto()
    var editando by remember { mutableStateOf(false) }
    var expulsando by remember { mutableStateOf<FichaMesa?>(null) }
    val codigo = Codigos.formatear(m.codigo)
    hueco.Marco(PanelDm.CAMPANA, pie = { Boton("Editar campaña", { editando = true }, imagen = Icons.Sharp.Edit, bloque = true, margen = 20.dp) }) {
        Seccion("Código de la campaña")
        Placa(Modifier.fillMaxWidth(), pintura = Pintura.Metal) {
            Text(codigo, Modifier.fillMaxWidth().padding(vertical = 18.dp, horizontal = 12.dp).encogido(), style = cinzel(28), color = c.oro, textAlign = TextAlign.Center)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Boton("Copiar", { portapapeles.setText(AnnotatedString(codigo)); aviso("Código copiado") }, Modifier.weight(1f), variante = Variante.DORADO, imagen = Icons.Sharp.ContentCopy, bloque = true, margen = 12.dp)
            Boton("Enviar", { compartir("Únete a «${m.campana.nombre}» en Crónicas de la Marca con este código: $codigo") }, Modifier.weight(1f), imagen = Icons.Sharp.Share, bloque = true, margen = 12.dp)
        }
        Explicacion("Los jugadores lo escriben al elegir la campaña de su personaje.")
        Seccion("En la mesa")
        val fichas = m.fichas.orEmpty()
        if (fichas.isEmpty()) Explicacion(if (m.cargados) "Todavía no se ha unido ningún personaje." else "Buscando personajes…")
        Column {
            for (f in fichas) key(f.personaje.id) {
                Fila(null) {
                    Retrato(remember(f.personaje.fotoPath) { modeloRetrato(f.personaje.fotoPath) }, f.personaje.nombre, llamaDe(f.personaje.claseId), 30.dp)
                    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                        Text(f.personaje.nombre, style = Tipos.ui, color = c.tinta)
                        if (f.personaje.jugador.isNotBlank()) Text(f.personaje.jugador, style = Tipos.caption, color = c.tintaSuave)
                    }
                    Text(f.hoja.nombreClase, style = Tipos.uiSm, color = c.tintaSuave)
                    Box {
                        var menu by remember { mutableStateOf(false) }
                        Accion(Icons.Sharp.MoreVert, "Opciones de ${f.personaje.nombre}") { menu = true }
                        MenuHud(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Ver ficha", style = Tipos.ui, color = c.tinta) }, onClick = { menu = false; m.onVerFicha(f) })
                            DropdownMenuItem(text = { Text("Quitar de la campaña", style = Tipos.ui, color = c.sangre) }, onClick = { menu = false; expulsando = f })
                        }
                    }
                }
            }
        }
    }
    if (editando) EditarCampanaDialog(m.campana, m.vm.campanas, onGuardada = { editando = false }, onDismiss = { editando = false })
    expulsando?.let { f ->
        ConfirmarDialog(
            "Quitar de la campaña",
            "${f.personaje.nombre} deja «${m.campana.nombre}». El jugador conserva su personaje y podrá volver a unirse con el código.",
            confirmar = "Quitar", onDismiss = { expulsando = null }
        ) { m.vm.expulsar(f.personaje.id) }
    }
}
