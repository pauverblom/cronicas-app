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
import androidx.navigation.toRoute
import io.github.pauverblom.cronicas.data.AjustesApp
import io.github.pauverblom.cronicas.ui.ajustes.AjustesScreen
import io.github.pauverblom.cronicas.ui.hoja.HojaScreen
import io.github.pauverblom.cronicas.ui.home.HomeScreen
import io.github.pauverblom.cronicas.ui.home.InicioScreen
import io.github.pauverblom.cronicas.ui.campana.CampanaScreen
import io.github.pauverblom.cronicas.ui.campana.DmScreen
import io.github.pauverblom.cronicas.ui.cronica.CronicaScreen
import io.github.pauverblom.cronicas.ui.wizard.WizardScreen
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

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppNavigation(ajustes: AjustesApp) {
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
                    onAjustes = { nav.navigate(RutaAjustes) }
                )
            }
            composable<RutaHome> {
                ConTransicion(this@SharedTransitionLayout, this) {
                    HomeScreen(
                        onAbrir = { nav.navigate(RutaHoja(it)) },
                        onNuevo = { nav.navigate(RutaWizard) },
                        onVolver = { nav.popBackStack() },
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
            composable<RutaDm> {
                DmScreen(onVolver = { nav.popBackStack() }, onAbrir = { nav.navigate(RutaCampana(it)) })
            }
            composable<RutaCronica> {
                CronicaScreen(onVolver = { nav.popBackStack() })
            }
            composable<RutaCampana> { entrada ->
                ConTransicion(this@SharedTransitionLayout, this) {
                    CampanaScreen(
                        codigo = entrada.toRoute<RutaCampana>().codigo,
                        ajustes = ajustes,
                        onVolver = { nav.popBackStack() },
                        onAbrir = { nav.navigate(RutaHoja(it, dm = true)) }
                    )
                }
            }
            composable<RutaHoja> {
                ConTransicion(this@SharedTransitionLayout, this) {
                    HojaScreen(ajustes = ajustes, onVolver = { nav.popBackStack() })
                }
            }
        }
    }
}
