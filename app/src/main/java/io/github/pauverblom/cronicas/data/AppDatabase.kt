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
    version = 8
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

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                // La versión 4 rehace el esquema para la ficha de personaje: los datos de la 3 se descartan.
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "cronicas_marca.db"
                )
                    .addMigrations(MIGRACION_4_5, MIGRACION_5_6, MIGRACION_6_7, MIGRACION_7_8)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
