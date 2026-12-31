package io.github.pauverblom.cronicas.data.cronica

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** Lo que ocurrió en un hexágono, contado por alguien del grupo. */
data class Relato(
    val id: String,
    val campana: String,
    val titulo: String,
    val texto: String,
    val hex: Hex,
    val sesion: Int,
    /** Su sitio dentro de la sesión, desde 1. */
    val orden: Int,
    /** Año del juego, del calendario de Valion (CV). */
    val anio: Int,
    val autor: String,
    /** Cuándo se escribió: «28/12/2026». */
    val fecha: String,
    /** La cuenta que lo escribió, en el Firebase del que venga. */
    val uid: String? = null
)

/** De la primera a la última que se jugó. */
val PorOrden: Comparator<Relato> = compareBy({ it.anio }, { it.sesion }, { it.orden }, { it.id })

/**
 * El diario entero: las historias, sus campañas y los lugares que alguien ha recolocado. Se guarda y se exporta con el
 * mismo JSON que «Descargar copia» en el diario web de Jorge, así que lo de uno se abre en el otro.
 */
data class Diario(
    /** Nombre → color (ARGB). */
    val campanas: Map<String, Int> = emptyMap(),
    val relatos: List<Relato> = emptyList(),
    /** Nombre de un lugar de [LUGARES] → dónde está en realidad. */
    val correcciones: Map<String, Hex> = emptyMap()
) {
    val vacio: Boolean get() = relatos.isEmpty() && campanas.isEmpty()
    val tieneAlgo: Boolean get() = !vacio || correcciones.isNotEmpty()

    fun relato(id: String?): Relato? = relatos.firstOrNull { it.id == id }

    fun con(r: Relato): Diario = copy(relatos = relatos.filter { it.id != r.id } + r)

    /** Las de [campana] (todas si es null), en el orden en que ocurrieron. */
    fun de(campana: String?): List<Relato> = relatos.filter { campana == null || it.campana == campana }.sortedWith(PorOrden)

    fun hexDe(l: Lugar): Hex = correcciones[l.nombre] ?: l.hex

    /** «Robleda», «Junto a Robleda» o, lejos de todo lugar con nombre, «Hexágono 438-22» o «Hexágono 27-30 de Vermigor». */
    fun nombreDe(h: Hex): String {
        val puntos = LUGARES.filter { !it.region }
        puntos.firstOrNull { hexDe(it) == h }?.let { return it.nombre }
        puntos.firstOrNull { hexDe(it).junto(h) }?.let { return "Junto a ${it.nombre}" }
        return "Hexágono ${h.nombre}" + if (h.mapa == Mapa.MARCA) "" else " de ${h.mapa.nombre}"
    }

    /** Añade lo de [otro]. Si algo está en los dos, se queda lo de [otro]. */
    fun mezclar(otro: Diario): Diario {
        val nuevos = otro.relatos.map { it.id }.toSet()
        return Diario(campanas + otro.campanas, relatos.filter { it.id !in nuevos } + otro.relatos, correcciones + otro.correcciones)
    }

    fun aJson(): String = Bonito.encodeToString(JsonObject.serializer(), buildJsonObject {
        put("campanas", JsonObject(campanas.mapValues { JsonPrimitive(colorHex(it.value)) }))
        put("entradas", JsonArray(relatos.map { r ->
            buildJsonObject {
                put("id", r.id)
                put("campana", r.campana)
                put("titulo", r.titulo)
                put("texto", r.texto)
                put("hex", r.hex.nombre)
                put("pos", r.hex.clave)
                // Como texto, que es como los guarda el diario web
                put("sesion", r.sesion.toString())
                put("orden", r.orden.toString())
                put("anio", r.anio.toString())
                put("autor", r.autor)
                put("fecha", r.fecha)
                r.uid?.let { put("uid", it) }
            }
        }))
        put("lugares", JsonObject(correcciones.mapValues { JsonPrimitive(it.value.clave) }))
    })

    companion object {
        private val Bonito = Json { prettyPrint = true }

        /** Falla si [texto] no es una copia. Las historias que no se entienden se saltan: [saltadas] recibe cuántas. */
        fun deJson(texto: String, saltadas: (Int) -> Unit = {}): Diario {
            val raiz = Json.parseToJsonElement(texto).jsonObject
            require("entradas" in raiz || "campanas" in raiz) { "No es una copia del diario" }
            val entradas = raiz["entradas"] as? JsonArray ?: JsonArray(emptyList())
            val leidas = entradas.mapNotNull(::leer)
            saltadas(entradas.size - leidas.size)
            fun textos(campo: String) = (raiz[campo] as? JsonObject).orEmpty().mapValues { it.value.texto() }
            return de(leidas, textos("campanas"), textos("lugares"))
        }

        /** [campanas]: nombre → «#rrggbb». [lugares]: nombre → clave del hexágono. */
        fun de(leidos: List<Relato>, campanas: Map<String, String>, lugares: Map<String, String>): Diario {
            val relatos = numerar(leidos)
            val colores = campanas.mapNotNull { (n, c) -> colorDe(c)?.let { n to it } }.toMap()
            val huerfanas = relatos.map { it.campana }.toSet() - colores.keys
            return Diario(
                colores + huerfanas.associateWith { COLOR_SIN_CAMPANA },
                relatos,
                lugares.mapNotNull { (n, p) -> Hex.deClave(p)?.let { n to it } }.toMap()
            )
        }

        private fun leer(e: JsonElement): Relato? {
            val o = e as? JsonObject ?: return null
            fun t(k: String) = o[k].texto().trim()
            return Relato(
                id = t("id").ifEmpty { return null },
                campana = t("campana").ifEmpty { return null },
                titulo = t("titulo"),
                texto = t("texto"),
                hex = Hex.deClave(t("pos")) ?: return null,
                sesion = t("sesion").toIntOrNull() ?: 0,
                orden = t("orden").toIntOrNull() ?: 0,
                anio = t("anio").toIntOrNull() ?: 0,
                autor = t("autor"),
                fecha = t("fecha"),
                uid = t("uid").ifEmpty { null }
            )
        }

        /** Las primeras historias no decían su orden: a cada una, el primer hueco de su sesión, según se escribieron. */
        private fun numerar(relatos: List<Relato>): List<Relato> = relatos.groupBy { Triple(it.campana, it.anio, it.sesion) }.values.flatMap { l ->
            val usados = l.map { it.orden }.filter { it > 0 }.toMutableSet()
            l.sortedBy { it.id }.map { r ->
                if (r.orden > 0) r else r.copy(orden = generateSequence(1) { it + 1 }.first { it !in usados }.also { usados += it })
            }
        }

        private fun JsonElement?.texto(): String = (this as? JsonPrimitive)?.contentOrNull.orEmpty()
    }
}

/** Gris: una historia de una campaña que la copia no trae. */
private const val COLOR_SIN_CAMPANA = 0xFF8A8F99.toInt()

fun colorHex(argb: Int): String = "#" + (argb and 0xFFFFFF).toString(16).padStart(6, '0')

private fun colorDe(hex: String): Int? =
    hex.removePrefix("#").takeIf { it.length == 6 }?.toIntOrNull(16)?.let { it or (0xFF shl 24) }
