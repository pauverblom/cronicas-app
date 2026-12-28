package io.github.pauverblom.cronicas.data

import androidx.room.withTransaction
import io.github.pauverblom.cronicas.rules.Monedas
import io.github.pauverblom.cronicas.rules.data.ArticuloDef
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.io.File

class Repository(private val db: AppDatabase) {

    // ── Personajes ──
    fun resumenes(): Flow<List<ResumenPersonaje>> =
        combine(db.personajeDao().getAll(), db.estadoDao().getAll()) { ps, es ->
            val porId = es.associateBy { it.personajeId }
            ps.map { ResumenPersonaje(it, porId[it.id]) }
        }

    fun personaje(id: Long): Flow<Personaje?> = db.personajeDao().observe(id)
    suspend fun getPersonaje(id: Long): Personaje? = db.personajeDao().getById(id)

    /** Crea el personaje con todas sus filas y las habilidades de su clase y especie. */
    suspend fun crearPersonaje(
        p: Personaje,
        c: Caracteristicas,
        pgMaximos: Int,
        tesoro: Tesoro
    ): Long = db.withTransaction {
        val id = db.personajeDao().insert(p)
        db.caracteristicasDao().upsert(c.copy(personajeId = id))
        db.estadoDao().upsert(Estado(personajeId = id, pgActuales = pgMaximos, pgMaximos = pgMaximos))
        db.tesoroDao().upsert(tesoro.copy(personajeId = id))
        sincronizarHabilidades(id)
        id
    }

    suspend fun updatePersonaje(p: Personaje) = db.withTransaction {
        db.personajeDao().update(p)
        sincronizarHabilidades(p.id)
    }

    suspend fun deletePersonaje(p: Personaje) {
        db.personajeDao().delete(p.id)
        p.fotoPath?.let { File(it).delete() }
    }

    /**
     * Añade las habilidades de reglamento que faltan para la clase, la secundaria y la especie al nivel actual,
     * y quita las de reglamento que ya no corresponden (p. ej. al cambiar de clase).
     */
    suspend fun sincronizarHabilidades(pid: Long) {
        val p = db.personajeDao().getById(pid) ?: return
        val (sobran, nuevas) = habilidadesDeReglamento(p, db.habilidadDao().getAll(pid))
        sobran.forEach { db.habilidadDao().delete(it) }
        if (nuevas.isNotEmpty()) db.habilidadDao().insertAll(nuevas)
    }

    /** Sube (o fija) el nivel y suma los PG ganados a los máximos y a los actuales. */
    suspend fun subirNivel(pid: Long, nuevoNivel: Int, pgGanados: Int) = db.withTransaction {
        val p = db.personajeDao().getById(pid) ?: return@withTransaction
        db.personajeDao().update(p.copy(nivel = nuevoNivel))
        val e = db.estadoDao().get(pid) ?: Estado(pid)
        db.estadoDao().upsert(e.copy(pgMaximos = e.pgMaximos + pgGanados, pgActuales = e.pgActuales + pgGanados))
        sincronizarHabilidades(pid)
    }

    // ── Características y estado ──
    fun caracteristicas(pid: Long): Flow<Caracteristicas?> = db.caracteristicasDao().observe(pid)
    suspend fun upsertCaracteristicas(c: Caracteristicas) = db.caracteristicasDao().upsert(c)
    fun estado(pid: Long): Flow<Estado?> = db.estadoDao().observe(pid)
    suspend fun getEstado(pid: Long): Estado? = db.estadoDao().get(pid)
    suspend fun upsertEstado(e: Estado) = db.estadoDao().upsert(e)

    // ── Objetos ──
    fun objetos(pid: Long): Flow<List<Objeto>> = db.objetoDao().observe(pid)
    suspend fun insertObjeto(o: Objeto): Long = db.objetoDao().insert(o)
    suspend fun updateObjeto(o: Objeto) = db.objetoDao().update(o)

    suspend fun deleteObjeto(o: Objeto) = db.withTransaction {
        db.objetoDao().vaciarContenedor(o.id)
        db.objetoDao().delete(o)
    }

    /**
     * Añade un artículo del catálogo. Si [comprar], descuenta el precio de las monedas;
     * devuelve false si no hay dinero suficiente (y entonces no añade nada).
     */
    suspend fun anadirDeCatalogo(pid: Long, art: ArticuloDef, lotes: Int, comprar: Boolean): Boolean = db.withTransaction {
        if (comprar) {
            val t = db.tesoroDao().get(pid) ?: Tesoro(pid)
            val pagado = Monedas.pagar(t.bolsa(), art.precioMc * lotes) ?: return@withTransaction false
            db.tesoroDao().upsert(t.conBolsa(pagado))
        }
        db.objetoDao().insert(objetoDesde(pid, art, lotes))
        true
    }

    // ── Tesoro ──
    fun tesoro(pid: Long): Flow<Tesoro?> = db.tesoroDao().observe(pid)
    suspend fun upsertTesoro(t: Tesoro) = db.tesoroDao().upsert(t)

    // ── Habilidades, condiciones, compañía ──
    fun habilidades(pid: Long): Flow<List<Habilidad>> = db.habilidadDao().observe(pid)
    suspend fun insertHabilidad(h: Habilidad) = db.habilidadDao().insert(h)
    suspend fun updateHabilidad(h: Habilidad) = db.habilidadDao().update(h)

    /** Las de reglamento se ocultan (para que no vuelvan al subir de nivel); las propias se borran. */
    suspend fun deleteHabilidad(h: Habilidad) =
        if (h.origen == Habilidad.ORIGEN_PROPIA) db.habilidadDao().delete(h) else db.habilidadDao().update(h.copy(oculta = true))

    fun condiciones(pid: Long): Flow<List<Condicion>> = db.condicionDao().observe(pid)
    suspend fun insertCondicion(c: Condicion) = db.condicionDao().insert(c)
    suspend fun updateCondicion(c: Condicion) = db.condicionDao().update(c)
    suspend fun deleteCondicion(c: Condicion) = db.condicionDao().delete(c)

    fun companias(pid: Long): Flow<List<Compania>> = db.companiaDao().observe(pid)
    suspend fun insertCompania(c: Compania) = db.companiaDao().insert(c)
    suspend fun updateCompania(c: Compania) = db.companiaDao().update(c)

    suspend fun deleteCompania(c: Compania) = db.withTransaction {
        db.objetoDao().descargarCompania(c.id)
        db.companiaDao().delete(c)
    }

    // ── Conjuros ──
    fun conjuros(): Flow<List<Conjuro>> = db.conjuroDao().getAll()
    suspend fun countConjurosCatalogo(): Int = db.conjuroDao().countCatalogo()
    suspend fun insertConjuros(list: List<Conjuro>) = db.conjuroDao().insertAll(list)
    suspend fun insertConjuro(c: Conjuro): Long = db.conjuroDao().insert(c)
    fun conjurosDe(pid: Long): Flow<List<ConjuroConDetalle>> = db.conjuroDao().observeDePersonaje(pid)

    suspend fun aprenderConjuro(pid: Long, cid: Long, nivel: Int) =
        db.conjuroDao().insertDePersonaje(ConjuroPersonaje(pid, cid, nivel))

    suspend fun olvidarConjuro(pid: Long, cid: Long) = db.conjuroDao().deleteDePersonaje(pid, cid)
    suspend fun updateConjuroPersonaje(cp: ConjuroPersonaje) = db.conjuroDao().updateDePersonaje(cp)
    suspend fun descansar(pid: Long) = db.conjuroDao().descansar(pid)

    fun espaciosForzados(pid: Long): Flow<List<EspacioOverride>> = db.conjuroDao().observeEspacios(pid)
    suspend fun forzarEspacios(pid: Long, nivel: Int, total: Int?) =
        if (total == null) db.conjuroDao().deleteEspacio(pid, nivel) else db.conjuroDao().upsertEspacio(EspacioOverride(pid, nivel, total))

    /**
     * Columnas (con cabecera): nombre, clases, tl, componentes, alcance, duracion, ts, rc, descripcion.
     * "clases" usa el formato "mago=1;clerigo=2".
     */
    suspend fun importConjurosFromCsv(csvContent: String): Int {
        val conjuros = conjurosDesdeCsv(csvContent)
        if (conjuros.isNotEmpty()) db.conjuroDao().insertAll(conjuros)
        return conjuros.size
    }

    // ── Notas ──
    fun notas(pid: Long): Flow<List<Nota>> = db.notaDao().observe(pid)
    /** Las notas nuevas van arriba de la lista: antes de la de menor [Nota.orden]. */
    suspend fun insertNota(n: Nota): Long = db.withTransaction {
        db.notaDao().insert(n.copy(orden = (db.notaDao().ordenMinimo(n.personajeId) ?: 0) - 1))
    }
    suspend fun updateNota(n: Nota) = db.notaDao().update(n)

    /**
     * Guarda [n] por su [Nota.uid], sin cambiarla de sitio en la lista ni de carpeta. Si ya no está (se borró en otro dispositivo
     * mientras se escribía), vuelve a añadirla: no se pierde lo escrito.
     */
    suspend fun guardarNota(n: Nota) = db.withTransaction {
        val previa = db.notaDao().porUid(n.personajeId, n.uid)
        if (previa == null) insertNota(n.copy(id = 0)) else db.notaDao().update(n.copy(id = previa.id, orden = previa.orden, carpeta = previa.carpeta))
    }

    /** Pone al personaje en una campaña (o lo saca, con null): recibirá todas las imágenes que tenga. */
    suspend fun setMesa(pid: Long, mesa: String?) = db.personajeDao().setMesa(pid, mesa, 0)

    /** Guarda la nota de una imagen de la campaña, enviada en [creado]. False si ya se había recibido. */
    suspend fun recibirDeMesa(n: Nota, mesa: String, creado: Long): Boolean = db.withTransaction {
        val p = db.personajeDao().getById(n.personajeId)
        if (p == null || p.mesa != mesa || creado <= p.mesaHasta) return@withTransaction false
        val nueva = db.notaDao().porUid(n.personajeId, n.uid) == null
        if (nueva) insertNota(n)
        db.personajeDao().setMesa(p.id, mesa, creado)
        nueva
    }

    /** Hashes de las imágenes de todas las notas. */
    suspend fun imagenesEnUso(): Set<String> = db.notaDao().todasLasImagenes().flatMap(ImagenNota::leer).map { it.hash }.toSet()
    suspend fun deleteNota(id: Long) = db.notaDao().delete(id)

    /** Deja las notas en el orden de [ids] (las de un personaje, de arriba abajo). */
    suspend fun ordenarNotas(ids: List<Long>) = db.withTransaction {
        ids.forEachIndexed { i, id -> db.notaDao().setOrden(id, i) }
    }

    /** Pasa la nota [n] a la carpeta de uid [carpeta] (vacío: fuera de las carpetas), arriba del todo. */
    suspend fun moverNota(n: Nota, carpeta: String) = db.withTransaction {
        db.notaDao().mover(n.id, carpeta, (db.notaDao().ordenMinimo(n.personajeId) ?: 0) - 1)
    }

    /** Elimina una carpeta; las notas que tuviera quedan fuera de las carpetas. */
    suspend fun deleteCarpeta(c: Nota) = db.withTransaction {
        db.notaDao().vaciarCarpeta(c.personajeId, c.uid)
        db.notaDao().delete(c.id)
    }

    internal val database: AppDatabase get() = db

    companion object {
        fun objetoDesde(pid: Long, art: ArticuloDef, lotes: Int = 1) = objetoDeCatalogo(pid, art, lotes)
    }
}
