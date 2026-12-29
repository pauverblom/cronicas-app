package io.github.pauverblom.cronicas.ui.campana

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.sharp.Bedtime
import androidx.compose.material.icons.sharp.Forest
import androidx.compose.material.icons.sharp.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.pauverblom.cronicas.data.campana.Ambiente
import io.github.pauverblom.cronicas.ui.common.animacionesActivas
import io.github.pauverblom.cronicas.ui.hud.Orn
import io.github.pauverblom.cronicas.ui.hud.Pintura
import io.github.pauverblom.cronicas.ui.hud.brocha
import io.github.pauverblom.cronicas.ui.hud.encogido
import io.github.pauverblom.cronicas.ui.hud.foco
import io.github.pauverblom.cronicas.ui.hud.ornamento
import io.github.pauverblom.cronicas.ui.plataforma.VentanaCompleta
import io.github.pauverblom.cronicas.ui.plataforma.propiedadesDialogo
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val Ambiente.icono: ImageVector
    get() = when (this) {
        Ambiente.BATALLA -> Icons.Sharp.LocalFireDepartment
        Ambiente.OSCURIDAD -> Icons.Sharp.Bedtime
        Ambiente.BOSQUE -> Icons.Sharp.Forest
    }

/** Un trozo de la rueda: el anillo entre [dentro] (fracción del radio) y el borde, [barrido] grados desde [desde]. */
private class FormaSector(private val desde: Float, private val barrido: Float, private val dentro: Float, private val hueco: Float = 1.2f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        androidx.compose.ui.graphics.Outline.Generic(camino(size))

    fun camino(size: Size): Path = Path().apply {
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension / 2
        // La separación entre sectores es la misma en grados fuera que dentro a ojo: más abierta en el borde interior
        val huecoDentro = hueco / dentro
        arcTo(Rect(c, r), desde + hueco, barrido - 2 * hueco, true)
        arcTo(Rect(c, r * dentro), desde + barrido - huecoDentro, -(barrido - 2 * huecoDentro), false)
        close()
    }
}

private const val DENTRO = 0.36f

/**
 * La rueda con la que quien dirige elige la ambientación. Detrás se ve el efecto del sector señalado, tal como lo verán
 * los jugadores. [enCurso]: se está enviando.
 */
@Composable
fun RuedaAmbiente(actual: Ambiente?, enCurso: Boolean, onElegir: (Ambiente?) -> Unit, onDismiss: () -> Unit) {
    val c = Marca.colores
    var senalado by remember { mutableStateOf<Ambiente?>(null) }
    val muestra = senalado ?: actual
    val abre = remember { Animatable(0f) }
    val anima = animacionesActivas()
    LaunchedEffect(Unit) { if (anima) abre.animateTo(1f, tween(220)) else abre.snapTo(1f) }
    Dialog(onDismissRequest = onDismiss, properties = propiedadesDialogo()) {
        VentanaCompleta()
        Box(
            Modifier.fillMaxSize().background(Color(0xE6050308))
                .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Cerrar", onClick = onDismiss)
        ) {
            FondoAmbiente(muestra, Modifier.matchParentSize())
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), contentAlignment = Alignment.Center) {
                val lado = minOf(maxWidth - 16.dp, maxHeight - 130.dp, 440.dp).coerceAtLeast(220.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Box(
                        Modifier.size(lado).graphicsLayer {
                            alpha = abre.value
                            scaleX = 0.85f + 0.15f * abre.value
                            scaleY = scaleX
                        }.drawBehind { drawCircle(Pintura.Metal.brocha(c), size.minDimension / 2 + 5 * density, style = Stroke(2 * density)) },
                        contentAlignment = Alignment.Center
                    ) {
                        val todos = Ambiente.entries
                        val barrido = 360f / todos.size
                        todos.forEachIndexed { i, a ->
                            Sector(
                                a, desde = -90f - barrido / 2 + i * barrido, barrido, lado,
                                puesto = a == actual, activo = !enCurso,
                                onSenalar = { si -> if (si) senalado = a else if (senalado == a) senalado = null },
                                onClick = { onElegir(a) }
                            )
                        }
                        Centro(lado * DENTRO * 0.9f, ninguno = actual == null, enCurso = enCurso) { onElegir(null) }
                    }
                    Column(Modifier.widthIn(max = 420.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(muestra?.nombre ?: "Ambientación", style = Tipos.tituloLg, color = muestra?.let { Color(it.colores.acento) } ?: c.oro, textAlign = TextAlign.Center)
                        Text(
                            muestra?.descripcion ?: "Cambia las fichas de los jugadores de esta campaña. Al quitarla, cada una recupera su tema.",
                            style = Tipos.uiSm, color = Color(0xFFD9CFBA), textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Sector(
    a: Ambiente, desde: Float, barrido: Float, lado: Dp, puesto: Boolean, activo: Boolean,
    onSenalar: (Boolean) -> Unit, onClick: () -> Unit
) {
    val interaccion = remember { MutableInteractionSource() }
    val encima by interaccion.collectIsHoveredAsState()
    val enfocado by interaccion.collectIsFocusedAsState()
    val vivo = encima || enfocado
    LaunchedEffect(vivo) { onSenalar(vivo) }
    val forma = remember(desde, barrido) { FormaSector(desde, barrido, DENTRO) }
    val acento = Color(a.colores.acento)
    val fondo = Color(a.colores.fondo)
    val medio = (desde + barrido / 2) * PI.toFloat() / 180
    Box(
        // El recorte también decide dónde se puede tocar: los sectores ocupan la misma caja
        Modifier.size(lado).clip(forma)
            .clickable(interaccion, null, enabled = activo, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Ambientación ${a.nombre}"; selected = puesto }
            .drawWithContent {
                val camino = forma.camino(size)
                val luz = if (puesto) 0.05f else if (vivo) 0.25f else 0.5f
                drawPath(
                    camino,
                    Brush.radialGradient(
                        DENTRO to lerp(fondo, Color.Black, luz + 0.35f), 1f to lerp(fondo, Color.Black, luz),
                        radius = size.minDimension / 2
                    )
                )
                drawContent()
                // La mitad de fuera del trazo la quita el recorte
                drawPath(camino, if (puesto) acento else lerp(acento, Color.Black, if (vivo) 0.2f else 0.55f), style = Stroke((if (puesto) 7 else 4) * density))
            },
        contentAlignment = Alignment.Center
    ) {
        val r = lado * 0.5f * 0.685f
        Column(
            Modifier.offset(r * cos(medio), r * sin(medio)).width(lado * 0.27f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(a.icono, null, Modifier.size(lado * 0.11f), tint = lerp(acento, Color.White, if (puesto || vivo) 0.35f else 0.1f))
            Text(a.nombre, style = if (lado < 280.dp) Tipos.uiSm else Tipos.ui, color = Color(0xFFF6EEDC), textAlign = TextAlign.Center, modifier = Modifier.encogido(0.7f))
        }
    }
}

/** El centro de la rueda: quita la ambientación. */
@Composable
private fun Centro(lado: Dp, ninguno: Boolean, enCurso: Boolean, onClick: () -> Unit) {
    val c = Marca.colores
    val interaccion = remember { MutableInteractionSource() }
    val encima by interaccion.collectIsHoveredAsState()
    Box(
        Modifier.size(lado).foco(interaccion).clip(CircleShape)
            .background(if (encima) c.vitela200 else c.vitela100)
            .clickable(interaccion, null, enabled = !enCurso, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Sin ambientación"; selected = ninguno }
            .drawWithContent {
                drawContent()
                drawCircle(if (ninguno) c.oro else c.hierro, size.minDimension / 2, style = Stroke((if (ninguno) 6 else 3) * density))
            }
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(if (enCurso) "Enviando…" else "Ninguna", style = Tipos.ui, color = if (ninguno) c.oro else c.tinta, textAlign = TextAlign.Center, modifier = Modifier.encogido(0.6f))
    }
}

/** El botón que abre la rueda, siempre a mano en la campaña: enseña la ambientación puesta. */
@Composable
fun BotonAmbiente(actual: Ambiente?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Marca.colores
    val interaccion = remember { MutableInteractionSource() }
    val fondo = actual?.let { Color(it.colores.fondo) } ?: c.vitela200
    Box(
        modifier.size(68.dp).foco(interaccion).clip(CircleShape)
            .clickable(interaccion, null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Ambientación: ${actual?.nombre ?: "ninguna"}" }
            .drawWithContent {
                drawCircle(c.noche)
                drawCircle(Brush.radialGradient(listOf(lerp(fondo, Color.White, 0.08f), lerp(fondo, Color.Black, 0.6f))), size.minDimension * 0.46f)
                drawContent()
                ornamento(Orn.ANILLO, Pintura.Metal.brocha(c), Rect(Offset.Zero, size))
            },
        contentAlignment = Alignment.Center
    ) {
        if (actual != null) Icon(actual.icono, null, Modifier.size(30.dp), tint = Color(actual.colores.acento))
        // Sin ninguna, la rueda en pequeño
        else Canvas(Modifier.size(38.dp)) {
            val barrido = 360f / Ambiente.entries.size
            Ambiente.entries.forEachIndexed { i, a ->
                drawPath(FormaSector(-90f - barrido / 2 + i * barrido, barrido, DENTRO, 5f).camino(size), lerp(Color(a.colores.fondo), Color(a.colores.acento), 0.45f))
            }
        }
    }
}
