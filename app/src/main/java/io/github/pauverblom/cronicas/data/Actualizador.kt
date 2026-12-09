package io.github.pauverblom.cronicas.data

import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import io.github.pauverblom.cronicas.CronicasApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

/**
 * Busca en GitHub la última versión publicada y, si es más nueva que la instalada, la descarga y se la pasa al
 * instalador del sistema, que pide confirmación (y, la primera vez, permiso para instalar apps de esta fuente).
 * Solo se puede instalar encima si el APK está firmado con la misma clave que la app instalada.
 *
 * Las compilaciones de depuración son otra app (.debug) y no se actualizan así: [disponible] es falso.
 */
class Actualizador(private val app: Application) {

    /** Falso en las compilaciones de depuración (y en la web). */
    val disponible: Boolean = app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0

    private val paquete = app.packageManager.getPackageInfo(app.packageName, 0)
    val versionInstalada: String = paquete.versionName ?: "?"
    private val codigoInstalado = PackageInfoCompat.getLongVersionCode(paquete)

    private val prefs = app.getSharedPreferences("actualizaciones", Context.MODE_PRIVATE)

    private val _estado = MutableStateFlow<EstadoActualizacion>(EstadoActualizacion.Desconocido)
    val estado: StateFlow<EstadoActualizacion> = _estado.asStateFlow()

    /** La versión cuyo aviso en la pantalla de inicio se ha cerrado («Ahora no»). */
    private val _descartada = MutableStateFlow(prefs.getString(DESCARTADA, null))
    val descartada: StateFlow<String?> = _descartada.asStateFlow()

    /** La ventana de confirmación del sistema, por si no se pudo abrir sola (la app estaba en segundo plano). */
    private var confirmacion: Intent? = null

    /** De la app, no de una pantalla: la descarga sigue aunque se salga de Ajustes. */
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Comprueba si hay una versión nueva (con [forzar], aunque se haya comprobado hace poco). */
    fun buscar(forzar: Boolean = false) {
        alcance.launch { comprobar(forzar) }
    }

    /** Descarga e instala [v]. */
    fun actualizar(v: VersionPublicada) {
        alcance.launch { instalar(v) }
    }

    /**
     * Mira si hay una versión nueva. Sin [forzar], usa lo último que se supo si es de hace menos de
     * [CADA_CUANTO] y, sin conexión, deja el estado como estaba.
     */
    private suspend fun comprobar(forzar: Boolean, avisarFallo: Boolean = forzar) {
        if (!disponible) return
        when (_estado.value) {
            is EstadoActualizacion.Comprobando, is EstadoActualizacion.Descargando, is EstadoActualizacion.Confirmando -> return
            else -> Unit
        }
        val ultima = prefs.getLong(COMPROBADO, 0)
        if (!forzar && System.currentTimeMillis() - ultima < CADA_CUANTO) {
            val guardada = prefs.getString(VERSION, null)?.let { runCatching { json.decodeFromString(VersionPublicada.serializer(), it) }.getOrNull() }
            _estado.value = resultado(guardada)
            return
        }
        val antes = _estado.value
        _estado.value = EstadoActualizacion.Comprobando
        val v = runCatching { withContext(Dispatchers.IO) { ultimaPublicada() } }.getOrElse {
            _estado.value = if (avisarFallo) EstadoActualizacion.Fallo("No se pudo comprobar. ¿Hay conexión?", null) else antes
            return
        }
        prefs.edit()
            .putLong(COMPROBADO, System.currentTimeMillis())
            .putString(VERSION, v?.let { json.encodeToString(VersionPublicada.serializer(), it) })
            .apply()
        _estado.value = resultado(v)
    }

    /**
     * Para la notificación en segundo plano ([AvisoActualizaciones]): comprueba ya y devuelve la versión nueva si
     * aún no se ha avisado de ella, una sola vez por versión. Sin conexión, o sin nada nuevo, null.
     */
    suspend fun nuevaSinAvisar(): VersionPublicada? {
        comprobar(forzar = true, avisarFallo = false)
        val v = (_estado.value as? EstadoActualizacion.Disponible)?.version ?: return null
        if (prefs.getString(AVISADA, null) == v.nombre) return null
        prefs.edit().putString(AVISADA, v.nombre).apply()
        return v
    }

    private fun resultado(v: VersionPublicada?) =
        if (v != null && v.codigo > codigoInstalado) EstadoActualizacion.Disponible(v) else EstadoActualizacion.AlDia

    /** Oculta el aviso de la pantalla de inicio para esta versión (en Ajustes se sigue ofreciendo). */
    fun descartar(v: VersionPublicada) {
        prefs.edit().putString(DESCARTADA, v.nombre).apply()
        _descartada.value = v.nombre
    }

    /** Descarga [v] directamente en una sesión del instalador del sistema y la entrega para confirmarla. */
    private suspend fun instalar(v: VersionPublicada) {
        if (!disponible) return
        if (_estado.value is EstadoActualizacion.Descargando) return
        _estado.value = EstadoActualizacion.Descargando(v, null)
        val instalador = app.packageManager.packageInstaller
        var sesion = -1
        try {
            withContext(Dispatchers.IO) {
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(app.packageName)
                    if (v.tamano > 0) setSize(v.tamano)
                    // Desde la segunda actualización hecha aquí (Android 12+), sin confirmar; si no se puede, la pide
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                    }
                }
                sesion = instalador.createSession(params)
                instalador.openSession(sesion).use { s ->
                    descargar(v, s)
                    val intent = Intent(app, ReceptorInstalacion::class.java).setPackage(app.packageName)
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                    // Antes de entregarla: la respuesta del sistema puede llegar en cualquier momento
                    _estado.value = EstadoActualizacion.Confirmando(v)
                    s.commit(PendingIntent.getBroadcast(app, sesion, intent, flags).intentSender)
                }
            }
        } catch (e: Exception) {
            if (sesion != -1) runCatching { instalador.abandonSession(sesion) }
            _estado.value = EstadoActualizacion.Fallo("No se pudo descargar la actualización. ¿Hay conexión?", v)
        }
    }

    private fun descargar(v: VersionPublicada, s: PackageInstaller.Session) {
        val conexion = abrir(v.urlApk, "application/octet-stream")
        try {
            if (conexion.responseCode != HttpURLConnection.HTTP_OK) error("HTTP ${conexion.responseCode}")
            val total = conexion.contentLengthLong.takeIf { it > 0 } ?: v.tamano.takeIf { it > 0 }
            s.openWrite("cronicas.apk", 0, total ?: -1).use { salida ->
                conexion.inputStream.use { entrada ->
                    val buffer = ByteArray(64 * 1024)
                    var leidos = 0L
                    var ultimoAviso = 0f
                    while (true) {
                        val n = entrada.read(buffer)
                        if (n < 0) break
                        salida.write(buffer, 0, n)
                        leidos += n
                        if (total != null) {
                            val p = (leidos.toFloat() / total).coerceAtMost(1f)
                            if (p - ultimoAviso >= 0.01f || p == 1f) {
                                ultimoAviso = p
                                _estado.value = EstadoActualizacion.Descargando(v, p)
                            }
                        }
                    }
                }
                s.fsync(salida)
            }
        } finally {
            conexion.disconnect()
        }
    }

    /** Abre de nuevo la ventana de confirmación del sistema, si quedó pendiente. */
    fun confirmar() {
        val i = confirmacion ?: return
        runCatching { app.startActivity(Intent(i).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Lo que responde el instalador del sistema (ver [ReceptorInstalacion]). */
    internal fun respuesta(estado: Int, mensaje: String?, confirmar: Intent?) {
        val v = (_estado.value as? EstadoActualizacion.Confirmando)?.version
            ?: (_estado.value as? EstadoActualizacion.Descargando)?.version
        when (estado) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                confirmacion = confirmar
                confirmar()
            }
            // La app se sustituye y se cierra: no hay nada más que hacer
            PackageInstaller.STATUS_SUCCESS -> confirmacion = null
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                confirmacion = null
                _estado.value = v?.let { EstadoActualizacion.Disponible(it) } ?: EstadoActualizacion.Desconocido
            }
            else -> {
                confirmacion = null
                _estado.value = EstadoActualizacion.Fallo(mensajeDeFallo(estado, mensaje), v)
            }
        }
    }

    private fun mensajeDeFallo(estado: Int, mensaje: String?): String = when (estado) {
        PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
            "No se pudo instalar: la app instalada no está firmada con la clave de las versiones publicadas."
        PackageInstaller.STATUS_FAILURE_STORAGE -> "No se pudo instalar: no hay espacio suficiente."
        PackageInstaller.STATUS_FAILURE_BLOCKED -> "El sistema ha bloqueado la instalación."
        else -> "No se pudo instalar la actualización" + (mensaje?.let { " ($it)" } ?: "") + "."
    }

    private fun ultimaPublicada(): VersionPublicada? {
        val conexion = abrir(API_ULTIMA, "application/vnd.github+json")
        try {
            when (conexion.responseCode) {
                HttpURLConnection.HTTP_OK -> Unit
                HttpURLConnection.HTTP_NOT_FOUND -> return null // aún no hay ninguna publicada
                else -> error("HTTP ${conexion.responseCode}")
            }
            val r = json.decodeFromString(PublicacionGitHub.serializer(), conexion.inputStream.bufferedReader().use { it.readText() })
            if (r.draft || r.prerelease) return null
            val codigo = Versiones.codigo(r.tag) ?: return null
            val apk = r.assets.firstOrNull { it.name.endsWith(".apk") } ?: return null
            return VersionPublicada(r.tag.removePrefix("v"), codigo, Versiones.notasEnTexto(r.body.orEmpty()), apk.url, apk.size)
        } finally {
            conexion.disconnect()
        }
    }

    private fun abrir(url: String, accept: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", accept)
            setRequestProperty("User-Agent", "CronicasMarca/$versionInstalada (Android)")
        }

    @Serializable
    private class PublicacionGitHub(
        @SerialName("tag_name") val tag: String,
        val body: String? = null,
        val draft: Boolean = false,
        val prerelease: Boolean = false,
        val assets: List<Adjunto> = emptyList()
    )

    @Serializable
    private class Adjunto(val name: String, @SerialName("browser_download_url") val url: String, val size: Long = 0)

    companion object {
        private const val API_ULTIMA = "https://api.github.com/repos/pauverblom/cronicas-app/releases/latest"
        private const val CADA_CUANTO = 6 * 60 * 60 * 1000L
        private const val COMPROBADO = "comprobado"
        private const val VERSION = "version"
        private const val DESCARTADA = "descartada"
        private const val AVISADA = "avisada"
        private val json = Json { ignoreUnknownKeys = true }
    }
}

/** Recibe del instalador del sistema cómo va la instalación de una actualización. */
class ReceptorInstalacion : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? CronicasApp ?: return
        app.actualizador.respuesta(
            intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE),
            intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE),
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
        )
    }
}
