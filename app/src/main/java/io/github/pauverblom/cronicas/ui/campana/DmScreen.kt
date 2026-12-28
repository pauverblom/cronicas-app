package io.github.pauverblom.cronicas.ui.campana

import io.github.pauverblom.cronicas.ui.hud.Retrato
import io.github.pauverblom.cronicas.ui.home.RejillaPersonajes
import io.github.pauverblom.cronicas.ui.plataforma.modeloRetrato
import io.github.pauverblom.cronicas.ui.common.llamaDe
import io.github.pauverblom.cronicas.ui.common.esAmplia
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import io.github.pauverblom.cronicas.ui.hud.encogido
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.sharp.ArrowBack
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.pauverblom.cronicas.data.campana.Campana
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Cabecera
import io.github.pauverblom.cronicas.ui.hud.EstadoVacio
import io.github.pauverblom.cronicas.ui.hud.Glifo
import io.github.pauverblom.cronicas.ui.hud.Pintura
import io.github.pauverblom.cronicas.ui.hud.Placa
import io.github.pauverblom.cronicas.ui.hud.TituloPantalla
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

/** La vista de DM: las campañas que dirige la cuenta. */
@Composable
fun DmScreen(onVolver: () -> Unit, onAbrir: (codigo: String) -> Unit, vm: DmViewModel = viewModel()) {
    val estado by vm.campanas.estado.collectAsState()
    val dirigidas = estado.campanas.filter { it.dirigida }
    var creando by remember { mutableStateOf(false) }

    val amplia = esAmplia()
    Column(Modifier.fillMaxSize()) {
        Cabecera(
            navegacion = { BotonIcono(onVolver, "Volver al inicio") { Icon(Icons.AutoMirrored.Sharp.ArrowBack, null, Modifier.size(24.dp)) } },
            acciones = {
                if (amplia && dirigidas.isNotEmpty() && vm.campanas.disponible) {
                    Boton("Nueva campaña", { creando = true }, variante = Variante.DORADO, icono = Glifo.MAS)
                    Spacer(Modifier.width(12.dp))
                }
            }
        ) { TituloPantalla("Mis campañas") }
        if (dirigidas.isEmpty()) {
            Box(Modifier.fillMaxSize().navigationBarsPadding(), contentAlignment = Alignment.Center) {
                EstadoVacio(
                    "¿Diriges la partida?",
                    if (vm.campanas.disponible) "Crea una campaña y pasa su código a los jugadores: verás aquí sus personajes y podrás enviarles imágenes."
                    else "Las campañas necesitan conexión con la nube, y ahora no está disponible."
                ) { if (vm.campanas.disponible) Boton("Crear campaña", { creando = true }, variante = Variante.DORADO) }
            }
        } else {
            if (vm.campanas.disponible && !amplia) {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 560.dp).align(Alignment.CenterHorizontally)) {
                    Boton("Nueva campaña", { creando = true }, variante = Variante.DORADO, icono = Glifo.MAS, bloque = true)
                }
            }
            RejillaPersonajes(amplia, dirigidas.size) {
                items(dirigidas, key = { it.codigo }) { TarjetaCampana(it, vm, amplia) { onAbrir(it.codigo) } }
                item { Box(Modifier.navigationBarsPadding()) }
            }
        }
    }

    if (creando) {
        EditarCampanaDialog(null, vm.campanas, onGuardada = { creando = false; onAbrir(it.codigo) }, onDismiss = { creando = false })
    }
}

@Composable
private fun TarjetaCampana(campana: Campana, vm: DmViewModel, grande: Boolean, onClick: () -> Unit) {
    val c = Marca.colores
    val personajes by remember(campana.codigo) { vm.personajes(campana.codigo) }.collectAsState(null)
    val nombres = personajes?.let { l -> if (l.isEmpty()) "Sin personajes" else l.joinToString(", ") { it.personaje.nombre } }.orEmpty()
    Placa(Modifier.fillMaxWidth(), pintura = Pintura.Metal, onClick = onClick) {
        if (grande) Column(
            Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            EscudoCampana(campana, 136.dp)
            Text(campana.nombre, style = Tipos.tituloLg, color = c.tinta, textAlign = TextAlign.Center, modifier = Modifier.encogido(0.7f))
            // Los retratos de sus personajes, cada uno con el fuego de su clase
            val presentes = personajes.orEmpty()
            if (presentes.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                presentes.take(5).forEach { r ->
                    val p = r.personaje
                    Retrato(remember(p.fotoPath) { modeloRetrato(p.fotoPath) }, p.nombre, llamaDe(p.claseId), 44.dp)
                }
            }
            Text(nombres, style = Tipos.ui, color = c.tintaSuave, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
        } else Row(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            EscudoCampana(campana, 56.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(campana.nombre, style = Tipos.encabezado, color = c.tinta, modifier = Modifier.encogido())
                Text(
                    nombres,
                    style = Tipos.uiSm, color = c.tintaSuave, maxLines = 3, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
