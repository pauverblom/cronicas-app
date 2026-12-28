package io.github.pauverblom.cronicas.ui.cuenta

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import io.github.pauverblom.cronicas.data.cuenta.Cuenta
import io.github.pauverblom.cronicas.data.cuenta.EntradaCancelada
import io.github.pauverblom.cronicas.web.Nube
import kotlinx.coroutines.launch

/** Devuelve la función que abre la ventana de Google para entrar. [alAcabar] recibe el error, o null si ha ido bien. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun rememberEntrarConGoogle(cuenta: Cuenta, alAcabar: (Throwable?) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val fin by rememberUpdatedState(alAcabar)
    return {
        val esperar = Nube.entrar()
        scope.launch {
            fin(
                when (val codigo = esperar()) {
                    null -> null
                    "auth/popup-closed-by-user", "auth/cancelled-popup-request", "auth/user-cancelled" -> EntradaCancelada()
                    "auth/popup-blocked" -> IllegalStateException("El navegador ha bloqueado la ventana de Google. Permite las ventanas emergentes de esta página.")
                    else -> RuntimeException(codigo)
                }
            )
        }
    }
}
