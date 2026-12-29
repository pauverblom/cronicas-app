package io.github.pauverblom.cronicas.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Dónde está una imagen en la página: su centro, su ancho (en unidades de página) y su giro en grados, a derechas. */
data class Sitio(val x: Float, val y: Float, val ancho: Float, val giro: Float = 0f)

/**
 * Una imagen de una nota. El archivo se guarda aparte (AlmacenImagenes), con el SHA-256 de su contenido como nombre:
 * es el mismo en todos los dispositivos. El tamaño se guarda aquí para dejarle sitio antes de cargarla.
 * Sin [sitio] va en lo alto de la página, a todo el ancho ([colocadas] se lo da).
 */
data class ImagenNota(val hash: String, val ancho: Int, val alto: Int, val sitio: Sitio? = null) {

    private val lugar: Sitio get() = sitio ?: Sitio(ANCHO_PAGINA / 2, ANCHO_PAGINA * alto / ancho / 2, ANCHO_PAGINA)

    /** Alto que ocupa en la página, sin contar el giro. */
    val altoEnPagina: Float get() = lugar.ancho * alto / ancho

    /** Las cuatro esquinas (x, y), ya giradas: arriba a la izquierda y, desde ahí, a derechas. */
    val esquinas: FloatArray get() {
        val s = lugar
        val a = s.giro * PI.toFloat() / 180
        val w = s.ancho / 2
        val h = altoEnPagina / 2
        return FloatArray(8).also {
            for (i in 0..3) {
                val dx = if (i == 0 || i == 3) -w else w
                val dy = if (i < 2) -h else h
                it[i * 2] = s.x + dx * cos(a) - dy * sin(a)
                it[i * 2 + 1] = s.y + dx * sin(a) + dy * cos(a)
            }
        }
    }

    /** Izquierda, arriba, derecha y abajo, contando el giro. */
    val limites: FloatArray get() = esquinas.let { e ->
        val x = listOf(e[0], e[2], e[4], e[6])
        val y = listOf(e[1], e[3], e[5], e[7])
        floatArrayOf(x.min(), y.min(), x.max(), y.max())
    }

    fun contiene(px: Float, py: Float): Boolean {
        val s = lugar
        val a = s.giro * PI.toFloat() / 180
        val dx = px - s.x
        val dy = py - s.y
        return abs(dx * cos(a) + dy * sin(a)) <= s.ancho / 2 && abs(dy * cos(a) - dx * sin(a)) <= altoEnPagina / 2
    }

    /** En otro sitio, sin que su centro salga de la página ni se haga demasiado pequeña o grande. */
    fun en(x: Float, y: Float, ancho: Float = lugar.ancho, giro: Float = lugar.giro): ImagenNota =
        copy(sitio = Sitio(x.coerceIn(0f, ANCHO_PAGINA), y.coerceAtLeast(0f), limitarAncho(ancho), (giro % 360 + 360) % 360))

    private fun limitarAncho(a: Float): Float {
        // El lado mayor manda: una tira muy larga tampoco se vuelve imposible de tocar
        val lado = maxOf(1f, alto.toFloat() / ancho)
        return a.coerceIn(ANCHO_MINIMO / lado, ANCHO_MAXIMO / lado)
    }

    /** Desplazada, ampliada y girada alrededor del punto ([cx], [cy]): lo que hacen dos dedos. */
    fun transformada(dx: Float, dy: Float, factor: Float, grados: Float, cx: Float, cy: Float): ImagenNota {
        val s = lugar
        val ancho = limitarAncho(s.ancho * factor)
        val f = ancho / s.ancho
        val a = grados * PI.toFloat() / 180
        val rx = (s.x - cx) * f
        val ry = (s.y - cy) * f
        return en(cx + rx * cos(a) - ry * sin(a) + dx, cy + rx * sin(a) + ry * cos(a) + dy, ancho, s.giro + grados)
    }

    /** Al llevar su [esquina] (0..3) hasta ([px], [py]): la de enfrente no se mueve y la proporción se conserva. */
    fun estirada(esquina: Int, px: Float, py: Float): ImagenNota {
        val e = esquinas
        val ox = e[(esquina + 2) % 4 * 2]
        val oy = e[(esquina + 2) % 4 * 2 + 1]
        val dx = e[esquina * 2] - ox
        val dy = e[esquina * 2 + 1] - oy
        val d = hypot(dx, dy)
        val ancho = limitarAncho(lugar.ancho * ((px - ox) * dx + (py - oy) * dy) / (d * d))
        val f = ancho / lugar.ancho
        return en(ox + dx * f / 2, oy + dy * f / 2, ancho)
    }

    /** Derecha del todo si le falta muy poco para estarlo. */
    fun enderezada(): ImagenNota {
        val s = lugar
        val recto = (s.giro / 90).roundToInt() * 90f
        return if (abs(s.giro - recto) < 4f) en(s.x, s.y, s.ancho, recto) else this
    }

    companion object {
        private const val ANCHO_MINIMO = 60f
        private const val ANCHO_MAXIMO = 3000f

        /**
         * Como se guarda en [Nota.imagenes]: «hash:ancho:alto» y, si tiene sitio, «:x:y:ancho:giro» en décimas; separadas
         * por «;». Las versiones anteriores a la 0.9 solo leen los tres primeros: las muestran arriba, pero conservan el resto.
         */
        fun escribir(lista: List<ImagenNota>): String = lista.joinToString(";") { i ->
            "${i.hash}:${i.ancho}:${i.alto}" +
                (i.sitio?.let { s -> listOf(s.x, s.y, s.ancho, s.giro).joinToString("") { ":${(it * 10).roundToInt()}" } } ?: "")
        }

        fun leer(texto: String): List<ImagenNota> = texto.split(';').mapNotNull { parte ->
            val campos = parte.split(':')
            // El hash hace de nombre de archivo: solo se acepta si de verdad lo es
            val hash = campos[0].takeIf { h -> h.length == 64 && h.all { it in '0'..'9' || it in 'a'..'f' } } ?: return@mapNotNull null
            val ancho = campos.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            val alto = campos.getOrNull(2)?.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            val s = campos.drop(3).mapNotNull { it.toIntOrNull()?.div(10f) }
            ImagenNota(hash, ancho, alto).let { if (s.size == 4 && s[2] > 0) it.en(s[0], s[1], s[2], s[3]) else it }
        }
    }
}

val Nota.listaImagenes: List<ImagenNota> get() = ImagenNota.leer(imagenes)

/** Todas con su sitio: las que no lo tienen, en lo alto de la página, a todo el ancho y una debajo de otra. */
fun List<ImagenNota>.colocadas(): List<ImagenNota> {
    var y = 0f
    return map { i ->
        if (i.sitio != null) i
        else {
            val alto = ANCHO_PAGINA * i.alto / i.ancho
            i.copy(sitio = Sitio(ANCHO_PAGINA / 2, y + alto / 2, ANCHO_PAGINA)).also { y += alto }
        }
    }
}

/** Si la nota se abre en el lienzo (tiene algo escrito a mano o una imagen) y no en el formulario de texto. */
val Nota.esLienzo: Boolean get() = trazos.isNotEmpty() || imagenes.isNotEmpty()

/** Identificador nuevo para una nota, el mismo en todos los dispositivos. */
fun nuevoUidNota(): String = Random.nextLong().toULong().toString(16).padStart(16, '0')

/** Una imagen ya reducida y lista para enviar. */
class ImagenLista(val bytes: ByteArray, val ancho: Int, val alto: Int)

/** Lado mayor y peso con los que viaja una imagen: en base64 tiene que caber en un documento de Firestore (1 MiB). */
const val LADO_MAXIMO_IMAGEN = 2048
const val PESO_MAXIMO_IMAGEN = 690_000

/**
 * Letras de trazos que caben en todas las notas de un personaje. La ficha entera viaja en un documento de menos de
 * 900 000: así siempre queda sitio para el resto.
 */
const val TINTA_MAXIMA = 700_000
