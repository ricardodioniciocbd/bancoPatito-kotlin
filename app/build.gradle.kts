plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.cbd.bancopatitov1"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.cbd.bancopatitov1"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // OWASP MASWE — exponer logs solo en debug
            buildConfigField("boolean", "ENABLE_HTTP_LOGS", "true")
        }
        release {
            // OWASP MASWE — Protección contra ingeniería inversa (MASTG-TEST-0210)
            // R8/ProGuard renombra clases y métodos para que JADX no muestre código legible
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Nunca exponer tokens JWT en Logcat en producción
            buildConfigField("boolean", "ENABLE_HTTP_LOGS", "false")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    // Iconos extendidos de Material (Visibility, SwapHoriz, History, Logout, etc.)
    implementation(libs.androidx.compose.material.icons.extended)

    // Retrofit + OkHttp — cliente HTTP para la API REST
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.okhttp.logging)

    // OWASP MASWE: almacenamiento cifrado del JWT (AES-256-GCM + Android Keystore)
    implementation(libs.security.crypto)

    // Navegación entre pantallas con Compose
    implementation(libs.navigation.compose)

    // ViewModel + StateFlow para arquitectura MVVM
    implementation(libs.lifecycle.viewmodel.compose)

    // Coroutines para llamadas asíncronas a la API
    implementation(libs.kotlinx.coroutines.android)

    // OWASP MASWE — Autenticación biométrica (MASWE-0024)
    // Permite usar huella / Face Unlock como segundo factor de re-autenticación
    implementation(libs.androidx.biometric)

    // OWASP MASWE — Detección de root (MASWE-0048)
    // Bloquea la app en dispositivos comprometidos (acceso a EncryptedSharedPreferences)
    implementation(libs.rootbeer.lib)

    // ProcessLifecycleOwner — detección de app en background para timeout de sesión
    implementation(libs.androidx.lifecycle.process)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
