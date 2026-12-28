package io.github.pauverblom.cronicas.ui.cuenta

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.pauverblom.cronicas.data.cuenta.Cuenta
import io.github.pauverblom.cronicas.data.cuenta.EntradaCancelada
import io.github.pauverblom.cronicas.data.cuenta.Sesion
import io.github.pauverblom.cronicas.ui.common.ConfirmarDialog
import io.github.pauverblom.cronicas.ui.hud.Boton
import io.github.pauverblom.cronicas.ui.hud.Cabecera
import io.github.pauverblom.cronicas.ui.hud.Cargando
import io.github.pauverblom.cronicas.ui.hud.EstadoVacio
import io.github.pauverblom.cronicas.ui.hud.TituloPantalla
import io.github.pauverblom.cronicas.ui.hud.Variante
import io.github.pauverblom.cronicas.ui.hud.Ventana
import io.github.pauverblom.cronicas.ui.theme.Marca
import io.github.pauverblom.cronicas.ui.theme.Tipos
import kotlinx.coroutines.launch

/** Enseña [contenido] cuando se ha entrado con una cuenta, o si esta compilación no tiene cuentas. */
@Composable
fun ConCuenta(cuenta: Cuenta, contenido: @Composable () -> Unit) {
    val sesion by cuenta.sesion.collectAsState()
    when {
        !cuenta.disponible || sesion is Sesion.Dentro -> contenido()
        sesion is Sesion.Cargando -> Cargando()
        else -> EntrarScreen(cuenta)
    }
}

@Composable
private fun EntrarScreen(cuenta: Cuenta) {
    val c = Marca.colores
    val sinCuenta by cuenta.sinCuenta.collectAsState(0)
    var entrando by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val entrar = rememberEntrarConGoogle(cuenta) { e ->
        entrando = false
        error = when (e) {
            null, is EntradaCancelada -> null
            is IllegalStateException -> e.message
            else -> "No se pudo entrar. ¿Hay conexión a internet?"
        }
    }
    Column(Modifier.fillMaxSize()) {
        Cabecera { TituloPantalla("Crónicas de la Marca") }
        Box(Modifier.fillMaxSize().navigationBarsPadding().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
            EstadoVacio(
                "Entra en la Marca",
                "Con tu cuenta de Google tendrás tus personajes y tus campañas en todos tus dispositivos."
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Boton(
                        if (entrando) "Entrando…" else "Entrar con Google",
                        { entrando = true; error = null; entrar() },
                        variante = Variante.DORADO,
                        activo = !entrando
                    )
                    val aviso = when (sinCuenta) {
                        0 -> null
                        1 -> "El personaje de este dispositivo pasará a tu cuenta."
                        else -> "Los $sinCuenta personajes de este dispositivo pasarán a tu cuenta."
                    }
                    Text(
                        error ?: aviso ?: "Solo hace falta conexión la primera vez.",
                        Modifier.widthIn(max = 320.dp),
                        style = Tipos.uiSm,
                        color = if (error != null) c.sangre else c.tintaSuave,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/** La cuenta en los ajustes, para saber cuál es y cerrar la sesión. */
@Composable
fun VentanaCuenta(cuenta: Cuenta, modifier: Modifier = Modifier) {
    val usuario = (cuenta.sesion.collectAsState().value as? Sesion.Dentro)?.usuario ?: return
    val c = Marca.colores
    val scope = rememberCoroutineScope()
    var confirmando by remember { mutableStateOf(false) }
    var saliendo by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    Ventana("Cuenta", modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column {
                if (usuario.nombre.isNotBlank()) Text(usuario.nombre, style = Tipos.ui, color = c.tinta)
                Text(usuario.correo, style = Tipos.uiSm, color = c.tintaSuave)
            }
            Text("Tus personajes y tus campañas están en todos los dispositivos en los que entres con esta cuenta.", style = Tipos.cuerpoSm, color = c.tintaSuave)
            if (error) {
                Text(
                    "No se ha cerrado la sesión: queda algo por subir y no se ha podido. Inténtalo con conexión a internet.",
                    style = Tipos.uiSm, color = c.sangre
                )
            }
            Boton(
                if (saliendo) "Cerrando sesión…" else "Cerrar sesión",
                { confirmando = true },
                Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
                activo = !saliendo
            )
        }
    }
    if (confirmando) {
        ConfirmarDialog(
            titulo = "Cerrar sesión",
            texto = "Tus personajes dejarán de estar en este dispositivo. Siguen en tu cuenta: volverán cuando entres otra vez.",
            confirmar = "Salir",
            destructivo = false,
            onDismiss = { confirmando = false },
            onConfirm = {
                saliendo = true
                error = false
                scope.launch {
                    error = runCatching { cuenta.salir() }.isFailure
                    saliendo = false
                }
            }
        )
    }
}
