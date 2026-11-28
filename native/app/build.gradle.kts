plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.openblast.game"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.openblast.game"   // same id as the WebView app, so it installs as an update
        minSdk = 21
        targetSdk = 29                         // signed with the existing key (v1 scheme) outside CI
        versionCode = 20
        versionName = "2.0.0"
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    androidResources { noCompress += listOf("wav") } // SoundPool needs uncompressed assets
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    lint { abortOnError = false; checkReleaseBuilds = false }
}
