plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "pe.botonera.live.chat"
    compileSdk = 36

    defaultConfig {
        applicationId = "pe.botonera.live.chat"
        minSdk = 26
        targetSdk = 36
        versionCode = 32
        versionName = "0.32-play"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Sale sin firmar. Después se firma con herramientas/firmar.sh.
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
