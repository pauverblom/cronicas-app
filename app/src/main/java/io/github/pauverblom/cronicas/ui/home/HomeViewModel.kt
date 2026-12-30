package io.github.pauverblom.cronicas.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.pauverblom.cronicas.CronicasApp
import io.github.pauverblom.cronicas.data.Backup
import io.github.pauverblom.cronicas.data.DatosGrupos
import io.github.pauverblom.cronicas.data.Novedad
import io.github.pauverblom.cronicas.data.Novedades
import io.github.pauverblom.cronicas.data.Personaje
import io.github.pauverblom.cronicas.ui.foto.Retratos
import io.github.pauverblom.cronicas.ui.plataforma.Archivo
import io.github.pauverblom.cronicas.ui.plataforma.escribirArchivo
import io.github.pauverblom.cronicas.ui.plataforma.leerArchivo
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as CronicasApp).repository
    private val cuenta = (app as CronicasApp).cuenta
    private val imagenes = (app as CronicasApp).imagenes
    val campanas = (app as CronicasApp).campanas
    val diario = (app as CronicasApp).cronica.diario
    private val gruposRepo = (app as CronicasApp).grupos
    private val actualizador = (app as CronicasApp).actualizador

    val actualizacion = actualizador.estado
    val actualizacionDescartada = actualizador.descartada
    val accionesActualizacion = actualizador.acciones()

    val conCuenta = cuenta.disponible

    /**
     * Sin las copias de los jugadores que se dirigen, que solo salen en la vista de DM. Null mientras carga, también la
     * primera vez que se descargan los de la cuenta.
     */
    val personajes = combine(campanas.propios, cuenta.descargando) { l, descargando -> l.takeIf { it.isNotEmpty() || !descargando } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val ajustes = (app as CronicasApp).ajustes

    /**
     * Las novedades que enseñar una vez al abrir tras actualizar. En una instalación nueva (sin personajes y sin
     * haber visto ninguna) no se enseñan: se dan por vistas.
     */
    val novedades = combine(ajustes.novedadesVistas, personajes.filterNotNull()) { vista, lista ->
        if (vista == null && lista.isEmpty()) {
            ajustes.setNovedadesVistas(Novedades.ultima)
            emptyList()
        } else Novedades.desde(vista)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList<Novedad>())

    fun novedadesVistas() = viewModelScope.launch { ajustes.setNovedadesVistas(Novedades.ultima) }

    val grupos = gruposRepo.datos.map<DatosGrupos, DatosGrupos?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun eliminar(p: Personaje) = viewModelScope.launch {
        cuenta.eliminar(p)
        gruposRepo.editar { it.sacar(p.id) }
    }

    fun asignarCampana(pid: Long, codigo: String) = viewModelScope.launch {
        campanas.asignar(pid, codigo)
        gruposRepo.editar { it.sacar(pid) }
    }

    fun olvidarCampana(codigo: String) = viewModelScope.launch { campanas.olvidar(codigo) }
    fun plegarCampana(codigo: String, plegada: Boolean) = viewModelScope.launch { campanas.plegar(codigo, plegada) }
    fun plegarGrupo(id: Long, plegado: Boolean) = viewModelScope.launch { gruposRepo.editar { it.plegar(id, plegado) } }

    fun exportar(pid: Long, archivo: Archivo, onFin: (Boolean) -> Unit) = viewModelScope.launch {
        val ok = runCatching {
            val json = Backup.exportar(repo, pid, imagenes)
            escribirArchivo(getApplication(), archivo, json.encodeToByteArray())
        }.isSuccess
        onFin(ok)
    }

    fun importar(archivo: Archivo, onFin: (Long?) -> Unit) = viewModelScope.launch {
        val app = getApplication<Application>()
        val id = runCatching {
            val texto = leerArchivo(app, archivo).decodeToString()
            Backup.importar(repo, texto, Retratos.directorio(app), imagenes)
        }.getOrNull()
        onFin(id)
    }
}
