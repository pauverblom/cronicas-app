package io.github.pauverblom.cronicas.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Personaje::class,
        Caracteristicas::class,
        Estado::class,
        Objeto::class,
        Tesoro::class,
        Habilidad::class,
        Condicion::class,
        Compania::class,
        Conjuro::class,
        ConjuroPersonaje::class,
        EspacioOverride::class,
        Nota::class
    ],
    version = 11
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun personajeDao(): PersonajeDao
    abstract fun caracteristicasDao(): CaracteristicasDao
    abstract fun estadoDao(): EstadoDao
    abstract fun objetoDao(): ObjetoDao
    abstract fun tesoroDao(): TesoroDao
    abstract fun habilidadDao(): HabilidadDao
    abstract fun condicionDao(): CondicionDao
    abstract fun companiaDao(): CompaniaDao
    abstract fun conjuroDao(): ConjuroDao
    abstract fun notaDao(): NotaDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /** Conjuro guardado en un pergamino. */
        private val MIGRACION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE objeto ADD COLUMN conjuroId INTEGER")
            }
        }

        /** Daño atenuado y otros ataques, de la ficha impresa. */
        private val MIGRACION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE estado ADD COLUMN danoAtenuado INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE estado ADD COLUMN otrosAtaques TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Tema propio de cada ficha y los tres colores del retrato. */
        private val MIGRACION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE personaje ADD COLUMN colorRetratoMarco INTEGER")
                db.execSQL("ALTER TABLE personaje ADD COLUMN colorRetratoFondo INTEGER")
                db.execSQL("ALTER TABLE personaje ADD COLUMN tema TEXT")
                db.execSQL("ALTER TABLE personaje ADD COLUMN colorAcento INTEGER")
                db.execSQL("ALTER TABLE personaje ADD COLUMN colorMarco INTEGER")
                db.execSQL("ALTER TABLE personaje ADD COLUMN colorFondo INTEGER")
            }
        }

        /** Orden de las notas, que se cambia arrastrándolas. */
        private val MIGRACION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE nota ADD COLUMN orden INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Bonificadores a las características, con su motivo, en vez de modificadores fijados a mano. SQLite (hasta
         * Android 11) no sabe quitar columnas: se rehace la tabla. Los modificadores fijados se descartan.
         */
        private val MIGRACION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val comunes = "personajeId, fue, des, con, int_, sab, car, " +
                    "fuePrimaria, desPrimaria, conPrimaria, intPrimaria, sabPrimaria, carPrimaria"
                db.execSQL(
                    "CREATE TABLE caracteristicas_nueva (personajeId INTEGER NOT NULL, fue INTEGER NOT NULL, " +
                        "des INTEGER NOT NULL, con INTEGER NOT NULL, int_ INTEGER NOT NULL, sab INTEGER NOT NULL, " +
                        "car INTEGER NOT NULL, fuePrimaria INTEGER NOT NULL, desPrimaria INTEGER NOT NULL, " +
                        "conPrimaria INTEGER NOT NULL, intPrimaria INTEGER NOT NULL, sabPrimaria INTEGER NOT NULL, " +
                        "carPrimaria INTEGER NOT NULL, fueBonus INTEGER NOT NULL DEFAULT 0, " +
                        "desBonus INTEGER NOT NULL DEFAULT 0, conBonus INTEGER NOT NULL DEFAULT 0, " +
                        "intBonus INTEGER NOT NULL DEFAULT 0, sabBonus INTEGER NOT NULL DEFAULT 0, " +
                        "carBonus INTEGER NOT NULL DEFAULT 0, fueBonusNota TEXT NOT NULL DEFAULT '', " +
                        "desBonusNota TEXT NOT NULL DEFAULT '', conBonusNota TEXT NOT NULL DEFAULT '', " +
                        "intBonusNota TEXT NOT NULL DEFAULT '', sabBonusNota TEXT NOT NULL DEFAULT '', " +
                        "carBonusNota TEXT NOT NULL DEFAULT '', PRIMARY KEY(personajeId), " +
                        "FOREIGN KEY(personajeId) REFERENCES personaje(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("INSERT INTO caracteristicas_nueva ($comunes) SELECT $comunes FROM caracteristicas")
                db.execSQL("DROP TABLE caracteristicas")
                db.execSQL("ALTER TABLE caracteristicas_nueva RENAME TO caracteristicas")
            }
        }

        /** Notas escritas a mano y con imágenes, y la mesa de juego que las envía. */
        private val MIGRACION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE nota ADD COLUMN uid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE nota ADD COLUMN trazos TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE nota ADD COLUMN imagenes TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE personaje ADD COLUMN mesa TEXT")
                db.execSQL("ALTER TABLE personaje ADD COLUMN mesaHasta INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Carpetas de notas. */
        private val MIGRACION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE nota ADD COLUMN carpeta TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE nota ADD COLUMN esCarpeta INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                // La versión 4 rehace el esquema para la ficha de personaje: los datos de la 3 se descartan.
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "cronicas_marca.db"
                )
                    .addMigrations(
                        MIGRACION_4_5, MIGRACION_5_6, MIGRACION_6_7, MIGRACION_7_8, MIGRACION_8_9, MIGRACION_9_10, MIGRACION_10_11
                    )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
