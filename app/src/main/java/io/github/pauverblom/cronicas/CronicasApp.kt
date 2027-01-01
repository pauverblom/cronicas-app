package io.github.pauverblom.cronicas

import android.app.Application
import io.github.pauverblom.cronicas.data.Actualizador
import io.github.pauverblom.cronicas.data.AjustesRepository
import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.AppDatabase
import io.github.pauverblom.cronicas.data.AvisoActualizaciones
import io.github.pauverblom.cronicas.data.Copias
import io.github.pauverblom.cronicas.data.FichasLocalesRoom
import io.github.pauverblom.cronicas.data.GruposRepository
import io.github.pauverblom.cronicas.data.TextosEnArchivos
import io.github.pauverblom.cronicas.data.Repository
import io.github.pauverblom.cronicas.data.SeedData
import io.github.pauverblom.cronicas.data.campana.Campanas
import io.github.pauverblom.cronicas.data.campana.CampanasGuardadas
import io.github.pauverblom.cronicas.data.campana.NubeCampanasFirestore
import io.github.pauverblom.cronicas.data.cronica.Cronica
import io.github.pauverblom.cronicas.data.cronica.GuardadoCronica
import io.github.pauverblom.cronicas.data.cronica.NubeCronicaFirestore
import io.github.pauverblom.cronicas.data.cuenta.Cuenta
import io.github.pauverblom.cronicas.data.documento.AlmacenDocumentos
import io.github.pauverblom.cronicas.data.documento.Documentos
import io.github.pauverblom.cronicas.data.documento.NubeDocumentosFirestore
import io.github.pauverblom.cronicas.data.documento.SincronizadorDocumentos
import io.github.pauverblom.cronicas.data.cuenta.NubeCuentaFirebase
import io.github.pauverblom.cronicas.data.sync.Sincronizador
import io.github.pauverblom.cronicas.ui.foto.Retratos
import io.github.pauverblom.cronicas.ui.common.Ilustraciones
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

class CronicasApp : Application() {

    lateinit var database: AppDatabase
        private set

    lateinit var repository: Repository
        private set

    lateinit var ajustes: AjustesRepository
        private set

    lateinit var sincronizador: Sincronizador
        private set

    lateinit var imagenes: AlmacenImagenes
        private set

    lateinit var copias: Copias
        private set

    lateinit var campanas: Campanas
        private set

    lateinit var cuenta: Cuenta
        private set

    lateinit var almacenDocumentos: AlmacenDocumentos
        private set

    lateinit var sincronizadorDocumentos: SincronizadorDocumentos
        private set

    val cronica by lazy {
        val prefs = getSharedPreferences("cronica", MODE_PRIVATE)
        Cronica(object : GuardadoCronica {
            override fun leer() = prefs.getString("diario", null)
            override fun escribir(json: String) = prefs.edit().putString("diario", json).apply()
        }, NubeCronicaFirestore(this), cuenta.sesion, MainScope()).apply { iniciar() }
    }

    lateinit var grupos: GruposRepository
        private set

    lateinit var actualizador: Actualizador
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        repository = Repository(database)
        ajustes = AjustesRepository(this)
        grupos = GruposRepository(this)
        Ilustraciones.cargar(assets)
        imagenes = AlmacenImagenes(File(filesDir, "imagenes"))
        val locales = FichasLocalesRoom(repository, Retratos.directorio(this))
        // Fuera de la copia de Google, que tiene un límite de tamaño para toda la app
        val textos = TextosEnArchivos(File(noBackupFilesDir, "fichas"))
        copias = Copias(textos, locales, appScope, System::currentTimeMillis)
        sincronizador = Sincronizador(this, locales, textos, copias, imagenes)
        sincronizador.iniciar()
        almacenDocumentos = AlmacenDocumentos(this, File(filesDir, "documentos"))
        val documentos = Documentos(almacenDocumentos)
        campanas = Campanas(repository, imagenes, NubeCampanasFirestore(this), sincronizador, CampanasGuardadas(this), appScope) {
            documentos.imagenesEnUso() + copias.imagenesEnUso()
        }
        copias.ajeno = campanas::esCopia
        copias.iniciar()
        campanas.iniciar()
        val nubeCuenta = NubeCuentaFirebase(this)
        sincronizadorDocumentos = SincronizadorDocumentos(
            documentos, almacenDocumentos, NubeDocumentosFirestore(this, almacenDocumentos), imagenes, nubeCuenta.sesion, appScope
        )
        cuenta = Cuenta(repository, nubeCuenta, sincronizador, campanas, appScope, sincronizadorDocumentos, copias)
        sincronizadorDocumentos.iniciar()
        cuenta.iniciar()
        actualizador = Actualizador(this)
        appScope.launch {
            SeedData.seedIfEmpty(repository, assets)
        }
        actualizador.buscar()
        if (actualizador.disponible) AvisoActualizaciones.programar(this)
    }
}
