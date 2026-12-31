package io.github.pauverblom.cronicas.data.documento

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Lo que quien dirige prepara para una campaña, además de sus PDF. Va con los documentos (ver Documentos), un texto por
 * elemento, con la clave `dm-{campaña}-{id}`: cambiar uno no toca los demás, y dos dispositivos que cambian cosas distintas
 * no se pisan. Solo lo lee su cuenta.
 */
@Serializable
sealed interface ElementoDm {
    /** Solo letras y cifras: va en la clave, y con ella en el nombre de un archivo. */
    val id: String
}

/** Un monstruo de la lista de quien dirige. Todo lo escribe a mano: las cifras son textos porque admiten de todo («1d8 / 1d8»). */
@Serializable
@SerialName("monstruo")
data class Monstruo(
    override val id: String, val nombre: String, val ca: String = "", val pg: Int = 0, val ataques: String = "", val dano: String = "",
    val moral: String = "", val salvacion: String = "", val notas: String = "",
    /** Dónde sale: un PDF de la campaña y la página de él, desde 1. */
    val documento: String? = null, val pagina: Int? = null
) : ElementoDm

/** Un monstruo en escena: una copia con sus propios PG. */
@Serializable
@SerialName("escena")
data class EnEscena(override val id: String, val monstruo: String, val nombre: String, val pg: Int, val pgMax: Int, val creado: Long) : ElementoDm

/** Dónde está una ficha en el mapa de batalla: [de] es el código de un personaje o el id de un monstruo en escena. */
@Serializable
@SerialName("ficha")
data class FichaMapa(override val id: String, val de: String, val x: Int, val y: Int) : ElementoDm

enum class TipoEntrada(val etiqueta: String, val uno: String) { LUGAR("Lugares", "Lugar"), PNJ("PNJ", "PNJ"), MARCA("Marcas", "Marca") }

/** Una entrada del índice: lleva a una página, que se busca por su id ([hoja]) y así la encuentra aunque se cambie de sitio. */
@Serializable
@SerialName("entrada")
data class EntradaIndice(
    override val id: String, val tipo: TipoEntrada, val nombre: String, val grupo: String = "", val documento: String, val hoja: String
) : ElementoDm

@Serializable
@SerialName("nota")
data class NotaDm(override val id: String, val titulo: String, val texto: String, val fijada: Boolean = false, val cambiada: Long = 0) : ElementoDm

/** Una imagen lista para enviar. Hasta que se envía solo está en la cuenta de quien dirige. */
@Serializable
@SerialName("imagen")
data class ImagenPreparada(override val id: String, val titulo: String, val hash: String, val ancho: Int, val alto: Int, val creado: Long) : ElementoDm

/** Todo lo de una campaña, en el orden en que se enseña. */
class MesaDm(elementos: Collection<ElementoDm> = emptyList()) {
    val monstruos = elementos.filterIsInstance<Monstruo>().sortedBy { it.nombre.lowercase() }
    val enEscena = elementos.filterIsInstance<EnEscena>().sortedWith(compareBy({ it.creado }, { it.nombre }))
    val fichas = elementos.filterIsInstance<FichaMapa>().associateBy { it.de }
    val indice = elementos.filterIsInstance<EntradaIndice>()
    val notas = elementos.filterIsInstance<NotaDm>().sortedWith(compareBy({ !it.fijada }, { -it.cambiada }))
    val imagenes = elementos.filterIsInstance<ImagenPreparada>().sortedBy { it.creado }

    fun monstruo(id: String) = monstruos.firstOrNull { it.id == id }
}

/** El nombre de otra copia de [nombre]: el primer número libre («Ghoul», «Ghoul 2», «Ghoul 3»). */
fun nombreCopia(nombre: String, hay: Collection<String>): String =
    if (nombre !in hay) nombre else generateSequence(2) { it + 1 }.map { "$nombre $it" }.first { it !in hay }

/** Las notas a mano de quien dirige son documentos de esta «campaña»: así las versiones de antes no las mezclan con los PDF. */
fun notasDe(codigo: String): String = "notas:$codigo"

/** Lo que hay abierto en una campaña. Es de este dispositivo: no va a la cuenta. */
@Serializable
data class VistaDm(val abiertos: List<String> = emptyList(), val activa: String? = null, val izquierda: String? = null, val derecha: String? = null)
