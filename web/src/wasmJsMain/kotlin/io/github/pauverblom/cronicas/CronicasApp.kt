package io.github.pauverblom.cronicas

import android.app.Application
import io.github.pauverblom.cronicas.data.Actualizador
import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.AjustesRepository
import io.github.pauverblom.cronicas.data.Copias
import io.github.pauverblom.cronicas.data.GruposRepository
import io.github.pauverblom.cronicas.data.Repository
import io.github.pauverblom.cronicas.data.campana.Campanas
import io.github.pauverblom.cronicas.data.cronica.Cronica
import io.github.pauverblom.cronicas.data.cronica.GuardadoCronica
import io.github.pauverblom.cronicas.data.cronica.NubeCronica
import io.github.pauverblom.cronicas.data.cuenta.Cuenta
import io.github.pauverblom.cronicas.data.documento.AlmacenDocumentos
import io.github.pauverblom.cronicas.data.documento.SincronizadorDocumentos
import io.github.pauverblom.cronicas.data.sync.Sincronizador
import io.github.pauverblom.cronicas.web.jsGuardarLocal
import io.github.pauverblom.cronicas.web.jsLeerLocal
import kotlinx.coroutines.MainScope

/** Los servicios de la app en la web (en Android los crea CronicasApp.onCreate). */
class CronicasApp(
    val repository: Repository,
    val ajustes: AjustesRepository,
    val sincronizador: Sincronizador,
    val grupos: GruposRepository,
    val imagenes: AlmacenImagenes,
    val copias: Copias,
    val campanas: Campanas,
    val cuenta: Cuenta,
    val almacenDocumentos: AlmacenDocumentos,
    val sincronizadorDocumentos: SincronizadorDocumentos,
    nubeCronica: NubeCronica,
    val actualizador: Actualizador = Actualizador()
) : Application() {
    val cronica by lazy {
        Cronica(object : GuardadoCronica {
            override fun leer() = jsLeerLocal("cronicas.cronica")
            override fun escribir(json: String) { jsGuardarLocal("cronicas.cronica", json) }
        }, nubeCronica, cuenta.sesion, MainScope()).apply { iniciar() }
    }
}
