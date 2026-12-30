package io.github.pauverblom.cronicas.ui.home

import io.github.pauverblom.cronicas.ui.common.esAmplia
import io.github.pauverblom.cronicas.ui.common.ANCHO_AMPLIA
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.sharp.AutoStories
import androidx.compose.material.icons.sharp.Map
import androidx.compose.material.icons.sharp.Person
import androidx.compose.material.icons.sharp.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Cabecera
import io.github.pauverblom.cronicas.ui.hud.Pintura
import io.github.pauverblom.cronicas.ui.hud.Placa
import io.github.pauverblom.cronicas.ui.hud.TituloPantalla
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

/** La pantalla principal: entrar como jugador, como quien dirige o al diario del grupo. */
@Composable
fun InicioScreen(onJugador: () -> Unit, onDm: () -> Unit, onCronica: () -> Unit, onAjustes: () -> Unit, vm: HomeViewModel = viewModel()) {
    val personajes by vm.personajes.collectAsState()
    val estado by vm.campanas.estado.collectAsState()
    val diario by vm.diario.collectAsState()
    val actualizacion by vm.actualizacion.collectAsState()
    val actualizacionDescartada by vm.actualizacionDescartada.collectAsState()
    val novedades by vm.novedades.collectAsState()

    Column(Modifier.fillMaxSize()) {
        Cabecera(acciones = {
            BotonIcono(onAjustes, "Ajustes") { Icon(Icons.Sharp.Settings, null, Modifier.size(24.dp)) }
        }) { TituloPantalla("Crónicas de la Marca") }
        NovedadesTrasActualizar(novedades, onVisto = { vm.novedadesVistas() })
        AvisoActualizacion(
            actualizacion, actualizacionDescartada, vm.accionesActualizacion,
            Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp).widthIn(max = 560.dp).align(Alignment.CenterHorizontally)
        )
        BoxWithConstraints(Modifier.fillMaxSize().navigationBarsPadding(), contentAlignment = Alignment.Center) {
            val cuantosPersonajes = personajes?.size
            val dirigidas = estado.campanas.count { it.dirigida }
            val jugador = @Composable { m: Modifier ->
                Puerta(
                    "Jugador", "Tus personajes, agrupados por campaña.",
                    when (cuantosPersonajes) { null -> ""; 0 -> "Ningún personaje todavía"; 1 -> "1 personaje"; else -> "$cuantosPersonajes personajes" },
                    Icons.Sharp.Person, onJugador, m
                )
            }
            val dm = @Composable { m: Modifier ->
                Puerta(
                    "DM", "Tus campañas y las fichas de sus jugadores.",
                    when (dirigidas) { 0 -> "Ninguna campaña todavía"; 1 -> "1 campaña"; else -> "$dirigidas campañas" },
                    Icons.Sharp.AutoStories, onDm, m
                )
            }
            val cronica = @Composable { m: Modifier ->
                val historias = diario.relatos.size
                Puerta(
                    "Crónica", "Lo que ha pasado en la Marca, sobre su mapa.",
                    when (historias) { 0 -> "Ninguna historia todavía"; 1 -> "1 historia"; else -> "$historias historias" },
                    Icons.Sharp.Map, onCronica, m
                )
            }
            // Lado a lado en pantallas anchas; en un móvil, una encima de la otra
            if (maxWidth >= 760.dp) {
                Row(Modifier.widthIn(max = if (maxWidth >= ANCHO_AMPLIA.dp) 1440.dp else 960.dp).padding(24.dp).verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    jugador(Modifier.weight(1f))
                    dm(Modifier.weight(1f))
                    cronica(Modifier.weight(1f))
                }
            } else {
                Column(Modifier.widthIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    jugador(Modifier.fillMaxWidth())
                    dm(Modifier.fillMaxWidth())
                    cronica(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun Puerta(titulo: String, texto: String, detalle: String, icono: ImageVector, onClick: () -> Unit, modifier: Modifier) {
    val c = Marca.colores
    val amplia = esAmplia()
    Placa(modifier, pintura = Pintura.Metal, onClick = onClick) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = if (amplia) 420.dp else 176.dp).padding(horizontal = 24.dp, vertical = if (amplia) 24.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (amplia) 16.dp else 8.dp, Alignment.CenterVertically)
        ) {
            Icon(icono, null, Modifier.size(if (amplia) 128.dp else 48.dp), tint = c.oro)
            Text(titulo, style = if (amplia) Tipos.tituloXl.copy(fontSize = 44.sp, lineHeight = 52.sp) else Tipos.tituloXl, color = c.tinta, textAlign = TextAlign.Center)
            Text(texto, style = if (amplia) Tipos.cuerpo.copy(fontSize = 20.sp, lineHeight = 28.sp) else Tipos.ui, color = c.tintaSuave, textAlign = TextAlign.Center)
            Text(detalle, style = if (amplia) Tipos.ui else Tipos.uiSm, color = c.oro, textAlign = TextAlign.Center)
        }
    }
}
