import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import coil3.compose.setSingletonImageLoaderFactory
import coil3.ImageLoader
import coil3.network.ktor3.KtorNetworkFetcherFactory
import io.github.pauverblom.cronicas.CronicasApp
import io.github.pauverblom.cronicas.data.AjustesRepository
import io.github.pauverblom.cronicas.data.Almacen
import io.github.pauverblom.cronicas.data.AlmacenImagenes
import io.github.pauverblom.cronicas.data.Copias
import io.github.pauverblom.cronicas.data.FichasLocalesWeb
import io.github.pauverblom.cronicas.data.GruposRepository
import io.github.pauverblom.cronicas.data.TextosWeb
import io.github.pauverblom.cronicas.data.Repository
import io.github.pauverblom.cronicas.data.catalogoConjurosDesdeJson
import io.github.pauverblom.cronicas.data.campana.Campanas
import io.github.pauverblom.cronicas.data.campana.CampanasGuardadas
import io.github.pauverblom.cronicas.data.campana.NubeCampanasWeb
import io.github.pauverblom.cronicas.data.cronica.NubeCronicaWeb
import io.github.pauverblom.cronicas.data.cuenta.Cuenta
import io.github.pauverblom.cronicas.data.cuenta.NubeCuentaWeb
import io.github.pauverblom.cronicas.data.documento.AlmacenDocumentos
import io.github.pauverblom.cronicas.data.documento.Documentos
import io.github.pauverblom.cronicas.data.documento.NubeDocumentosWeb
import io.github.pauverblom.cronicas.data.documento.SincronizadorDocumentos
import io.github.pauverblom.cronicas.data.sync.Sincronizador
import io.github.pauverblom.cronicas.ui.AppNavigation
import io.github.pauverblom.cronicas.ui.hud.Noche
import io.github.pauverblom.cronicas.ui.campana.ImagenRecibidaHost
import io.github.pauverblom.cronicas.ui.cuenta.ConCuenta
import io.github.pauverblom.cronicas.ui.plataforma.AvisoHost
import io.github.pauverblom.cronicas.ui.plataforma.ahora
import io.github.pauverblom.cronicas.ui.theme.CronicasMarcaTheme
import io.github.pauverblom.cronicas.ui.theme.FuentesWeb
import io.github.pauverblom.cronicas.web.Nube
import io.github.pauverblom.cronicas.web.jsListo
import io.github.pauverblom.cronicas.web.jsTactil
import io.github.pauverblom.cronicas.web.recursos.Res
import kotlinx.browser.document
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.ExperimentalResourceApi

@OptIn(ExperimentalComposeUiApi::class, ExperimentalResourceApi::class)
fun main() {
    val scope = MainScope()
    scope.launch {
        FuentesWeb.cargar()
        val catalogo = catalogoConjurosDesdeJson(Res.readBytes("files/conjuros.json").decodeToString())
            .mapIndexed { i, c -> c.copy(id = i + 1L) }
        val almacen = Almacen(catalogo, scope)
        val repository = Repository(almacen)
        val imagenes = AlmacenImagenes()
        val nube = Nube.disponible()
        val locales = FichasLocalesWeb(almacen)
        val copias = Copias(TextosWeb, locales, scope, ::ahora)
        val sincronizador = Sincronizador(locales, nube, TextosWeb, copias, scope, imagenes)
        val almacenDocumentos = AlmacenDocumentos()
        val documentos = Documentos(almacenDocumentos)
        val campanas = Campanas(repository, imagenes, NubeCampanasWeb(nube), sincronizador, CampanasGuardadas(), scope) {
            documentos.imagenesEnUso() + copias.imagenesEnUso()
        }
        copias.ajeno = campanas::esCopia
        val nubeCuenta = NubeCuentaWeb(nube)
        val sincronizadorDocumentos = SincronizadorDocumentos(documentos, almacenDocumentos, NubeDocumentosWeb(nube), imagenes, nubeCuenta.sesion, scope)
        val app = CronicasApp(
            repository = repository,
            ajustes = AjustesRepository(),
            sincronizador = sincronizador,
            grupos = GruposRepository(),
            imagenes = imagenes,
            copias = copias,
            campanas = campanas,
            cuenta = Cuenta(repository, nubeCuenta, sincronizador, campanas, scope, sincronizadorDocumentos, copias),
            almacenDocumentos = almacenDocumentos,
            sincronizadorDocumentos = sincronizadorDocumentos,
            nubeCronica = NubeCronicaWeb(nube)
        )
        app.copias.iniciar()
        app.sincronizador.iniciar()
        app.campanas.iniciar()
        app.cuenta.iniciar()
        app.sincronizadorDocumentos.iniciar()
        jsListo()
        // En #app, que deja libre la barra de estado y el indicador de inicio (ver index.html)
        ComposeViewport(document.getElementById("app")!!) {
            setSingletonImageLoaderFactory { contexto ->
                ImageLoader.Builder(contexto).components { add(KtorNetworkFetcherFactory()) }.build()
            }
            EscalaVentana {
                val ajustes by app.ajustes.ajustes.collectAsState(initial = app.ajustes.actuales)
                CronicasMarcaTheme(ajustes) {
                    // La app aparece fundiéndose y creciendo un poco. Además deja preparado en la GPU lo que necesitan las
                    // capas translúcidas y escaladas, que si no se prepararía al abrir la primera ficha, en plena transición
                    val aparicion = remember { Animatable(0f) }
                    LaunchedEffect(Unit) { aparicion.animateTo(1f, tween(350)) }
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        alpha = aparicion.value
                        val e = 0.97f + 0.03f * aparicion.value
                        scaleX = e
                        scaleY = e
                    }) {
                        Noche { ConCuenta(app.cuenta) { AppNavigation(app, ajustes) } }
                    }
                    ImagenRecibidaHost(app.campanas)
                }
                AvisoHost()
            }
        }
    }
}

/**
 * En ventanas mayores que un monitor corriente, todo crece con ellas: si no, el contenido se queda pequeño en medio de
 * la pantalla. En las táctiles no: el editor nativo de los campos se coloca encima con las medidas de la página.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun EscalaVentana(contenido: @Composable () -> Unit) {
    if (jsTactil()) return contenido()
    val ventana = LocalWindowInfo.current.containerSize
    val base = LocalDensity.current
    val escala = minOf(ventana.width / base.density / 1760f, ventana.height / base.density / 1000f).coerceIn(1f, 1.6f)
    CompositionLocalProvider(LocalDensity provides Density(base.density * escala, base.fontScale), content = contenido)
}
