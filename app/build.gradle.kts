plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "pl.artsoft.jimi"
    compileSdk = 35

    defaultConfig {
        applicationId = "pl.artsoft.jimi"
        minSdk = 26
        targetSdk = 34
        // numer etapu zmieniasz tylko tutaj
        val etap = 8
        // GitHub Actions podaje numer uruchomienia; lokalnie (bez niego) wychodzi 0
        val kompilacja = (System.getenv("GITHUB_RUN_NUMBER") ?: "0").toIntOrNull() ?: 0
        versionCode = kompilacja.coerceAtLeast(1)
        versionName = "etap$etap kompilacja $kompilacja"
        // biblioteka Vosk niesie natywne pliki dla wielu procesorów; telefony mają arm64 (starsze armeabi-v7a)
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    signingConfigs {
        // stały klucz: kolejne wersje instalują się NA WIERZCH (ustawienia i klucze zostają)
        create("staly") {
            storeFile = file("jimi-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("staly")
            isDebuggable = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-session:1.4.1")
    implementation("com.google.android.gms:play-services-cast-framework:21.3.0")
    implementation("androidx.mediarouter:mediarouter:1.6.0")
    // lokalne wykrywanie hasła "Jimi" (oszczędność baterii zamiast pętli rozpoznawania Google)
    implementation("com.alphacephei:vosk-android:0.3.47")
    implementation("net.java.dev.jna:jna:5.13.0@aar")
    // Garmin Connect IQ: rozmowa z aplikacją Jimi na zegarku Fenix
    implementation("com.garmin.connectiq:ciq-companion-app-sdk:2.0.3@aar")
}
