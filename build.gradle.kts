// Los plugins van en el classpath raíz para que el plugin de Kotlin vea el de Android.
// Con -PcoreOnly no se descarga el plugin de Android (ver settings.gradle.kts).
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.2.21")
        if (!project.hasProperty("coreOnly")) {
            classpath("com.android.tools.build:gradle:8.13.0")
        }
    }
}
