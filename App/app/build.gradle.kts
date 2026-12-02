import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URI
import java.util.Collections

plugins {
    alias(libs.plugins.android.application)
}

/**
 * Localiza o IPv4 da Wi-Fi/Ethernet ativa para o emulador acessar a API local.
 * LINK_HEALTH_BACKEND_HOST permite uma substituicao manual somente se necessario.
 */
fun detectarHostBackend(): String {
    val bloqueadas = listOf("virtual", "vmware", "vbox", "hyper-v", "wsl", "docker", "bluetooth")
    val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
        .filter { networkInterface ->
            networkInterface.isUp && !networkInterface.isLoopback && !networkInterface.isVirtual &&
                bloqueadas.none { bloqueada ->
                    "${networkInterface.name} ${networkInterface.displayName}".lowercase().contains(bloqueada)
                }
        }
        .sortedBy { networkInterface ->
            val nome = "${networkInterface.name} ${networkInterface.displayName}".lowercase()
            when {
                "wi-fi" in nome || "wifi" in nome || "wlan" in nome -> 0
                "ethernet" in nome || "eth" in nome -> 1
                else -> 2
            }
        }

    return interfaces.asSequence()
        .flatMap { networkInterface -> Collections.list(networkInterface.inetAddresses).asSequence() }
        .filterIsInstance<Inet4Address>()
        .firstOrNull { address -> !address.isLoopbackAddress && !address.isLinkLocalAddress && address.isSiteLocalAddress }
        ?.hostAddress
        ?: "10.0.2.2" // Alias do computador no emulador, inclusive sem Wi-Fi ativo.
}

// O modo de testes informa a URL completa, incluindo a porta efetivamente escolhida.
// HOST continua aceito para os comandos/instalacoes anteriores.
val backendBaseUrl = run {
    val configured = System.getenv("LINK_HEALTH_BACKEND_URL")?.trim()?.takeIf { it.isNotEmpty() }
    val value = configured ?: run {
        val host = System.getenv("LINK_HEALTH_BACKEND_HOST")?.trim()?.takeIf { it.isNotEmpty() }
            ?: detectarHostBackend()
        val port = System.getenv("LINK_HEALTH_BACKEND_PORT")?.trim()?.takeIf { it.isNotEmpty() } ?: "8080"
        "http://$host:$port"
    }
    val uri = try { URI(value) } catch (e: Exception) {
        throw GradleException("LINK_HEALTH_BACKEND_URL deve ser uma URL HTTP/HTTPS valida.")
    }
    if (uri.scheme !in listOf("http", "https") || uri.host.isNullOrBlank() ||
        uri.userInfo != null || uri.query != null || uri.fragment != null ||
        uri.path !in listOf("", "/") || (uri.port != -1 && uri.port !in 1..65535)) {
        throw GradleException("Use uma URL como http://192.168.1.10:18080, sem senha, caminho ou parametros.")
    }
    uri.toASCIIString().trimEnd('/')
}

// Evita que arquivos temporários do Gradle fiquem bloqueados pela sincronização do OneDrive.
val testBuildDirectory = providers.gradleProperty("linkHealthBuildDir").orNull
layout.buildDirectory.set(
    if (!testBuildDirectory.isNullOrBlank()) file(testBuildDirectory)
    else File(
        System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir"),
        "LinkHealth-Android-Build/${project.name}"
    )
)

android {
    namespace = "br.edu.pucgoias.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "br.edu.pucgoias.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // IP identificado automaticamente em cada build de desenvolvimento.
            // A configuração é exclusiva do build debug; a versão publicada usa HTTPS.
            buildConfigField("String", "BACKEND_BASE_URL", "\"${backendBaseUrl}\"")
        }
        release {
            optimization {
                enable = false
            }
            // A versão distribuída só deve receber uma URL HTTPS real, definida na implantação.
            buildConfigField("String", "BACKEND_BASE_URL", "\"\"")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        // Gera uma classe de binding para cada layout (ex.: activity_login.xml -> ActivityLoginBinding)
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.recyclerview)
    // Banco local (Room) para uso parcial sem conexão (R5)
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}
