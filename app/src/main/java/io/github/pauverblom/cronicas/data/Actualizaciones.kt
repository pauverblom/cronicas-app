package io.github.pauverblom.cronicas.data

import kotlinx.serialization.Serializable

/*
 * Actualizaciones de la app Android desde las versiones publicadas en GitHub (las mismas que usa Obtainium).
 * Este archivo lo comparte la web; el que comprueba, descarga e instala es Actualizador.
 */

/** Una versión publicada: su etiqueta sin la «v» («0.5.6»), su versionCode, las novedades y el APK. */
@Serializable
data class VersionPublicada(val nombre: String, val codigo: Long, val notas: String, val urlApk: String, val tamano: Long)

sealed interface EstadoActualizacion {
    /** Aún no se ha comprobado (o la comprobación automática falló sin conexión). */
    data object Desconocido : EstadoActualizacion
    data object Comprobando : EstadoActualizacion
    data object AlDia : EstadoActualizacion
    data class Disponible(val version: VersionPublicada) : EstadoActualizacion
    /** [progreso] de 0 a 1, o null si no se sabe el tamaño. */
    data class Descargando(val version: VersionPublicada, val progreso: Float?) : EstadoActualizacion
    /** Descargada: falta que el usuario confirme la instalación en la ventana del sistema. */
    data class Confirmando(val version: VersionPublicada) : EstadoActualizacion
    /** [version] es la que se intentaba instalar, o null si falló la comprobación. */
    data class Fallo(val mensaje: String, val version: VersionPublicada?) : EstadoActualizacion
}

object Versiones {
    private val etiqueta = Regex("""^v?(\d+)\.(\d{1,2})\.(\d{1,2})$""")

    /** El versionCode de una etiqueta «vX.Y.Z», como lo calcula la publicación (release.yml); null si no lo es. */
    fun codigo(tag: String): Long? = etiqueta.matchEntire(tag.trim())?.destructured?.let { (a, b, c) ->
        a.toLong() * 10000 + b.toLong() * 100 + c.toLong()
    }

    /**
     * Las novedades de GitHub (Markdown) como texto: sin negritas ni el enlace «Full Changelog», con viñetas «•».
     */
    fun notasEnTexto(markdown: String): String = markdown
        .replace("\r\n", "\n")
        .lines()
        .filterNot { it.trim().startsWith("**Full Changelog**") }
        .joinToString("\n") { linea ->
            linea.replace("**", "").replace(Regex("""^(\s*)[-*] """), "$1• ")
        }
        .trim()
}
