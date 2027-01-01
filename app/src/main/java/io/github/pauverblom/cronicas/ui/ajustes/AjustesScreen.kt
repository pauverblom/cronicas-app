package io.github.pauverblom.cronicas.ui.ajustes

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.sharp.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.pauverblom.cronicas.data.AjustesApp
import io.github.pauverblom.cronicas.data.Modo
import io.github.pauverblom.cronicas.data.Tema
import io.github.pauverblom.cronicas.ui.cuenta.VentanaCuenta
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Cabecera
import io.github.pauverblom.cronicas.ui.hud.Etiqueta
import io.github.pauverblom.cronicas.ui.hud.TituloPantalla
import io.github.pauverblom.cronicas.ui.hud.Tono
import io.github.pauverblom.cronicas.ui.hud.Ventana
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos
import io.github.pauverblom.cronicas.ui.home.VentanaActualizaciones
import io.github.pauverblom.cronicas.ui.home.VentanaNovedades

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AjustesScreen(onVolver: () -> Unit, vm: AjustesViewModel = viewModel()) {
    val ajustes by vm.ajustes.collectAsState(initial = AjustesApp())
    val actualizacion by vm.actualizacion.collectAsState()
    val c = Marca.colores
    Column(Modifier.fillMaxSize()) {
        Cabecera(navegacion = {
            BotonIcono(onVolver, "Volver") { Icon(Icons.AutoMirrored.Sharp.ArrowBack, null, Modifier.size(24.dp)) }
        }) { TituloPantalla("Ajustes") }
        val aspecto = @Composable {
            Ventana("Tema") {
                ListaTemas(
                    opciones = Tema.DE_LA_APP,
                    elegido = ajustes.tema,
                    onElegir = { it?.let(vm::setTema) },
                    colores = ajustes.colores,
                    onColores = vm::setColores
                )
                Text(
                    "Cada personaje puede tener su propio tema (también con los colores de su retrato): «Tema de la ficha», en el menú de cada ficha.",
                    style = Tipos.cuerpoSm,
                    color = c.tintaSuave,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Ventana("Modo") {
                val fijo = ajustes.tema == Tema.PERGAMINO_OSCURO || ajustes.tema == Tema.PERGAMINO_CLARO
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                    Modo.entries.forEach { m ->
                        Etiqueta(
                            m.etiqueta,
                            tono = if (ajustes.modo == m && !fijo) Tono.ORO else Tono.LISO,
                            onClick = if (fijo) null else ({ vm.setModo(m) })
                        )
                    }
                }
                if (fijo) {
                    Text(
                        "Los temas pergamino tienen su propio modo claro u oscuro.",
                        style = Tipos.cuerpoSm,
                        color = c.tintaSuave,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
        val cuenta = @Composable {
            VentanaCuenta(vm.cuenta)
            VentanaCopias(vm.copias)
            if (vm.actualizacionDisponible) {
                VentanaActualizaciones(vm.versionInstalada, actualizacion, vm.accionesActualizacion)
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // En una ventana ancha, tres columnas; en una mediana, dos; en el móvil, todo seguido
            val columnas: List<@Composable () -> Unit> = when {
                maxWidth >= 1350.dp -> listOf(aspecto, cuenta, { VentanaNovedades() })
                maxWidth >= 900.dp -> listOf(aspecto, { cuenta(); VentanaNovedades() })
                else -> listOf({ aspecto(); cuenta(); VentanaNovedades() })
            }
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                Row(
                    Modifier
                        .widthIn(max = 600.dp * columnas.size)
                        .padding(horizontal = 16.dp, vertical = 22.dp)
                        .navigationBarsPadding(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    columnas.forEach { columna ->
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(30.dp)) { columna() }
                    }
                }
            }
        }
    }
}
