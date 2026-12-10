import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// La versión vive en version.properties ("MAJOR.MINOR.PATCH"); versionCode se calcula de ella
// para que cada release se instale como actualización de la anterior.
// VERSION_SUFFIX marca las compilaciones que no son release (p. ej. "-dev.42" o "-test.3f2a1c0").
val appVersion: String = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}.getProperty("version")
val (vMajor, vMinor, vPatch) = appVersion.split('.').map { it.toInt() }

android {
    namespace = "com.kbzonzito.markdownvisor"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.kbzonzito.markdownvisor"
        minSdk = 26
        targetSdk = 36
        versionCode = vMajor * 10000 + vMinor * 100 + vPatch
        versionName = appVersion + (System.getenv("VERSION_SUFFIX") ?: "")
    }

    // Firma de release: la llave de Printer Hub, desde los secretos de GitHub o desde
    // ~/.config/printer-hub (scripts/build-apk.sh). Sin ella se usa la llave debug.
    val keystorePath: String? = System.getenv("KEYSTORE_PATH")
    signingConfigs {
        create("release") {
            if (keystorePath != null) {
                storeFile = file(keystorePath)
                storeType = "pkcs12"
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName(if (keystorePath != null) "release" else "debug")
            // R8 quita el código y los recursos sin usar (el APK baja y arranca antes).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.webkit:webkit:1.14.0")
    // Compila por adelantado el código del arranque (src/main/baseline-prof.txt) al instalar.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
}

// El renderizador (web/) se compila en assets/viewer/ antes de cada build.
val buildWeb by tasks.registering(Exec::class) {
    val webDir = rootProject.file("web")
    workingDir = webDir
    commandLine("sh", "-c", "[ -d node_modules ] || npm ci; npm run build")
    inputs.dir(webDir.resolve("src"))
    inputs.files(webDir.resolve("build.mjs"), webDir.resolve("package-lock.json"))
    outputs.dir(file("src/main/assets/viewer"))
}
tasks.named("preBuild") { dependsOn(buildWeb) }
