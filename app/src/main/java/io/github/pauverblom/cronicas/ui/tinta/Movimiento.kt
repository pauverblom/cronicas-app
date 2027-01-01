package io.github.pauverblom.cronicas.ui.tinta

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/**
 * Lo que la página se mueve sola: el impulso al soltarla, volver a su sitio después de ampliarla y ajustarse al ancho.
 * Si mientras tanto algo la lleva a otra parte (pasar de página, deshacer, girar la pantalla), se para.
 */
internal class Movimiento(private val editor: EditorTinta, private val scope: CoroutineScope, private val densidad: Float) {
    /** Falso si el sistema pide no animar: entonces no hay impulso, y lo demás va de golpe. */
    var anima = true
    private var tarea: Job? = null
    private var alAcabar: (() -> Unit)? = null

    /** Va lanzada: tocarla es pararla, no tocar lo que haya debajo. */
    var lanzada = false
        private set

    fun parar() {
        tarea?.cancel()
        tarea = null
        alAcabar = null
        lanzada = false
    }

    /** La deja ya donde iba a acabar: se va a escribir, y no puede moverse debajo de la punta. */
    fun acabar() {
        val fin = alAcabar
        parar()
        fin?.invoke()
    }

    /** Sigue con la velocidad que llevaba, en píxeles por segundo, y se va frenando. Nunca añade páginas. */
    fun lanzar(velocidad: Offset) {
        parar()
        val v = velocidad.getDistance()
        if (!anima || v < 80f * densidad) return
        val rapidez = minOf(v, 9_000f * densidad)
        val rumbo = velocidad / v
        lanzada = true
        mover {
            var antes = 0f
            val salto = editor.saltos
            AnimationState(0f, rapidez).animateDecay(exponentialDecay(FRENO, 12f * densidad)) {
                val d = value - antes
                antes = value
                if (editor.saltos != salto || !editor.deslizar(rumbo * d)) cancelAnimation()
            }
            lanzada = false
        }
    }

    /** Al soltarla después de ampliar, la lleva a su sitio: centrada si es estrecha, y sin huecos en los bordes. */
    fun asentar() = llevar(editor.escala, editor.reposo(), 200)

    /** Ajusta la página al ancho de la pantalla, sin perder de vista el punto [p]. */
    fun ajustarAlAncho(p: Offset) {
        val e = editor.escalaDeAncho
        llevar(e, editor.alAmpliar(e, p), 260)
    }

    private fun llevar(e1: Float, d1: Offset, ms: Int) {
        parar()
        val e0 = editor.escala
        val d0 = editor.desplazamiento
        if (e0 == 0f || (e0 == e1 && (d1 - d0).getDistance() < 0.5f)) return
        if (!anima) return editor.colocar(e1, d1)
        alAcabar = { editor.colocar(e1, d1) }
        mover {
            val salto = editor.saltos
            animate(0f, 1f, animationSpec = tween(ms, easing = FastOutSlowInEasing)) { t, _ ->
                if (editor.saltos == salto) {
                    val e = if (t == 1f) e1 else exp(ln(e0) + (ln(e1) - ln(e0)) * t)
                    // Al ampliar, a la vez que la escala: así hay un punto que no se mueve en todo el camino
                    val k = if (abs(e1 - e0) < e0 * 0.001f) t else (e - e0) / (e1 - e0)
                    editor.colocar(e, d0 + (d1 - d0) * k)
                }
            }
            alAcabar = null
        }
    }

    private fun mover(f: suspend () -> Unit) { tarea = scope.launch { f() } }
}

/** Lo que frena: con 1, un impulso de 1000 píxeles por segundo recorre unos 390. */
private const val FRENO = 0.6f
