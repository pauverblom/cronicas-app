package io.github.pauverblom.cronicas.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.pauverblom.cronicas.data.Novedad
import io.github.pauverblom.cronicas.data.Novedades
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.Dialogo
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.hud.Ventana
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

/** Una versión del historial: su número y fecha, y lo que cambió en viñetas. */
@Composable
private fun EntradaNovedad(n: Novedad) {
    val c = Marca.colores
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Versión ${n.version} · ${n.fecha}", style = Tipos.encabezado, color = c.oro)
        n.cambios.forEach { cambio ->
            Row {
                Text("•", style = Tipos.cuerpo, color = c.oro, modifier = Modifier.padding(end = 8.dp))
                Text(cambio, style = Tipos.cuerpo, color = c.tinta)
            }
        }
    }
}

@Composable
private fun ListaNovedades(lista: List<Novedad>) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) { lista.forEach { EntradaNovedad(it) } }
}

/** Lo nuevo desde la última vez, una sola vez tras actualizar. */
@Composable
fun NovedadesTrasActualizar(lista: List<Novedad>, onVisto: () -> Unit) {
    if (lista.isEmpty()) return
    Dialogo(
        "Novedades",
        onDismiss = onVisto,
        ancho = 640.dp,
        acciones = { Boton("Entendido", onVisto, variante = Variante.DORADO) }
    ) { ListaNovedades(lista) }
}

/** El historial de cambios en Ajustes: la última versión y, al pulsar, todas. */
@Composable
fun VentanaNovedades(modifier: Modifier = Modifier) {
    var todas by remember { mutableStateOf(false) }
    Ventana("Novedades", modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            EntradaNovedad(Novedades.lista.first())
            Boton("Historial de versiones", { todas = true })
        }
    }
    if (todas) {
        Dialogo(
            "Historial de versiones",
            onDismiss = { todas = false },
            ancho = 640.dp,
            acciones = { Boton("Cerrar", { todas = false }, variante = Variante.DORADO) }
        ) { ListaNovedades(Novedades.lista) }
    }
}
