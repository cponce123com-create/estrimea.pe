plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "pe.botonera.live.chat"
    compileSdk = 35

    defaultConfig {
        applicationId = "pe.botonera.live.chat"
        minSdk = 26
        targetSdk = 34
        versionCode = 6
        versionName = "0.6"
    }

    signingConfigs {
        create("pruebas") {
            storeFile = file("pruebas.keystore")
            storePassword = "pruebas"
            keyAlias = "pruebas"
            keyPassword = "pruebas"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // La llave no está en el repositorio. Sin ella se compila igual, pero el APK sale sin firmar y no se puede instalar.
            if (file("pruebas.keystore").exists()) signingConfig = signingConfigs.getByName("pruebas")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // Las librerías van comprimidas y se extraen al instalar. Solo celulares ARM.
    packaging { jniLibs { useLegacyPackaging = true } }
    lint { checkReleaseBuilds = false }
}
