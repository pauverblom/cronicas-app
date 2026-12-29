package io.github.pauverblom.cronicas.ui.campana

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.pauverblom.cronicas.data.campana.Campana
import io.github.pauverblom.cronicas.data.campana.Campanas
import io.github.pauverblom.cronicas.data.prepararImagen
import io.github.pauverblom.cronicas.data.sync.Codigos
import io.github.pauverblom.cronicas.ui.common.FormularioDialog
import io.github.pauverblom.cronicas.ui.common.SelectorColorDialog
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.Campo
import io.github.pauverblom.cronicas.ui.hud.Dialogo
import io.github.pauverblom.cronicas.ui.hud.Opcion
import io.github.pauverblom.cronicas.ui.hud.Subtitulo
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.plataforma.azarSeguro
import io.github.pauverblom.cronicas.ui.plataforma.rememberAbrirArchivo
import io.github.pauverblom.cronicas.ui.plataforma.rememberLeerArchivo
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos
import kotlinx.coroutines.launch
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

internal const val SIN_CONEXION = "No se pudo. ¿Hay conexión a internet?"

private const val AVISO_FICHA = "Quien dirige la campaña podrá ver y cambiar la ficha del personaje."

/** Pide el código de una campaña y la añade a este dispositivo. */
@Composable
fun UnirseCampanaDialog(campanas: Campanas, onUnida: (Campana) -> Unit, onDismiss: () -> Unit) {
    var codigo by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var uniendo by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    FormularioDialog(
        titulo = "Unirse a una campaña",
        onDismiss = onDismiss,
        guardar = if (uniendo) "Uniendo…" else "Unirse",
        guardarActivo = Codigos.normalizar(codigo).length == Codigos.LARGO && !uniendo,
        onGuardar = {
            uniendo = true
            scope.launch {
                runCatching { campanas.unirse(codigo) }
                    .onSuccess(onUnida)
                    .onFailure { e -> error = (e as? IllegalArgumentException)?.message ?: SIN_CONEXION }
                uniendo = false
            }
        }
    ) {
        Text("Escribe el código que te dé quien dirige la partida.")
        Campo(codigo, { codigo = it; error = null }, "Código de la campaña", marcador = "XXXX-XXXX-XXXX", error = error, enfocarAlAbrir = true)
    }
}

/**
 * Elige la campaña de un personaje entre las de este dispositivo, con un código o creando una. [cerrar] es el texto del
 * botón que lo deja como está, y [onCerrar] lo que hace.
 */
@Composable
fun ElegirCampanaDialog(
    titulo: String,
    texto: String?,
    campanas: Campanas,
    conocidas: List<Campana>,
    actual: String?,
    cerrar: String = "Cancelar",
    onElegir: (Campana) -> Unit,
    onDismiss: () -> Unit,
    onCerrar: () -> Unit = onDismiss
) {
    val c = Marca.colores
    var uniendose by remember { mutableStateOf(false) }
    var creando by remember { mutableStateOf(false) }
    Dialogo(titulo, onDismiss = onDismiss, acciones = { Boton(cerrar, onCerrar, variante = Variante.DISCRETO) }) {
        if (texto != null) Text(texto)
        for (k in conocidas) {
            Opcion(k.codigo == actual, { onElegir(k) }) {
                EscudoCampana(k, 32.dp)
                Text(k.nombre, Modifier.weight(1f).padding(start = 12.dp), style = Tipos.ui, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        BotonesCampana({ uniendose = true }, { creando = true })
        Text(AVISO_FICHA, style = Tipos.uiSm, color = c.tintaSuave)
    }
    if (uniendose) UnirseCampanaDialog(campanas, onUnida = { uniendose = false; onElegir(it) }, onDismiss = { uniendose = false })
    if (creando) EditarCampanaDialog(null, campanas, onGuardada = { creando = false; onElegir(it) }, onDismiss = { creando = false })
}

/** Los dos caminos para tener una campaña que aún no está en la lista, y [otros] botones detrás. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BotonesCampana(onUnirse: () -> Unit, onCrear: () -> Unit, modifier: Modifier = Modifier, otros: @Composable () -> Unit = {}) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Boton("Tengo un código", onUnirse, margen = 24.dp)
        Boton("Crear campaña", onCrear, margen = 24.dp)
        otros()
    }
}

/** La imagen de una campaña va dentro de su documento, y se guarda en cada dispositivo: pequeña. */
private const val LADO_ICONO = 256
private const val PESO_ICONO = 60_000

/** Crea una campaña ([campana] null) o cambia su nombre, su icono, su color y su imagen. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalEncodingApi::class)
@Composable
fun EditarCampanaDialog(
    campana: Campana?,
    campanas: Campanas,
    onGuardada: (Campana) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Marca.colores
    val scope = rememberCoroutineScope()
    var datos by remember {
        mutableStateOf(campana ?: Campana(Codigos.nuevo(::azarSeguro), "", ICONOS_CAMPANA.first().id, c.oro.toArgb()))
    }
    var enCurso by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var eligiendoColor by remember { mutableStateOf(false) }
    val leer = rememberLeerArchivo()
    val elegirImagen = rememberAbrirArchivo(arrayOf("image/*")) { archivo ->
        scope.launch {
            val imagen = runCatching { prepararImagen(leer(archivo), LADO_ICONO, PESO_ICONO) }.getOrNull()
            if (imagen == null) error = "No se pudo leer esa imagen"
            else { error = null; datos = datos.copy(imagen = Base64.encode(imagen.bytes)) }
        }
    }
    FormularioDialog(
        titulo = if (campana == null) "Nueva campaña" else "Editar campaña",
        onDismiss = onDismiss,
        guardar = when { enCurso -> "Guardando…"; campana == null -> "Crear"; else -> "Guardar" },
        guardarActivo = datos.nombre.isNotBlank() && !enCurso,
        onGuardar = {
            enCurso = true
            error = null
            scope.launch {
                val lista = datos.copy(nombre = datos.nombre.trim())
                runCatching { if (campana == null) campanas.crear(lista) else { campanas.editar(lista); lista } }
                    .onSuccess(onGuardada)
                    .onFailure { error = SIN_CONEXION }
                enCurso = false
            }
        }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            EscudoCampana(datos, 72.dp)
            Campo(datos.nombre, { datos = datos.copy(nombre = it.take(80)) }, "Nombre", Modifier.weight(1f), marcador = "Las sombras de Robleda", enfocarAlAbrir = campana == null)
        }
        Subtitulo("Icono")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ICONOS_CAMPANA.forEach { i ->
                val elegido = datos.imagen == null && datos.icono == i.id
                val forma = CutCornerShape(6.dp)
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(forma)
                        .then(if (elegido) Modifier.border(2.dp, c.oro, forma) else Modifier)
                        .clickable(role = Role.RadioButton) { datos = datos.copy(icono = i.id, imagen = null) }
                        .semantics { contentDescription = i.nombre; selected = elegido },
                    contentAlignment = Alignment.Center
                ) { Icon(i.vector, null, Modifier.size(28.dp), tint = if (elegido) c.oro else c.tintaSuave) }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Boton("Color…", { eligiendoColor = true }, margen = 24.dp)
            Boton("Usar imagen…", elegirImagen, margen = 24.dp)
        }
        error?.let { Text(it, style = Tipos.uiSm, color = c.sangre) }
        if (campana == null) {
            Text("Quien la crea la dirige, en todos sus dispositivos.", style = Tipos.uiSm, color = c.tintaSuave)
        }
    }
    if (eligiendoColor) {
        SelectorColorDialog("Color de la campaña", datos.color ?: c.oro.toArgb(), onElegir = { datos = datos.copy(color = it) }, onDismiss = { eligiendoColor = false })
    }
}
