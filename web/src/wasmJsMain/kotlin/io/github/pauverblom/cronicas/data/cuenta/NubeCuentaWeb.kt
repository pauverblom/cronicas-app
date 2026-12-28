package io.github.pauverblom.cronicas.data.cuenta

import io.github.pauverblom.cronicas.data.Backup
import io.github.pauverblom.cronicas.data.PersonajeExportado
import io.github.pauverblom.cronicas.web.Nube
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** La cuenta en la web: los mismos documentos que Android, a través de nube.js. */
class NubeCuentaWeb(override val disponible: Boolean) : NubeCuenta {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private class UsuarioJs(val uid: String, val nombre: String, val correo: String)

    @Serializable
    private class FichaJs(val datos: String, val dueno: String?, val esMio: Boolean)

    private val _sesion = MutableStateFlow(if (disponible) Sesion.Cargando else Sesion.Fuera)
    override val sesion: StateFlow<Sesion> = _sesion.asStateFlow()

    init {
        if (disponible) Nube.escucharSesion { texto ->
            _sesion.value = if (texto.isEmpty()) Sesion.Fuera
            else json.decodeFromString<UsuarioJs>(texto).let { Sesion.Dentro(Usuario(it.uid, it.nombre, it.correo)) }
        }
    }

    override suspend fun salir() = Nube.salir()

    override suspend fun olvidar() {
        // Almacen guarda los cambios con un poco de retraso, y esto recarga la página
        delay(1_000)
        Nube.olvidar()
    }

    override fun personajes(): Flow<Map<String, Boolean>> = callbackFlow {
        val id = Nube.escucharMisPersonajes(
            { texto -> trySend(json.decodeFromString<Map<String, Boolean>>(texto)) },
            { error -> close(IllegalStateException(error)) }
        )
        awaitClose { Nube.dejar(id) }
    }.conflate().distinctUntilChanged()

    override suspend fun reclamar(codigo: String): Reclamo = withTimeout(20_000) {
        val f = Nube.leer(codigo)?.let { json.decodeFromString<FichaJs>(it) }
        when {
            f == null -> Reclamo.NO_EXISTE
            f.esMio -> Reclamo.HECHO
            f.dueno != null -> Reclamo.DE_OTRA
            else -> {
                val campana = runCatching { Backup.json.decodeFromString(PersonajeExportado.serializer(), f.datos).personaje.mesa }.getOrNull()
                Nube.reclamar(codigo, campana)
                Reclamo.HECHO
            }
        }
    }

    override fun borrar(codigo: String, imagenes: List<String>) = Nube.borrarPersonaje(codigo, json.encodeToString(imagenes))

    override suspend fun esperarEnvios() = withTimeout(30_000) { Nube.esperarEnvios() }
}
