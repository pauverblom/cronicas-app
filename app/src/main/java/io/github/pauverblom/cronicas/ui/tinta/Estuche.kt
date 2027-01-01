package io.github.pauverblom.cronicas.ui.tinta

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import io.github.pauverblom.cronicas.data.AjustesRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/** Lo elegido en la barra. La paleta, los colores y los grosores se guardan en el dispositivo; lo demás dura lo que la app. */
object Estuche {
    var herramienta by mutableStateOf(Herramienta.PLUMA)
    /** Con la que dibuja el lápiz aunque esté elegida la mano. */
    var ultima by mutableStateOf(Herramienta.PLUMA)
    /** Si un dedo dibuja o mueve la página. Al usar un lápiz por primera vez, los dedos pasan a mover. */
    var dedoDibuja by mutableStateOf(true)
    /** Se está cambiando el grosor: la página enseña cómo queda. */
    var ajustando by mutableStateOf(false)
    private var lapizVisto = false

    private var tinta by mutableStateOf(COLORES_TINTA)
    private var subrayador by mutableStateOf(COLORES_SUBRAYADOR)
    private val colores = mutableStateMapOf(
        Herramienta.PLUMA to COLORES_TINTA[0], Herramienta.LAPIZ to COLORES_TINTA.last(), Herramienta.SUBRAYADOR to COLORES_SUBRAYADOR[0]
    )
    private val grosores = mutableStateMapOf(Herramienta.PLUMA to 4.5f, Herramienta.LAPIZ to 5f, Herramienta.SUBRAYADOR to 28f, Herramienta.GOMA to 28f)

    fun elegir(h: Herramienta) {
        herramienta = h
        if (h.util != null || h == Herramienta.GOMA) ultima = h
    }

    fun color(h: Herramienta): Int = colores[h] ?: COLORES_TINTA[0]
    fun ponerColor(h: Herramienta, argb: Int) { colores[h] = argb }

    /** Lo que deja ver el subrayador lo que tiene debajo (0..1); vale para lo que se subraye a partir de ahora. */
    var opacidad by mutableStateOf(OPACIDAD_NORMAL)
        private set
    fun ponerOpacidad(o: Float) { opacidad = (o.coerceIn(OPACIDAD_MINIMA, OPACIDAD_MAXIMA) * 100).roundToInt() / 100f }

    /** El color con el que queda guardado un trazo de [h]: en el subrayador, con su opacidad. */
    internal fun tinta(h: Herramienta): Int = if (h == Herramienta.SUBRAYADOR) conOpacidad(color(h), opacidad) else color(h)

    /** Grosor en unidades de página; en la goma, su diámetro. */
    fun grosor(h: Herramienta): Float = grosores[h] ?: 5f
    fun ponerGrosor(h: Herramienta, g: Float) {
        // En décimas, que es como se guarda
        grosores[h] = (g.coerceIn(GROSOR_MINIMO, GROSOR_MAXIMO) * 10).roundToInt() / 10f
    }

    // ── La paleta: una para la pluma y el lápiz, otra para el subrayador ──

    fun paleta(h: Herramienta): List<Int> = if (h == Herramienta.SUBRAYADOR) subrayador else tinta

    private fun ponerPaleta(h: Herramienta, l: List<Int>) { if (h == Herramienta.SUBRAYADOR) subrayador = l else tinta = l }

    private fun comparten(h: Herramienta) = if (h == Herramienta.SUBRAYADOR) listOf(h) else listOf(Herramienta.PLUMA, Herramienta.LAPIZ)

    /** Cambia el color del puesto [i] por otro; quien lo estuviera usando pasa a usar el nuevo. */
    fun cambiarColor(h: Herramienta, i: Int, argb: Int) {
        val antes = paleta(h).getOrNull(i) ?: return
        ponerPaleta(h, paleta(h).toMutableList().also { it[i] = argb })
        if (antes !in paleta(h)) comparten(h).forEach { if (color(it) == antes) ponerColor(it, argb) }
    }

    fun anadirColor(h: Herramienta, argb: Int) {
        if (argb !in paleta(h) && paleta(h).size < COLORES_MAXIMOS) ponerPaleta(h, paleta(h) + argb)
        ponerColor(h, argb)
    }

    /** Siempre queda al menos uno. */
    fun quitarColor(h: Herramienta, i: Int) {
        if (paleta(h).size < 2 || i !in paleta(h).indices) return
        ponerPaleta(h, paleta(h).filterIndexed { k, _ -> k != i })
        comparten(h).forEach { if (color(it) !in paleta(h)) ponerColor(it, paleta(h)[0]) }
    }

    fun restaurarPaleta(h: Herramienta) {
        ponerPaleta(h, if (h == Herramienta.SUBRAYADOR) COLORES_SUBRAYADOR else COLORES_TINTA)
        comparten(h).forEach { if (color(it) !in paleta(h)) ponerColor(it, paleta(h)[0]) }
    }

    fun usarLapiz() {
        if (!lapizVisto) { lapizVisto = true; dedoDibuja = false }
    }

    // ── Guardarlo ──

    @Serializable
    private class Guardado(
        val tinta: List<Int> = COLORES_TINTA, val subrayador: List<Int> = COLORES_SUBRAYADOR,
        val colores: Map<String, Int> = emptyMap(), val grosores: Map<String, Float> = emptyMap(), val opacidad: Float = OPACIDAD_NORMAL
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun escribir(): String = json.encodeToString(
        Guardado.serializer(), Guardado(tinta, subrayador, colores.mapKeys { it.key.name }, grosores.mapKeys { it.key.name }, opacidad)
    )

    /** Pone lo que se guardó con [escribir]; si no se entiende, todo se queda como está. */
    fun leer(texto: String?) {
        val g = texto?.let { runCatching { json.decodeFromString(Guardado.serializer(), it) }.getOrNull() } ?: return
        if (g.tinta.isNotEmpty()) tinta = g.tinta.take(COLORES_MAXIMOS)
        if (g.subrayador.isNotEmpty()) subrayador = g.subrayador.take(COLORES_MAXIMOS)
        if (g.opacidad.isFinite()) ponerOpacidad(g.opacidad)
        for (h in Herramienta.entries) {
            if (h.util != null) g.colores[h.name]?.let { ponerColor(h, it) }
            g.grosores[h.name]?.takeIf { it.isFinite() }?.let { ponerGrosor(h, it) }
        }
    }
}

/** Lee la paleta y los grosores guardados, y los guarda poco después de cada cambio. No termina. */
suspend fun recordarEstuche(ajustes: AjustesRepository) {
    Estuche.leer(ajustes.estuche.first())
    snapshotFlow { Estuche.escribir() }.drop(1).collectLatest {
        delay(400)
        ajustes.setEstuche(it)
    }
}

internal const val COLORES_MAXIMOS = 24

/** De un pelo a media página de ancho. */
internal const val GROSOR_MINIMO = 0.5f
internal const val GROSOR_MAXIMO = 500f

internal const val OPACIDAD_NORMAL = 0.25f
internal const val OPACIDAD_MINIMA = 0.05f
internal const val OPACIDAD_MAXIMA = 0.8f

/** Dónde cae un grosor en la barra (0..1). Cada tramo multiplica: hay tanto sitio para los finos como para los enormes. */
internal fun posicionGrosor(g: Float): Float = (ln(g / GROSOR_MINIMO) / ln(GROSOR_MAXIMO / GROSOR_MINIMO)).coerceIn(0f, 1f)
internal fun grosorEn(posicion: Float): Float = GROSOR_MINIMO * (GROSOR_MAXIMO / GROSOR_MINIMO).pow(posicion.coerceIn(0f, 1f))

internal val COLORES_TINTA = listOf(0xFF2B2118, 0xFF7A1F17, 0xFF2848A8, 0xFF2E7D5B, 0xFF6A3FA0, 0xFFB5651D, 0xFF7B7369, 0xFF3D3A38).map { it.toInt() }
internal val COLORES_SUBRAYADOR = listOf(0xFFFFC93C, 0xFF7FCB7A, 0xFF6FB7F2, 0xFFF58FB0, 0xFFF39A4A).map { it.toInt() }
