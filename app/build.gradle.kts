plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.apkbuilder.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.apkbuilder.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 7
        versionName = "1.6"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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

dependencies {
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.0.20")
    implementation("androidx.core:core:1.13.1")
    // On-device APK signing (v1 + v2 schemes) for the template-inject-sign builder.
    implementation("com.android.tools.build:apksig:8.5.2")
}
