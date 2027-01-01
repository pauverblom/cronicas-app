package io.github.pauverblom.cronicas.data

import androidx.room.InvalidationTracker
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

class FichasLocalesRoom(private val repo: Repository, private val dirRetratos: File) : FichasLocales {
    private val db get() = repo.database

    override val cambios: Flow<Unit> = callbackFlow {
        val observador = object : InvalidationTracker.Observer(TABLAS) {
            override fun onInvalidated(tables: Set<String>) {
                trySend(Unit)
            }
        }
        db.invalidationTracker.addObserver(observador)
        awaitClose { db.invalidationTracker.removeObserver(observador) }
    }.conflate()

    override suspend fun ids(): List<Long> = repo.resumenes().first().map { it.personaje.id }

    override suspend fun leer(pid: Long): PersonajeExportado? = db.withTransaction {
        if (repo.getPersonaje(pid) == null) null else Backup.instantanea(repo, pid, conRetrato = false)
    }

    override suspend fun cambiar(pid: Long, f: (PersonajeExportado) -> PersonajeExportado?) = db.withTransaction {
        val e = leer(pid)?.let(f) ?: return@withTransaction
        Backup.escribir(db, e.copy(retratoBase64 = null), sobre = pid, dirRetratos)
        Unit
    }

    override suspend fun crear(e: PersonajeExportado): Long = Backup.escribir(db, e, sobre = null, dirRetratos)

    override suspend fun borrar(pid: Long) {
        repo.getPersonaje(pid)?.let { repo.deletePersonaje(it) }
    }

    override suspend fun asentar() = true

    override suspend fun retrato(pid: Long): ByteArray? = withContext(Dispatchers.IO) {
        repo.getPersonaje(pid)?.fotoPath?.let(::File)?.takeIf { it.exists() }?.readBytes()
    }

    override suspend fun ponerRetrato(pid: Long, bytes: ByteArray?) = withContext(Dispatchers.IO) {
        val f = bytes?.let { File(dirRetratos.apply { mkdirs() }, "retrato_${pid}_${System.currentTimeMillis()}.jpg").apply { writeBytes(it) } }
        val anterior = db.withTransaction {
            val p = db.personajeDao().getById(pid) ?: return@withTransaction null
            db.personajeDao().update(p.copy(fotoPath = f?.absolutePath))
            p.fotoPath
        }
        anterior?.let(::File)?.takeIf { it.absolutePath != f?.absolutePath }?.delete()
        Unit
    }

    private companion object {
        val TABLAS = arrayOf(
            "personaje", "caracteristicas", "estado", "objeto", "tesoro", "habilidad",
            "condicion", "compania", "conjuro_personaje", "espacio_override", "nota"
        )
    }
}

/** Cada texto en un archivo de [dir]. */
class TextosEnArchivos(private val dir: File) : GuardadoTextos {
    override suspend fun leer(clave: String): String? = withContext(Dispatchers.IO) { File(dir, clave).takeIf { it.exists() }?.readText() }

    override suspend fun escribir(clave: String, texto: String) = withContext(Dispatchers.IO) {
        dir.mkdirs()
        // Primero con otro nombre: un corte a medias no estropea lo que había
        val temporal = File(dir, "$clave.tmp")
        temporal.writeText(texto)
        check(temporal.renameTo(File(dir, clave))) { "No se ha podido guardar $clave" }
    }

    override suspend fun borrar(clave: String): Unit = withContext(Dispatchers.IO) { File(dir, clave).delete() }

    override suspend fun claves(): Set<String> = withContext(Dispatchers.IO) { dir.list().orEmpty().filter { !it.endsWith(".tmp") }.toSet() }
}
