package io.github.pauverblom.cronicas.ui.hoja

import io.github.pauverblom.cronicas.ui.plataforma.formatoFechaHora
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.pauverblom.cronicas.data.Nota
import io.github.pauverblom.cronicas.ui.common.ConfirmarDialog
import io.github.pauverblom.cronicas.ui.common.FormularioDialog
import io.github.pauverblom.cronicas.data.esLienzo
import io.github.pauverblom.cronicas.data.nuevoUidNota
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.tinta.LienzoDialog
import io.github.pauverblom.cronicas.ui.tinta.MiniaturaPagina
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Campo
import io.github.pauverblom.cronicas.ui.hud.EstadoVacio
import io.github.pauverblom.cronicas.ui.hud.Glifo
import io.github.pauverblom.cronicas.ui.hud.IconoGlifo
import io.github.pauverblom.cronicas.ui.hud.MedallonFlotante
import io.github.pauverblom.cronicas.ui.hud.Placa
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos

@Composable
fun NotasTab(ui: HojaUi, vm: HojaViewModel) {
    var editando by remember { mutableStateOf<Nota?>(null) }
    var borrando by remember { mutableStateOf<Nota?>(null) }
    val c = Marca.colores

    // Mientras se arrastra una nota (y hasta que la base de datos devuelve el orden nuevo) se muestra esta lista
    var reordenadas by remember { mutableStateOf<List<Nota>?>(null) }
    val notas = reordenadas ?: ui.notas
    val rejilla = rememberLazyGridState()
    val reordenar = rememberReordenarRejilla(
        rejilla,
        mover = { desde, hasta -> reordenadas = notas.toMutableList().apply { add(hasta, removeAt(desde)) } },
        alSoltar = {
            val ids = reordenadas?.map { it.id }
            if (ids != null && ids != ui.notas.map { it.id }) vm.ordenarNotas(ids) else reordenadas = null
        }
    )
    LaunchedEffect(ui.notas) { if (reordenar.arrastrada == null) reordenadas = null }

    Box(Modifier.fillMaxSize()) {
        if (ui.notas.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EstadoVacio(null, "Sin notas. Pulsa + para apuntar algo de la partida, o el lápiz para escribir a mano.")
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(320.dp),
                modifier = Modifier.fillMaxSize(),
                state = rejilla,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(notas, key = { it.id }) { n ->
                    val i = notas.indexOf(n)
                    val moverA = { j: Int -> vm.ordenarNotas(notas.toMutableList().apply { add(j, removeAt(i)) }.map { it.id }) }
                    val enMovimiento = when (n.id) {
                        reordenar.arrastrada -> Modifier.zIndex(2f).graphicsLayer {
                            val t = reordenar.traslacion
                            translationX = t.x
                            translationY = t.y
                            scaleX = 1.03f
                            scaleY = 1.03f
                        }
                        reordenar.soltada -> Modifier.zIndex(1f).graphicsLayer {
                            val t = reordenar.vuelta.value
                            translationX = t.x
                            translationY = t.y
                        }
                        else -> Modifier.animateItem()
                    }
                    Placa(
                        Modifier
                            .arrastrarParaOrdenar(reordenar, n.id)
                            .then(enMovimiento)
                            .fillMaxWidth()
                            .semantics {
                                customActions = listOfNotNull(
                                    CustomAccessibilityAction("Subir nota") { moverA(i - 1); true }.takeIf { i > 0 },
                                    CustomAccessibilityAction("Bajar nota") { moverA(i + 1); true }.takeIf { i < notas.lastIndex }
                                )
                            },
                        // Al soltar una nota sin moverla tras mantenerla pulsada, no se abre ni se borra
                        onClick = { if (reordenar.arrastrada == null) { if (n.esLienzo) vm.abrirLienzo(n) else editando = n } }
                    ) {
                        Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    n.titulo.ifBlank { "Sin título" },
                                    style = Tipos.encabezado.copy(letterSpacing = Tipos.etiquetaCaps.letterSpacing),
                                    color = c.oro,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                BotonIcono({ if (reordenar.arrastrada == null) borrando = n }, "Eliminar nota") { IconoGlifo(Glifo.CERRAR, tamano = 16.dp, color = c.tintaSuave) }
                            }
                            if (n.contenido.isNotBlank()) {
                                Text(n.contenido, style = Tipos.cuerpo, color = c.tinta, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 12.dp))
                            }
                            if (n.esLienzo) MiniaturaPagina(n, vm.imagenes, Modifier.padding(top = 4.dp, end = 12.dp))
                            Text(formatoFechaHora(n.timestamp), style = Tipos.caption, color = c.tintaSuave, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
        }
        Row(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MedallonFlotante(Glifo.LAPIZ, "Nueva nota a mano", onClick = { vm.abrirLienzo(Nota(personajeId = ui.personaje.id)) })
            MedallonFlotante(Glifo.MAS, "Nueva nota", onClick = { editando = Nota(personajeId = ui.personaje.id) })
        }
    }

    editando?.let { n ->
        var titulo by remember(n) { mutableStateOf(n.titulo) }
        var contenido by remember(n) { mutableStateOf(n.contenido) }
        FormularioDialog(
            if (n.id == 0L) "Nueva nota" else "Editar nota",
            onDismiss = { editando = null },
            guardarActivo = titulo.isNotBlank() || contenido.isNotBlank(),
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
            Campo(contenido, { contenido = it }, "Contenido", unaLinea = false, minLineas = 7)
        }
    }
    vm.lienzo?.let { LienzoDialog(it, vm.imagenes, onGuardar = vm::guardarLienzo, onCerrar = vm::cerrarLienzo) }
    borrando?.let { n ->
        ConfirmarDialog("Eliminar nota", "¿Eliminar «${n.titulo.ifBlank { "Sin título" }}»?", onDismiss = { borrando = null }) { vm.eliminarNota(n.id) }
    }
}
