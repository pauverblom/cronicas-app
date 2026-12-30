package io.github.pauverblom.cronicas.ui

import io.github.pauverblom.cronicas.ui.hud.Pantallas
import io.github.pauverblom.cronicas.ui.hud.ConTransicion
import io.github.pauverblom.cronicas.ui.common.animacionesActivas
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.runtime.Composable
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.pauverblom.cronicas.CronicasApp
import io.github.pauverblom.cronicas.data.AjustesApp
import io.github.pauverblom.cronicas.ui.ajustes.AjustesScreen
import io.github.pauverblom.cronicas.ui.ajustes.AjustesViewModel
import io.github.pauverblom.cronicas.ui.hoja.HojaScreen
import io.github.pauverblom.cronicas.ui.hoja.HojaViewModel
import io.github.pauverblom.cronicas.ui.home.HomeScreen
import io.github.pauverblom.cronicas.ui.home.HomeViewModel
import io.github.pauverblom.cronicas.ui.home.InicioScreen
import io.github.pauverblom.cronicas.ui.campana.CampanaScreen
import io.github.pauverblom.cronicas.ui.campana.DmScreen
import io.github.pauverblom.cronicas.ui.cronica.CronicaScreen
import io.github.pauverblom.cronicas.ui.cronica.CronicaViewModel
import io.github.pauverblom.cronicas.ui.campana.DmViewModel
import io.github.pauverblom.cronicas.ui.wizard.WizardScreen
import io.github.pauverblom.cronicas.ui.wizard.WizardViewModel
import kotlinx.serialization.Serializable

@Serializable
object RutaInicio

/** La vista de jugador. */
@Serializable
object RutaHome

@Serializable
object RutaWizard

@Serializable
object RutaAjustes

/** La vista de DM. */
@Serializable
object RutaDm

/** El diario del grupo, sobre el mapa. */
@Serializable
object RutaCronica

@Serializable
data class RutaCampana(val codigo: String)

/** [dm]: la abre quien dirige la campaña del personaje, desde la vista de DM. */
@Serializable
data class RutaHoja(val personajeId: Long, val dm: Boolean = false)

/** Igual que en Android, pero creando los ViewModels a mano (en la web no hay fábrica por reflexión). */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppNavigation(app: CronicasApp, ajustes: AjustesApp) {
    val nav = rememberNavController()
    val anima = animacionesActivas()
    SharedTransitionLayout {
        NavHost(
            navController = nav,
            startDestination = RutaInicio,
            enterTransition = { Pantallas.entrar(anima) },
            exitTransition = { Pantallas.salir(anima) },
            popEnterTransition = { Pantallas.volver(anima) },
            popExitTransition = { Pantallas.cerrar(anima) }
        ) {
            composable<RutaInicio> {
                InicioScreen(
                    onJugador = { nav.navigate(RutaHome) },
                    onDm = { nav.navigate(RutaDm) },
                    onCronica = { nav.navigate(RutaCronica) },
                    onAjustes = { nav.navigate(RutaAjustes) },
                    vm = viewModel { HomeViewModel(app) }
                )
            }
            composable<RutaHome> {
                ConTransicion(this@SharedTransitionLayout, this) {
                    HomeScreen(
                        onAbrir = { nav.navigate(RutaHoja(it)) },
                        onNuevo = { nav.navigate(RutaWizard) },
                        onVolver = { nav.popBackStack() },
                        ajustes = ajustes,
                        vm = viewModel { HomeViewModel(app) }
                    )
                }
            }
            composable<RutaWizard> {
                WizardScreen(
                    onCancelar = { nav.popBackStack() },
                    onCreado = { id ->
                        nav.navigate(RutaHoja(id)) { popUpTo(RutaHome) }
                    },
                    vm = viewModel { WizardViewModel(app) }
                )
            }
            composable<RutaAjustes> {
                AjustesScreen(onVolver = { nav.popBackStack() }, vm = viewModel { AjustesViewModel(app) })
            }
            composable<RutaDm> {
                DmScreen(onVolver = { nav.popBackStack() }, onAbrir = { nav.navigate(RutaCampana(it)) }, vm = viewModel { DmViewModel(app) })
            }
            composable<RutaCronica> {
                CronicaScreen(onVolver = { nav.popBackStack() }, vm = viewModel { CronicaViewModel(app) })
            }
            composable<RutaCampana> { entrada ->
                ConTransicion(this@SharedTransitionLayout, this) {
                    CampanaScreen(
                        codigo = entrada.toRoute<RutaCampana>().codigo,
                        ajustes = ajustes,
                        onVolver = { nav.popBackStack() },
                        onAbrir = { nav.navigate(RutaHoja(it, dm = true)) },
                        vm = viewModel { DmViewModel(app) }
                    )
                }
            }
            composable<RutaHoja> {
                ConTransicion(this@SharedTransitionLayout, this) {
                    HojaScreen(
                        ajustes = ajustes,
                        onVolver = { nav.popBackStack() },
                        vm = viewModel { HojaViewModel(app, createSavedStateHandle()) }
                    )
                }
            }
        }
    }
}
