package io.github.pauverblom.cronicas.data.cronica

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Dónde se guarda el diario en este dispositivo. */
interface GuardadoCronica {
    fun leer(): String?
    fun escribir(json: String)
}

/**
 * El diario del grupo. Prototipo: vive solo en este dispositivo y pasa a otros con la copia. Falta llevarlo a Firestore,
 * cuando esté decidido quién puede leer y cambiar cada historia.
 */
class Cronica(private val guardado: GuardadoCronica) {
    private val _diario = MutableStateFlow(guardado.leer()?.let { runCatching { Diario.deJson(it) }.getOrNull() } ?: Diario())
    val diario: StateFlow<Diario> = _diario.asStateFlow()

    fun cambiar(f: (Diario) -> Diario) {
        _diario.update(f)
        guardado.escribir(_diario.value.aJson())
    }

    fun guardar(r: Relato) = cambiar { it.con(r) }
    fun borrar(id: String) = cambiar { d -> d.copy(relatos = d.relatos.filter { it.id != id }) }
    fun ponerCampana(nombre: String, color: Int) = cambiar { it.copy(campanas = it.campanas + (nombre to color)) }
    fun recolocar(l: Lugar, h: Hex) = cambiar { it.copy(correcciones = it.correcciones + (l.nombre to h)) }
}
