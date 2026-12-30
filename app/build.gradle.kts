import java.util.Properties

plugins {
    id("com.android.application")
}

// Keystore sendiri, dibaca dari keystore.properties (di-ignore git, dibikin scripts\\new-keystore.ps1).
// Debug DAN release sama-sama di-sign key ini, jadi APK di HP selalu satu signature
// (bisa `adb install -r` bolak-balik tanpa uninstall).
val ksFile = rootProject.file("keystore.properties")
val ks = Properties().apply { if (ksFile.exists()) ksFile.inputStream().use { load(it) } }
val hasKs = ks.isNotEmpty()
if (!hasKs) logger.warn("TrebuchetPlus: keystore.properties nggak ada -> debug pakai debug key bawaan, release unsigned")

android {
    namespace = "id.dovefee.trebuchetplus"
    compileSdk = 36

    defaultConfig {
        applicationId = "id.dovefee.trebuchetplus"
        minSdk = 30          // target cuma Trebuchet Android 11 (SDK 30)
        targetSdk = 36
        versionCode = 16
        versionName = "0.7.1-dev"
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        if (hasKs) {
            create("tp") {
                val secret: String? = ks.getProperty("storePassword")
                storeFile = rootProject.file(ks.getProperty("storeFile"))
                storePassword = secret
                keyAlias = ks.getProperty("keyAlias")
                keyPassword = secret
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (hasKs) signingConfig = signingConfigs.getByName("tp")
        }
        getByName("release") {
            isMinifyEnabled = false   // jangan diobfuscate, entry Xposed harus tetap utuh
            if (hasKs) signingConfig = signingConfigs.getByName("tp")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // compileOnly: API disediakan Vector saat runtime, JANGAN dibundel ke APK
    compileOnly("de.robv.android.xposed:api:82")
}
