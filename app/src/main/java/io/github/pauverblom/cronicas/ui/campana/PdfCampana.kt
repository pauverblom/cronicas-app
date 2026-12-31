package io.github.pauverblom.cronicas.ui.campana

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.pauverblom.cronicas.data.documento.Documento
import io.github.pauverblom.cronicas.data.documento.paginaPdf
import io.github.pauverblom.cronicas.ui.common.ConfirmarDialog
import io.github.pauverblom.cronicas.ui.common.signo
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.BotonIcono
import io.github.pauverblom.cronicas.ui.hud.Glifo
import io.github.pauverblom.cronicas.ui.hud.IconoGlifo
import io.github.pauverblom.cronicas.ui.hud.Placa
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.hud.colorEstadoPg
import io.github.pauverblom.cronicas.ui.plataforma.rememberAbrirPdf
import io.github.pauverblom.cronicas.ui.plataforma.rememberAviso
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos
import io.github.pauverblom.cronicas.ui.tinta.ExtrasDocumento
import io.github.pauverblom.cronicas.ui.tinta.LienzoDialog
import io.github.pauverblom.cronicas.ui.tinta.miniaturaPdf
import kotlin.math.roundToInt

private const val SOLO_AQUI = "Solo en este dispositivo: es demasiado grande para tu cuenta"

/** Los PDF de la campaña: cada uno se abre como un cuaderno en el que se puede escribir. */
@Composable
internal fun PanelPdf(codigo: String, vm: DmViewModel) {
    val c = Marca.colores
    val aviso = rememberAviso()
    val documentos by remember(codigo) { vm.documentos(codigo) }.collectAsState(null)
    val avances by vm.sincronizador.avances.collectAsState()
    val soloAqui by vm.sincronizador.soloAqui.collectAsState(emptySet())
    var anadiendo by remember { mutableStateOf(false) }
    var borrando by remember { mutableStateOf<Documento?>(null) }
    val elegir = rememberAbrirPdf { archivo ->
        anadiendo = true
        vm.anadirPdf(codigo, archivo) { bien ->
            anadiendo = false
            if (!bien) aviso("No se pudo abrir ese PDF. ¿Tiene contraseña?", largo = true)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (documentos?.isEmpty() == true) Text(
            "Añade los módulos de la campaña para subrayarlos, escribir encima y dejar notitas. Solo los ves tú, en todos tus dispositivos.",
            style = Tipos.uiSm, color = c.tintaSuave
        )
        for (d in documentos.orEmpty()) androidx.compose.runtime.key(d.id) {
            val pdf = d.hojas.firstOrNull { it.pdf.isNotEmpty() }
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = "Abrir", role = Role.Button) { vm.abrirDocumento(d) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.size(52.dp, 72.dp).background(Color.White)) {
                    miniaturaPdf(d.hojas.firstOrNull()?.paginaPdf, vm.pdfs, avances.keys)?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                }
                Column(Modifier.weight(1f)) {
                    Text(d.titulo.ifBlank { "Sin nombre" }, style = Tipos.ui, color = c.tinta, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    val avance = avances[pdf?.pdf]
                    Text(
                        when {
                            avance != null -> "${d.hojas.size} páginas · ${(avance * 100).roundToInt()} % sincronizado"
                            pdf?.pdf in soloAqui -> SOLO_AQUI
                            else -> "${d.hojas.size} páginas"
                        }, style = Tipos.uiSm, color = c.tintaSuave
                    )
                }
                BotonIcono({ borrando = d }, "Borrar ${d.titulo}") { IconoGlifo(Glifo.CERRAR, tamano = 14.dp, color = c.tintaSuave) }
            }
        }
        Boton(if (anadiendo) "Añadiendo…" else "Añadir PDF", elegir, activo = !anadiendo, bloque = true)
    }
    borrando?.let { d ->
        ConfirmarDialog(
            "Borrar PDF", "Se borra «${d.titulo}» con todo lo que has escrito en él, de este y de tus otros dispositivos. No se puede deshacer.",
            confirmar = "Borrar", onDismiss = { borrando = null }
        ) { vm.borrarDocumento(d) }
    }
}

/** El documento abierto, a pantalla completa. */
@Composable
internal fun DocumentoAbierto(codigo: String, vm: DmViewModel, onAbrir: (pid: Long) -> Unit) {
    val editor = vm.lienzo ?: return
    val avances by vm.sincronizador.avances.collectAsState()
    val hashes = remember(editor) { editor.pdfs }
    val avance = hashes.firstNotNullOfOrNull { avances[it] }
    val llega = vm.trayendo && avance != null
    LienzoDialog(
        editor, vm.imagenes, onFoto = { a, fin -> vm.fotoEnDocumento(a, fin) }, onGuardar = vm::guardarDocumento, onCerrar = vm::cerrarDocumento,
        documento = ExtrasDocumento(
            vm.pdfs,
            aviso = when {
                llega -> "Descargando el PDF… ${((avance ?: 0f) * 100).roundToInt()} %"
                vm.faltaPdf -> "El PDF no está en este dispositivo. Si lo acabas de añadir en otro, espera a que termine de subir y vuelve a abrirlo."
                else -> null
            },
            cambios = vm.trayendo,
            personajes = { PersonajesMesa(codigo, vm) { vm.guardarDocumento(); onAbrir(it) } }
        )
    )
}

/** Lo que se consulta en la mesa de cada personaje, sin salir del módulo. Tocar uno abre su ficha. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonajesMesa(codigo: String, vm: DmViewModel, onAbrir: (pid: Long) -> Unit) {
    val c = Marca.colores
    val fichas by remember(codigo) { vm.fichas(codigo) }.collectAsState(null)
    if (fichas?.isEmpty() == true) return Text("Todavía no se ha unido ningún personaje.", Modifier.padding(20.dp), style = Tipos.ui, color = c.tintaSuave)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(fichas.orEmpty(), key = { it.personaje.id }) { f ->
            val h = f.hoja
            Placa(Modifier.fillMaxWidth(), onClick = { onAbrir(f.personaje.id) }) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column {
                        Text(f.personaje.nombre, style = Tipos.encabezado, color = c.oro)
                        Text("${h.nombreClase.ifBlank { "Sin clase" }} · NV ${h.nivel}", style = Tipos.uiSm, color = c.tintaSuave)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Cifra("CA", "${h.ca.total}")
                        Cifra("PG", "${f.estado.pgActuales}/${f.estado.pgMaximos}", colorEstadoPg(c, f.estado.pgActuales, f.estado.pgMaximos))
                        Cifra("BA", signo(h.ba))
                        Cifra("MOV", "${h.movimiento} m")
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (x in h.caracteristicas) Text("${x.atributo.abrev} ${signo(x.bonusTirada)}", style = Tipos.uiSm, color = c.atributo(x.atributo))
                    }
                    if (f.condiciones.isNotEmpty()) Text(f.condiciones.joinToString(", ") { it.nombre }, style = Tipos.uiSm, color = c.sangre)
                }
            }
        }
    }
}

@Composable
private fun Cifra(etiqueta: String, valor: String, color: Color = Marca.colores.tinta) = Column {
    Text(etiqueta, style = Tipos.etiquetaCaps, color = Marca.colores.tintaSuave)
    Text(valor, style = Tipos.cifraMd, color = color)
}
