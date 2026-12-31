package io.github.pauverblom.cronicas.ui.campana

import io.github.pauverblom.cronicas.ui.home.RejillaPersonajes
import io.github.pauverblom.cronicas.ui.common.rejillaGrande
import io.github.pauverblom.cronicas.ui.common.esAmplia
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import io.github.pauverblom.cronicas.ui.hud.encogido
import io.github.pauverblom.cronicas.ui.hud.FilaAdaptable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.sharp.ArrowBack
import androidx.compose.material.icons.sharp.MoreVert
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import io.github.pauverblom.cronicas.data.AjustesApp
import io.github.pauverblom.cronicas.data.ImagenLista
import io.github.pauverblom.cronicas.data.Personaje
import io.github.pauverblom.cronicas.data.campana.Ambiente
import io.github.pauverblom.cronicas.data.campana.ImagenCampana
import io.github.pauverblom.cronicas.data.sync.Codigos
import io.github.pauverblom.cronicas.ui.common.ConfirmarDialog
import io.github.pauverblom.cronicas.ui.common.FormularioDialog
import io.github.pauverblom.cronicas.ui.hoja.VistaPrevia
import io.github.pauverblom.cronicas.ui.home.TarjetaPersonaje
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Cabecera
import io.github.pauverblom.cronicas.ui.hud.Campo
import io.github.pauverblom.cronicas.ui.hud.Glifo
import io.github.pauverblom.cronicas.ui.hud.IconoGlifo
import io.github.pauverblom.cronicas.ui.hud.MenuHud
import io.github.pauverblom.cronicas.ui.hud.Placa
import io.github.pauverblom.cronicas.ui.hud.PlacaTitulo
import io.github.pauverblom.cronicas.ui.hud.TituloPantalla
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.plataforma.rememberAbrirArchivo
import io.github.pauverblom.cronicas.ui.plataforma.rememberAviso
import io.github.pauverblom.cronicas.ui.theme.CronicasMarcaTheme
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

/** Una campaña en la vista de DM: su código, sus personajes (cada uno abre su ficha) y las imágenes enviadas. */
@Composable
fun CampanaScreen(codigo: String, ajustes: AjustesApp, onVolver: () -> Unit, onAbrir: (pid: Long) -> Unit, vm: DmViewModel = viewModel()) {
    val estado by vm.campanas.estado.collectAsState()
    val campana = estado.campana(codigo)
    if (campana == null) {
        // Borrada: aquí, o desde otra pestaña
        LaunchedEffect(Unit) { onVolver() }
        return
    }
    val c = Marca.colores
    val aviso = rememberAviso()
    val portapapeles = LocalClipboardManager.current
    val personajes by remember(codigo) { vm.personajes(codigo) }.collectAsState(null)
    var cargados by remember { mutableStateOf(false) }
    LaunchedEffect(codigo) { vm.campanas.seguirPersonajes(codigo) { cargados = true } }
    var fallo by remember { mutableStateOf(false) }
    val enviadas by remember(codigo) { vm.enviadas(codigo) { fallo = true } }.collectAsState(null)

    val documentos by remember(codigo) { vm.documentos(codigo) }.collectAsState(null)
    var menu by remember { mutableStateOf(false) }
    var editando by remember { mutableStateOf(false) }
    var borrando by remember { mutableStateOf(false) }
    var enBorrado by remember { mutableStateOf(false) }
    var rueda by remember { mutableStateOf(false) }
    var ambientando by remember { mutableStateOf(false) }
    val amplia = esAmplia()
    var expulsando by remember { mutableStateOf<Personaje?>(null) }
    var quitando by remember { mutableStateOf<ImagenCampana?>(null) }
    var preparando by remember { mutableStateOf(false) }
    var lista by remember { mutableStateOf<ImagenLista?>(null) }
    val elegir = rememberAbrirArchivo(arrayOf("image/*")) { archivo ->
        preparando = true
        vm.preparar(archivo) { imagen ->
            preparando = false
            if (imagen == null) aviso("No se pudo leer esa imagen", largo = true) else lista = imagen
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Cabecera(
                navegacion = { BotonIcono(onVolver, "Volver a mis campañas") { Icon(Icons.AutoMirrored.Sharp.ArrowBack, null, Modifier.size(24.dp)) } },
                acciones = {
                    Box {
                        BotonIcono({ menu = true }, "Opciones de la campaña") { Icon(Icons.Sharp.MoreVert, null, Modifier.size(24.dp)) }
                        MenuHud(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Editar…", style = Tipos.ui, color = c.tinta) }, onClick = { menu = false; editando = true })
                            DropdownMenuItem(text = { Text("Borrar campaña", style = Tipos.ui, color = c.sangre) }, onClick = { menu = false; borrando = true })
                        }
                    }
                }
            ) {
                EscudoCampana(campana, 44.dp)
                Box(Modifier.weight(1f)) { TituloPantalla(campana.nombre, if (enBorrado) "Borrando…" else null) }
            }
            val panelCodigo = @Composable {
                Placa(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        FilaAdaptable({ Text(Codigos.formatear(codigo), style = Tipos.cifraMd.copy(fontSize = Tipos.ui.fontSize), color = c.tinta, modifier = Modifier.encogido()) }) {
                            Boton("Copiar", {
                                portapapeles.setText(AnnotatedString(Codigos.formatear(codigo)))
                                aviso("Código copiado")
                            }, variante = Variante.DISCRETO)
                        }
                        Text("Pasa este código a los jugadores: lo escriben al elegir la campaña de su personaje.", style = Tipos.uiSm, color = c.tintaSuave)
                        Boton(if (preparando) "Preparando…" else "Enviar imagen", elegir, variante = Variante.DORADO, activo = !preparando, bloque = true)
                    }
                }
            }
            val presentes = personajes.orEmpty()
            val tarjetas: LazyGridScope.() -> Unit = {
                entera("titulo_personajes") { Titulo("Personajes", personajes?.size) }
                if (presentes.isEmpty()) {
                    entera("sin_personajes") {
                        Text(if (cargados) "Todavía no se ha unido ningún personaje." else "Buscando personajes…", style = Tipos.ui, color = c.tintaSuave)
                    }
                }
                items(presentes, key = { it.personaje.id }) { r ->
                    CronicasMarcaTheme(ajustes.paraPersonaje(r.personaje)) {
                        TarjetaPersonaje(
                            r,
                            conJugador = true,
                            grande = amplia,
                            onClick = {
                                VistaPrevia.poner(r.personaje)
                                onAbrir(r.personaje.id)
                            }
                        ) { cerrar ->
                            DropdownMenuItem(
                                text = { Text("Quitar de la campaña", style = Tipos.ui, color = Marca.colores.sangre) },
                                onClick = { cerrar(); expulsando = r.personaje }
                            )
                        }
                    }
                }
            }
            val imagenes = enviadas
            val sinImagenes = when {
                fallo -> "No se pueden ver las imágenes enviadas. ¿Hay conexión a internet?"
                imagenes == null -> "Cargando…"
                imagenes.isEmpty() -> "A quien tenga la app abierta le aparecen al momento; a los demás, al abrirla. Se guardan en sus notas."
                else -> null
            }
            val avisoImagenes = @Composable { sinImagenes?.let { Text(it, style = Tipos.uiSm, color = if (fallo) c.sangre else c.tintaSuave) } }
            val fila = @Composable { i: ImagenCampana ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AsyncImage(i.bytes, null, Modifier.size(if (amplia) 96.dp else 64.dp), contentScale = ContentScale.Crop)
                    Text(i.titulo.ifBlank { "Sin título" }, style = Tipos.ui, color = c.tinta, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    BotonIcono({ quitando = i }, "Quitar de la campaña ${i.titulo}") { IconoGlifo(Glifo.CERRAR, tamano = 14.dp, color = c.tintaSuave) }
                }
            }
            if (amplia) {
                // Lo que se envía a los jugadores, a la izquierda; ellos, en el resto de la ventana
                Row(Modifier.fillMaxSize().padding(start = 32.dp)) {
                    LazyColumn(
                        Modifier.width(440.dp),
                        contentPadding = PaddingValues(top = 12.dp, bottom = 40.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(key = "codigo") { panelCodigo() }
                        item(key = "titulo_pdf") { Titulo("PDF", documentos?.size) }
                        item(key = "pdf") { PanelPdf(codigo, vm) }
                        item(key = "titulo_imagenes") { Titulo("Imágenes enviadas", enviadas?.size) }
                        if (sinImagenes != null) item(key = "sin_imagenes") { avisoImagenes() }
                        else items(imagenes.orEmpty().asReversed(), key = { it.id }) { fila(it) }
                        item { Box(Modifier.navigationBarsPadding().height(72.dp)) }
                    }
                    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                        val r = rejillaGrande(maxWidth, presentes.size.coerceAtLeast(1), minimo = 260.dp)
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(r.columnas),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 32.dp, end = r.lado * 2 - 32.dp, top = 4.dp, bottom = 40.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            tarjetas()
                            item { Box(Modifier.navigationBarsPadding().height(72.dp)) }
                        }
                    }
                }
            } else {
                RejillaPersonajes(false, 1) {
                    entera("codigo") { panelCodigo() }
                    tarjetas()
                    entera("titulo_pdf") { Titulo("PDF", documentos?.size) }
                    entera("pdf") { PanelPdf(codigo, vm) }
                    entera("titulo_imagenes") { Titulo("Imágenes enviadas", enviadas?.size) }
                    if (sinImagenes != null) entera("sin_imagenes") { avisoImagenes() }
                    else items(imagenes.orEmpty().asReversed(), key = { it.id }) { fila(it) }
                    item { Box(Modifier.navigationBarsPadding().height(72.dp)) }
                }
            }
        }
        BotonAmbiente(
            Ambiente.de(campana.ambiente), { rueda = true },
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = if (amplia) 32.dp else 16.dp, bottom = if (amplia) 32.dp else 16.dp)
        )
    }

    DocumentoAbierto(codigo, vm, onAbrir)
    if (rueda) {
        RuedaAmbiente(
            Ambiente.de(campana.ambiente), enCurso = ambientando,
            onElegir = { a ->
                ambientando = true
                vm.ambientar(codigo, a) { ok ->
                    ambientando = false
                    if (ok) rueda = false else aviso(SIN_CONEXION, largo = true)
                }
            },
            onDismiss = { rueda = false }
        )
    }
    lista?.let { imagen ->
        var titulo by remember(imagen) { mutableStateOf("") }
        var enCurso by remember(imagen) { mutableStateOf(false) }
        FormularioDialog(
            "Enviar a la campaña",
            onDismiss = { lista = null },
            guardar = if (enCurso) "Enviando…" else "Enviar",
            guardarActivo = !enCurso,
            onGuardar = {
                enCurso = true
                vm.enviar(codigo, titulo, imagen) { ok ->
                    enCurso = false
                    if (ok) { lista = null; aviso("Imagen enviada") } else aviso(SIN_CONEXION, largo = true)
                }
            }
        ) {
            AsyncImage(imagen.bytes, "Imagen que se va a enviar", Modifier.fillMaxWidth().heightIn(max = 260.dp), contentScale = ContentScale.Fit)
            Campo(titulo, { titulo = it.take(80) }, "Título (opcional)", marcador = "Las puertas de Robleda")
        }
    }
    quitando?.let { i ->
        ConfirmarDialog(
            "Quitar imagen",
            "Se quita de la campaña: quien se una después no la verá. Quien ya la recibió la conserva en sus notas.",
            confirmar = "Quitar",
            onDismiss = { quitando = null }
        ) { vm.borrarImagen(codigo, i) { ok -> if (!ok) aviso(SIN_CONEXION, largo = true) } }
    }
    expulsando?.let { p ->
        ConfirmarDialog(
            "Quitar de la campaña",
            "${p.nombre} deja «${campana.nombre}». El jugador conserva su personaje y podrá volver a unirse con el código.",
            confirmar = "Quitar",
            onDismiss = { expulsando = null }
        ) { vm.expulsar(p.id) }
    }
    if (editando) EditarCampanaDialog(campana, vm.campanas, onGuardada = { editando = false }, onDismiss = { editando = false })
    if (borrando) {
        ConfirmarDialog(
            "Borrar campaña",
            "Se borran «${campana.nombre}», sus imágenes y sus PDF de la nube, y no se puede deshacer. Los jugadores conservan sus personajes, " +
                "sin campaña, y las imágenes de sus notas.",
            confirmar = "Borrar",
            onDismiss = { borrando = false }
        ) {
            enBorrado = true
            vm.borrar(codigo) { ok -> enBorrado = false; if (!ok) aviso(SIN_CONEXION, largo = true) }
        }
    }
}

/** Un elemento a todo el ancho de la rejilla. */
private fun LazyGridScope.entera(clave: String, contenido: @Composable () -> Unit) =
    item(key = clave, span = { GridItemSpan(maxLineSpan) }) { contenido() }

@Composable
private fun Titulo(texto: String, cuantos: Int?) {
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PlacaTitulo(texto)
        if (cuantos != null) Text("$cuantos", style = Tipos.uiSm, color = Marca.colores.tintaSuave)
    }
}
