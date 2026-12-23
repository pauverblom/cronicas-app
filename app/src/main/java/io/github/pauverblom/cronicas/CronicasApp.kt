package io.github.pauverblom.cronicas

import android.app.Application
import io.github.pauverblom.cronicas.data.Actualizador
import io.github.pauverblom.cronicas.data.AjustesRepository
import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.AppDatabase
import io.github.pauverblom.cronicas.data.AvisoActualizaciones
import io.github.pauverblom.cronicas.data.CampanasRepository
import io.github.pauverblom.cronicas.data.Repository
import io.github.pauverblom.cronicas.data.SeedData
import io.github.pauverblom.cronicas.data.mesa.GuardadoMesas
import io.github.pauverblom.cronicas.data.mesa.Mesas
import io.github.pauverblom.cronicas.data.mesa.NubeMesasFirestore
import io.github.pauverblom.cronicas.data.sync.Sincronizador
import io.github.pauverblom.cronicas.ui.foto.Retratos
import io.github.pauverblom.cronicas.ui.common.Ilustraciones
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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

    lateinit var mesas: Mesas
        private set

    lateinit var campanas: CampanasRepository
        private set

    lateinit var actualizador: Actualizador
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        repository = Repository(database)
        ajustes = AjustesRepository(this)
        campanas = CampanasRepository(this)
        Ilustraciones.cargar(assets)
        imagenes = AlmacenImagenes(File(filesDir, "imagenes"))
        sincronizador = Sincronizador(this, repository, Retratos.directorio(this), imagenes)
        sincronizador.iniciar()
        mesas = Mesas(repository, imagenes, NubeMesasFirestore(this), GuardadoMesas(this), sincronizador::ponerAlDia, appScope)
        mesas.iniciar()
        actualizador = Actualizador(this)
        appScope.launch {
            SeedData.seedIfEmpty(repository, assets)
        }
        actualizador.buscar()
        if (actualizador.disponible) AvisoActualizaciones.programar(this)
    }
}
