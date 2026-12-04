plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "se.snabbhjul.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "se.snabbhjul.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.2"
    }

    // Fast nyckel så att varje ny version kan installeras ovanpå den gamla.
    // Det är en hobbynyckel som ligger öppet i repot; byt ut den innan appen
    // läggs ut på Google Play.
    signingConfigs {
        create("snabbhjul") {
            storeFile = file("signing.p12")
            storeType = "pkcs12"
            storePassword = "snabbhjul"
            keyAlias = "snabbhjul"
            keyPassword = "snabbhjul"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("snabbhjul")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("snabbhjul")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
