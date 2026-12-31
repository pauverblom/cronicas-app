package io.github.pauverblom.cronicas.ui.tinta

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.sharp.ArrowBack
import androidx.compose.material.icons.sharp.MoreVert
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.pauverblom.cronicas.data.ANCHO_PAGINA
import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.PaginaPdf
import io.github.pauverblom.cronicas.data.Papel
import io.github.pauverblom.cronicas.data.documento.AlmacenDocumentos
import io.github.pauverblom.cronicas.ui.common.ConfirmarDialog
import io.github.pauverblom.cronicas.ui.hoja.CapaArrastre
import io.github.pauverblom.cronicas.ui.hoja.arrastrable
import io.github.pauverblom.cronicas.ui.hoja.rememberReordenarRejilla
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.MenuHud
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.plataforma.VentanaCompleta
import io.github.pauverblom.cronicas.ui.plataforma.anchoVentanaDp
import io.github.pauverblom.cronicas.ui.plataforma.propiedadesDialogo
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

/** Todas las páginas en pequeño: tocar una va a ella; arrastrarla la cambia de sitio. */
@Composable
internal fun PaginasDialog(editor: EditorTinta, almacen: AlmacenImagenes, pdfs: AlmacenDocumentos?, onCerrar: () -> Unit) {
    val c = Marca.colores
    // Mientras se arrastra, el orden que se ve; al soltar, pasa al editor
    var orden by remember(editor.hojas) { mutableStateOf(editor.hojas.map { it.id }) }
    val porId = editor.hojas.associateBy { it.id }
    val rejilla = rememberLazyGridState(initialFirstVisibleItemIndex = (editor.actual - 2).coerceAtLeast(0))
    val arrastre = rememberReordenarRejilla(
        rejilla,
        mover = { a, b -> orden = orden.toMutableList().apply { val i = indexOf(b); remove(a); add(i, a as String) } },
        alSoltar = { editor.ordenarHojas(orden) },
        intercambiables = { _, _ -> true }, admite = { _, _ -> false }, alSoltarEn = { _, _ -> }
    )
    var quitando by remember { mutableStateOf<String?>(null) }
    fun quitar(id: String) = editor.quitarHoja(editor.hojas.indexOfFirst { it.id == id })
    val actual = editor.hojas.getOrNull(editor.actual)?.id

    Dialog(onDismissRequest = onCerrar, properties = propiedadesDialogo()) {
        VentanaCompleta()
        Column(Modifier.fillMaxSize().background(c.noche).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            Row(Modifier.fillMaxWidth().background(c.vitela100).statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonIcono(onCerrar, "Volver a la página") { Icon(Icons.AutoMirrored.Sharp.ArrowBack, null, Modifier.size(24.dp)) }
                Column(Modifier.weight(1f).padding(8.dp)) {
                    Text("Páginas", style = Tipos.encabezado, color = c.oro)
                    Text("Arrastra una para cambiarla de sitio.", style = Tipos.caption, color = c.tintaSuave)
                }
                BotonIcono({ editor.deshacer() }, "Deshacer", activo = editor.puedeDeshacer) { Icon(IconoDeshacer, null, Modifier.size(24.dp)) }
                BotonIcono({ editor.rehacer() }, "Rehacer", activo = editor.puedeRehacer) { Icon(IconoRehacer, null, Modifier.size(24.dp)) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyVerticalGrid(
                    GridCells.Adaptive(if (anchoVentanaDp() >= 700) 190.dp else 140.dp), Modifier.fillMaxSize(), rejilla,
                    contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(orden.filter { it in porId }, key = { it }) { id ->
                        val h = porId.getValue(id)
                        val i = orden.indexOf(id)
                        var menu by remember { mutableStateOf(false) }
                        Column(Modifier.arrastrable(arrastre, id, Modifier.animateItem()), horizontalAlignment = Alignment.CenterHorizontally) {
                            MiniaturaHoja(
                                h, editor.papel, almacen, pdfs,
                                Modifier.then(if (id == actual) Modifier.border(3.dp, c.oro) else Modifier)
                                    .clickable(onClickLabel = "Ir a la página ${i + 1}", role = Role.Button) { editor.irAHoja(i); onCerrar() }
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${i + 1}", style = Tipos.ui, color = if (id == actual) c.oro else c.tintaSuave)
                                Box {
                                    BotonIcono({ menu = true }, "Opciones de la página ${i + 1}") { Icon(Icons.Sharp.MoreVert, null, Modifier.size(20.dp)) }
                                    MenuHud(expanded = menu, onDismissRequest = { menu = false }) {
                                        DropdownMenuItem(text = { Text("Añadir una detrás", style = Tipos.ui, color = c.tinta) }, onClick = { menu = false; editor.anadirHoja(i) })
                                        DropdownMenuItem(text = { Text("Duplicar", style = Tipos.ui, color = c.tinta) }, onClick = { menu = false; editor.duplicarHoja(i) })
                                        DropdownMenuItem(
                                            text = { Text("Borrar", style = Tipos.ui, color = c.sangre) },
                                            onClick = { menu = false; if (h.vacia && h.pdf == null) quitar(id) else quitando = id }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                CapaArrastre(arrastre, Modifier.fillMaxSize())
            }
            Row(Modifier.fillMaxWidth().background(c.vitela100).navigationBarsPadding().padding(8.dp), horizontalArrangement = Arrangement.Center) {
                Boton("Añadir página al final", { editor.anadirHoja(editor.hojas.lastIndex) }, variante = Variante.DORADO)
            }
        }
    }
    quitando?.let { id ->
        ConfirmarDialog("Borrar página", "Se borra la página con todo lo que tiene. Puedes recuperarla con Deshacer mientras no cierres.", confirmar = "Borrar", onDismiss = { quitando = null }) { quitar(id) }
    }
}

/** Una página en pequeño. */
@Composable
private fun MiniaturaHoja(h: HojaAbierta, papel: Papel, almacen: AlmacenImagenes, pdfs: AlmacenDocumentos?, modifier: Modifier) {
    val pintores = rememberPintores(h.imagenes, almacen, 400)
    val pdf = miniaturaPdf(h.pdf, pdfs)
    Canvas(modifier.fillMaxWidth().aspectRatio(ANCHO_PAGINA / h.alto).clipToBounds()) {
        val e = size.width / ANCHO_PAGINA
        scale(e, e, Offset.Zero) {
            val visible = Rect(0f, 0f, ANCHO_PAGINA, h.alto)
            pintarFondo(papel, h.imagenes, pintores, h.alto, visible, h.pdf != null, pdf)
            pintarTrazos(h.trazos, visible, e)
        }
        for (n in h.notitas) pintarNotita(Offset(n.x, n.y) * e, 12.dp.toPx())
    }
}

@Composable
internal fun miniaturaPdf(p: PaginaPdf?, pdfs: AlmacenDocumentos?, cambios: Any? = null): ImageBitmap? =
    produceState<ImageBitmap?>(null, p, cambios) { if (p != null && value == null) value = pdfs?.pagina(p.hash, p.numero, 360) }.value
