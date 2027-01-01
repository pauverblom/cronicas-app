package io.github.pauverblom.cronicas.data.sync

import io.github.pauverblom.cronicas.data.Caracteristicas
import io.github.pauverblom.cronicas.data.Compania
import io.github.pauverblom.cronicas.data.Condicion
import io.github.pauverblom.cronicas.data.Conjuro
import io.github.pauverblom.cronicas.data.ConjuroExportado
import io.github.pauverblom.cronicas.data.EspacioOverride
import io.github.pauverblom.cronicas.data.Estado
import io.github.pauverblom.cronicas.data.Habilidad
import io.github.pauverblom.cronicas.data.Nota
import io.github.pauverblom.cronicas.data.Objeto
import io.github.pauverblom.cronicas.data.Personaje
import io.github.pauverblom.cronicas.data.PersonajeExportado
import io.github.pauverblom.cronicas.data.Tesoro
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Junta los cambios que se han hecho a la vez en dos dispositivos en la misma ficha, a partir de la última que tuvieron
 * los dos en común. Lo que solo ha cambiado uno se queda como lo dejó ese, campo a campo y fila a fila. Si los dos han
 * cambiado lo mismo de forma distinta gana lo de aquí, menos en lo escrito en una nota: entonces se quedan las dos.
 * Lo que uno borra y el otro cambia, se queda.
 */
object Fusion {

    /** [choque]: los dos habían cambiado lo mismo, y algo de la otra ficha no está en [ficha]. */
    class Resultado(val ficha: PersonajeExportado, val choque: Boolean)

    private val json = Json { encodeDefaults = true }

    /** Los ids de las filas de la ficha que sale son provisionales: solo valen para las referencias entre ellas. */
    fun de(base: PersonajeExportado, local: PersonajeExportado, remota: PersonajeExportado): Resultado {
        val b = Canonica.de(base)
        val l = Canonica.de(local)
        val r = Canonica.de(remota)
        if (l == b) return Resultado(remota, false)
        if (r == b || r == l) return Resultado(local, false)
        return Mezcla().hacer(base, local, remota)
    }

    /** Si dicen lo mismo, aunque las filas estén en otro orden. */
    fun iguales(a: PersonajeExportado, b: PersonajeExportado): Boolean =
        Canonica.de(a) == Canonica.de(b) || Canonica.de(ordenada(a)) == Canonica.de(ordenada(b))

    private fun ordenada(e: PersonajeExportado): PersonajeExportado {
        val objetos = e.objetos.associate { it.id to it.nombre }
        val companias = e.companias.associate { it.id to it.nombre }
        fun <T> List<T>.por(s: KSerializer<T>, limpia: (T) -> T, antes: (T) -> String = { "" }) =
            map { antes(it) + json.encodeToString(s, limpia(it)) to it }.sortedBy { it.first }.map { it.second }
        return e.copy(
            objetos = e.objetos.por(Objeto.serializer(), { it.copy(id = 0, personajeId = 0, contenedorId = null, companiaId = null, conjuroId = null) }) {
                "${it.contenedorId?.let(objetos::get)}/${it.companiaId?.let(companias::get)}/"
            },
            companias = e.companias.por(Compania.serializer(), { it.copy(id = 0, personajeId = 0) }),
            habilidades = e.habilidades.por(Habilidad.serializer(), { it.copy(id = 0, personajeId = 0) }),
            condiciones = e.condiciones.por(Condicion.serializer(), { it.copy(id = 0, personajeId = 0) }),
            notas = e.notas.por(Nota.serializer(), { it.copy(id = 0, personajeId = 0) })
        )
    }

    /** Las filas de una misma lista en las tres fichas, con los ids ya puestos en común. */
    private class Trio<T>(val base: List<T>, val local: List<T>, val remota: List<T>)

    private class Mezcla {
        private var choque = false
        private var ultimoId = 0L

        fun hacer(base: PersonajeExportado, local: PersonajeExportado, remota: PersonajeExportado): Resultado {
            // Los conjuros de los pergaminos, por su nombre: el id es de cada dispositivo
            val pergaminos = LinkedHashMap<String, Conjuro>()
            for (c in local.conjurosPergaminos + remota.conjurosPergaminos + base.conjurosPergaminos) {
                if (c.nombre !in pergaminos) pergaminos[c.nombre] = c.copy(id = ++ultimoId)
            }

            val companias = emparejar(
                base.companias, local.companias, remota.companias, { it.id }, { c, id -> c.copy(id = id, personajeId = 0) },
                listOf({ texto(Compania.serializer(), it.copy(id = 0, personajeId = 0)) }, { "${it.tipo}/${it.nombre}" })
            )
            val objetos = objetos(base, local, remota, companias.second, pergaminos)
            val habilidades = emparejar(
                base.habilidades, local.habilidades, remota.habilidades, { it.id }, { h, id -> h.copy(id = id, personajeId = 0) },
                listOf({ texto(Habilidad.serializer(), it.copy(id = 0, personajeId = 0)) }, { "${it.origen}/${it.nombre}" })
            ).first
            val condiciones = emparejar(
                base.condiciones, local.condiciones, remota.condiciones, { it.id }, { c, id -> c.copy(id = id, personajeId = 0) },
                listOf({ texto(Condicion.serializer(), it.copy(id = 0, personajeId = 0)) }, { it.nombre })
            ).first

            val filasCompanias = filas(companias.first, Compania.serializer()) { it.id }
            val filasObjetos = sinReferenciasRotas(filas(objetos, Objeto.serializer()) { it.id }, filasCompanias.map { it.id }.toSet())
            val usados = filasObjetos.mapNotNull { it.conjuroId }.toSet()
            return Resultado(
                PersonajeExportado(
                    personaje = personaje(base.personaje, local.personaje, remota.personaje),
                    caracteristicas = suelta(base.caracteristicas, local.caracteristicas, remota.caracteristicas, Caracteristicas.serializer()) { it.copy(personajeId = 0) },
                    estado = suelta(base.estado, local.estado, remota.estado, Estado.serializer()) { it.copy(personajeId = 0) },
                    tesoro = suelta(base.tesoro, local.tesoro, remota.tesoro, Tesoro.serializer()) { it.copy(personajeId = 0) },
                    objetos = filasObjetos,
                    habilidades = filas(habilidades, Habilidad.serializer()) { it.id },
                    condiciones = filas(condiciones, Condicion.serializer()) { it.id },
                    companias = filasCompanias,
                    conjuros = conjuros(base.conjuros, local.conjuros, remota.conjuros),
                    espacios = filas(
                        Trio(base.espacios.sinDueno(), local.espacios.sinDueno(), remota.espacios.sinDueno()), EspacioOverride.serializer()
                    ) { it.nivel },
                    notas = notas(base.notas, local.notas, remota.notas),
                    conjurosPergaminos = pergaminos.values.filter { it.id in usados }
                ),
                choque
            )
        }

        private fun List<EspacioOverride>.sinDueno() = map { it.copy(personajeId = 0) }

        // ── Campos ──

        private fun <T> texto(s: KSerializer<T>, v: T): String = json.encodeToString(s, v)
        private fun <T> campos(s: KSerializer<T>, v: T): JsonObject = json.encodeToJsonElement(s, v).jsonObject

        /** Mezcla campo a campo. Los de [callados] no cuentan como choque: da igual con cuál quedarse. */
        private fun <T> mezclar(s: KSerializer<T>, base: T?, local: T, remota: T, callados: Set<String> = emptySet()): T {
            val b = base?.let { campos(s, it) }
            val r = campos(s, remota)
            val salida = campos(s, local).mapValues { (campo, aqui) ->
                val alli = r.getValue(campo)
                val antes = b?.get(campo)
                when {
                    aqui == alli || alli == antes -> aqui
                    aqui == antes -> alli
                    else -> {
                        if (campo !in callados) choque = true
                        aqui
                    }
                }
            }
            return json.decodeFromJsonElement(s, JsonObject(salida))
        }

        private fun <T : Any> suelta(base: T?, local: T?, remota: T?, s: KSerializer<T>, limpia: (T) -> T): T? {
            val b = base?.let(limpia)
            val l = local?.let(limpia)
            val r = remota?.let(limpia)
            return if (l == null || r == null) l ?: r else mezclar(s, b, l, r)
        }

        private fun personaje(base: Personaje, local: Personaje, remota: Personaje): Personaje {
            fun Personaje.limpio() = copy(id = 0, fotoPath = null, creado = 0)
            val p = mezclar(Personaje.serializer(), base.limpio(), local.limpio(), remota.limpio(), setOf("mesaHasta"))
            // La última imagen recibida: la más nueva de las dos, si las dos son de la campaña con la que se queda
            val hasta = listOf(local, remota).filter { it.mesa == p.mesa }.maxOfOrNull { it.mesaHasta } ?: 0
            return p.copy(creado = local.creado, mesaHasta = hasta)
        }

        // ── Filas ──

        /** Mezcla las filas de las tres listas, que se reconocen por su [clave]. Primero las de aquí, en su orden. */
        private fun <T, K> filas(
            t: Trio<T>, s: KSerializer<T>, callados: Set<String> = emptySet(),
            alMezclar: (base: T?, local: T, remota: T, mezcla: T) -> T = { _, _, _, m -> m },
            /** Lo que cuenta como haber cambiado la fila, para no dar por buena la que el otro ha borrado. */
            loSuyo: (T) -> T = { it },
            clave: (T) -> K
        ): List<T> {
            val base = t.base.associateBy(clave)
            val local = t.local.associateBy(clave)
            val remota = t.remota.associateBy(clave)
            return (local.keys + remota.keys).mapNotNull { k ->
                val b = base[k]
                val l = local[k]
                val r = remota[k]
                when {
                    l != null && r != null -> alMezclar(b, l, r, mezclar(s, b, l, r, callados))
                    // Falta en uno: lo ha borrado, o lo ha añadido el otro. Si el otro la ha cambiado, se queda
                    else -> (l ?: r)?.takeIf { b == null || loSuyo(it) != loSuyo(b) }
                }
            }
        }

        /**
         * Reconoce qué filas de las tres listas son la misma y les pone el mismo id: el de la base de datos es de cada
         * dispositivo. Se comparan por cada una de [firmas], de la más exigente a la menos; las que no estaban en [base],
         * solo por las primeras [exactas]. Da también, para cada lista, sus ids de antes y los de ahora.
         */
        private fun <T> emparejar(
            base: List<T>, local: List<T>, remota: List<T>, id: (T) -> Long, conId: (T, Long) -> T,
            firmas: List<(T) -> String?>, exactas: Int = 1, puede: (T, T) -> Boolean = { _, _ -> true }
        ): Pair<Trio<T>, List<Map<Long, Long>>> {
            val deBase = LongArray(base.size) { ++ultimoId }
            val deLocal = LongArray(local.size)
            val deRemota = LongArray(remota.size)
            casar(base, deBase, local, deLocal, firmas, puede)
            casar(base, deBase, remota, deRemota, firmas, puede)
            val nuevas = local.indices.filter { deLocal[it] == 0L }
            nuevas.forEach { deLocal[it] = ++ultimoId }
            // Lo mismo añadido en los dos no se repite
            casar(nuevas.map { local[it] }, nuevas.map { deLocal[it] }.toLongArray(), remota, deRemota, firmas.take(exactas), puede)
            remota.indices.filter { deRemota[it] == 0L }.forEach { deRemota[it] = ++ultimoId }
            fun con(l: List<T>, ids: LongArray) = l.mapIndexed { i, f -> conId(f, ids[i]) }
            fun mapa(l: List<T>, ids: LongArray) = l.withIndex().associate { (i, f) -> id(f) to ids[i] }
            return Trio(con(base, deBase), con(local, deLocal), con(remota, deRemota)) to
                listOf(mapa(base, deBase), mapa(local, deLocal), mapa(remota, deRemota))
        }

        /** Da a cada fila de [otra] sin id el de la primera libre de [base] con la misma firma. */
        private fun <T> casar(base: List<T>, ids: LongArray, otra: List<T>, deOtra: LongArray, firmas: List<(T) -> String?>, puede: (T, T) -> Boolean) {
            val ocupadas = deOtra.toHashSet()
            for (firma in firmas) {
                val libres = HashMap<String, MutableList<Int>>()
                for (i in base.indices) if (ids[i] !in ocupadas) firma(base[i])?.let { libres.getOrPut(it) { mutableListOf() } += i }
                for (j in otra.indices) {
                    if (deOtra[j] != 0L) continue
                    val candidatas = firma(otra[j])?.let(libres::get) ?: continue
                    val i = candidatas.firstOrNull { puede(base[it], otra[j]) } ?: continue
                    candidatas.remove(i)
                    deOtra[j] = ids[i]
                    ocupadas += ids[i]
                }
            }
        }

        // ── Objetos ──

        /** Un objeto con el nombre de dónde está: dos iguales en sitios distintos no se confunden. */
        private class EnSitio(val o: Objeto, val sitio: String)

        private fun objetos(
            base: PersonajeExportado, local: PersonajeExportado, remota: PersonajeExportado,
            companias: List<Map<Long, Long>>, pergaminos: Map<String, Conjuro>
        ): Trio<Objeto> {
            val fichas = listOf(base, local, remota).mapIndexed { i, e ->
                val nombres = e.objetos.associate { it.id to it.nombre }
                val monturas = e.companias.associate { it.id to it.nombre }
                val conjuros = e.conjurosPergaminos.associate { it.id to it.nombre }
                e.objetos.map { o ->
                    val sitio = "${o.contenedorId?.let(nombres::get)}/${o.companiaId?.let(monturas::get)}"
                    EnSitio(
                        o.copy(
                            personajeId = 0,
                            companiaId = o.companiaId?.let(companias[i]::get),
                            conjuroId = o.conjuroId?.let(conjuros::get)?.let(pergaminos::get)?.id
                        ), sitio
                    )
                }
            }
            fun contenido(e: EnSitio) = texto(Objeto.serializer(), e.o.copy(id = 0, contenedorId = null, companiaId = null))
            val (trio, ids) = emparejar(
                fichas[0], fichas[1], fichas[2], { it.o.id }, { e, id -> EnSitio(e.o.copy(id = id), e.sitio) },
                listOf({ "${contenido(it)}/${it.sitio}" }, ::contenido, { "${it.o.categoria}/${it.o.nombre}" }), exactas = 2
            )
            fun con(l: List<EnSitio>, m: Map<Long, Long>) = l.map { it.o.copy(contenedorId = it.o.contenedorId?.let(m::get)) }
            return Trio(con(trio.base, ids[0]), con(trio.local, ids[1]), con(trio.remota, ids[2]))
        }

        /** Saca lo que estaba en algo que ya no existe, o que al juntar los cambios ha quedado dentro de sí mismo. */
        private fun sinReferenciasRotas(objetos: List<Objeto>, companias: Set<Long>): List<Objeto> {
            val ids = objetos.map { it.id }.toSet()
            val dentroDe = objetos.associate { o -> o.id to o.contenedorId?.takeIf(ids::contains) }.toMutableMap()
            for (o in objetos) {
                val vistos = mutableSetOf(o.id)
                var sube = dentroDe[o.id]
                while (sube != null && vistos.add(sube)) sube = dentroDe[sube]
                if (sube == o.id) dentroDe[o.id] = null
            }
            return objetos.map { it.copy(contenedorId = dentroDe[it.id], companiaId = it.companiaId?.takeIf(companias::contains)) }
        }

        // ── Conjuros y notas ──

        private fun conjuros(base: List<ConjuroExportado>, local: List<ConjuroExportado>, remota: List<ConjuroExportado>): List<ConjuroExportado> {
            // El texto es del catálogo de cada dispositivo: no se compara
            val enteros = (remota + local).associate { it.conjuro.nombre to it.conjuro }
            fun List<ConjuroExportado>.soloNombre() = map { it.copy(conjuro = Conjuro(nombre = it.conjuro.nombre)) }
            return filas(Trio(base.soloNombre(), local.soloNombre(), remota.soloNombre()), ConjuroExportado.serializer()) { it.conjuro.nombre }
                .map { it.copy(conjuro = enteros.getValue(it.conjuro.nombre)) }
        }

        private fun notas(base: List<Nota>, local: List<Nota>, remota: List<Nota>): List<Nota> {
            val trio = emparejar(
                base, local, remota, { it.id }, { n, id -> n.copy(id = id, personajeId = 0) },
                listOf(
                    { it.uid.ifEmpty { null } },
                    { texto(Nota.serializer(), it.copy(id = 0, personajeId = 0, uid = "", orden = 0)) },
                    { n -> n.titulo.ifBlank { null }?.let { "${n.esCarpeta}/$it" } }
                ),
                exactas = 2,
                puede = { a, b -> a.uid.isEmpty() || b.uid.isEmpty() || a.uid == b.uid }
            ).first
            val dobles = mutableListOf<Nota>()
            val escrito = listOf<(Nota) -> String>({ it.contenido }, { it.trazos }, { it.imagenes })
            val juntas = filas(
                trio, Nota.serializer(), setOf("uid", "orden", "timestamp", "contenido", "trazos", "imagenes"),
                alMezclar = { b, l, r, m ->
                    val hora = maxOf(l.timestamp, r.timestamp)
                    if (escrito.any { it(l) != it(r) && (b == null || (it(l) != it(b) && it(r) != it(b))) }) {
                        // Escrita en los dos: se quedan las dos notas, cada una entera
                        val huella = escrito.map { it(r) }.hashCode().toUInt().toString(16)
                        dobles += r.copy(id = ++ultimoId, uid = "${r.uid.ifEmpty { "nota" }.take(40)}-$huella", titulo = "${r.titulo} (otro dispositivo)".trim())
                        m.copy(contenido = l.contenido, trazos = l.trazos, imagenes = l.imagenes, timestamp = hora)
                    } else m.copy(timestamp = hora)
                },
                loSuyo = { it.copy(orden = 0) }
            ) { it.id }
            val todas = juntas + dobles.filter { d -> juntas.none { it.uid == d.uid } }
            val carpetas = todas.filter { it.esCarpeta }.map { it.uid }.toSet()
            return todas.map { if (it.carpeta.isNotEmpty() && it.carpeta !in carpetas) it.copy(carpeta = "") else it }
                .sortedWith(compareBy<Nota> { it.orden }.thenByDescending { it.timestamp })
        }
    }
}
