package io.github.pauverblom.cronicas

import android.app.Application
import io.github.pauverblom.cronicas.data.Actualizador
import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.AjustesRepository
import io.github.pauverblom.cronicas.data.GruposRepository
import io.github.pauverblom.cronicas.data.Repository
import io.github.pauverblom.cronicas.data.campana.Campanas
import io.github.pauverblom.cronicas.data.cuenta.Cuenta
import io.github.pauverblom.cronicas.data.sync.Sincronizador

/** Los servicios de la app en la web (en Android los crea CronicasApp.onCreate). */
class CronicasApp(
    val repository: Repository,
    val ajustes: AjustesRepository,
    val sincronizador: Sincronizador,
    val grupos: GruposRepository,
    val imagenes: AlmacenImagenes,
    val campanas: Campanas,
    val cuenta: Cuenta,
    val actualizador: Actualizador = Actualizador()
) : Application()
