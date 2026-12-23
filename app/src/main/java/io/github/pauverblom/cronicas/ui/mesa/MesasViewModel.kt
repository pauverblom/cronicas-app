package io.github.pauverblom.cronicas.ui.mesa

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.pauverblom.cronicas.CronicasApp
import io.github.pauverblom.cronicas.data.ImagenLista
import io.github.pauverblom.cronicas.data.mesa.ImagenMesa
import io.github.pauverblom.cronicas.data.mesa.MesaPropia
import io.github.pauverblom.cronicas.data.prepararImagen
import io.github.pauverblom.cronicas.data.sync.Codigos
import io.github.pauverblom.cronicas.ui.plataforma.Archivo
import io.github.pauverblom.cronicas.ui.plataforma.azarSeguro
import io.github.pauverblom.cronicas.ui.plataforma.leerArchivo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/** Lo que hace quien dirige: crear mesas y enviar imágenes. */
class MesasViewModel(app: Application) : AndroidViewModel(app) {
    private val mesas = (app as CronicasApp).mesas

    val propias = mesas.propias

    /** Las imágenes de la mesa; [onError] si no se pueden leer. */
    fun enviadas(m: MesaPropia, onError: () -> Unit): Flow<List<ImagenMesa>> = mesas.enviadas(m).catch { onError() }

    fun crear(nombre: String, onFin: (Boolean) -> Unit) = viewModelScope.launch {
        onFin(runCatching { mesas.crear(nombre, Codigos.nuevo(::azarSeguro)) }.isSuccess)
    }

    fun cerrar(m: MesaPropia, imagenes: List<ImagenMesa>, onFin: (Boolean) -> Unit) = viewModelScope.launch {
        onFin(runCatching { mesas.cerrar(m, imagenes) }.isSuccess)
    }

    /** Lee y reduce la imagen elegida; null si no es una imagen. */
    fun preparar(archivo: Archivo, onFin: (ImagenLista?) -> Unit) = viewModelScope.launch {
        onFin(runCatching { prepararImagen(leerArchivo(getApplication(), archivo)) }.getOrNull())
    }

    fun enviar(m: MesaPropia, titulo: String, imagen: ImagenLista, onFin: (Boolean) -> Unit) = viewModelScope.launch {
        onFin(runCatching { mesas.enviar(m, titulo, imagen) }.isSuccess)
    }

    fun borrar(m: MesaPropia, imagen: ImagenMesa, onFin: (Boolean) -> Unit) = viewModelScope.launch {
        onFin(runCatching { mesas.borrar(m, imagen) }.isSuccess)
    }
}
