package io.github.pauverblom.cronicas.ui

import io.github.pauverblom.cronicas.ui.hud.Pantallas
import io.github.pauverblom.cronicas.ui.hud.ConTransicion
import io.github.pauverblom.cronicas.ui.common.animacionesActivas
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.pauverblom.cronicas.data.AjustesApp
import io.github.pauverblom.cronicas.ui.ajustes.AjustesScreen
import io.github.pauverblom.cronicas.ui.hoja.HojaScreen
import io.github.pauverblom.cronicas.ui.home.HomeScreen
import io.github.pauverblom.cronicas.ui.mesa.MesasScreen
import io.github.pauverblom.cronicas.ui.wizard.WizardScreen
import kotlinx.serialization.Serializable

@Serializable
object RutaHome

@Serializable
object RutaWizard

@Serializable
object RutaAjustes

@Serializable
object RutaMesas

@Serializable
data class RutaHoja(val personajeId: Long)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppNavigation(ajustes: AjustesApp) {
    val nav = rememberNavController()
    val anima = animacionesActivas()
    SharedTransitionLayout {
        NavHost(
            navController = nav,
            startDestination = RutaHome,
            enterTransition = { Pantallas.entrar(anima) },
            exitTransition = { Pantallas.salir(anima) },
            popEnterTransition = { Pantallas.volver(anima) },
            popExitTransition = { Pantallas.cerrar(anima) }
        ) {
            composable<RutaHome> {
                ConTransicion(this@SharedTransitionLayout, this) {
                    HomeScreen(
                        onAbrir = { nav.navigate(RutaHoja(it)) },
                        onNuevo = { nav.navigate(RutaWizard) },
                        onAjustes = { nav.navigate(RutaAjustes) },
                        onMesas = { nav.navigate(RutaMesas) },
                        ajustes = ajustes
                    )
                }
            }
            composable<RutaWizard> {
                WizardScreen(
                    onCancelar = { nav.popBackStack() },
                    onCreado = { id ->
                        nav.navigate(RutaHoja(id)) { popUpTo(RutaHome) }
                    }
                )
            }
            composable<RutaAjustes> {
                AjustesScreen(onVolver = { nav.popBackStack() })
            }
            composable<RutaMesas> {
                MesasScreen(onVolver = { nav.popBackStack() })
            }
            composable<RutaHoja> {
                ConTransicion(this@SharedTransitionLayout, this) {
                    HojaScreen(ajustes = ajustes, onVolver = { nav.popBackStack() })
                }
            }
        }
    }
}
