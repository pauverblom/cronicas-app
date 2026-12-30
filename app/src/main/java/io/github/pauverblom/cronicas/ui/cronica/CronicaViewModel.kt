package io.github.pauverblom.cronicas.ui.cronica

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.pauverblom.cronicas.CronicasApp
import io.github.pauverblom.cronicas.data.cronica.Conjunto
import io.github.pauverblom.cronicas.data.cronica.Diario
import io.github.pauverblom.cronicas.data.cronica.Hex
import io.github.pauverblom.cronicas.data.cronica.Lugar
import io.github.pauverblom.cronicas.data.cronica.Relato
import io.github.pauverblom.cronicas.data.cronica.distancia2
import io.github.pauverblom.cronicas.data.cuenta.Sesion
import io.github.pauverblom.cronicas.ui.plataforma.Archivo
import io.github.pauverblom.cronicas.ui.plataforma.ahora
import io.github.pauverblom.cronicas.ui.plataforma.azarSeguro
import io.github.pauverblom.cronicas.ui.plataforma.escribirArchivo
import io.github.pauverblom.cronicas.ui.plataforma.formatoFechaHora
import io.github.pauverblom.cronicas.ui.plataforma.leerArchivo
import kotlinx.coroutines.launch

/** Lo siguiente que se toque en el mapa es el nuevo sitio de esto. */
sealed interface Colocando {
    val nombre: String

    data class UnRelato(val relato: Relato) : Colocando {
        override val nombre get() = relato.titulo
    }

    data class UnLugar(val lugar: Lugar) : Colocando {
        override val nombre get() = lugar.nombre
    }
}

/** Una copia leída, a falta de confirmar. [saltadas]: historias que no se entienden. */
class CopiaLeida(val diario: Diario, val saltadas: Int)

class CronicaViewModel(app: Application) : AndroidViewModel(app) {
    private val cronica = (app as CronicasApp).cronica
    private val cuenta = (app as CronicasApp).cuenta
    val diario = cronica.diario
    val cargando = cronica.cargando
    val fallos = cronica.fallos
    val camara = Camara()

    /** La única campaña que se ve, o null para verlas todas. */
    var filtro by mutableStateOf<String?>(null)
    /** El mapa se ve por naciones. */
    var naciones by mutableStateOf(false)
    var enLista by mutableStateOf(false)
    var hex by mutableStateOf<Hex?>(null)
        private set
    /** La historia abierta, en [hex]. */
    var abierto by mutableStateOf<String?>(null)
        private set
    var colocando by mutableStateOf<Colocando?>(null)
        private set
    /** Dónde se va a poner lo que se está colocando, a falta de confirmar. */
    var destino by mutableStateOf<Hex?>(null)
        private set

    /** Lo que se ha buscado por tipo y se ve resaltado en el mapa; los sitios, del más cercano a lo que se veía al más lejano. */
    var resaltado by mutableStateOf<Conjunto?>(null)
        private set

    fun visibles(d: Diario): List<Relato> = d.de(filtro)

    fun tocar(h: Hex) {
        if (colocando != null) {
            destino = h
            return
        }
        hex = h
        // Si solo hay una historia, se abre sin pasar por la lista
        abierto = visibles(diario.value).filter { it.hex == h }.singleOrNull()?.id
    }

    fun abrir(r: Relato) {
        hex = r.hex
        abierto = r.id
    }

    /** De la historia abierta a las demás del hexágono, si las hay, y de ahí a nada. */
    fun cerrar() {
        if (abierto != null && visibles(diario.value).count { it.hex == hex } > 1) abierto = null
        else soltar()
    }

    fun soltar() {
        abierto = null
        hex = null
    }

    fun resaltar(c: Conjunto?) {
        val (x, y) = camara.x to camara.y
        resaltado = c?.let { Conjunto(it.nombre, it.clase, it.hexes.sortedBy { h -> distancia2(h.x, h.y, x, y) }) }
        if (c == null) return
        soltar()
        enLista = false
        camara.parar()
        camara.encuadrar(c.hexes)
    }

    fun colocar(que: Colocando) {
        resaltado = null
        colocando = que
        destino = null
        enLista = false
        soltar()
    }

    fun terminarColocar(confirma: Boolean) {
        val que = colocando
        val h = destino
        colocando = null
        destino = null
        if (!confirma || h == null) return
        when (que) {
            is Colocando.UnRelato -> que.relato.copy(hex = h).let { cronica.guardar(it); abrir(it) }
            is Colocando.UnLugar -> { cronica.recolocar(que.lugar, h); tocar(h) }
            null -> Unit
        }
    }

    /** Una historia en blanco en [h], que sigue a la última que se escribió. */
    fun nuevo(h: Hex): Relato {
        val d = diario.value
        val ultima = (if (filtro != null) d.de(filtro) else d.relatos).maxByOrNull { it.id }
        val campana = filtro ?: ultima?.campana ?: d.campanas.keys.firstOrNull().orEmpty()
        val anterior = d.de(campana).lastOrNull()
        val sesion = anterior?.sesion ?: 1
        val anio = anterior?.anio ?: ultima?.anio ?: 0
        val nombre = (cuenta.sesion.value as? Sesion.Dentro)?.usuario?.nombre?.substringBefore(' ')
        return Relato(
            // Empieza por la hora, como en el diario web: ordena por cuándo se escribieron
            id = "${ahora()}-" + (1..6).map { ALFABETO[azarSeguro(ALFABETO.length)] }.joinToString(""),
            campana = campana, titulo = "", texto = "", hex = h, sesion = sesion, orden = siguienteOrden(campana, sesion), anio = anio,
            autor = nombre.orEmpty(), fecha = formatoFechaHora(ahora()).take(10)
        )
    }

    fun siguienteOrden(campana: String, sesion: Int): Int =
        (diario.value.relatos.filter { it.campana == campana && it.sesion == sesion }.maxOfOrNull { it.orden } ?: 0) + 1

    fun guardar(r: Relato) {
        cronica.guardar(r)
        // Que no desaparezca al guardarla por estar viendo otra campaña
        if (filtro != null && filtro != r.campana) filtro = r.campana
        abrir(r)
    }

    fun borrar(r: Relato) {
        cronica.borrar(r.id)
        soltar()
    }

    fun ponerCampana(nombre: String, color: Int) = cronica.ponerCampana(nombre, color)

    fun leerCopia(archivo: Archivo, onFin: (CopiaLeida?) -> Unit) = viewModelScope.launch {
        onFin(runCatching {
            var saltadas = 0
            val d = Diario.deJson(leerArchivo(getApplication(), archivo).decodeToString()) { saltadas = it }
            CopiaLeida(d, saltadas)
        }.getOrNull())
    }

    fun importar(copia: Diario) {
        cronica.poner(copia)
        filtro = null
        soltar()
        camara.encuadrar(diario.value.relatos.map { it.hex })
    }

    fun exportar(archivo: Archivo, onFin: (Boolean) -> Unit) = viewModelScope.launch {
        onFin(runCatching { escribirArchivo(getApplication(), archivo, diario.value.aJson().encodeToByteArray()) }.isSuccess)
    }

    private companion object {
        const val ALFABETO = "abcdefghijklmnopqrstuvwxyz0123456789"
    }
}
