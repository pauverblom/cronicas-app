package io.github.pauverblom.cronicas.ui.cronica

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.sharp.DeleteOutline
import androidx.compose.material.icons.sharp.Edit
import androidx.compose.material.icons.sharp.OpenWith
import androidx.compose.material.icons.sharp.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pauverblom.cronicas.data.cronica.Diario
import io.github.pauverblom.cronicas.data.cronica.ESCUDOS
import io.github.pauverblom.cronicas.data.cronica.EnMapa
import io.github.pauverblom.cronicas.data.cronica.Hex
import io.github.pauverblom.cronicas.data.cronica.LUGARES
import io.github.pauverblom.cronicas.data.cronica.Lugar
import io.github.pauverblom.cronicas.data.cronica.Mapa
import io.github.pauverblom.cronicas.data.cronica.Relato
import io.github.pauverblom.cronicas.data.cronica.enMapa
import io.github.pauverblom.cronicas.ui.common.CampoNumero
import io.github.pauverblom.cronicas.ui.common.ConfirmarDialog
import io.github.pauverblom.cronicas.ui.common.Desplegable
import io.github.pauverblom.cronicas.ui.common.FormularioDialog
import io.github.pauverblom.cronicas.ui.common.RejillaCampos
import io.github.pauverblom.cronicas.ui.common.SelectorColorDialog
import io.github.pauverblom.cronicas.ui.common.dosColumnas
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Campo
import io.github.pauverblom.cronicas.ui.hud.Filete
import io.github.pauverblom.cronicas.ui.hud.Glifo
import io.github.pauverblom.cronicas.ui.hud.Pintura
import io.github.pauverblom.cronicas.ui.hud.Placa
import io.github.pauverblom.cronicas.ui.hud.Separador
import io.github.pauverblom.cronicas.ui.hud.Subtitulo
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.hud.encogido
import io.github.pauverblom.cronicas.ui.plataforma.rememberLectorMapa
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

/** El color de una campaña. Con borde de metal: también se ve el blanco sobre claro y el azul marino sobre oscuro. */
@Composable
fun PuntoCampana(color: Int?, tamano: Dp = 12.dp) {
    val c = Marca.colores
    Canvas(Modifier.size(tamano)) {
        drawCircle(Color(color ?: 0xFF8A8F99.toInt()))
        drawCircle(c.metalMedio, style = Stroke(1.5.dp.toPx()))
    }
}

/** Las historias, por campaña y sesión, como se leería la crónica. */
@Composable
fun ListaRelatos(diario: Diario, relatos: List<Relato>, elegido: String?, estado: LazyListState, onAbrir: (Relato) -> Unit, modifier: Modifier = Modifier) {
    val c = Marca.colores
    val porCampana = remember(relatos) { relatos.groupBy { it.campana }.toList() }
    LazyColumn(modifier, estado, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        porCampana.forEach { (campana, suyos) ->
            item(key = "c $campana") {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PuntoCampana(diario.campanas[campana], 16.dp)
                    Text(campana, style = Tipos.tituloLg, color = c.tinta, modifier = Modifier.semantics { heading() }.encogido())
                }
            }
            suyos.groupBy { it.anio to it.sesion }.forEach { (cuando, deSesion) ->
                item(key = "s $campana $cuando") { Subtitulo(cuandoFue(deSesion[0]), Modifier.padding(top = 8.dp)) }
                items(deSesion, key = { it.id }) { TarjetaRelato(it, diario, it.id == elegido, conSitio = true) { onAbrir(it) } }
            }
        }
        item { Box(Modifier.navigationBarsPadding()) }
    }
}

private fun cuandoFue(r: Relato) = "Sesión ${r.sesion}" + if (r.anio != 0) " · Año ${r.anio}" else ""

@Composable
private fun TarjetaRelato(r: Relato, diario: Diario, elegida: Boolean, conSitio: Boolean, onClick: () -> Unit) {
    val c = Marca.colores
    Placa(Modifier.fillMaxWidth(), pintura = if (elegida) Pintura.Metal else Pintura.Hierro, onClick = onClick) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!conSitio) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PuntoCampana(diario.campanas[r.campana])
                Text("${r.campana} · ${cuandoFue(r)}", style = Tipos.uiSm, color = c.tintaSuave)
            }
            Text(r.titulo, style = Tipos.encabezado.copy(letterSpacing = Tipos.tituloLg.letterSpacing), color = c.tinta)
            if (conSitio) {
                val sitio = remember(r.hex, diario.correcciones) { diario.nombreDe(r.hex) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Sharp.Place, null, Modifier.size(16.dp), tint = c.oro)
                    Text(sitio, style = Tipos.uiSm, color = c.tintaSuave)
                }
            }
            Text(r.texto, style = Tipos.cuerpoSm, color = c.tintaSuave, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Lo que hay en un hexágono: sus historias, y escribir una nueva. */
@Composable
fun HexagonoElegido(h: Hex, diario: Diario, relatos: List<Relato>, onAbrir: (Relato) -> Unit, onEscribir: () -> Unit, onRecolocar: (Lugar) -> Unit) {
    val c = Marca.colores
    val lugar = remember(h, diario.correcciones) { LUGARES.firstOrNull { !it.region && diario.hexDe(it) == h } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        remember(h) { enMapa(h) }?.let { LoDelMapa(it) }
        if (lugar?.descripcion?.isNotEmpty() == true) Text(lugar.descripcion + ".", style = Tipos.lore, color = c.tintaSuave)
        if (relatos.isEmpty()) Text("Aquí todavía no ha pasado nada.", style = Tipos.cuerpo, color = c.tintaSuave)
        relatos.forEach { TarjetaRelato(it, diario, elegida = false, conSitio = false) { onAbrir(it) } }
        Boton("Escribir qué pasó aquí", onEscribir, variante = Variante.DORADO, bloque = true)
        // Los de la Marca los colocó Jorge a ojo; los de Vermigor salen del propio mapa
        if (lugar?.mapa == Mapa.MARCA) Boton("${lugar.nombre} no está aquí", { onRecolocar(lugar) }, variante = Variante.DISCRETO, bloque = true)
    }
}

/** Lo que dibuja el mapa en el hexágono: «Ruinas», o el terreno, y lo que lo cruza; y de qué reino es, con su escudo. */
@Composable
private fun LoDelMapa(m: EnMapa) {
    val c = Marca.colores
    val partes = listOfNotNull(m.sitio, m.terreno) + m.pasa
    val leer = rememberLectorMapa()
    val archivo = ESCUDOS[m.reino]
    val escudo by produceState<ImageBitmap?>(null, archivo) { value = archivo?.let { leer("escudo_$it") } }
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        // El hueco se reserva antes de que cargue, para que el texto no salte
        if (archivo != null) Box(Modifier.size(40.dp, 60.dp)) {
            escudo?.let { Image(it, "Escudo de ${m.reino}", Modifier.fillMaxSize(), filterQuality = FilterQuality.High) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (partes.isNotEmpty()) Text(partes.first(), style = Tipos.encabezado.copy(letterSpacing = Tipos.tituloLg.letterSpacing), color = c.tinta)
            if (partes.size > 1) Text(partes.drop(1).joinToString(" · "), style = Tipos.uiSm, color = c.tintaSuave)
            if (m.reino != null) Text(m.reino, style = Tipos.ui, color = c.oro)
        }
    }
}

/** Una historia entera, con la anterior y la siguiente de su campaña para leer la crónica seguida. */
@Composable
fun RelatoAbierto(
    r: Relato, diario: Diario,
    onAbrir: (Relato) -> Unit, onEditar: () -> Unit, onMover: () -> Unit, onBorrar: () -> Unit, onEscribir: () -> Unit
) {
    val c = Marca.colores
    val suya = remember(diario, r.campana) { diario.de(r.campana) }
    val i = suya.indexOfFirst { it.id == r.id }
    var borrando by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PuntoCampana(diario.campanas[r.campana])
            Text("${r.campana} · ${cuandoFue(r)}", style = Tipos.uiSm, color = c.tintaSuave)
        }
        Text(r.titulo, style = Tipos.tituloLg, color = c.tinta, modifier = Modifier.semantics { heading() })
        SelectionContainer { Text(r.texto, style = Tipos.cuerpo, color = c.tinta) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(listOf(r.autor, r.fecha).filter { it.isNotEmpty() }.joinToString(", "), style = Tipos.uiSm, color = c.tintaSuave, modifier = Modifier.weight(1f))
            BotonIcono(onEditar, "Editar") { Icon(Icons.Sharp.Edit, null, Modifier.size(22.dp)) }
            BotonIcono(onMover, "Mover a otro hexágono") { Icon(Icons.Sharp.OpenWith, null, Modifier.size(22.dp)) }
            BotonIcono({ borrando = true }, "Borrar") { Icon(Icons.Sharp.DeleteOutline, null, Modifier.size(22.dp)) }
        }
        val anterior = suya.getOrNull(i - 1)
        val siguiente = suya.getOrNull(i + 1)
        if (anterior != null || siguiente != null) {
            Separador(compacto = true)
            siguiente?.let { Vecina("Siguiente", it, onAbrir) }
            if (anterior != null && siguiente != null) Filete()
            anterior?.let { Vecina("Anterior", it, onAbrir) }
        }
        Boton("Añadir otra aquí", onEscribir, Modifier.padding(top = 8.dp), icono = Glifo.MAS, bloque = true)
    }
    if (borrando) ConfirmarDialog("Borrar historia", "«${r.titulo}» se borrará del diario para todo el mundo.", "Borrar", onDismiss = { borrando = false }, onConfirm = onBorrar)
}

@Composable
private fun Vecina(cual: String, r: Relato, onAbrir: (Relato) -> Unit) {
    val c = Marca.colores
    Row(
        Modifier.fillMaxWidth().tocable { onAbrir(r) }.padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Text(cual, style = Tipos.uiSm, color = c.tintaSuave)
        Text(r.titulo, style = Tipos.ui, color = c.oro, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

/** Escribir o cambiar una historia. No se cierra con texto a medias sin preguntar. */
@Composable
fun EditarRelatoDialog(inicial: Relato, diario: Diario, siguienteOrden: (String, Int) -> Int, onGuardar: (Relato) -> Unit, onNuevaCampana: () -> Unit, onDismiss: () -> Unit) {
    val nueva = diario.relato(inicial.id) == null
    var campana by rememberSaveable { mutableStateOf(inicial.campana) }
    var titulo by rememberSaveable { mutableStateOf(inicial.titulo) }
    var texto by rememberSaveable { mutableStateOf(inicial.texto) }
    var sesion by rememberSaveable { mutableStateOf(inicial.sesion.toString()) }
    var anio by rememberSaveable { mutableStateOf(if (inicial.anio == 0) "" else inicial.anio.toString()) }
    var orden by rememberSaveable { mutableStateOf(inicial.orden.toString()) }
    var ordenAMano by rememberSaveable { mutableStateOf(false) }
    var autor by rememberSaveable { mutableStateOf(inicial.autor) }
    var descartando by remember { mutableStateOf(false) }
    // La primera campaña se crea desde aquí mismo
    if (campana.isEmpty() && diario.campanas.isNotEmpty()) campana = diario.campanas.keys.last()

    fun reordenar() {
        if (ordenAMano) return
        val s = sesion.toIntOrNull() ?: return
        orden = (if (!nueva && campana == inicial.campana && s == inicial.sesion) inicial.orden else siguienteOrden(campana, s)).toString()
    }

    val listo = campana.isNotEmpty() && titulo.isNotBlank() && texto.isNotBlank() && sesion.toIntOrNull() != null
    val cambiado = titulo != inicial.titulo || texto != inicial.texto
    FormularioDialog(
        if (nueva) "¿Qué pasó aquí?" else "Editar historia",
        onDismiss = { if (cambiado) descartando = true else onDismiss() },
        onGuardar = {
            onGuardar(
                inicial.copy(
                    campana = campana, titulo = titulo.trim(), texto = texto.trim(), sesion = sesion.toInt(), anio = anio.toIntOrNull() ?: 0,
                    orden = orden.toIntOrNull()?.coerceAtLeast(1) ?: siguienteOrden(campana, sesion.toInt()), autor = autor.trim()
                )
            )
        },
        guardarActivo = listo,
        ancho = 720.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Sharp.Place, null, Modifier.size(18.dp), tint = Marca.colores.oro)
            Text(diario.nombreDe(inicial.hex), style = Tipos.ui, color = Marca.colores.oro)
        }
        Campo(titulo, { titulo = it }, "Título", Modifier.fillMaxWidth())
        Campo(texto, { texto = it }, "Qué pasó", Modifier.fillMaxWidth(), unaLinea = false, minLineas = 7)
        RejillaCampos {
            if (diario.campanas.isEmpty()) Boton("Crear la campaña", onNuevaCampana, Modifier.dosColumnas(), icono = Glifo.MAS, bloque = true)
            else Desplegable("Campaña", diario.campanas.keys.toList(), campana, { it }, { campana = it; reordenar() }, Modifier.dosColumnas())
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CampoNumero(sesion, { sesion = it; reordenar() }, "Sesión", Modifier.weight(1f), maxLength = 4)
                CampoNumero(orden, { orden = it; ordenAMano = true }, "Orden", Modifier.weight(1f), maxLength = 3)
            }
            CampoNumero(anio, { anio = it }, "Año del juego", maxLength = 5)
            Campo(autor, { autor = it }, "Quién lo cuenta", Modifier.dosColumnas())
        }
    }
    if (descartando) ConfirmarDialog("¿Descartar lo escrito?", "Los cambios de esta historia no se han guardado.", "Descartar", onDismiss = { descartando = false }, onConfirm = onDismiss)
}

/** Colores de partida para las campañas: distintos entre sí y del mapa. */
private val COLORES_CAMPANA = listOf(0xFFC0392B, 0xFF7D3CB5, 0xFF1F5FBF, 0xFFE07A2E, 0xFF14808A, 0xFFC2448C).map { it.toInt() }

@Composable
fun NuevaCampanaDialog(existentes: Map<String, Int>, onCrear: (String, Int) -> Unit, onDismiss: () -> Unit) {
    val c = Marca.colores
    var nombre by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf(COLORES_CAMPANA.firstOrNull { it !in existentes.values } ?: COLORES_CAMPANA[0]) }
    var eligiendo by remember { mutableStateOf(false) }
    val repetida = existentes.keys.any { it.equals(nombre.trim(), ignoreCase = true) }
    FormularioDialog(
        "Nueva campaña", onDismiss, onGuardar = { onCrear(nombre.trim(), color); onDismiss() },
        guardar = "Crear", guardarActivo = nombre.isNotBlank() && !repetida
    ) {
        Campo(nombre, { nombre = it.take(40) }, "Nombre", Modifier.fillMaxWidth(), error = if (repetida) "Ya hay una campaña con ese nombre" else null, enfocarAlAbrir = true)
        Row(Modifier.fillMaxWidth().tocable { eligiendo = true }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PuntoCampana(color, 32.dp)
            Text("Su color en el mapa", style = Tipos.ui, color = c.tinta, modifier = Modifier.weight(1f))
            Text("Cambiar", style = Tipos.ui, color = c.oro)
        }
    }
    if (eligiendo) SelectorColorDialog("Color de la campaña", color, onElegir = { color = it }, onDismiss = { eligiendo = false })
}
