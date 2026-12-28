package io.github.pauverblom.cronicas.data

import android.app.Application
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** Abre con [AppDatabase.getInstance] una base de datos de versiones anteriores, creada con su esquema exportado. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class MigracionTest {

    private val ctx = ApplicationProvider.getApplicationContext<Application>()

    /** Cada prueba abre su base de datos: sin esto, la segunda recibiría la de la primera, ya cerrada. */
    @Before
    fun olvidarInstancia() {
        AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, null)
        ctx.deleteDatabase("cronicas_marca.db")
    }

    /** Crea «cronicas_marca.db» en la [version] dada con las tablas de su esquema y deja que [rellenar] la llene. */
    private fun crearVersion(version: Int, rellenar: (SupportSQLiteDatabase, Esquema) -> Unit) {
        val esquema = Esquema(File("schemas/io.github.pauverblom.cronicas.data.AppDatabase/$version.json"))
        val config = SupportSQLiteOpenHelper.Configuration.builder(ctx)
            .name("cronicas_marca.db")
            .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    esquema.sentencias.forEach(db::execSQL)
                    rellenar(db, esquema)
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        FrameworkSQLiteOpenHelperFactory().create(config).run {
            writableDatabase
            close()
        }
    }

    @Test
    fun deLaOchoQuitaLosModificadoresFijadosYConservaLasPuntuaciones() = runBlocking {
        crearVersion(8) { db, esquema ->
            db.execSQL(esquema.insertMinimo("personaje", mapOf("id" to "1", "nombre" to "'Ghitano'")))
            db.execSQL(
                "INSERT INTO caracteristicas (personajeId, fue, des, con, int_, sab, car, fuePrimaria, desPrimaria, " +
                    "conPrimaria, intPrimaria, sabPrimaria, carPrimaria, fueOverrideMod) " +
                    "VALUES (1, 15, 12, 9, 10, 13, 8, 1, 0, 0, 0, 0, 0, 3)"
            )
        }

        val db = AppDatabase.getInstance(ctx)
        try {
            val c = db.caracteristicasDao().get(1)!!
            assertEquals(Caracteristicas(1, fue = 15, des = 12, con = 9, int_ = 10, sab = 13, car = 8, fuePrimaria = true), c)
            assertEquals("Ghitano", db.personajeDao().getById(1)?.nombre)
        } finally {
            db.close()
        }
    }

    @Test
    fun deLaNueveConservaLasNotas() = runBlocking {
        crearVersion(9) { db, esquema ->
            db.execSQL(esquema.insertMinimo("personaje", mapOf("id" to "1", "nombre" to "'Ghitano'")))
            db.execSQL(esquema.insertMinimo("nota", mapOf("id" to "3", "personajeId" to "1", "titulo" to "'Pista'", "timestamp" to "7")))
        }

        val db = AppDatabase.getInstance(ctx)
        try {
            assertEquals(listOf(Nota(id = 3, personajeId = 1, titulo = "Pista", timestamp = 7)), db.notaDao().getAll(1))
            assertEquals(null, db.personajeDao().getById(1)?.mesa)
        } finally {
            db.close()
        }
    }

    @Test
    fun deLaDiezLasNotasQuedanFueraDeLasCarpetas() = runBlocking {
        crearVersion(10) { db, esquema ->
            db.execSQL(esquema.insertMinimo("personaje", mapOf("id" to "1", "nombre" to "'Ghitano'")))
            db.execSQL(esquema.insertMinimo("nota", mapOf("id" to "3", "personajeId" to "1", "titulo" to "'Pista'", "timestamp" to "7", "uid" to "'a1'", "orden" to "2")))
        }

        val db = AppDatabase.getInstance(ctx)
        try {
            assertEquals(listOf(Nota(id = 3, personajeId = 1, titulo = "Pista", timestamp = 7, uid = "a1", orden = 2)), db.notaDao().getAll(1))
        } finally {
            db.close()
        }
    }

    /** Las sentencias de un esquema exportado por Room (app/schemas). */
    private class Esquema(archivo: File) {
        private val bd = Json.parseToJsonElement(archivo.readText()).jsonObject.getValue("database").jsonObject
        private val entidades = bd.getValue("entities").jsonArray.map { it.jsonObject }

        val sentencias: List<String> = entidades.flatMap { e ->
            val tabla = e.getValue("tableName").jsonPrimitive.content
            val indices = e["indices"]?.jsonArray.orEmpty().map { it.jsonObject.getValue("createSql").jsonPrimitive.content }
            (listOf(e.getValue("createSql").jsonPrimitive.content) + indices).map { it.replace("\${TABLE_NAME}", tabla) }
        } + bd.getValue("setupQueries").jsonArray.map { it.jsonPrimitive.content }

        /** INSERT con [valores] y un valor vacío para cada columna obligatoria sin valor por defecto. */
        fun insertMinimo(tabla: String, valores: Map<String, String>): String {
            val campos = entidades.first { it.getValue("tableName").jsonPrimitive.content == tabla }.getValue("fields").jsonArray
            val todos = valores.toMutableMap()
            campos.map { it.jsonObject }.forEach { f ->
                val columna = f.getValue("columnName").jsonPrimitive.content
                val obligatoria = f["notNull"]?.jsonPrimitive?.boolean == true && "defaultValue" !in f
                if (obligatoria && columna !in todos) {
                    todos[columna] = if (f.getValue("affinity").jsonPrimitive.content == "TEXT") "''" else "0"
                }
            }
            return "INSERT INTO $tabla (${todos.keys.joinToString()}) VALUES (${todos.values.joinToString()})"
        }
    }
}
