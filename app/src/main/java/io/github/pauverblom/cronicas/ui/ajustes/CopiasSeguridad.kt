package io.github.pauverblom.cronicas.ui.ajustes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.pauverblom.cronicas.data.Copia
import io.github.pauverblom.cronicas.data.Copias
import io.github.pauverblom.cronicas.ui.common.ConfirmarDialog
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.Dialogo
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.hud.Ventana
import io.github.pauverblom.cronicas.ui.plataforma.formatoFechaHora
import io.github.pauverblom.cronicas.ui.plataforma.rememberAviso
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos
import kotlinx.coroutines.launch

@Composable
fun VentanaCopias(copias: Copias) {
    val todas by copias.todas.collectAsState()
    var abierto by remember { mutableStateOf(false) }
    Ventana("Copias de seguridad") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "La app guarda sola copias de tus personajes en este dispositivo: mientras juegas, y antes de que llegue un cambio de otro dispositivo. " +
                    "También están las de los personajes que elimines.",
                style = Tipos.cuerpoSm, color = Marca.colores.tintaSuave
            )
            Boton("Ver las copias", { abierto = true }, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp), activo = todas.isNotEmpty())
        }
    }
    if (abierto) CopiasDialog(copias, null) { abierto = false }
}

/** Las copias de [pid], o las de todos los personajes con null. */
@Composable
fun CopiasDialog(copias: Copias, pid: Long?, onDismiss: () -> Unit) {
    val todas by copias.todas.collectAsState()
    val lista = remember(todas, pid) { todas.filter { pid == null || it.pid == pid } }
    var elegida by remember { mutableStateOf<Copia?>(null) }
    val scope = rememberCoroutineScope()
    val aviso = rememberAviso()
    val c = Marca.colores
    Dialogo("Copias de seguridad", onDismiss, acciones = { Boton("Cerrar", onDismiss, variante = Variante.DISCRETO) }, ancho = 520.dp) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Text("Son de este dispositivo y no llevan el retrato.", style = Tipos.cuerpoSm, color = c.tintaSuave)
            if (lista.isEmpty()) Text("Aún no hay ninguna.", style = Tipos.cuerpo, color = c.tinta)
            lista.forEach { copia ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (pid == null) Text(copia.nombre, style = Tipos.ui, color = c.tinta)
                    Text(formatoFechaHora(copia.hora), style = Tipos.ui, color = c.tinta)
                    Text(copia.motivo.texto, style = Tipos.cuerpoSm, color = c.tintaSuave)
                    Text(copia.resumen(), style = Tipos.uiSm, color = c.tintaSuave)
                    Boton("Recuperar", { elegida = copia }, Modifier.padding(top = 4.dp), compacto = true, descripcion = "Recuperar la copia de ${formatoFechaHora(copia.hora)}")
                }
            }
        }
    }
    elegida?.let { copia ->
        ConfirmarDialog(
            titulo = "Recuperar copia",
            texto = "${copia.nombre} volverá a estar como el ${formatoFechaHora(copia.hora)}, también en tus otros dispositivos. " +
                "Antes se guarda una copia de cómo está ahora. Si ya no existe, se crea de nuevo.",
            confirmar = "Recuperar",
            destructivo = false,
            onDismiss = { elegida = null },
            onConfirm = {
                scope.launch {
                    val bien = runCatching { copias.recuperar(copia) }.isSuccess
                    aviso(if (bien) "Copia recuperada" else "No se pudo recuperar la copia")
                    if (bien) onDismiss()
                }
            }
        )
    }
}

private fun Copia.resumen(): String = listOf(
    "Nivel $nivel", "PG $pg/$pgMaximos",
    if (objetos == 1) "1 objeto" else "$objetos objetos",
    if (notas == 1) "1 nota" else "$notas notas"
).joinToString(" · ")
