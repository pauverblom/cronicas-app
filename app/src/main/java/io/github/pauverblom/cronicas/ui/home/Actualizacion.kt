package io.github.pauverblom.cronicas.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.pauverblom.cronicas.data.Actualizador
import io.github.pauverblom.cronicas.data.EstadoActualizacion
import io.github.pauverblom.cronicas.data.VersionPublicada
import io.github.pauverblom.cronicas.ui.common.FormularioDialog
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Glifo
import io.github.pauverblom.cronicas.ui.hud.IconoGlifo
import io.github.pauverblom.cronicas.ui.hud.Placa
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.hud.Ventana
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

/** Lo que se puede hacer con una actualización desde la interfaz. */
class AccionesActualizacion(
    val buscar: () -> Unit,
    val instalar: (VersionPublicada) -> Unit,
    val confirmar: () -> Unit,
    val descartar: (VersionPublicada) -> Unit
)

fun Actualizador.acciones() = AccionesActualizacion(
    buscar = { buscar(forzar = true) },
    instalar = ::actualizar,
    confirmar = ::confirmar,
    descartar = ::descartar
)

/**
 * Aviso en la pantalla de inicio cuando hay una versión nueva, mientras se descarga y si algo falla. Se cierra con
 * la X hasta la siguiente versión; en Ajustes sigue ofreciéndose.
 */
@Composable
fun AvisoActualizacion(estado: EstadoActualizacion, descartada: String?, acciones: AccionesActualizacion, modifier: Modifier = Modifier) {
    val c = Marca.colores
    var novedades by remember { mutableStateOf<VersionPublicada?>(null) }
    val version = when (estado) {
        is EstadoActualizacion.Disponible -> estado.version.takeIf { it.nombre != descartada }
        is EstadoActualizacion.Descargando -> estado.version
        is EstadoActualizacion.Confirmando -> estado.version
        is EstadoActualizacion.Fallo -> estado.version
        else -> null
    } ?: return

    Placa(modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (estado) {
                        is EstadoActualizacion.Descargando -> "Descargando la versión ${version.nombre}"
                        is EstadoActualizacion.Confirmando -> "Versión ${version.nombre} lista"
                        // La web no numera sus versiones (código 0)
                        else -> if (version.codigo == 0L) "Versión nueva disponible" else "Versión ${version.nombre} disponible"
                    },
                    style = Tipos.encabezado,
                    color = c.oro,
                    modifier = Modifier.weight(1f)
                )
                if (estado is EstadoActualizacion.Disponible || estado is EstadoActualizacion.Fallo) {
                    BotonIcono({ acciones.descartar(version) }, "Ahora no") { IconoGlifo(Glifo.CERRAR, tamano = 16.dp, color = c.tintaSuave) }
                }
            }
            Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EstadoYAcciones(estado, acciones, onNovedades = { novedades = it })
            }
        }
    }
    novedades?.let { v -> NovedadesDialog(v, onDismiss = { novedades = null }, onActualizar = { novedades = null; acciones.instalar(v) }) }
}

/** La sección «Actualizaciones» de Ajustes: la versión instalada, cómo está la comprobación y qué hacer. */
@Composable
fun VentanaActualizaciones(versionInstalada: String, estado: EstadoActualizacion, acciones: AccionesActualizacion, modifier: Modifier = Modifier) {
    val c = Marca.colores
    var novedades by remember { mutableStateOf<VersionPublicada?>(null) }
    Ventana("Actualizaciones", modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Versión instalada: $versionInstalada", style = Tipos.cuerpo, color = c.tinta)
            when (estado) {
                EstadoActualizacion.Desconocido, EstadoActualizacion.AlDia, EstadoActualizacion.Comprobando -> {
                    if (estado == EstadoActualizacion.AlDia) Text("Tienes la última versión.", style = Tipos.cuerpoSm, color = c.tintaSuave)
                    val comprobando = estado == EstadoActualizacion.Comprobando
                    Boton(if (comprobando) "Comprobando…" else "Buscar actualizaciones", acciones.buscar, activo = !comprobando)
                }
                is EstadoActualizacion.Fallo -> if (estado.version == null) {
                    Text(estado.mensaje, style = Tipos.cuerpoSm, color = c.alerta)
                    Boton("Buscar actualizaciones", acciones.buscar)
                } else {
                    EstadoYAcciones(estado, acciones, onNovedades = { novedades = it })
                }
                else -> EstadoYAcciones(estado, acciones, onNovedades = { novedades = it })
            }
            Text(
                "Se comprueba al abrir la app y, cada pocas horas, también con la app cerrada: si hay una versión nueva, te llega una notificación. Android pide confirmar cada instalación y, la primera vez, permitir que Crónicas instale apps.",
                style = Tipos.cuerpoSm,
                color = c.tintaSuave
            )
        }
    }
    novedades?.let { v -> NovedadesDialog(v, onDismiss = { novedades = null }, onActualizar = { novedades = null; acciones.instalar(v) }) }
}

/** El texto y los botones de una actualización encontrada: disponible, descargándose, por confirmar o fallida. */
@Composable
private fun EstadoYAcciones(estado: EstadoActualizacion, acciones: AccionesActualizacion, onNovedades: (VersionPublicada) -> Unit) {
    val c = Marca.colores
    when (estado) {
        is EstadoActualizacion.Disponible -> {
            Text("Hay una versión nueva de la app.", style = Tipos.cuerpoSm, color = c.tintaSuave)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                // Repartidos a partes iguales y con poco margen: en un móvil estrecho no cabrían los dos enteros
                if (estado.version.notas.isNotBlank()) {
                    Boton("Novedades", { onNovedades(estado.version) }, Modifier.weight(1f), compacto = true, bloque = true, margen = 12.dp)
                }
                Boton("Actualizar", { acciones.instalar(estado.version) }, Modifier.weight(1f), variante = Variante.DORADO, compacto = true, bloque = true, margen = 12.dp)
            }
        }
        is EstadoActualizacion.Descargando -> {
            val p = estado.progreso
            Text(if (p == null) "Descargando…" else "Descargando… ${(p * 100).toInt()} %", style = Tipos.cuerpoSm, color = c.tintaSuave)
            BarraDescarga(p)
        }
        is EstadoActualizacion.Confirmando -> {
            Text("Confirma la instalación en la ventana de Android. Si no ha salido, pulsa Instalar.", style = Tipos.cuerpoSm, color = c.tintaSuave)
            Boton("Instalar", acciones.confirmar, variante = Variante.DORADO, compacto = true)
        }
        is EstadoActualizacion.Fallo -> {
            Text(estado.mensaje, style = Tipos.cuerpoSm, color = c.alerta)
            estado.version?.let { v -> Boton("Reintentar", { acciones.instalar(v) }, compacto = true) }
        }
        else -> Unit
    }
}

/** Barra de la descarga; sin [progreso] (tamaño desconocido), un tramo fijo. */
@Composable
private fun BarraDescarga(progreso: Float?) {
    val c = Marca.colores
    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.hierroBajo)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progreso ?: 0.3f).background(c.oro))
    }
}

@Composable
private fun NovedadesDialog(v: VersionPublicada, onDismiss: () -> Unit, onActualizar: () -> Unit) {
    FormularioDialog("Novedades de la ${v.nombre}", onDismiss = onDismiss, onGuardar = onActualizar, guardar = "Instalar") {
        Text(v.notas.ifBlank { "Esta versión no tiene notas." }, style = Tipos.cuerpo)
    }
}
