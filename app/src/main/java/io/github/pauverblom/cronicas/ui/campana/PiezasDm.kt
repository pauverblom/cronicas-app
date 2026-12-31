package io.github.pauverblom.cronicas.ui.campana

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.sharp.MenuBook
import androidx.compose.material.icons.automirrored.sharp.Toc
import androidx.compose.material.icons.sharp.Close
import androidx.compose.material.icons.sharp.EditNote
import androidx.compose.material.icons.sharp.GridOn
import androidx.compose.material.icons.sharp.Groups
import androidx.compose.material.icons.sharp.Image
import androidx.compose.material.icons.sharp.LocalFireDepartment
import androidx.compose.material.icons.sharp.Pets
import androidx.compose.material.icons.sharp.PictureAsPdf
import androidx.compose.material.icons.sharp.PushPin
import androidx.compose.material.icons.sharp.Search
import androidx.compose.material.icons.sharp.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Campo
import io.github.pauverblom.cronicas.ui.hud.FormaEscudo
import io.github.pauverblom.cronicas.ui.hud.FormaPestana
import io.github.pauverblom.cronicas.ui.hud.FormaPlaca
import io.github.pauverblom.cronicas.ui.hud.FormaVentana
import io.github.pauverblom.cronicas.ui.hud.LetraFija
import io.github.pauverblom.cronicas.ui.hud.Medidor
import io.github.pauverblom.cronicas.ui.hud.Orn
import io.github.pauverblom.cronicas.ui.hud.Pintura
import io.github.pauverblom.cronicas.ui.hud.TipoTextura
import io.github.pauverblom.cronicas.ui.hud.brocha
import io.github.pauverblom.cronicas.ui.hud.colorEstadoPg
import io.github.pauverblom.cronicas.ui.hud.cristal
import io.github.pauverblom.cronicas.ui.hud.encogido
import io.github.pauverblom.cronicas.ui.hud.foco
import io.github.pauverblom.cronicas.ui.hud.interior
import io.github.pauverblom.cronicas.ui.hud.marco
import io.github.pauverblom.cronicas.ui.hud.ornamento
import io.github.pauverblom.cronicas.ui.theme.Cinzel
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

/** Los paneles del centro de control. Los de [izquierda] son los de jugar; los demás, los de consultar y preparar. */
enum class PanelDm(val etiqueta: String, val titulo: String, val izquierda: Boolean = false) {
    PERSONAJES("Personajes", "Personajes", true),
    MONSTRUOS("Monstruos", "Monstruos", true),
    INDICE("Índice", "Índice"),
    NOTAS("Notas", "Notas del DM"),
    PDF("PDF", "PDF de la campaña"),
    IMAGENES("Imágenes", "Imágenes"),
    AMBIENTE("Ambiente", "Ambientación"),
    CAMPANA("Campaña", "Campaña");

    internal val icono: ImageVector
        get() = when (this) {
            PERSONAJES -> Icons.Sharp.Groups
            MONSTRUOS -> Icons.Sharp.Pets
            INDICE -> Icons.AutoMirrored.Sharp.Toc
            NOTAS -> Icons.Sharp.EditNote
            PDF -> Icons.Sharp.PictureAsPdf
            IMAGENES -> Icons.Sharp.Image
            AMBIENTE -> Icons.Sharp.LocalFireDepartment
            CAMPANA -> Icons.Sharp.VpnKey
        }
}

internal val IconoBatalla get() = Icons.Sharp.GridOn
internal val IconoDocumento get() = Icons.AutoMirrored.Sharp.MenuBook

/** El hueco en el que se pinta un panel: su título, la chincheta y la equis; debajo, el contenido, y un [pie] siempre a la vista. */
@Composable
internal fun MarcoPanel(
    panel: PanelDm, fijo: Boolean, onFijar: (() -> Unit)?, onCerrar: () -> Unit, modifier: Modifier = Modifier,
    pie: (@Composable () -> Unit)? = null, contenido: @Composable ColumnScope.() -> Unit
) {
    val c = Marca.colores
    Column(
        modifier.drawBehind {
            interior(c, FormaVentana, cristal(c), TipoTextura.VENTANA, sombra = true)
            marco(Orn.PANEL, Pintura.Metal.brocha(c), density)
        }.padding(horizontal = 24.dp).padding(top = 14.dp, bottom = 24.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(panel.icono, null, Modifier.size(24.dp), tint = c.oro)
            Text(panel.titulo.uppercase(), Modifier.weight(1f).padding(horizontal = 10.dp).semantics { heading() }.encogido(0.7f), style = Tipos.encabezado, color = c.oro)
            if (onFijar != null) BotonIcono(onFijar, if (fijo) "Soltar este panel" else "Fijar este panel: seguirá abierto al volver", Modifier.size(40.dp).semantics { selected = fijo }) {
                Icon(Icons.Sharp.PushPin, null, Modifier.size(20.dp), tint = if (fijo) c.oro else c.tintaSuave)
            }
            BotonIcono(onCerrar, "Cerrar ${panel.titulo}", Modifier.size(40.dp)) { Icon(Icons.Sharp.Close, null, Modifier.size(22.dp), tint = c.tintaSuave) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.regla))
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = contenido
        )
        if (pie != null) Box(Modifier.fillMaxWidth().padding(top = 6.dp)) { pie() }
    }
}

/** Una pestaña de los carriles de los lados, o de la barra de abajo. */
@Composable
internal fun PestanaCarril(etiqueta: String, icono: ImageVector, elegida: Boolean, modifier: Modifier = Modifier, cuantos: Int = 0, onClick: () -> Unit) {
    val c = Marca.colores
    val interaccion = remember { MutableInteractionSource() }
    val color = if (elegida) c.oro else c.tintaSuave
    Box(
        modifier.foco(interaccion).clickable(interaccion, null, role = Role.Tab, onClick = onClick)
            .semantics(mergeDescendants = true) { selected = elegida; if (cuantos > 0) contentDescription = "$etiqueta: $cuantos en escena" }
            .then(if (elegida) Modifier.drawBehind {
                interior(c, FormaPlaca, cristal(c))
                marco(Orn.CHAFLAN, Pintura.Metal.brocha(c), 16f / 18f * density)
            } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        LetraFija {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box {
                    Icon(icono, null, Modifier.size(26.dp), tint = color)
                    if (cuantos > 0) Text(
                        "$cuantos", Modifier.align(Alignment.TopEnd).offset(x = 12.dp, y = (-6).dp).background(c.oroRelleno, CircleShape).widthIn(min = 18.dp).padding(horizontal = 4.dp),
                        style = Tipos.caption.copy(fontWeight = FontWeight.Bold), color = c.sobreOro, textAlign = TextAlign.Center
                    )
                }
                Text(etiqueta, Modifier.padding(horizontal = 3.dp).encogido(0.7f), style = Tipos.uiSm.copy(fontSize = 13.sp), color = color)
            }
        }
    }
}

/** La pestaña de algo abierto en el centro. */
@Composable
internal fun PestanaAbierta(titulo: String, icono: ImageVector, elegida: Boolean, onClick: () -> Unit, onCerrar: () -> Unit) {
    val c = Marca.colores
    val interaccion = remember { MutableInteractionSource() }
    val color = if (elegida) c.oro else c.tintaSuave
    Row(
        Modifier.heightIn(min = if (elegida) 42.dp else 38.dp).foco(interaccion).clickable(interaccion, null, role = Role.Tab, onClick = onClick)
            .semantics(mergeDescendants = true) { selected = elegida }
            .drawBehind {
                interior(c, FormaPestana, if (elegida) cristal(c) else SolidColor(c.vitela300))
                marco(Orn.PESTANA, (if (elegida) Pintura.Metal else Pintura.Hierro).brocha(c), density)
            }.padding(start = 16.dp, end = if (elegida) 6.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icono, null, Modifier.size(18.dp), tint = color)
        Text(titulo.ifBlank { "Sin nombre" }, Modifier.padding(horizontal = 8.dp, vertical = 6.dp).widthIn(max = 240.dp).encogido(), style = Tipos.ui.copy(fontSize = 15.sp, lineHeight = 18.sp), color = color)
        if (elegida) BotonIcono(onCerrar, "Cerrar la pestaña $titulo", Modifier.size(34.dp)) { Icon(Icons.Sharp.Close, null, Modifier.size(16.dp), tint = c.tintaSuave) }
    }
}

/** La CA en su escudo. */
@Composable
internal fun EscudoCa(ca: String, modifier: Modifier = Modifier, ancho: Dp = 38.dp) {
    val c = Marca.colores
    LetraFija {
        Column(
            modifier.size(ancho, ancho * 1.24f).semantics(mergeDescendants = true) { contentDescription = "Clase de armadura $ca" }.drawBehind {
                interior(c, FormaEscudo, SolidColor(c.vitela300))
                ornamento(Orn.ESCUDO, Pintura.Metal.brocha(c))
            }.padding(top = ancho * 0.16f, start = 3.dp, end = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("CA", style = cinzel(9), color = c.oro)
            Text(ca.ifBlank { "–" }, Modifier.encogido(0.5f), style = cinzel(if (ca.length > 2) 12 else 16), color = c.tinta, textAlign = TextAlign.Center)
        }
    }
}


internal fun cinzel(tamano: Int) = TextStyle(fontFamily = Cinzel, fontSize = tamano.sp, lineHeight = (tamano * 1.2f).sp, fontWeight = FontWeight.Bold, letterSpacing = 0.04.em)

/** La barra de PG con su cifra al lado. */
@Composable
internal fun BarraPg(actuales: Int, maximos: Int, modifier: Modifier = Modifier, letra: Int = 16) {
    val c = Marca.colores
    val color = colorEstadoPg(c, actuales, maximos)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Medidor(if (maximos > 0) actuales.toFloat() / maximos else 0f, SolidColor(color), Modifier.weight(1f), pequeno = true)
        Text("$actuales/$maximos", Modifier.semantics { contentDescription = "Puntos de golpe: $actuales de $maximos" }, style = cinzel(letra), color = color)
    }
}

@Composable
internal fun Buscador(valor: String, onValor: (String) -> Unit, marcador: String) {
    val c = Marca.colores
    Campo(valor, onValor, null, marcador = marcador, final = {
        if (valor.isEmpty()) Icon(Icons.Sharp.Search, null, Modifier.padding(end = 12.dp).size(22.dp), tint = c.tintaSuave)
        else BotonIcono({ onValor("") }, "Borrar la búsqueda", Modifier.size(40.dp)) { Icon(Icons.Sharp.Close, null, Modifier.size(20.dp)) }
    })
}

/** Lo que se busca sin mirar mayúsculas ni tildes. */
internal fun String.sinTildes(): String = lowercase().map { "aeiouun".getOrNull("áéíóúüñ".indexOf(it)) ?: it }.joinToString("")
internal fun coincide(busca: String, vararg textos: String): Boolean = busca.isBlank() || busca.trim().sinTildes().let { b -> textos.any { b in it.sinTildes() } }

/** Unas pocas opciones, una elegida. */
@Composable
internal fun <T> Selector(opciones: List<T>, elegida: T, etiquetaDe: (T) -> String, onElegir: (T) -> Unit) {
    val c = Marca.colores
    Row(Modifier.fillMaxWidth().border(1.dp, c.dorado)) {
        for (o in opciones) Box(
            Modifier.weight(1f).heightIn(min = 44.dp).background(if (o == elegida) c.oro.copy(alpha = 0.18f) else c.vitela300.copy(alpha = 0f))
                .clickable(role = Role.Tab) { onElegir(o) }.semantics { selected = o == elegida }.padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) { Text(etiquetaDe(o), Modifier.encogido(), style = Tipos.ui, color = if (o == elegida) c.oro else c.tintaSuave) }
    }
}

/** Las tarjetas de un panel: en una columna, o de dos en dos cuando el panel ocupa todo el ancho. */
@Composable
internal fun <T> Tarjetas(lista: List<T>, clave: (T) -> Any, tarjeta: @Composable (T, Modifier) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val columnas = if (maxWidth >= 620.dp) 2 else 1
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (fila in lista.chunked(columnas)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (x in fila) androidx.compose.runtime.key(clave(x)) { tarjeta(x, Modifier.weight(1f)) }
            repeat(columnas - fila.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Una imagen de las guardadas en este dispositivo; mientras no llega, el hueco. */
@Composable
internal fun ImagenGuardada(hash: String, almacen: AlmacenImagenes, descripcion: String?, modifier: Modifier, escala: ContentScale = ContentScale.Crop) {
    val cambios by almacen.cambios.collectAsState()
    val bytes by produceState<ByteArray?>(null, hash, cambios) { if (value == null) value = runCatching { almacen.leer(hash) }.getOrNull() }
    Box(modifier.background(Marca.colores.vitela300)) { bytes?.let { AsyncImage(it, descripcion, Modifier.matchParentSize(), contentScale = escala) } }
}

/** «ETIQUETA valor», en una línea. */
@Composable
internal fun Dato(etiqueta: String, valor: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    Text(etiqueta, style = Tipos.etiquetaCaps, color = Marca.colores.oro)
    Text(valor, style = Tipos.uiSm, color = Marca.colores.tinta)
}
