package io.github.pauverblom.cronicas.ui.hoja

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.pauverblom.cronicas.data.Nota
import io.github.pauverblom.cronicas.data.esLienzo
import io.github.pauverblom.cronicas.data.nuevoUidNota
import io.github.pauverblom.cronicas.ui.common.ConfirmarDialog
import io.github.pauverblom.cronicas.ui.common.FormularioDialog
import io.github.pauverblom.cronicas.ui.common.LocalAnimacionesVisibles
import io.github.pauverblom.cronicas.ui.common.esAmplia
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Campo
import io.github.pauverblom.cronicas.ui.hud.Dialogo
import io.github.pauverblom.cronicas.ui.hud.EstadoVacio
import io.github.pauverblom.cronicas.ui.hud.Glifo
import io.github.pauverblom.cronicas.ui.hud.IconoGlifo
import io.github.pauverblom.cronicas.ui.hud.MedallonFlotante
import io.github.pauverblom.cronicas.ui.hud.MenuHud
import io.github.pauverblom.cronicas.ui.hud.Opcion
import io.github.pauverblom.cronicas.ui.hud.Pintura
import io.github.pauverblom.cronicas.ui.hud.Placa
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.hud.encogido
import io.github.pauverblom.cronicas.ui.plataforma.ManejarAtras
import io.github.pauverblom.cronicas.ui.plataforma.formatoFechaHora
import io.github.pauverblom.cronicas.ui.plataforma.rememberAbrirFoto
import io.github.pauverblom.cronicas.ui.plataforma.rememberAviso
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Paleta
import io.github.pauverblom.cronicas.ui.theme.Tipos
import io.github.pauverblom.cronicas.ui.tinta.LienzoDialog
import io.github.pauverblom.cronicas.ui.tinta.MiniaturaPagina

/** La barra de la carpeta abierta como destino: soltar ahí una nota la saca. */
private const val FUERA = "fuera"

/**
 * Las notas del personaje. Las carpetas van delante; al abrir una se ve lo que tiene dentro. Una nota se mete en una
 * carpeta soltándola encima, y se saca soltándola en la barra de la carpeta abierta. También desde su menú.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotasTab(ui: HojaUi, vm: HojaViewModel) {
    var editando by remember { mutableStateOf<Nota?>(null) }
    var borrando by remember { mutableStateOf<Nota?>(null) }
    var moviendo by remember { mutableStateOf<Nota?>(null) }
    // La carpeta a la que se le está poniendo nombre: nueva si no tiene id
    var nombrando by remember { mutableStateOf<Nota?>(null) }
    var borrandoCarpeta by remember { mutableStateOf<Nota?>(null) }
    var abiertaUid by rememberSaveable { mutableStateOf("") }

    // Mientras se arrastra una nota (y hasta que la base de datos devuelve el cambio) se muestra esta lista
    var provisionales by remember { mutableStateOf<List<Nota>?>(null) }
    val todas = provisionales ?: ui.notas
    val carpetas = todas.filter { it.esCarpeta }
    val abierta = carpetas.firstOrNull { it.uid == abiertaUid }
    val sueltas = todas.filter { n -> !n.esCarpeta && carpetas.none { it.uid == n.carpeta } }
    val notas = if (abierta != null) todas.filter { !it.esCarpeta && it.carpeta == abierta.uid } else sueltas
    ManejarAtras(activo = abierta != null && LocalAnimacionesVisibles.current.value) { abiertaUid = "" }

    fun buscar(id: Any) = todas.firstOrNull { it.id == id }
    fun mover(n: Nota, carpeta: String) {
        provisionales = listOf(n.copy(carpeta = carpeta)) + todas.filter { it.id != n.id }
        vm.moverNota(n, carpeta)
    }

    val rejilla = rememberLazyGridState()
    val reordenar = rememberReordenarRejilla(
        rejilla,
        mover = { id, otra ->
            val desde = todas.indexOfFirst { it.id == id }
            val hasta = todas.indexOfFirst { it.id == otra }
            if (desde >= 0 && hasta >= 0) provisionales = todas.toMutableList().apply { add(hasta, removeAt(desde)) }
        },
        alSoltar = {
            val ids = provisionales?.map { it.id }
            if (ids != null && ids != ui.notas.map { it.id }) vm.ordenarNotas(ids) else provisionales = null
        },
        intercambiables = { id, otra -> buscar(id)?.esCarpeta == buscar(otra)?.esCarpeta },
        admite = { id, destino -> buscar(id)?.esCarpeta == false && (destino == FUERA) == (abierta != null) },
        alSoltarEn = { id, destino ->
            val n = ui.notas.firstOrNull { it.id == id }
            // El orden que tuviera al pasar por encima de otras no cuenta: va arriba del todo de su nuevo sitio
            provisionales = null
            if (n != null) mover(n, if (destino == FUERA) "" else buscar(destino)?.uid.orEmpty())
        }
    )
    LaunchedEffect(ui.notas) { if (reordenar.arrastrada == null) provisionales = null }
    // Una carpeta nueva (o una foto) entra por arriba: sin esto quedaría fuera de la vista, porque la rejilla se queda en la nota en
    // la que estaba
    var creada by remember { mutableStateOf(false) }
    LaunchedEffect(carpetas.size, notas.size) { if (creada) { creada = false; rejilla.animateScrollToItem(0) } }
    // Cada carpeta se ve desde arriba
    LaunchedEffect(abierta?.uid) { rejilla.scrollToItem(0) }

    val aviso = rememberAviso()
    val elegirFoto = rememberAbrirFoto { archivo ->
        aviso("Añadiendo la foto…")
        vm.notaConFoto(archivo, abierta?.uid.orEmpty()) { bien ->
            if (bien) creada = true else aviso("No se pudo leer esa imagen", largo = true)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (abierta != null) {
                BarraCarpeta(
                    abierta, notas.size, reordenar,
                    onSalir = { abiertaUid = "" }, onNombre = { nombrando = abierta }, onEliminar = { borrandoCarpeta = abierta }
                )
            }
            if (notas.isEmpty() && (abierta != null || carpetas.isEmpty())) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 88.dp), contentAlignment = Alignment.Center) {
                    EstadoVacio(
                        null,
                        if (abierta != null) "Carpeta vacía. Para meter una nota, sal de la carpeta y arrástrala hasta ella."
                        else "Sin notas. Pulsa + para apuntar algo de la partida, el lápiz para escribir a mano o la imagen para subir una foto."
                    )
                }
            } else {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    // Las carpetas ocupan media nota: caben dos en cada fila del móvil
                    val anchoNota = if (esAmplia()) 380.dp else 320.dp
                    val columnas = ((maxWidth - 20.dp) / (anchoNota + 12.dp)).toInt().coerceAtLeast(1)
                    val porCarpeta = if (maxWidth < 300.dp * LocalDensity.current.fontScale) 2 else 1
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columnas * 2),
                        modifier = Modifier.fillMaxSize(),
                        state = rejilla,
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = if (abierta != null) 8.dp else 22.dp, bottom = if (maxWidth < 340.dp) 188.dp else 112.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (abierta == null) items(carpetas, key = { it.id }, span = { GridItemSpan(porCarpeta) }) { k ->
                            TarjetaCarpeta(
                                k, todas.count { it.carpeta == k.uid && !it.esCarpeta }, sobre = reordenar.sobre == k.id,
                                Modifier
                                    .destinoArrastre(reordenar, k.id)
                                    .arrastrable(reordenar, k.id, Modifier.animateItem())
                                    .accionesOrden(carpetas, k, "carpeta", vm::ordenarNotas)
                            ) { if (reordenar.arrastrada == null) abiertaUid = k.uid }
                        }
                        // Las notas empiezan siempre en su propia fila
                        if (abierta == null && carpetas.isNotEmpty()) item(key = "bajo_carpetas", span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier) }
                        items(notas, key = { it.id }, span = { GridItemSpan(2) }) { n ->
                            TarjetaNota(
                                n, vm,
                                Modifier
                                    .arrastrable(reordenar, n.id, Modifier.animateItem())
                                    .accionesOrden(notas, n, "nota", vm::ordenarNotas),
                                // Al soltar una nota sin moverla tras mantenerla pulsada, no se abre
                                onClick = { if (reordenar.arrastrada == null) { if (n.esLienzo) vm.abrirLienzo(n) else editando = n } },
                                onMover = { moviendo = n },
                                onSacar = if (abierta != null) ({ mover(n, "") }) else null,
                                onEliminar = { borrando = n }
                            )
                        }
                    }
                }
            }
        }
        FlowRow(
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (abierta == null) MedallonFlotante(Glifo.CARPETA, "Nueva carpeta", onClick = { nombrando = Nota(personajeId = ui.personaje.id, esCarpeta = true) })
            // Lo que se crea con una carpeta abierta va dentro de ella
            val nueva = Nota(personajeId = ui.personaje.id, carpeta = abierta?.uid.orEmpty())
            MedallonFlotante(Glifo.FOTO, "Nueva nota con una foto", onClick = elegirFoto)
            MedallonFlotante(Glifo.LAPIZ, "Nueva nota a mano", onClick = { vm.abrirLienzo(nueva) })
            MedallonFlotante(Glifo.MAS, "Nueva nota", onClick = { editando = nueva })
        }
        CapaArrastre(reordenar, Modifier.matchParentSize())
    }

    editando?.let { n ->
        var titulo by remember(n) { mutableStateOf(n.titulo) }
        var contenido by remember(n) { mutableStateOf(n.contenido) }
        FormularioDialog(
            if (n.id == 0L) "Nueva nota" else "Editar nota",
            onDismiss = { editando = null },
            guardarActivo = titulo.isNotBlank() || contenido.isNotBlank(),
            ancho = 760.dp,
            onGuardar = { vm.guardarNota(n.copy(titulo = titulo, contenido = contenido)); editando = null },
            extraBoton = {
                Boton("A mano", {
                    val nota = n.copy(titulo = titulo, contenido = contenido, uid = n.uid.ifEmpty { nuevoUidNota() })
                    if (nota.titulo.isNotBlank() || nota.contenido.isNotBlank()) vm.guardarNota(nota)
                    vm.abrirLienzo(nota)
                    editando = null
                }, variante = Variante.DISCRETO, descripcion = "Escribir a mano en esta nota")
            }
        ) {
            Campo(titulo, { titulo = it }, "Título")
            Campo(contenido, { contenido = it }, "Contenido", unaLinea = false, minLineas = if (esAmplia()) 14 else 7)
        }
    }
    vm.lienzo?.let { LienzoDialog(it, vm.imagenes, onFoto = { a, fin -> vm.fotoEnLienzo(a, fin) }, onGuardar = vm::guardarLienzo, onCerrar = vm::cerrarLienzo) }
    borrando?.let { n ->
        ConfirmarDialog("Eliminar nota", "¿Eliminar «${n.titulo.ifBlank { "Sin título" }}»?", onDismiss = { borrando = null }) { vm.eliminarNota(n.id) }
    }
    moviendo?.let { n ->
        Dialogo("Mover nota", onDismiss = { moviendo = null }, acciones = { Boton("Cancelar", { moviendo = null }, variante = Variante.DISCRETO) }) {
            @Composable
            fun Destino(nombre: String, uid: String) = Opcion((abierta?.uid ?: "") == uid, { mover(n, uid); moviendo = null }) {
                Text(nombre, Modifier.weight(1f), style = Tipos.ui)
            }
            Destino("Fuera de las carpetas", "")
            for (k in carpetas) Destino(k.titulo, k.uid)
            Boton("Nueva carpeta", { nombrando = Nota(personajeId = ui.personaje.id, esCarpeta = true) }, icono = Glifo.MAS, bloque = true)
        }
    }
    nombrando?.let { k ->
        var nombre by remember(k) { mutableStateOf(k.titulo) }
        FormularioDialog(
            if (k.id == 0L) "Nueva carpeta" else "Cambiar nombre",
            onDismiss = { nombrando = null },
            guardar = if (k.id == 0L) "Crear" else "Guardar",
            guardarActivo = nombre.isNotBlank(),
            onGuardar = {
                if (k.id != 0L) vm.renombrarCarpeta(k, nombre.trim())
                else {
                    // Desde «Mover nota», la nota va a la carpeta recién creada
                    creada = true
                    vm.crearCarpeta(nombre.trim(), moviendo)
                    moviendo = null
                }
                nombrando = null
            }
        ) { Campo(nombre, { nombre = it.take(60) }, "Nombre", marcador = "Pistas, personajes, lugares…", enfocarAlAbrir = true) }
    }
    borrandoCarpeta?.let { k ->
        ConfirmarDialog(
            "Eliminar carpeta",
            "¿Eliminar la carpeta «${k.titulo}»?" + if (notas.isEmpty()) "" else " Sus notas no se borran: quedan fuera de las carpetas.",
            onDismiss = { borrandoCarpeta = null }
        ) { vm.eliminarCarpeta(k) }
    }
}

/** Lo mismo que arrastrar, para quien usa un lector de pantalla: subir y bajar un puesto en [lista]. */
private fun Modifier.accionesOrden(lista: List<Nota>, n: Nota, que: String, onOrden: (List<Long>) -> Unit) = semantics {
    val i = lista.indexOf(n)
    fun moverA(j: Int): Boolean { onOrden(lista.toMutableList().apply { add(j, removeAt(i)) }.map { it.id }); return true }
    customActions = listOfNotNull(
        CustomAccessibilityAction("Subir $que") { moverA(i - 1) }.takeIf { i > 0 },
        CustomAccessibilityAction("Bajar $que") { moverA(i + 1) }.takeIf { i in 0 until lista.lastIndex }
    )
}

private fun cuantasNotas(n: Int) = when (n) { 0 -> "Vacía"; 1 -> "1 nota"; else -> "$n notas" }

/** Una carpeta cerrada. [sobre]: hay una nota encima, lista para soltarla dentro. */
@Composable
private fun TarjetaCarpeta(k: Nota, cuantas: Int, sobre: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Marca.colores
    Placa(modifier.fillMaxWidth(), pintura = Pintura.Metal, relleno = if (sobre) rellenoDestino(c) else null, onClick = onClick) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconoGlifo(Glifo.CARPETA, tamano = 28.dp, color = if (sobre) c.oroBrillo else c.oro)
            Column(Modifier.weight(1f)) {
                Text(k.titulo, style = Tipos.ui, color = c.tinta, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.encogido())
                Text(cuantasNotas(cuantas), style = Tipos.caption, color = c.tintaSuave)
            }
        }
    }
}

private fun rellenoDestino(c: Paleta) = SolidColor(c.oroRelleno.copy(alpha = 0.35f).compositeOver(c.vitela200))

/** Cabecera de la carpeta abierta. Mientras se arrastra una nota, el sitio donde soltarla para sacarla. */
@Composable
private fun BarraCarpeta(k: Nota, cuantas: Int, reordenar: ReordenarRejilla, onSalir: () -> Unit, onNombre: () -> Unit, onEliminar: () -> Unit) {
    val c = Marca.colores
    var menu by remember { mutableStateOf(false) }
    val arrastrando = reordenar.arrastrada != null
    val sobre = reordenar.sobre == FUERA
    Placa(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp).fillMaxWidth().destinoArrastre(reordenar, FUERA),
        pintura = Pintura.Metal, relleno = if (sobre) rellenoDestino(c) else null
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BotonIcono(onSalir, "Salir de la carpeta") { Icon(Icons.AutoMirrored.Sharp.ArrowBack, null, Modifier.size(24.dp)) }
            IconoGlifo(Glifo.CARPETA, tamano = 28.dp, color = if (sobre) c.oroBrillo else c.oro)
            Column(Modifier.weight(1f)) {
                Text(k.titulo, style = Tipos.encabezado, color = c.tinta, modifier = Modifier.encogido())
                Text(
                    if (arrastrando) "Suelta la nota aquí para sacarla" else cuantasNotas(cuantas),
                    style = Tipos.uiSm, color = if (arrastrando) c.oro else c.tintaSuave
                )
            }
            Box {
                BotonIcono({ menu = true }, "Opciones de la carpeta") { Icon(Icons.Sharp.MoreVert, null, Modifier.size(24.dp)) }
                MenuHud(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Cambiar nombre", style = Tipos.ui, color = c.tinta) }, onClick = { menu = false; onNombre() })
                    DropdownMenuItem(text = { Text("Eliminar carpeta", style = Tipos.ui, color = c.sangre) }, onClick = { menu = false; onEliminar() })
                }
            }
        }
    }
}

@Composable
private fun TarjetaNota(
    n: Nota, vm: HojaViewModel, modifier: Modifier,
    onClick: () -> Unit, onMover: () -> Unit, onSacar: (() -> Unit)?, onEliminar: () -> Unit
) {
    val c = Marca.colores
    var menu by remember { mutableStateOf(false) }
    Placa(modifier.fillMaxWidth(), onClick = onClick) {
        Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    n.titulo.ifBlank { "Sin título" },
                    style = Tipos.encabezado.copy(letterSpacing = Tipos.etiquetaCaps.letterSpacing),
                    color = c.oro,
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Box {
                    BotonIcono({ menu = true }, "Opciones de la nota") { Icon(Icons.Sharp.MoreVert, null, Modifier.size(24.dp)) }
                    MenuHud(expanded = menu, onDismissRequest = { menu = false }) {
                        if (onSacar != null) {
                            DropdownMenuItem(text = { Text("Sacar de la carpeta", style = Tipos.ui, color = c.tinta) }, onClick = { menu = false; onSacar() })
                        }
                        DropdownMenuItem(text = { Text("Mover a una carpeta…", style = Tipos.ui, color = c.tinta) }, onClick = { menu = false; onMover() })
                        DropdownMenuItem(text = { Text("Eliminar", style = Tipos.ui, color = c.sangre) }, onClick = { menu = false; onEliminar() })
                    }
                }
            }
            if (n.contenido.isNotBlank()) {
                Text(
                    n.contenido, style = Tipos.cuerpo, color = c.tinta, maxLines = if (esAmplia()) 10 else 3,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 12.dp)
                )
            }
            if (n.esLienzo) MiniaturaPagina(n, vm.imagenes, Modifier.padding(top = 4.dp, end = 12.dp))
            Text(formatoFechaHora(n.timestamp), style = Tipos.caption, color = c.tintaSuave, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
