package io.github.pauverblom.cronicas.data.cronica

import io.github.pauverblom.cronicas.web.Nube
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** El diario en la web: los mismos documentos que Android, a través de nube.js, en el formato de las copias. */
class NubeCronicaWeb(override val disponible: Boolean) : NubeCronica {

    override fun diario(): Flow<FotoCronica> = callbackFlow {
        val id = Nube.escucharCronica(
            {
                val o = Json.parseToJsonElement(it).jsonObject
                trySend(FotoCronica(
                    Diario.deJson(it),
                    o.getValue("borrados").jsonArray.map { b -> b.jsonPrimitive.content }.toSet(),
                    o.getValue("confirmada").jsonPrimitive.boolean
                ))
            },
            { close(IllegalStateException(it)) }
        )
        awaitClose { Nube.dejar(id) }
    }.conflate().distinctUntilChanged()

    override suspend fun subir(d: Diario) = Nube.subirCronica(d.aJson())
    override suspend fun borrar(id: String) = Nube.borrarRelato(id)
}
