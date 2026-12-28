package io.github.pauverblom.cronicas.ui.campana

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.sharp.Anchor
import androidx.compose.material.icons.sharp.AutoStories
import androidx.compose.material.icons.sharp.Bedtime
import androidx.compose.material.icons.sharp.Castle
import androidx.compose.material.icons.sharp.Church
import androidx.compose.material.icons.sharp.Diamond
import androidx.compose.material.icons.sharp.Explore
import androidx.compose.material.icons.sharp.Flag
import androidx.compose.material.icons.sharp.Forest
import androidx.compose.material.icons.sharp.Key
import androidx.compose.material.icons.sharp.LocalFireDepartment
import androidx.compose.material.icons.sharp.Map
import androidx.compose.material.icons.sharp.Pets
import androidx.compose.material.icons.sharp.Sailing
import androidx.compose.material.icons.sharp.Shield
import androidx.compose.material.icons.sharp.Terrain
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import io.github.pauverblom.cronicas.data.campana.Campana
import io.github.pauverblom.cronicas.ui.hud.Orn
import io.github.pauverblom.cronicas.ui.hud.Pintura
import io.github.pauverblom.cronicas.ui.hud.brocha
import io.github.pauverblom.cronicas.ui.hud.ornamento
import io.github.pauverblom.cronicas.ui.theme.Marca
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** Un icono de campaña. El [id] se guarda en la nube: no se cambia. */
class IconoCampana(val id: String, val nombre: String, val vector: ImageVector)

val ICONOS_CAMPANA: List<IconoCampana> = listOf(
    IconoCampana("castillo", "Castillo", Icons.Sharp.Castle),
    IconoCampana("escudo", "Escudo", Icons.Sharp.Shield),
    IconoCampana("estandarte", "Estandarte", Icons.Sharp.Flag),
    IconoCampana("mapa", "Mapa", Icons.Sharp.Map),
    IconoCampana("brujula", "Brújula", Icons.Sharp.Explore),
    IconoCampana("montana", "Montaña", Icons.Sharp.Terrain),
    IconoCampana("bosque", "Bosque", Icons.Sharp.Forest),
    IconoCampana("barco", "Barco", Icons.Sharp.Sailing),
    IconoCampana("ancla", "Ancla", Icons.Sharp.Anchor),
    IconoCampana("templo", "Templo", Icons.Sharp.Church),
    IconoCampana("fuego", "Fuego", Icons.Sharp.LocalFireDepartment),
    IconoCampana("luna", "Luna", Icons.Sharp.Bedtime),
    IconoCampana("bestia", "Bestia", Icons.Sharp.Pets),
    IconoCampana("gema", "Gema", Icons.Sharp.Diamond),
    IconoCampana("llave", "Llave", Icons.Sharp.Key),
    IconoCampana("libro", "Libro", Icons.Sharp.AutoStories)
)

/** El icono de una campaña en su medallón: el símbolo elegido sobre su color, o su imagen. */
@OptIn(ExperimentalEncodingApi::class)
@Composable
fun EscudoCampana(campana: Campana, tamano: Dp, modifier: Modifier = Modifier) {
    val c = Marca.colores
    val color = campana.color?.let { Color(it) } ?: c.oro
    val imagen = remember(campana.imagen) { campana.imagen?.let { runCatching { Base64.decode(it) }.getOrNull() } }
    Box(
        modifier.size(tamano).drawWithContent {
            drawCircle(
                Brush.radialGradient(
                    0f to lerp(color, Color.Black, 0.45f), 1f to lerp(color, Color.Black, 0.82f),
                    center = Offset(size.width / 2, size.height * 0.4f), radius = size.minDimension * 0.6f
                ),
                radius = size.minDimension * 0.46f
            )
            drawContent()
            val m = size.width * 0.04f
            ornamento(Orn.ANILLO, Pintura.Metal.brocha(c), Rect(Offset(-m, -m), Size(size.width + 2 * m, size.height + 2 * m)))
        },
        contentAlignment = Alignment.Center
    ) {
        if (imagen != null) {
            AsyncImage(imagen, null, Modifier.fillMaxSize(0.84f).clip(CircleShape), contentScale = ContentScale.Crop)
        } else {
            val icono = ICONOS_CAMPANA.firstOrNull { it.id == campana.icono } ?: ICONOS_CAMPANA.first()
            // Aclarado, para que se lea sobre el fondo oscuro de su mismo color
            Icon(icono.vector, null, Modifier.fillMaxSize(0.5f), tint = lerp(color, Color.White, 0.45f))
        }
    }
}
