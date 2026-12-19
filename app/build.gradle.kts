plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "uz.jarvis.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "uz.jarvis.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 6
        versionName = "3.3"
    }

    // Doimiy imzo: har bir yangi versiya eskisining ustidan yangilanish bo'lib o'rnatiladi.
    // Bu faqat shaxsiy (Play Market'dan tashqari) o'rnatish uchun debug-kalit, maxfiy emas.
    signingConfigs {
        getByName("debug") {
            storeFile = file("jarvis-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
