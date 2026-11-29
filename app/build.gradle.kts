plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.cam.visor"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.cam.visor"
        minSdk = 29
        targetSdk = 34
        // En GitHub Actions el número sube solo con cada compilación, así el APK nuevo se instala encima del anterior.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "1.0.$versionCode"
        // libVLC trae todas las arquitecturas y pesa mucho; los teléfonos actuales usan estas dos.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    // La clave de firma no está en el repositorio: la genera y conserva GitHub Actions.
    val claveFirma = System.getenv("FIRMA_CLAVE")
    val archivoClave = file("cam.keystore")
    if (claveFirma != null && archivoClave.exists()) {
        signingConfigs {
            create("cam") {
                storeFile = archivoClave
                storePassword = claveFirma
                keyAlias = "cam"
                keyPassword = claveFirma
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfigs.findByName("cam")?.let { signingConfig = it }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.videolan.android:libvlc-all:3.6.0")
    testImplementation("junit:junit:4.13.2")
}
