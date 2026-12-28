package io.github.pauverblom.cronicas.ui.cuenta

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import io.github.pauverblom.cronicas.data.cuenta.Cuenta
import io.github.pauverblom.cronicas.data.cuenta.EntradaCancelada
import io.github.pauverblom.cronicas.data.cuenta.NubeCuentaFirebase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch

/** Devuelve la función que abre la ventana de Google para entrar. [alAcabar] recibe el error, o null si ha ido bien. */
@Composable
fun rememberEntrarConGoogle(cuenta: Cuenta, alAcabar: (Throwable?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fin by rememberUpdatedState(alAcabar)
    return {
        scope.launch {
            val error = try {
                (cuenta.nube as NubeCuentaFirebase).entrar(pedirToken(context))
                null
            } catch (e: GetCredentialCancellationException) {
                EntradaCancelada()
            } catch (e: NoCredentialException) {
                IllegalStateException("No hay ninguna cuenta de Google en este dispositivo. Añádela en los ajustes del sistema.")
            } catch (e: TimeoutCancellationException) {
                e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Cuenta", "No se pudo entrar", e)
                e
            }
            fin(error)
        }
    }
}

/** [context] tiene que ser el de la actividad. */
private suspend fun pedirToken(context: Context): String {
    val opcion = GetSignInWithGoogleOption.Builder(idClienteWeb(context)).build()
    val credencial = CredentialManager.create(context)
        .getCredential(context, GetCredentialRequest.Builder().addCredentialOption(opcion).build())
        .credential
    return GoogleIdTokenCredential.createFrom(credencial.data).idToken
}

/**
 * El id con el que Google da el token para Firebase. Lo genera google-services.json si se descargó con Google ya
 * activado; con uno anterior falta, y sirve el de siempre, que es público (va dentro de cada APK).
 */
private fun idClienteWeb(context: Context): String {
    val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    return if (id != 0) context.getString(id) else ID_CLIENTE_WEB
}

private const val ID_CLIENTE_WEB = "386090814317-nrcekecvgacqje9fol67fllst51ajd7g.apps.googleusercontent.com"
