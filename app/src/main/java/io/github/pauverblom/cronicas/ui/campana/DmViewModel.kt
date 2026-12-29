package io.github.pauverblom.cronicas.ui.campana

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.pauverblom.cronicas.CronicasApp
import io.github.pauverblom.cronicas.data.ImagenLista
import io.github.pauverblom.cronicas.data.campana.Ambiente
import io.github.pauverblom.cronicas.data.campana.ImagenCampana
import io.github.pauverblom.cronicas.data.prepararImagen
import io.github.pauverblom.cronicas.ui.plataforma.Archivo
import io.github.pauverblom.cronicas.ui.plataforma.leerArchivo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/** Lo que hace quien dirige: sus campañas, los personajes que tienen y las imágenes que envía. */
class DmViewModel(app: Application) : AndroidViewModel(app) {
    val campanas = (app as CronicasApp).campanas

    fun personajes(codigo: String) = campanas.personajes(codigo)

    /** Las imágenes de la campaña; [onError] si no se pueden leer. */
    fun enviadas(codigo: String, onError: () -> Unit): Flow<List<ImagenCampana>> = campanas.enviadas(codigo).catch { onError() }

    fun borrar(codigo: String, onFin: (Boolean) -> Unit) = hacer(onFin) { campanas.borrar(codigo) }

    fun ambientar(codigo: String, ambiente: Ambiente?, onFin: (Boolean) -> Unit) = hacer(onFin) { campanas.ambientar(codigo, ambiente) }

    fun expulsar(pid: Long) = viewModelScope.launch { campanas.expulsar(pid) }

    /** Lee y reduce la imagen elegida; null si no es una imagen. */
    fun preparar(archivo: Archivo, onFin: (ImagenLista?) -> Unit) = viewModelScope.launch {
        onFin(runCatching { prepararImagen(leerArchivo(getApplication(), archivo)) }.getOrNull())
    }

    fun enviar(codigo: String, titulo: String, imagen: ImagenLista, onFin: (Boolean) -> Unit) = hacer(onFin) { campanas.enviar(codigo, titulo, imagen) }

    fun borrarImagen(codigo: String, imagen: ImagenCampana, onFin: (Boolean) -> Unit) = hacer(onFin) { campanas.borrarImagen(codigo, imagen) }

    private fun hacer(onFin: (Boolean) -> Unit, f: suspend () -> Unit) = viewModelScope.launch { onFin(runCatching { f() }.isSuccess) }
}
