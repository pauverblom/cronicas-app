package io.github.pauverblom.cronicas.ui.tinta

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.ImageBitmap
import io.github.pauverblom.cronicas.data.ANCHO_PAGINA
import io.github.pauverblom.cronicas.data.PaginaPdf
import io.github.pauverblom.cronicas.data.documento.AlmacenDocumentos
import io.github.pauverblom.cronicas.ui.plataforma.AlFaltarMemoria
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** Anchos en píxeles con los que se pinta una página: el de leer, y los de ampliar. Más ocuparía demasiada memoria. */
private val ANCHOS_PDF = listOf(1000, 1600, 2400)

/** El de las copias pequeñas: borrosas, pero se pintan y ocupan seis veces menos que una de leer. */
internal const val ANCHO_BORRADOR = 400

/** Lo que pueden ocupar las copias de un PDF, en bytes: unas 40 pequeñas, y unas 13 de leer o 3 de las más ampliadas. */
private const val LIMITE_BORRADORES = 40L * ANCHO_BORRADOR * 566 * 4
private const val LIMITE_NITIDAS = 80L * 1024 * 1024

/** Lo que se está mirando: las páginas [primera]..[ultima] de [paginas] (null: no es de un PDF), con [ancho] píxeles. */
internal data class VistaPdf(val paginas: List<PaginaPdf?>, val primera: Int, val ultima: Int, val ancho: Int)

/** La página que toca pintar. [mejora]: ya se lee, pero se ha ampliado. */
internal data class PedidoPdf(val pagina: PaginaPdf, val ancho: Int, val mejora: Boolean = false)

/**
 * Las páginas ya pintadas de un PDF. De cada una puede haber dos copias: una pequeña, que se tiene enseguida y de muchas
 * páginas, para no llegar nunca a una en blanco; y otra nítida, de las que se leen y las últimas leídas. Cuando no caben,
 * se van las más lejanas a la que se mira.
 */
internal class CachePdf<T : Any>(
    private val pesa: (T) -> Long, private val anchoDe: (T) -> Int,
    private val limiteBorradores: Long = LIMITE_BORRADORES, private val limiteNitidas: Long = LIMITE_NITIDAS
) {
    private val borradores = mutableStateMapOf<PaginaPdf, T>()
    private val nitidas = mutableStateMapOf<PaginaPdf, T>()
    /** Las que no se han podido pintar: no se vuelve a probar hasta [reintentar]. */
    private val fallidas = HashSet<PaginaPdf>()
    private var antes = 0
    private var sentido = 1

    /** La mejor copia que hay de [p]. */
    operator fun get(p: PaginaPdf): T? = nitidas[p] ?: borradores[p]

    val bytes: Long get() = borradores.values.sumOf(pesa) + nitidas.values.sumOf(pesa)

    /**
     * Lo más urgente que falta. Primero que se vea algo, luego que se lea bien, y después lo que viene: más por donde se va
     * que por donde se vino.
     */
    fun siguiente(v: VistaPdf): PedidoPdf? {
        if (v.primera != antes) { sentido = if (v.primera > antes) 1 else -1; antes = v.primera }
        val vistas = v.primera..v.ultima
        fun delante(n: Int) = if (sentido > 0) v.ultima + n else v.primera - n
        fun detras(n: Int) = if (sentido > 0) v.primera - n else v.ultima + n
        fun borrador(i: Int): PedidoPdf? = v.paginas.getOrNull(i)?.takeIf { it !in fallidas && this[it] == null }?.let { PedidoPdf(it, ANCHO_BORRADOR) }
        fun nitida(i: Int, ancho: Int): PedidoPdf? = v.paginas.getOrNull(i)?.takeIf { it !in fallidas }?.let { p ->
            val hay = nitidas[p]
            if (hay != null && anchoDe(hay) >= ancho) null else PedidoPdf(p, ancho, hay != null)
        }
        return vistas.firstNotNullOfOrNull(::borrador)
            ?: (1..2).firstNotNullOfOrNull { borrador(delante(it)) }
            ?: vistas.firstNotNullOfOrNull { nitida(it, v.ancho) }
            ?: (3..DELANTE).firstNotNullOfOrNull { borrador(delante(it)) }
            ?: nitida(delante(1), ANCHOS_PDF[0]) ?: nitida(detras(1), ANCHOS_PDF[0])
            ?: (1..DETRAS).firstNotNullOfOrNull { borrador(detras(it)) }
            ?: nitida(delante(2), ANCHOS_PDF[0])
    }

    /** Guarda lo pintado (null: no se ha podido) y hace sitio. */
    fun guardar(p: PedidoPdf, imagen: T?, v: VistaPdf) {
        when {
            imagen == null -> fallidas.add(p.pagina)
            p.ancho == ANCHO_BORRADOR -> borradores[p.pagina] = imagen
            else -> nitidas[p.pagina] = imagen
        }
        val donde = HashMap<PaginaPdf, Int>()
        v.paginas.forEachIndexed { i, q -> if (q != null) donde[q] = i }
        fun lejos(q: PaginaPdf): Int = donde[q]?.let { if (it < v.primera) v.primera - it else maxOf(0, it - v.ultima) } ?: Int.MAX_VALUE
        // Lo que siguiente() pide no se quita nunca: se estaría pintando sin parar
        recortar(borradores, limiteBorradores, DELANTE, ::lejos)
        recortar(nitidas, limiteNitidas, 2, ::lejos)
    }

    private fun recortar(copias: MutableMap<PaginaPdf, T>, limite: Long, cerca: Int, lejos: (PaginaPdf) -> Int) {
        var total = copias.values.sumOf(pesa)
        if (total <= limite) return
        for (q in copias.keys.sortedByDescending(lejos)) {
            if (total <= limite || lejos(q) <= cerca) return
            total -= copias.remove(q)?.let(pesa) ?: 0
        }
    }

    fun reintentar() = fallidas.clear()

    /** Falta memoria: se queda solo lo que se está viendo. */
    fun soltar(v: VistaPdf?) {
        val vistas = v?.let { (it.primera..it.ultima).mapNotNull { i -> it.paginas.getOrNull(i) } }.orEmpty().toSet()
        (nitidas.keys - vistas).forEach { nitidas.remove(it) }
        (borradores.keys - vistas).forEach { borradores.remove(it) }
    }

    private companion object {
        /** Cuántas copias pequeñas se tienen preparadas a cada lado. */
        const val DELANTE = 12
        const val DETRAS = 5
    }
}

/**
 * Las páginas de PDF que se ven y las de alrededor, ya pintadas. Se pintan de una en una y cada una hasta el final: al pasar
 * deprisa, lo empezado también sirve. [cambios]: al cambiar se vuelven a pedir las que faltaban (acaba de llegar el PDF).
 */
@Composable
internal fun rememberPaginasPdf(editor: EditorTinta, almacen: AlmacenDocumentos?, cambios: Any?): CachePdf<ImageBitmap> {
    val cache = remember(editor) { CachePdf<ImageBitmap>({ it.width * 4L * it.height }, { it.width }) }
    val vista by remember(editor) {
        val paginas = derivedStateOf { editor.hojas.map { it.pdf } }
        derivedStateOf {
            if (editor.escala == 0f) return@derivedStateOf null
            val vistas = editor.aLaVista
            VistaPdf(paginas.value, vistas.first, vistas.last, ANCHOS_PDF.firstOrNull { it >= editor.escala * ANCHO_PAGINA * 0.9f } ?: ANCHOS_PDF.last())
        }
    }
    AlFaltarMemoria { cache.soltar(vista) }
    DisposableEffect(cache) { onDispose { cache.soltar(null) } }
    LaunchedEffect(cache, almacen, cambios) {
        if (almacen == null) return@LaunchedEffect
        cache.reintentar()
        while (true) {
            val v = vista
            val pedido = v?.let(cache::siguiente)
            if (pedido == null) { snapshotFlow { vista }.first { it != v }; continue }
            if (pedido.mejora) {
                // Mientras se amplía con los dedos no merece la pena
                delay(250)
                if (vista?.let(cache::siguiente) != pedido) continue
            }
            val imagen = almacen.pagina(pedido.pagina.hash, pedido.pagina.numero, pedido.ancho)
            cache.guardar(pedido, imagen, vista ?: v)
        }
    }
    return cache
}
