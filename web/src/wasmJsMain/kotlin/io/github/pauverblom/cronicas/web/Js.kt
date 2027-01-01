package io.github.pauverblom.cronicas.web

import kotlinx.coroutines.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.js.Promise

// Puente con las ayudas de JavaScript de resources/ayudas.js y resources/nube.js.

@JsFun("(accept) => window.cronicasElegirArchivo(accept)")
private external fun jsElegirArchivo(accept: String): Promise<JsString?>

@JsFun("(nombre, mime, base64) => window.cronicasDescargar(nombre, mime, base64)")
external fun jsDescargar(nombre: String, mime: String, base64: String)

/** False si no hay menú de compartir y se ha copiado. */
@JsFun("(texto) => { if (navigator.share) { navigator.share({ text: texto }).catch(() => {}); return true; } navigator.clipboard?.writeText(texto); return false; }")
external fun jsCompartir(texto: String): Boolean

@JsFun("(base64) => window.cronicasProcesarRetrato(base64)")
private external fun jsProcesarRetrato(base64: String): Promise<JsString?>

@JsFun("(ms) => window.cronicasFechaHora(ms)")
external fun jsFechaHora(ms: Double): String

/** Pantalla táctil (iPhone, iPad, Android): el puntero principal es un dedo. */
@JsFun("() => navigator.maxTouchPoints > 0 && window.matchMedia('(pointer: coarse)').matches")
external fun jsTactil(): Boolean

@JsFun("(argb) => window.cronicasPintarBarra(argb)")
external fun jsPintarBarra(argb: Int)

@JsFun("() => Date.now()")
external fun jsAhora(): Double

@JsFun("() => !window.matchMedia('(prefers-reduced-motion: reduce)').matches")
external fun jsAnimaciones(): Boolean

@JsFun("() => { const b = document.baseURI; return b.substring(0, b.lastIndexOf('/') + 1); }")
external fun jsBaseUrl(): String

@JsFun("() => window.cronicasListo()")
external fun jsListo()

@JsFun("(n) => { const a = new Uint32Array(1); crypto.getRandomValues(a); return a[0] % n; }")
external fun jsAzar(n: Int): Int

@JsFun("(k) => window.localStorage.getItem(k)")
external fun jsLeerLocal(clave: String): String?

@JsFun("(k, v) => { try { window.localStorage.setItem(k, v); return true; } catch (e) { console.warn('localStorage lleno', e); return false; } }")
external fun jsGuardarLocal(clave: String, valor: String): Boolean

@JsFun("(k) => window.localStorage.removeItem(k)")
external fun jsBorrarLocal(clave: String)

@OptIn(ExperimentalEncodingApi::class)
fun aBase64(bytes: ByteArray): String = Base64.encode(bytes)

@OptIn(ExperimentalEncodingApi::class)
fun deBase64(texto: String): ByteArray = Base64.decode(texto)

/**
 * Abre ya el selector de archivos del navegador (hay que llamarlo dentro del toque del usuario: Safari no lo abre
 * desde código asíncrono) y devuelve una función que espera el archivo elegido, o null si se cancela.
 * El archivo llega como JSON {"nombre", "mime", "base64"}.
 */
fun elegirArchivo(accept: String): suspend () -> String? {
    val promesa = jsElegirArchivo(accept)
    return { promesa.await<JsString?>()?.toString() }
}

/** JSON {"base64", "color"} del retrato recortado, o null si no es una imagen. */
suspend fun procesarRetrato(base64: String): String? = jsProcesarRetrato(base64).await<JsString?>()?.toString()

@JsFun("(b, m, l, p) => window.cronicasPrepararImagen(b, m, l, p)")
private external fun jsPrepararImagen(base64: String, mime: String, lado: Int, peso: Int): Promise<JsString?>

/** JSON {"base64", "ancho", "alto"} de la imagen lista para enviar, o null si no es una imagen. */
suspend fun prepararImagenJs(base64: String, mime: String, lado: Int, peso: Int): String? =
    jsPrepararImagen(base64, mime, lado, peso).await<JsString?>()?.toString()

@JsFun("(url) => window.cronicasBajar(url)")
private external fun jsBajar(url: String): Promise<JsString?>

/** El contenido de un archivo de la página, en base64; null si no se puede bajar. */
suspend fun bajarBase64(url: String): String? = jsBajar(url).await<JsString?>()?.toString()

@JsFun("() => window.cronicasPuntero.tipo")
external fun jsPunteroTipo(): String

@JsFun("() => window.cronicasPuntero.presion")
external fun jsPunteroPresion(): Float

@JsFun("() => window.cronicasPuntero.goma")
external fun jsPunteroGoma(): Boolean

// ── Imágenes en IndexedDB (ayudas.js, cronicasImagenes) ──

@JsFun("(h) => window.cronicasImagenes.leer(h)")
private external fun jsImagenLeer(hash: String): Promise<JsString?>

@JsFun("(h, b) => window.cronicasImagenes.guardar(h, b)")
private external fun jsImagenGuardar(hash: String, base64: String): Promise<JsAny?>

@JsFun("() => window.cronicasImagenes.claves()")
private external fun jsImagenClaves(): Promise<JsString>

@JsFun("(h) => window.cronicasImagenes.borrar(h)")
private external fun jsImagenBorrar(hash: String): Promise<JsAny?>

object ImagenesDb {
    suspend fun leer(hash: String): String? = jsImagenLeer(hash).await<JsString?>()?.toString()
    suspend fun guardar(hash: String, base64: String) { jsImagenGuardar(hash, base64).await<JsAny?>() }
    /** JSON con la lista de hashes. */
    suspend fun claves(): String = jsImagenClaves().await<JsString>().toString()
    suspend fun borrar(hash: String) { jsImagenBorrar(hash).await<JsAny?>() }
}

// ── Los documentos y sus PDF en IndexedDB (documentos.js) ──

@JsFun("(k) => window.cronicasDocumentos.leer(k)")
private external fun jsDocLeer(clave: String): Promise<JsString?>

@JsFun("(k, t) => window.cronicasDocumentos.guardar(k, t)")
private external fun jsDocGuardar(clave: String, texto: String): Promise<JsAny?>

@JsFun("(k) => window.cronicasDocumentos.borrar(k)")
private external fun jsDocBorrar(clave: String): Promise<JsAny?>

@JsFun("() => window.cronicasDocumentos.claves()")
private external fun jsDocClaves(): Promise<JsString>

@JsFun("(l) => window.cronicasDocumentos.limpiarPdf(l)")
private external fun jsPdfLimpiar(enUso: String): Promise<JsAny?>

@JsFun("() => window.cronicasDocumentos.elegirPdf()")
private external fun jsPdfElegir(): Promise<JsString?>

@JsFun("(c) => window.cronicasDocumentos.importarPdf(c)")
private external fun jsPdfImportar(clave: Int): Promise<JsString?>

@JsFun("(h, n, a) => window.cronicasDocumentos.paginaPdf(h, n, a)")
private external fun jsPdfPagina(hash: String, numero: Int, ancho: Int): Promise<JsString?>

@JsFun("(h) => window.cronicasDocumentos.tamanoPdf(h)")
private external fun jsPdfTamano(hash: String): Promise<JsNumber?>

object DocumentosDb {
    suspend fun tamanoPdf(hash: String): Long? = jsPdfTamano(hash).await<JsNumber?>()?.toDouble()?.toLong()
    suspend fun leer(clave: String): String? = jsDocLeer(clave).await<JsString?>()?.toString()
    suspend fun guardar(clave: String, texto: String) { jsDocGuardar(clave, texto).await<JsAny?>() }
    suspend fun borrar(clave: String) { jsDocBorrar(clave).await<JsAny?>() }
    /** JSON con la lista de claves. */
    suspend fun claves(): String = jsDocClaves().await<JsString>().toString()
    /** [enUso]: JSON con la lista de hashes que se quedan. */
    suspend fun limpiarPdf(enUso: String) { jsPdfLimpiar(enUso).await<JsAny?>() }
    /** Como [elegirArchivo], pero el PDF se queda en JavaScript: JSON {"nombre", "clave"}. */
    fun elegirPdf(): suspend () -> String? {
        val promesa = jsPdfElegir()
        return { promesa.await<JsString?>()?.toString() }
    }
    /** JSON {"hash", "medidas": [[ancho, alto]...]}, o null si no se puede abrir. */
    suspend fun importarPdf(clave: Int): String? = jsPdfImportar(clave).await<JsString?>()?.toString()
    /** La página en JPEG y en base64, o null. */
    suspend fun paginaPdf(hash: String, numero: Int, ancho: Int): String? = jsPdfPagina(hash, numero, ancho).await<JsString?>()?.toString()
}

// ── Las copias de seguridad de las fichas y lo que recuerda la sincronización, en IndexedDB (ayudas.js) ──

@JsFun("(k) => window.cronicasFichas.leer(k)")
private external fun jsFichaLeer(clave: String): Promise<JsString?>

@JsFun("(k, t) => window.cronicasFichas.guardar(k, t)")
private external fun jsFichaGuardar(clave: String, texto: String): Promise<JsAny?>

@JsFun("() => window.cronicasFichas.claves()")
private external fun jsFichaClaves(): Promise<JsString>

@JsFun("(k) => window.cronicasFichas.borrar(k)")
private external fun jsFichaBorrar(clave: String): Promise<JsAny?>

object FichasDb {
    suspend fun leer(clave: String): String? = jsFichaLeer(clave).await<JsString?>()?.toString()
    suspend fun guardar(clave: String, texto: String) { jsFichaGuardar(clave, texto).await<JsAny?>() }
    /** JSON con la lista de claves. */
    suspend fun claves(): String = jsFichaClaves().await<JsString>().toString()
    suspend fun borrar(clave: String) { jsFichaBorrar(clave).await<JsAny?>() }
}

// ── Firebase (nube.js) ──

@JsFun("() => window.cronicasNubeLista")
private external fun jsNubeLista(): Promise<JsAny?>

@JsFun("() => window.cronicasNube.conSesion()")
private external fun jsNubeConSesion(): Boolean

@JsFun("(cb) => window.cronicasNube.escucharSesion(cb)")
private external fun jsNubeEscucharSesion(cb: (String) -> Unit)

@JsFun("() => window.cronicasNube.entrar()")
private external fun jsNubeEntrar(): Promise<JsString?>

@JsFun("() => window.cronicasNube.salir()")
private external fun jsNubeSalir(): Promise<JsAny?>

@JsFun("() => window.cronicasNube.olvidar()")
private external fun jsNubeOlvidar(): Promise<JsAny?>

@JsFun("(cb, f) => window.cronicasNube.escucharMisPersonajes(cb, f)")
private external fun jsNubeEscucharMisPersonajes(cb: (String) -> Unit, alFallar: (String) -> Unit): Int

@JsFun("(c, k) => window.cronicasNube.reclamar(c, k)")
private external fun jsNubeReclamar(codigo: String, campana: String?): Promise<JsAny?>

@JsFun("(c, i) => window.cronicasNube.borrarPersonaje(c, i)")
private external fun jsNubeBorrarPersonaje(codigo: String, imagenes: String)

@JsFun("() => window.cronicasNube.esperarEnvios()")
private external fun jsNubeEsperarEnvios(): Promise<JsAny?>

@JsFun("(cb, f) => window.cronicasNube.escucharDirigidas(cb, f)")
private external fun jsNubeEscucharDirigidas(cb: (String) -> Unit, alFallar: (String) -> Unit): Int

@JsFun("(c) => window.cronicasNube.leer(c)")
private external fun jsNubeLeer(codigo: String): Promise<JsString?>

@JsFun("(c, e) => window.cronicasNube.crearFicha(c, e)")
private external fun jsNubeCrearFicha(codigo: String, escritura: String)

@JsFun("(c, f) => window.cronicasNube.modificarFicha(c, f)")
private external fun jsNubeModificarFicha(codigo: String, f: (String?) -> String?): Promise<JsAny?>

@JsFun("(c, cb) => window.cronicasNube.escuchar(c, cb)")
private external fun jsNubeEscuchar(codigo: String, cb: (String) -> Unit): Int

@JsFun("(id) => window.cronicasNube.dejar(id)")
private external fun jsNubeDejar(id: Int)

@JsFun("(c) => window.cronicasNube.leerRetrato(c)")
private external fun jsNubeLeerRetrato(codigo: String): Promise<JsString?>

@JsFun("(c, h, i) => window.cronicasNube.subirImagen(c, h, i)")
private external fun jsNubeSubirImagen(codigo: String, hash: String, imagen: String): Promise<JsAny?>

@JsFun("(c, h) => window.cronicasNube.bajarImagen(c, h)")
private external fun jsNubeBajarImagen(codigo: String, hash: String): Promise<JsString?>

@JsFun("(c, d) => window.cronicasNube.crearCampana(c, d)")
private external fun jsNubeCrearCampana(codigo: String, datos: String): Promise<JsAny?>

@JsFun("(c, d) => window.cronicasNube.actualizarCampana(c, d)")
private external fun jsNubeActualizarCampana(codigo: String, datos: String): Promise<JsAny?>

@JsFun("(c, a) => window.cronicasNube.ambientar(c, a)")
private external fun jsNubeAmbientar(codigo: String, ambiente: String?): Promise<JsAny?>

@JsFun("(c) => window.cronicasNube.borrarCampana(c)")
private external fun jsNubeBorrarCampana(codigo: String): Promise<JsAny?>

@JsFun("(c) => window.cronicasNube.leerCampana(c)")
private external fun jsNubeLeerCampana(codigo: String): Promise<JsString?>

@JsFun("(c, cb, f) => window.cronicasNube.escucharCampana(c, cb, f)")
private external fun jsNubeEscucharCampana(codigo: String, cb: (String) -> Unit, alFallar: (String) -> Unit): Int

@JsFun("(c, p, n, j) => window.cronicasNube.inscribir(c, p, n, j)")
private external fun jsNubeInscribir(codigo: String, personaje: String, nombre: String, jugador: String): Promise<JsAny?>

@JsFun("(c, p) => window.cronicasNube.darDeBaja(c, p)")
private external fun jsNubeDarDeBaja(codigo: String, personaje: String): Promise<JsAny?>

@JsFun("(c, cb, f) => window.cronicasNube.escucharPersonajes(c, cb, f)")
private external fun jsNubeEscucharPersonajes(codigo: String, cb: (String) -> Unit, alFallar: (String) -> Unit): Int

@JsFun("(c, t, i, w, h) => window.cronicasNube.enviarImagen(c, t, i, w, h)")
private external fun jsNubeEnviarImagen(codigo: String, titulo: String, imagen: String, ancho: Int, alto: Int): Promise<JsAny?>

@JsFun("(c, i) => window.cronicasNube.borrarImagen(c, i)")
private external fun jsNubeBorrarImagen(codigo: String, id: String): Promise<JsAny?>

@JsFun("(c, d, cb, f) => window.cronicasNube.escucharImagenes(c, d, cb, f)")
private external fun jsNubeEscucharImagenes(codigo: String, desde: Double, cb: (String) -> Unit, alFallar: (String) -> Unit): Int

@JsFun("(p, s) => window.cronicasNube.susurrar(p, s)")
private external fun jsNubeSusurrar(personaje: String, susurro: String): Promise<JsAny?>

@JsFun("(p, c, cb, f) => window.cronicasNube.escucharSusurros(p, c, cb, f)")
private external fun jsNubeEscucharSusurros(personaje: String, campana: String, cb: (String) -> Unit, alFallar: (String) -> Unit): Int

@JsFun("(p, i) => window.cronicasNube.susurroLeido(p, i)")
private external fun jsNubeSusurroLeido(personaje: String, id: String): Promise<JsAny?>

@JsFun("(p, i, m) => window.cronicasNube.cogerSusurro(p, i, m)")
private external fun jsNubeCogerSusurro(personaje: String, id: String, marca: String): Promise<JsBoolean>

@JsFun("(cb, f) => window.cronicasNube.escucharCronica(cb, f)")
private external fun jsNubeEscucharCronica(cb: (String) -> Unit, alFallar: (String) -> Unit): Int

@JsFun("(d) => window.cronicasNube.subirCronica(d)")
private external fun jsNubeSubirCronica(diario: String): Promise<JsAny?>

@JsFun("(id) => window.cronicasNube.borrarRelato(id)")
private external fun jsNubeBorrarRelato(id: String): Promise<JsAny?>

/** La API de Firestore de nube.js. Solo existe si hay configuración de Firebase y el SDK ha cargado. */
// Lo de la cuenta: documentos, PDF y fotos
@JsFun("(k, t) => window.cronicasNube.escribirDocumento(k, t)")
private external fun jsNubeEscribirDocumento(clave: String, texto: String): Promise<JsAny?>
@JsFun("(k) => window.cronicasNube.borrarDocumento(k)")
private external fun jsNubeBorrarDocumento(clave: String): Promise<JsAny?>
@JsFun("(d, cb, f) => window.cronicasNube.escucharDocumentos(d, cb, f)")
private external fun jsNubeEscucharDocumentos(desde: Double, cb: (String) -> Unit, alFallar: (String) -> Unit): Int
@JsFun("() => window.cronicasNube.pdfs()")
private external fun jsNubePdfs(): Promise<JsString>
@JsFun("(h, a) => window.cronicasNube.subirPdf(h, a)")
private external fun jsNubeSubirPdf(hash: String, avance: (Float) -> Unit): Promise<JsAny?>
@JsFun("(h, a) => window.cronicasNube.bajarPdf(h, a)")
private external fun jsNubeBajarPdf(hash: String, avance: (Float) -> Unit): Promise<JsBoolean>
@JsFun("(h) => window.cronicasNube.borrarPdf(h)")
private external fun jsNubeBorrarPdf(hash: String): Promise<JsAny?>
@JsFun("(h, i) => window.cronicasNube.subirImagenCuenta(h, i)")
private external fun jsNubeSubirImagenCuenta(hash: String, imagen: String): Promise<JsAny?>
@JsFun("(h) => window.cronicasNube.bajarImagenCuenta(h)")
private external fun jsNubeBajarImagenCuenta(hash: String): Promise<JsString?>

/** Lo que es solo de la cuenta con la que se ha entrado: `cuentas/{uid}`. */
object NubeMia {
    suspend fun escribir(clave: String, texto: String) { jsNubeEscribirDocumento(clave, texto).await<JsAny?>() }
    suspend fun borrar(clave: String) { jsNubeBorrarDocumento(clave).await<JsAny?>() }
    /** [cb] recibe un JSON con la lista de cambios. Se deja con [Nube.dejar]. */
    fun escuchar(desde: Long, cb: (String) -> Unit, alFallar: (String) -> Unit): Int = jsNubeEscucharDocumentos(desde.toDouble(), cb, alFallar)
    /** JSON hash → bytes. */
    suspend fun pdfs(): String = jsNubePdfs().await<JsString>().toString()
    suspend fun subirPdf(hash: String, avance: (Float) -> Unit) { jsNubeSubirPdf(hash, avance).await<JsAny?>() }
    suspend fun bajarPdf(hash: String, avance: (Float) -> Unit): Boolean = jsNubeBajarPdf(hash, avance).await<JsBoolean>().toBoolean()
    suspend fun borrarPdf(hash: String) { jsNubeBorrarPdf(hash).await<JsAny?>() }
    suspend fun subirImagen(hash: String, imagen: String) { jsNubeSubirImagenCuenta(hash, imagen).await<JsAny?>() }
    suspend fun bajarImagen(hash: String): String? = jsNubeBajarImagenCuenta(hash).await<JsString?>()?.toString()
}

object Nube {
    /** Espera a nube.js (como mucho 15 s, por si el SDK no se puede descargar). */
    suspend fun disponible(): Boolean = withTimeoutOrNull(15_000) { jsNubeLista().await<JsAny?>() } != null

    // Cuenta
    fun exigirSesion() = check(jsNubeConSesion()) { "No se ha entrado con ninguna cuenta" }

    /** [cb] recibe un JSON {"uid", "nombre", "correo"}, o un texto vacío si no se ha entrado. */
    fun escucharSesion(cb: (String) -> Unit) = jsNubeEscucharSesion(cb)

    /**
     * Abre ya la ventana de Google (dentro del toque del usuario: si no, el navegador la bloquea) y devuelve una función
     * que espera a que acabe. Da null si ha ido bien, o el código del error de Firebase.
     */
    fun entrar(): suspend () -> String? {
        val promesa = jsNubeEntrar()
        return { promesa.await<JsString?>()?.toString() }
    }
    suspend fun salir() { jsNubeSalir().await<JsAny?>() }
    /** Borra lo que Firestore guarda en este navegador y recarga la página. */
    suspend fun olvidar() { jsNubeOlvidar().await<JsAny?>() }
    /** [cb] recibe un JSON con los personajes de la cuenta: código → si se ha borrado. */
    fun escucharMisPersonajes(cb: (String) -> Unit, alFallar: (String) -> Unit): Int = jsNubeEscucharMisPersonajes(cb, alFallar)
    suspend fun reclamar(codigo: String, campana: String?) { jsNubeReclamar(codigo, campana).await<JsAny?>() }
    /** [imagenes]: JSON con los hashes de las imágenes de sus notas. */
    fun borrarPersonaje(codigo: String, imagenes: String) = jsNubeBorrarPersonaje(codigo, imagenes)
    suspend fun esperarEnvios() { jsNubeEsperarEnvios().await<JsAny?>() }

    /** JSON {"formato", "datos", "retratoHash", "borrado", "dueno", "esMio", "hora"} del servidor, o null si no existe. */
    suspend fun leer(codigo: String): String? = jsNubeLeer(codigo).await<JsString?>()?.toString()

    /**
     * La crea a nombre de la cuenta, sin esperar al servidor. [escritura]: JSON {"formato", "datos", "retratoHash", "campana",
     * "retrato"}, con «retrato» como el de [leerRetrato], o null si no ha cambiado.
     */
    fun crear(codigo: String, escritura: String) = jsNubeCrearFicha(codigo, escritura)

    /** En una transacción, escribe lo que dé [f] (como en [crear], o null) a partir de lo que haya (como en [leer]). */
    suspend fun modificar(codigo: String, f: (String?) -> String?) { jsNubeModificarFicha(codigo, f).await<JsAny?>() }

    fun escuchar(codigo: String, cb: (String) -> Unit): Int = jsNubeEscuchar(codigo, cb)

    fun dejar(id: Int) = jsNubeDejar(id)

    /** JSON {"hash", "imagen"}, o null si no hay retrato. */
    suspend fun leerRetrato(codigo: String): String? = jsNubeLeerRetrato(codigo).await<JsString?>()?.toString()

    // Imágenes de las notas, en base64
    suspend fun subirImagen(codigo: String, hash: String, imagen: String) { jsNubeSubirImagen(codigo, hash, imagen).await<JsAny?>() }
    suspend fun bajarImagen(codigo: String, hash: String): String? = jsNubeBajarImagen(codigo, hash).await<JsString?>()?.toString()

    // Campañas. Los datos van en JSON {"nombre", "icono", "color", "imagen"}, y al leerlos también "codigo" y "dirigida";
    // lo que se escucha se deja con [dejar]
    suspend fun crearCampana(codigo: String, datos: String) { jsNubeCrearCampana(codigo, datos).await<JsAny?>() }
    suspend fun actualizarCampana(codigo: String, datos: String) { jsNubeActualizarCampana(codigo, datos).await<JsAny?>() }
    suspend fun ambientar(codigo: String, ambiente: String?) { jsNubeAmbientar(codigo, ambiente).await<JsAny?>() }
    suspend fun borrarCampana(codigo: String) { jsNubeBorrarCampana(codigo).await<JsAny?>() }
    suspend fun leerCampana(codigo: String): String? = jsNubeLeerCampana(codigo).await<JsString?>()?.toString()
    /** [cb] recibe los datos, o un texto vacío si la campaña no existe. */
    fun escucharCampana(codigo: String, cb: (String) -> Unit, alFallar: (String) -> Unit): Int = jsNubeEscucharCampana(codigo, cb, alFallar)

    /** [cb] recibe un JSON con la lista de campañas que dirige la cuenta. */
    fun escucharDirigidas(cb: (String) -> Unit, alFallar: (String) -> Unit): Int = jsNubeEscucharDirigidas(cb, alFallar)

    suspend fun inscribir(codigo: String, personaje: String, nombre: String, jugador: String) {
        jsNubeInscribir(codigo, personaje, nombre, jugador).await<JsAny?>()
    }
    suspend fun darDeBaja(codigo: String, personaje: String) { jsNubeDarDeBaja(codigo, personaje).await<JsAny?>() }
    /** [cb] recibe un JSON con los códigos de los personajes de otras cuentas. */
    fun escucharPersonajes(codigo: String, cb: (String) -> Unit, alFallar: (String) -> Unit): Int = jsNubeEscucharPersonajes(codigo, cb, alFallar)

    suspend fun enviarImagen(codigo: String, titulo: String, imagen: String, ancho: Int, alto: Int) {
        jsNubeEnviarImagen(codigo, titulo, imagen, ancho, alto).await<JsAny?>()
    }
    suspend fun borrarImagen(codigo: String, id: String) { jsNubeBorrarImagen(codigo, id).await<JsAny?>() }
    /** [cb] recibe un JSON con la lista de imágenes. */
    fun escucharImagenes(codigo: String, desde: Long, cb: (String) -> Unit, alFallar: (String) -> Unit): Int =
        jsNubeEscucharImagenes(codigo, desde.toDouble(), cb, alFallar)

    // Susurros, en el JSON de Susurro
    suspend fun susurrar(personaje: String, susurro: String) { jsNubeSusurrar(personaje, susurro).await<JsAny?>() }
    /** [cb] recibe un JSON con la lista de susurros. */
    fun escucharSusurros(personaje: String, campana: String, cb: (String) -> Unit, alFallar: (String) -> Unit): Int =
        jsNubeEscucharSusurros(personaje, campana, cb, alFallar)
    suspend fun susurroLeido(personaje: String, id: String) { jsNubeSusurroLeido(personaje, id).await<JsAny?>() }
    suspend fun cogerSusurro(personaje: String, id: String, marca: String): Boolean = jsNubeCogerSusurro(personaje, id, marca).await<JsBoolean>().toBoolean()

    // Crónica, en el JSON de las copias (Diario.kt)
    /** [cb] recibe además "borrados" (ids) y "confirmada" (si es lo que tiene el servidor). */
    fun escucharCronica(cb: (String) -> Unit, alFallar: (String) -> Unit): Int = jsNubeEscucharCronica(cb, alFallar)
    suspend fun subirCronica(diario: String) { jsNubeSubirCronica(diario).await<JsAny?>() }
    suspend fun borrarRelato(id: String) { jsNubeBorrarRelato(id).await<JsAny?>() }
}

// ── Editor nativo de los campos (ayudas.js, cronicasEditor) ──

@JsFun("(o, v, x, y, w, h, cambio, cierre) => window.cronicasEditor.abrir(o, v, x, y, w, h, cambio, cierre)")
external fun jsEditorAbrir(opciones: String, valor: String, x: Float, y: Float, ancho: Float, alto: Float, alCambiar: (String) -> Unit, alCerrar: () -> Unit): JsAny

@JsFun("(e, x, y, w, h) => window.cronicasEditor.colocar(e, x, y, w, h)")
external fun jsEditorColocar(e: JsAny, x: Float, y: Float, ancho: Float, alto: Float)

@JsFun("(e, v) => window.cronicasEditor.poner(e, v)")
external fun jsEditorPoner(e: JsAny, valor: String)

@JsFun("(e) => window.cronicasEditor.cerrar(e)")
external fun jsEditorCerrar(e: JsAny)
