import java.net.URI
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    namespace = "app.reuniones"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.reuniones"
        minSdk = 29
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.0"
        // sherpa-onnx trae las librerías nativas de todas las arquitecturas (58 MB); el teléfono es arm64.
        ndk { abiFilters += "arm64-v8a" }
    }

    // El APK de debug se firma siempre con ~/.android/debug.keystore de la Mac,
    // así una versión nueva se instala encima de la anterior sin perder datos.

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

// El esquema de cada versión de la base se guarda en el repo para escribir migraciones.
room {
    schemaDirectory("$projectDir/schemas")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// La librería de sherpa-onnx (Transcripción en el teléfono) no está en el repo: pesa 58 MB.
// Si falta en app/libs, el build la baja de la release oficial y comprueba su suma SHA-256.
val sherpaAar = layout.projectDirectory.file("libs/sherpa-onnx-2.0.4.aar").asFile
val descargarSherpaOnnx by tasks.registering {
    outputs.file(sherpaAar)
    onlyIf { !sherpaAar.exists() }
    doLast {
        sherpaAar.parentFile.mkdirs()
        val parcial = File(sherpaAar.path + ".part")
        URI("https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-2.0.4.aar").toURL().openStream().use { entrada ->
            parcial.outputStream().use { entrada.copyTo(it) }
        }
        val suma = MessageDigest.getInstance("SHA-256").digest(parcial.readBytes()).joinToString("") { "%02x".format(it) }
        if (suma != "1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc") {
            parcial.delete()
            throw GradleException("La suma SHA-256 de sherpa-onnx-2.0.4.aar no coincide: $suma")
        }
        parcial.renameTo(sherpaAar)
    }
}

dependencies {
    implementation(files(sherpaAar).builtBy(descargarSherpaOnnx))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.work.runtime)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    // SQLite de verdad en los tests de la JVM, para probar las actualizaciones de la base sin emulador.
    testImplementation(libs.robolectric)
}
