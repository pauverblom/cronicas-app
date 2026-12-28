package io.github.pauverblom.cronicas.data

import io.github.pauverblom.cronicas.web.jsGuardarLocal
import io.github.pauverblom.cronicas.web.jsLeerLocal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json

/** Grupos antiguos de la versión web, en localStorage. */
class GruposRepository {
    private val json = Json { ignoreUnknownKeys = true }

    private val estado = MutableStateFlow(
        jsLeerLocal(CLAVE)?.let { runCatching { json.decodeFromString(DatosGrupos.serializer(), it) }.getOrNull() } ?: DatosGrupos()
    )

    val datos: Flow<DatosGrupos> = estado

    suspend fun editar(cambio: (DatosGrupos) -> DatosGrupos) {
        val nuevos = cambio(estado.value)
        jsGuardarLocal(CLAVE, json.encodeToString(DatosGrupos.serializer(), nuevos))
        estado.value = nuevos
    }

    private companion object {
        const val CLAVE = "cronicas.campanas"
    }
}
