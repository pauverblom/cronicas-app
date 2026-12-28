package io.github.pauverblom.cronicas

import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import io.github.pauverblom.cronicas.data.AjustesApp
import io.github.pauverblom.cronicas.ui.AppNavigation
import io.github.pauverblom.cronicas.ui.hud.Noche
import io.github.pauverblom.cronicas.ui.campana.ImagenRecibidaHost
import io.github.pauverblom.cronicas.ui.cuenta.ConCuenta
import io.github.pauverblom.cronicas.ui.theme.CronicasMarcaTheme
import io.github.pauverblom.cronicas.ui.theme.esTemaOscuro

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val ajustesRepo = (application as CronicasApp).ajustes
        pedirPermisoNotificaciones()
        setContent {
            val ajustes by ajustesRepo.ajustes.collectAsState(initial = AjustesApp())
            val oscuro = esTemaOscuro(ajustes)
            // Iconos de la barra de estado claros u oscuros según el tema elegido, no el del sistema
            DisposableEffect(oscuro) {
                val estilo = if (oscuro) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = estilo, navigationBarStyle = estilo)
                onDispose {}
            }
            CronicasMarcaTheme(ajustes) {
                Noche {
                    // Tumbado, el agujero de la cámara y los botones de Android quedan a un lado: nada debajo de ellos
                    Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                        ConCuenta((application as CronicasApp).cuenta) { AppNavigation(ajustes) }
                    }
                }
                ImagenRecibidaHost((application as CronicasApp).campanas)
            }
        }
    }

    private val permisoNotificaciones = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    /**
     * Android 13+: pide una vez el permiso de notificaciones, para avisar de las versiones nuevas
     * (AvisoActualizaciones). Si se deniega no se vuelve a pedir; se puede activar en los ajustes del sistema.
     */
    private fun pedirPermisoNotificaciones() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (!(application as CronicasApp).actualizador.disponible) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val prefs = getSharedPreferences("actualizaciones", Context.MODE_PRIVATE)
        if (prefs.getBoolean(PERMISO_PEDIDO, false)) return
        prefs.edit().putBoolean(PERMISO_PEDIDO, true).apply()
        permisoNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private companion object {
        const val PERMISO_PEDIDO = "permiso_notificaciones_pedido"
    }
}
