import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
}

// La versión web (Kotlin/Wasm + Compose Multiplatform) compila tal cual estos archivos de la app Android:
// reglas, modelo de datos, tema, componentes y pantallas. Lo que depende de Android (base de datos, archivos,
// Firebase, tipografías...) lo sustituyen los archivos de src/wasmJsMain con las mismas declaraciones.
val appKotlin = rootProject.layout.projectDirectory.dir("app/src/main/java/io/github/pauverblom/cronicas")
val compartidos = listOf(
    "rules/**",
    "data/Entities.kt",
    "data/FichaExportada.kt",
    "data/ConjuroConDetalle.kt",
    "data/AjustesApp.kt",
    "data/GruposLocales.kt",
    "data/Modelo.kt",
    "data/Tinta.kt",
    "data/ImagenesNota.kt",
    "data/Copias.kt",
    "data/Cuaderno.kt",
    "data/documento/Bestiario.kt",
    "data/documento/Documentos.kt",
    "data/documento/MesaDm.kt",
    "data/documento/SincronizadorDocumentos.kt",
    "data/campana/Ambiente.kt",
    "data/campana/Campanas.kt",
    "data/campana/Susurros.kt",
    "data/cronica/Cronica.kt",
    "data/cronica/Diario.kt",
    "data/cronica/EnElMapa.kt",
    "data/cronica/Hex.kt",
    "data/cronica/Leyenda.kt",
    "data/cronica/LeyendaVermigor.kt",
    "data/cronica/Lugares.kt",
    "data/cuenta/Cuenta.kt",
    "data/Actualizaciones.kt",
    "data/Novedades.kt",
    "data/sync/Canonica.kt",
    "data/sync/Codigos.kt",
    "data/sync/Fusion.kt",
    "data/sync/Reintentos.kt",
    "data/sync/SincronizadorFichas.kt",
    "data/sync/SincronizadorImagenes.kt",
    "ui/theme/Theme.kt",
    "ui/theme/Tipos.kt",
    "ui/hud/**",
    "ui/common/Amplia.kt",
    "ui/common/Carrusel.kt",
    "ui/common/Componentes.kt",
    "ui/common/SelectorColor.kt",
    "ui/common/Fuego.kt",
    "ui/hoja/**",
    "ui/home/**",
    "ui/wizard/**",
    "ui/ajustes/**",
    "ui/tinta/**",
    "ui/campana/**",
    "ui/cronica/**",
    "ui/cuenta/EntrarScreen.kt",
    "ui/foto/RetratoAvatar.kt"
)

val copiarCodigo by tasks.registering(Sync::class) {
    from(appKotlin) { include(compartidos) }
    into(layout.buildDirectory.dir("compartido/io/github/pauverblom/cronicas"))
}

// Tipografías, catálogo de conjuros y bestiario de la app, como recursos de Compose (se leen con Res.readBytes)
val copiarRecursos by tasks.registering(Sync::class) {
    from(rootProject.file("app/src/main/res/font")) { into("files/fuentes") }
    from(rootProject.file("app/src/main/assets")) { include("conjuros.json", "monstruos.json"); into("files") }
    into(layout.buildDirectory.dir("recursos"))
}

// Ilustraciones del reglamento y teselas del mapa: archivos estáticos junto a la página, y su lista como código
val ilustraciones = rootProject.file("app/src/main/assets/ilustraciones")
// Lo que abre los PDF (pdf.js, de Mozilla): solo se baja al usar un PDF. La versión «legacy» vale para más navegadores
val pdfJs by configurations.creating { isTransitive = false }
dependencies { pdfJs(libs.pdfjs) }
val copiarEstaticos by tasks.registering(Sync::class) {
    from({ zipTree(pdfJs.singleFile) }) {
        include("**/legacy/build/pdf.min.mjs", "**/legacy/build/pdf.worker.min.mjs", "**/wasm/*", "**/iccs/*", "**/standard_fonts/*", "**/cmaps/*")
        exclude("**/wasm/quickjs*")
        eachFile {
            val r = relativePath.segments.dropWhile { it != "legacy" && it != "wasm" && it != "iccs" && it != "standard_fonts" && it != "cmaps" }
            relativePath = RelativePath(true, "pdfjs", *(if (r.first() == "legacy") r.takeLast(1) else r).toTypedArray())
        }
        includeEmptyDirs = false
    }
    from(ilustraciones) { into("ilustraciones") }
    from(rootProject.file("app/src/main/assets/mapa")) { into("mapa") }
    into(layout.buildDirectory.dir("estaticos"))
}
val listarIlustraciones by tasks.registering {
    val salida = layout.buildDirectory.dir("generado/io/github/pauverblom/cronicas/ui/common")
    inputs.dir(ilustraciones)
    outputs.dir(salida)
    doLast {
        val nombres = ilustraciones.listFiles().orEmpty().map { it.name }.filter { it.endsWith(".webp") }.sorted()
        val f = salida.get().file("IlustracionesDisponibles.kt").asFile
        f.parentFile.mkdirs()
        f.writeText(
            "package io.github.pauverblom.cronicas.ui.common\n\n" +
                "/** Generado por web/build.gradle.kts a partir de app/src/main/assets/ilustraciones. */\n" +
                "internal val ILUSTRACIONES_DISPONIBLES: Set<String> = setOf(\n" +
                nombres.joinToString(",\n") { "    \"$it\"" } + "\n)\n"
        )
    }
}

// La versión publicada (el commit, desde web.yml: -PversionWeb=...), para avisar cuando se publica otra.
// Sin ella («dev», al compilar en local) no se comprueba.
val versionWeb = (findProperty("versionWeb") as String?)?.filter { it.isLetterOrDigit() }?.ifEmpty { null } ?: "dev"
val generarVersion by tasks.registering {
    val salida = layout.buildDirectory.dir("version/io/github/pauverblom/cronicas/data")
    inputs.property("versionWeb", versionWeb)
    outputs.dir(salida)
    doLast {
        val f = salida.get().file("VersionWeb.kt").asFile
        f.parentFile.mkdirs()
        f.writeText(
            "package io.github.pauverblom.cronicas.data\n\n" +
                "/** Generado por web/build.gradle.kts: la versión de esta compilación (el commit), o «dev». */\n" +
                "internal const val VERSION_WEB = \"$versionWeb\"\n"
        )
    }
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        moduleName = "cronicas"
        browser {
            commonWebpackConfig { outputFileName = "cronicas.js" }
        }
        binaries.executable()
    }

    sourceSets {
        val wasmJsMain by getting {
            kotlin.srcDir(copiarCodigo.map { layout.buildDirectory.dir("compartido").get() })
            kotlin.srcDir(listarIlustraciones.map { layout.buildDirectory.dir("generado").get() })
            kotlin.srcDir(generarVersion.map { layout.buildDirectory.dir("version").get() })
            resources.srcDir(copiarEstaticos.map { layout.buildDirectory.dir("estaticos").get() })
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.ui)
                implementation(compose.material3)
                implementation(compose.materialIconsExtended)
                implementation(compose.components.resources)
                implementation(libs.kmp.navigation.compose)
                implementation(libs.kmp.lifecycle.viewmodel.compose)
                implementation(libs.kmp.lifecycle.runtime.compose)
                implementation(libs.kotlinx.coroutines.core.web)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.coil.compose)
                implementation(libs.coil.network.ktor3)
                implementation(libs.ktor.client.js)
                implementation(libs.material.kolor)
            }
        }
    }
}

compose.resources {
    packageOfResClass = "io.github.pauverblom.cronicas.web.recursos"
    generateResClass = always
    customDirectory(
        sourceSetName = "wasmJsMain",
        directoryProvider = copiarRecursos.map { layout.buildDirectory.dir("recursos").get() }
    )
}
