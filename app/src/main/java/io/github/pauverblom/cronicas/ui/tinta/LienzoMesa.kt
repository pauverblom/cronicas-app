package io.github.pauverblom.cronicas.ui.tinta

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.sharp.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.sharp.KeyboardArrowRight
import androidx.compose.material.icons.sharp.MoreVert
import androidx.compose.material.icons.sharp.Tune
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.Papel
import io.github.pauverblom.cronicas.ui.common.FormularioDialog
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Campo
import io.github.pauverblom.cronicas.ui.hud.FormaPlaca
import io.github.pauverblom.cronicas.ui.hud.LetraFija
import io.github.pauverblom.cronicas.ui.hud.MenuHud
import io.github.pauverblom.cronicas.ui.hud.Orn
import io.github.pauverblom.cronicas.ui.hud.Pintura
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.hud.brocha
import io.github.pauverblom.cronicas.ui.hud.interior
import io.github.pauverblom.cronicas.ui.hud.marco
import io.github.pauverblom.cronicas.ui.plataforma.Archivo
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

/** Desde este ancho libre, las páginas de un documento se ven de dos en dos. */
private val ANCHO_DOBLE = 1180.dp

/** Lo que ocupa la barra de abajo, para que no tape el final de la última página. */
private val ALTO_BARRA = 78.dp

/**
 * Un documento abierto dentro de otra pantalla, con lo de escribir en una barra que flota abajo. Se guarda solo, como
 * [LienzoDialog].
 */
@Composable
internal fun LienzoMesa(
    editor: EditorTinta, almacen: AlmacenImagenes, documento: ExtrasDocumento, onFoto: (Archivo, alTerminar: (Boolean) -> Unit) -> Unit, onGuardar: () -> Unit,
    modifier: Modifier = Modifier
) {
    GuardarSolo(editor, onGuardar)
    var paginas by remember { mutableStateOf(false) }
    var nombre by remember { mutableStateOf(false) }
    val foto = rememberFotoLienzo(onFoto)
    val margen = with(LocalDensity.current) { ALTO_BARRA.toPx() }
    SideEffect { editor.margenAbajo = margen }
    BoxWithConstraints(modifier) {
        val ancho = maxWidth
        PaginaConNotitas(editor, almacen, documento, ANCHO_DOBLE)
        Column(Modifier.align(Alignment.TopCenter)) {
            AvisoLienzo(editor, documento.aviso)
            if (editor.guardado == Guardado.FALLO) Boton("No se pudo guardar. Reintentar", onGuardar, Modifier.padding(16.dp), variante = Variante.PELIGRO)
        }
        if (!editor.ilegible) BarraFlotante(
            editor, foto, ancho, onPaginas = { paginas = true }, onNombre = { nombre = true }, onGuardar, Modifier.align(Alignment.BottomCenter).padding(horizontal = 6.dp, vertical = 12.dp)
        )
    }
    if (paginas) PaginasDialog(editor, almacen, documento.pdfs) { paginas = false }
    if (nombre) {
        var titulo by remember { mutableStateOf(editor.nota.titulo) }
        FormularioDialog("Nombre", onDismiss = { nombre = false }, onGuardar = { editor.ponerTexto(titulo.trim(), ""); nombre = false }, guardarActivo = titulo.isNotBlank()) {
            Campo(titulo, { titulo = it }, "Nombre")
        }
    }
}

/** Las páginas, las herramientas y los colores. Encima, el grosor y la paleta de la que se tiene en la mano. */
@Composable
private fun BarraFlotante(
    editor: EditorTinta, foto: FotoLienzo, ancho: Dp, onPaginas: () -> Unit, onNombre: () -> Unit, onGuardar: () -> Unit, modifier: Modifier
) {
    val h = Estuche.herramienta
    // Con sitio para los colores, el resto de las opciones se abre aparte; sin él, salen al elegir la herramienta
    val conColores = ancho >= 900.dp
    var opciones by remember { mutableStateOf(false) }
    // El tamaño de los botones es fijo: la letra también
    LetraFija {
        Column(
            modifier.widthIn(max = 860.dp)
                // Con esto, lo que se toca en la barra no llega a la página
                .pointerInput(Unit) {}
                .animateContentSize(),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val conOpciones = h == Herramienta.FOTO || h == Herramienta.NOTITA || (opciones && h != Herramienta.MANO)
            if (conOpciones) Fondo { Column(Modifier.padding(horizontal = 6.dp, vertical = 2.dp).padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) { OpcionesHerramienta(editor, h, foto) } }
            val paginas = @Composable { Paginas(editor, onPaginas) }
            val herramientas = @Composable { lado: Dp ->
                for (x in Herramienta.entries) BotonHerramienta(x, editor, foto, Modifier.size(lado)) { if (!conColores) opciones = if (x == h) !opciones else true }
            }
            val cambios = @Composable {
                BotonIcono({ editor.deshacer() }, "Deshacer", Modifier.size(44.dp), activo = editor.puedeDeshacer) { Icon(IconoDeshacer, null, Modifier.size(24.dp)) }
                BotonIcono({ editor.rehacer() }, "Rehacer", Modifier.size(44.dp), activo = editor.puedeRehacer) { Icon(IconoRehacer, null, Modifier.size(24.dp)) }
                MenuPagina(editor, onNombre, onGuardar)
            }
            Fondo {
                if (ancho >= 680.dp) Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    paginas()
                    Raya()
                    herramientas(44.dp)
                    if (conColores && (h.util != null || h == Herramienta.GOMA)) {
                        Raya()
                        if (h.util != null) for (argb in Estuche.paleta(h).take(4)) ColorRapido(argb, argb == Estuche.color(h)) { Estuche.ponerColor(h, argb) }
                        BotonIcono({ opciones = !opciones }, "Grosor y colores", Modifier.size(44.dp).semantics { selected = opciones }) { Icon(Icons.Sharp.Tune, null, Modifier.size(24.dp)) }
                    }
                    Raya()
                    cambios()
                } else Column(Modifier.padding(horizontal = 8.dp, vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) { paginas(); Raya(); cambios() }
                    Row { herramientas(minOf(44.dp, (ancho - 30.dp) / Herramienta.entries.size)) }
                }
            }
        }
    }
}

@Composable
private fun Fondo(contenido: @Composable () -> Unit) {
    val c = Marca.colores
    Box(Modifier.drawBehind {
        interior(c, FormaPlaca, SolidColor(c.vitela100), sombra = true)
        marco(Orn.CHAFLAN, Pintura.Metal.brocha(c), 16f / 18f * density)
    }) { contenido() }
}

@Composable
private fun Raya() = Box(Modifier.padding(horizontal = 8.dp).width(1.dp).height(28.dp).background(Marca.colores.dorado))

@Composable
private fun Paginas(editor: EditorTinta, onVerTodas: () -> Unit) {
    val c = Marca.colores
    val r = editor.actuales
    val cual = if (r.first == r.last) "${r.first + 1}" else "${r.first + 1}–${r.last + 1}"
    BotonIcono({ editor.irAHoja(r.first - 1) }, "Página anterior", Modifier.size(44.dp), activo = r.first > 0) { Icon(Icons.AutoMirrored.Sharp.KeyboardArrowLeft, null, Modifier.size(26.dp)) }
    Box(
        Modifier.height(44.dp).widthIn(min = 72.dp).clickable(role = Role.Button, onClick = onVerTodas)
            .semantics(mergeDescendants = true) { contentDescription = "Página $cual de ${editor.hojas.size}. Ver todas" },
        contentAlignment = Alignment.Center
    ) { Text("$cual / ${editor.hojas.size}", style = Tipos.ui, color = c.tinta, textAlign = TextAlign.Center) }
    BotonIcono({ editor.irAHoja(r.last + 1) }, "Página siguiente", Modifier.size(44.dp), activo = r.last < editor.hojas.lastIndex) { Icon(Icons.AutoMirrored.Sharp.KeyboardArrowRight, null, Modifier.size(26.dp)) }
}

@Composable
private fun ColorRapido(argb: Int, elegido: Boolean, onClick: () -> Unit) {
    val c = Marca.colores
    Box(
        Modifier.size(36.dp, 44.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "Color ${nombreColor(argb)}"; selected = elegido },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(COLOR_PAPEL).padding(3.dp).clip(CircleShape).background(Color(argb)))
        if (elegido) Box(Modifier.size(32.dp).border(2.dp, c.oro, CircleShape))
    }
}

@Composable
private fun MenuPagina(editor: EditorTinta, onNombre: () -> Unit, onGuardar: () -> Unit) {
    val c = Marca.colores
    var menu by remember { mutableStateOf(false) }
    Box {
        BotonIcono({ menu = true }, "Papel y opciones", Modifier.size(44.dp)) { Icon(Icons.Sharp.MoreVert, null, Modifier.size(24.dp)) }
        MenuHud(expanded = menu, onDismissRequest = { menu = false }) {
            @Composable
            fun opcion(t: String, elegida: Boolean = false, activa: Boolean = true, color: Color = c.tinta, alTocar: () -> Unit) = DropdownMenuItem(
                text = { Text(t, style = Tipos.ui, color = if (elegida) c.oro else if (activa) color else c.tintaSuave) },
                onClick = { menu = false; alTocar() }, enabled = activa, modifier = Modifier.semantics { selected = elegida }
            )
            val guardado = editor.guardado
            opcion(if (guardado == Guardado.FALTA) "Guardar ahora" else guardado.etiqueta, activa = guardado == Guardado.FALTA || guardado == Guardado.FALLO, alTocar = onGuardar)
            // En las páginas de un PDF el papel no se ve
            if (editor.hojas.any { it.pdf == null }) Papel.entries.forEach { p -> opcion("Papel: ${p.etiqueta.lowercase()}", elegida = p == editor.papel) { editor.ponerPapel(p) } }
            opcion("Añadir una página en blanco detrás") { val i = editor.actuales.last; editor.anadirHoja(i); editor.irAHoja(i + 1) }
            opcion(if (Estuche.dedoDibuja) "Dibujar solo con el lápiz" else "Dibujar también con el dedo") { Estuche.dedoDibuja = !Estuche.dedoDibuja }
            opcion("Cambiar el nombre…", alTocar = onNombre)
            opcion("Borrar lo escrito en la página ${editor.actual + 1}", color = c.sangre) { editor.vaciar() }
        }
    }
}
