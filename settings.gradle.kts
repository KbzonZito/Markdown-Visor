pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "markdown-visor"

include(":core")
// Con -PcoreOnly solo se configura :core, que no necesita el SDK de Android
// (sirve para pasar sus tests en máquinas sin SDK).
if (!providers.gradleProperty("coreOnly").isPresent) {
    include(":app")
}
