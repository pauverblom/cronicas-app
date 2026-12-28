package io.github.pauverblom.cronicas.ui.campana

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import io.github.pauverblom.cronicas.data.campana.Campanas
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.plataforma.VentanaCompleta
import io.github.pauverblom.cronicas.ui.plataforma.propiedadesDialogo
import io.github.pauverblom.cronicas.ui.theme.Tipos

/** Enseña a pantalla completa la imagen que acaba de enviar quien dirige, esté donde esté el jugador en la app. */
@Composable
fun ImagenRecibidaHost(campanas: Campanas) {
    val recibida by campanas.recibida.collectAsState()
    val r = recibida ?: return
    Dialog(onDismissRequest = { campanas.cerrarRecibida() }, properties = propiedadesDialogo()) {
        VentanaCompleta()
        Column(
            Modifier
                .fillMaxSize()
                .background(Color(0xF2000000))
                .clickable(remember { MutableInteractionSource() }, null) { campanas.cerrarRecibida() }
                .safeDrawingPadding()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AsyncImage(r.bytes, r.titulo.ifBlank { "Imagen de la campaña" }, Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit)
            // Siempre sobre negro, sea cual sea el tema
            if (r.titulo.isNotBlank()) Text(r.titulo, style = Tipos.tituloLg, color = Color(0xFFE9D9B0), textAlign = TextAlign.Center)
            val mas = when (r.otras) { 0 -> ""; 1 -> ", con 1 imagen más"; else -> ", con ${r.otras} imágenes más" }
            Text("Guardada en las notas de ${r.personaje}$mas.", style = Tipos.uiSm, color = Color(0xFFB9AD92), textAlign = TextAlign.Center)
            Boton("Cerrar", { campanas.cerrarRecibida() }, variante = Variante.DORADO)
        }
    }
}
