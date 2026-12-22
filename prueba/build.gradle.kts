// App de prueba descartable: mide la Transcripción y el Resumen locales en el teléfono.
// No es parte de Reuniones. La librería sherpa-onnx se baja aparte (ver README.md).
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.reuniones.prueba"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.reuniones.prueba"
        minSdk = 29
        targetSdk = 36
        versionCode = 4
        versionName = "prueba-3"
        ndk { abiFilters += "arm64-v8a" }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        // LiteRT-LM viene compilada con un Kotlin más nuevo que el del proyecto.
        freeCompilerArgs.add("-Xskip-metadata-version-check")
    }
}

dependencies {
    implementation(files("libs/sherpa-onnx-2.0.4.aar"))
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.21.0")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
}
