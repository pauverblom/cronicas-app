package io.github.pauverblom.cronicas.ui.tinta

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.ImageBitmap
import io.github.pauverblom.cronicas.data.ANCHO_PAGINA
import io.github.pauverblom.cronicas.data.PaginaPdf
import io.github.pauverblom.cronicas.data.documento.AlmacenDocumentos
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Anchos en píxeles con los que se pinta una página: el de leer, y los de ampliar. Más ocuparía demasiada memoria. */
private val ANCHOS_PDF = listOf(1000, 1600, 2400)

/**
 * Las páginas de PDF que se ven y sus vecinas, ya pintadas. Al ampliar se ve la que hay y luego llega una más nítida.
 * [cambios]: al cambiar se vuelven a pedir las que faltaban (acaba de llegar el PDF).
 */
@Composable
internal fun rememberPaginasPdf(editor: EditorTinta, almacen: AlmacenDocumentos?, cambios: Any?): Map<PaginaPdf, ImageBitmap> {
    val listas = remember(editor) { mutableStateMapOf<PaginaPdf, ImageBitmap>() }
    LaunchedEffect(editor, almacen, cambios) {
        if (almacen == null) return@LaunchedEffect
        snapshotFlow {
            if (editor.escala == 0f) return@snapshotFlow emptyList()
            val v = editor.visible
            val a = editor.hojaEn(v.top)
            val b = editor.hojaEn(v.bottom)
            val ancho = ANCHOS_PDF.firstOrNull { it >= editor.escala * ANCHO_PAGINA * 0.9f } ?: ANCHOS_PDF.last()
            // Primero las que se ven; las de al lado, solo para leer
            (a..b).map { it to ancho } + listOf(b + 1 to ANCHOS_PDF[0], a - 1 to ANCHOS_PDF[0])
        }.collectLatest { pedidas ->
            val quiero = pedidas.mapNotNull { (i, ancho) -> editor.hojas.getOrNull(i)?.pdf?.let { it to ancho } }
            val claves = quiero.map { it.first }.toSet()
            listas.keys.filter { it !in claves }.forEach { listas.remove(it) }
            for ((p, ancho) in quiero) {
                val hay = listas[p]
                if (hay != null && hay.width >= ancho) continue
                // Mientras se amplía con los dedos no merece la pena
                if (hay != null) delay(250)
                almacen.pagina(p.hash, p.numero, ancho)?.let { listas[p] = it }
            }
        }
    }
    return listas
}
