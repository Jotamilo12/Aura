// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

// El proyecto vive dentro de OneDrive y la sincronización bloquea archivos generados
// a mitad de compilación. Compilar fuera de OneDrive evita esos fallos aleatorios.
allprojects {
    layout.buildDirectory.set(
        file("${System.getenv("LOCALAPPDATA")}/AuraBuild/out/${project.name}")
    )
}
