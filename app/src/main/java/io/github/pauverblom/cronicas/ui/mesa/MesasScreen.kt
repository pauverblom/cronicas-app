package io.github.pauverblom.cronicas.ui.mesa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.sharp.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import io.github.pauverblom.cronicas.data.ImagenLista
import io.github.pauverblom.cronicas.data.mesa.ImagenMesa
import io.github.pauverblom.cronicas.data.mesa.MesaPropia
import io.github.pauverblom.cronicas.data.sync.Codigos
import io.github.pauverblom.cronicas.ui.common.ConfirmarDialog
import io.github.pauverblom.cronicas.ui.common.FormularioDialog
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Cabecera
import io.github.pauverblom.cronicas.ui.hud.Campo
import io.github.pauverblom.cronicas.ui.hud.EstadoVacio
import io.github.pauverblom.cronicas.ui.hud.Glifo
import io.github.pauverblom.cronicas.ui.hud.IconoGlifo
import io.github.pauverblom.cronicas.ui.hud.Placa
import io.github.pauverblom.cronicas.ui.hud.TituloPantalla
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.plataforma.rememberAbrirArchivo
import io.github.pauverblom.cronicas.ui.plataforma.rememberAviso
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

private const val SIN_CONEXION = "No se pudo. ¿Hay conexión a internet?"

/** Las mesas de quien dirige: su código para los jugadores y las imágenes enviadas. */
@Composable
fun MesasScreen(onVolver: () -> Unit, vm: MesasViewModel = viewModel()) {
    val propias by vm.propias.collectAsState()
    val aviso = rememberAviso()
    var creando by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Cabecera(navegacion = {
            BotonIcono(onVolver, "Volver") { Icon(Icons.AutoMirrored.Sharp.ArrowBack, null, Modifier.size(24.dp)) }
        }) { TituloPantalla("Mesas de juego") }
        if (propias.isEmpty()) {
            Box(Modifier.fillMaxSize().navigationBarsPadding(), contentAlignment = Alignment.Center) {
                EstadoVacio(
                    "¿Diriges la partida?",
                    "Crea una mesa y pasa su código a los jugadores: las imágenes que envíes aparecerán en su pantalla y se guardarán en sus notas."
                ) { Boton("Crear mesa", { creando = true }, variante = Variante.DORADO) }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                for (m in propias) mesa(m, vm, aviso::invoke)
                item(key = "crear", span = { GridItemSpan(maxLineSpan) }) {
                    Boton("Crear otra mesa", { creando = true }, Modifier.navigationBarsPadding(), icono = Glifo.MAS)
                }
            }
        }
    }

    if (creando) {
        var nombre by remember { mutableStateOf("") }
        var enCurso by remember { mutableStateOf(false) }
        FormularioDialog(
            "Nueva mesa",
            onDismiss = { creando = false },
            guardar = if (enCurso) "Creando…" else "Crear",
            guardarActivo = nombre.isNotBlank() && !enCurso,
            onGuardar = {
                enCurso = true
                vm.crear(nombre) { ok ->
                    enCurso = false
                    if (ok) creando = false else aviso(SIN_CONEXION, true)
                }
            }
        ) {
            Campo(nombre, { nombre = it.take(80) }, "Nombre", marcador = "La partida de los jueves", enfocarAlAbrir = true)
            Text("Solo este dispositivo podrá enviar imágenes a la mesa.", style = Tipos.uiSm, color = Marca.colores.tintaSuave)
        }
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.mesa(m: MesaPropia, vm: MesasViewModel, aviso: (String, Boolean) -> Unit) {
    item(key = m.codigo, span = { GridItemSpan(maxLineSpan) }) { TarjetaMesa(m, vm, aviso) }
}

@Composable
private fun TarjetaMesa(m: MesaPropia, vm: MesasViewModel, aviso: (String, Boolean) -> Unit) {
    val c = Marca.colores
    val portapapeles = LocalClipboardManager.current
    var fallo by remember { mutableStateOf(false) }
    val enviadas by remember(m.codigo) { vm.enviadas(m) { fallo = true } }.collectAsState(null)
    var lista by remember { mutableStateOf<ImagenLista?>(null) }
    var preparando by remember { mutableStateOf(false) }
    var cerrando by remember { mutableStateOf(false) }
    var borrando by remember { mutableStateOf<ImagenMesa?>(null) }
    val elegir = rememberAbrirArchivo(arrayOf("image/*")) { archivo ->
        preparando = true
        vm.preparar(archivo) { imagen ->
            preparando = false
            if (imagen == null) aviso("No se pudo leer esa imagen", true) else lista = imagen
        }
    }
    Placa(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.nombre, style = Tipos.encabezado, color = c.oro, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                BotonIcono({ cerrando = true }, "Cerrar la mesa ${m.nombre}") { IconoGlifo(Glifo.CERRAR, tamano = 16.dp, color = c.tintaSuave) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(Codigos.formatear(m.codigo), style = Tipos.cifraMd.copy(fontSize = Tipos.ui.fontSize), color = c.tinta, modifier = Modifier.weight(1f))
                Boton("Copiar", {
                    portapapeles.setText(AnnotatedString(Codigos.formatear(m.codigo)))
                    aviso("Código copiado", false)
                }, variante = Variante.DISCRETO)
            }
            Text("Los jugadores lo escriben en «Mesa de juego…», en el menú de su personaje.", style = Tipos.uiSm, color = c.tintaSuave)
            Boton(if (preparando) "Preparando…" else "Enviar imagen", elegir, variante = Variante.DORADO, activo = !preparando, bloque = true)
            val imagenes = enviadas
            when {
                fallo -> Text("No se pueden ver las imágenes enviadas. ¿Hay conexión a internet?", style = Tipos.uiSm, color = c.sangre)
                imagenes == null -> Text("Cargando…", style = Tipos.uiSm, color = c.tintaSuave)
                else -> imagenes.asReversed().forEach { i ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AsyncImage(i.bytes, null, Modifier.size(64.dp), contentScale = ContentScale.Crop)
                        Text(i.titulo.ifBlank { "Sin título" }, style = Tipos.ui, color = c.tinta, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        BotonIcono({ borrando = i }, "Quitar de la mesa ${i.titulo}") { IconoGlifo(Glifo.CERRAR, tamano = 14.dp, color = c.tintaSuave) }
                    }
                }
            }
        }
    }
    lista?.let { imagen ->
        var titulo by remember(imagen) { mutableStateOf("") }
        var enCurso by remember(imagen) { mutableStateOf(false) }
        FormularioDialog(
            "Enviar a la mesa",
            onDismiss = { lista = null },
            guardar = if (enCurso) "Enviando…" else "Enviar",
            guardarActivo = !enCurso,
            onGuardar = {
                enCurso = true
                vm.enviar(m, titulo, imagen) { ok ->
                    enCurso = false
                    if (ok) { lista = null; aviso("Imagen enviada", false) } else aviso(SIN_CONEXION, true)
                }
            }
        ) {
            AsyncImage(imagen.bytes, "Imagen que se va a enviar", Modifier.fillMaxWidth().heightIn(max = 260.dp), contentScale = ContentScale.Fit)
            Campo(titulo, { titulo = it.take(80) }, "Título (opcional)", marcador = "Las puertas de Robleda")
        }
    }
    borrando?.let { i ->
        ConfirmarDialog(
            "Quitar imagen",
            "Se quita de la mesa: quien se una después no la verá. Quien ya la recibió la conserva en sus notas.",
            confirmar = "Quitar",
            onDismiss = { borrando = null }
        ) { vm.borrar(m, i) { ok -> if (!ok) aviso(SIN_CONEXION, true) } }
    }
    if (cerrando) {
        ConfirmarDialog(
            "Cerrar mesa",
            "Se borran de la nube las imágenes de «${m.nombre}» y ya no podrás enviar más. Los jugadores conservan las que tienen en sus notas.",
            confirmar = "Cerrar mesa",
            onDismiss = { cerrando = false }
        ) { vm.cerrar(m, enviadas.orEmpty()) { ok -> if (!ok) aviso(SIN_CONEXION, true) } }
    }
}
