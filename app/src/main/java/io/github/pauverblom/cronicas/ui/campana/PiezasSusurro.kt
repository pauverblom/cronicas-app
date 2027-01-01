package io.github.pauverblom.cronicas.ui.campana

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.sharp.Backpack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.pauverblom.cronicas.data.Objeto
import io.github.pauverblom.cronicas.data.campana.Susurro
import io.github.pauverblom.cronicas.rules.data.Categoria
import io.github.pauverblom.cronicas.ui.common.formatoVe
import io.github.pauverblom.cronicas.ui.plataforma.ahora
import io.github.pauverblom.cronicas.ui.plataforma.formatoFechaHora
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

/*
 * Lo que comparten las dos puntas de un susurro: la de quien dirige (Susurrar.kt) y la de quien juega (SusurrosDelDm.kt).
 */

internal val IconoObjeto get() = Icons.Sharp.Backpack

/** «18:05», o «30/12 18:05» si no es de hoy. */
internal fun horaSusurro(microsegundos: Long): String {
    val (dia, hora) = formatoFechaHora(microsegundos / 1000).split(' ', limit = 2)
    return if (dia == formatoFechaHora(ahora()).substringBefore(' ')) hora else "${dia.take(5)} $hora"
}

/** Lo que le ha pasado a un susurro propio. */
internal fun estadoSusurro(s: Susurro): String = when {
    s.pendiente -> "Sin enviar todavía"
    s.leido != null -> "Leído ${horaSusurro(s.leido)}"
    else -> "Enviado ${horaSusurro(s.creado)}"
}

/** El punto de que hay algo sin leer. Con un borde del color del fondo, para que se vea encima de un retrato. */
@Composable
internal fun PuntoSusurro(modifier: Modifier = Modifier) {
    val c = Marca.colores
    Box(modifier.size(15.dp).background(c.noche, CircleShape).padding(2.dp).background(c.violetaArcano, CircleShape))
}

/** Un mensaje de la conversación: los propios a la derecha, en morado; los del otro a la izquierda. [pie] va debajo. */
@Composable
internal fun Burbuja(propia: Boolean, pie: String?, modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) {
    val c = Marca.colores
    Column(
        modifier.fillMaxWidth().padding(start = if (propia) 40.dp else 0.dp, end = if (propia) 0.dp else 40.dp),
        horizontalAlignment = if (propia) Alignment.End else Alignment.Start, verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Column(
            Modifier.background(if (propia) c.violetaArcano.copy(alpha = 0.22f) else c.vitela300, CutCornerShape(7.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), content = contenido
        )
        if (pie != null) Text(pie, style = Tipos.caption, color = c.tintaSuave)
    }
}

/** El texto, la imagen y el objeto de un susurro. */
@Composable
internal fun ContenidoSusurro(s: Susurro) {
    val c = Marca.colores
    if (s.texto.isNotEmpty()) Text(s.texto, style = Tipos.cuerpo, color = c.tinta)
    if (s.imagen != null) {
        val bytes = remember(s.id) { s.imagenBytes }
        val proporcion = if (s.ancho > 0 && s.alto > 0) s.ancho.toFloat() / s.alto else 1f
        AsyncImage(
            bytes, "Imagen secreta",
            // Las muy altas no llenan la pantalla
            Modifier.widthIn(max = if (proporcion < 1f) (420 * proporcion).dp.coerceAtLeast(120.dp) else 420.dp).fillMaxWidth().aspectRatio(proporcion.coerceIn(0.3f, 4f)),
            contentScale = ContentScale.Fit
        )
    }
    if (s.objeto != null) {
        val o = remember(s.id) { s.objetoDado }
        if (o != null) TarjetaObjeto(o) else Text("Un objeto que esta versión de la app no entiende. Actualízala para cogerlo.", style = Tipos.uiSm, color = c.tintaSuave)
    }
}

@Composable
internal fun TarjetaObjeto(o: Objeto, modifier: Modifier = Modifier) {
    val c = Marca.colores
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(IconoObjeto, null, Modifier.size(24.dp), tint = c.oro)
        Column(Modifier.weight(1f, fill = false)) {
            Text(if (o.cantidad > 1) "${o.nombre} × ${o.cantidad}" else o.nombre, style = cinzel(15), color = c.tinta)
            Text(
                listOfNotNull(
                    if (o.esMagico) "${Categoria.of(o.categoria).etiqueta}, mágico" else Categoria.of(o.categoria).etiqueta,
                    o.formulaDano.ifBlank { null }, o.ca.takeIf { it != 0 }?.let { "CA $it" }, "VE ${formatoVe(o.ve)}"
                ).joinToString(" · "),
                style = Tipos.uiSm, color = c.tintaSuave
            )
            if (o.notas.isNotBlank()) Text(o.notas, style = Tipos.cuerpoSm, color = c.tinta)
        }
    }
}
