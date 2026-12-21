plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "gr.piso.traktstick"
    compileSdk = 34
    defaultConfig {
        applicationId = "gr.piso.traktstick"
        minSdk = 23
        targetSdk = 34
        versionCode = 2
        versionName = "0.2-test"
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64") }
    }
    signingConfigs {
        getByName("debug") { enableV1Signing = true; enableV2Signing = true }
    }
    buildTypes { release { isMinifyEnabled = false } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_1_8; targetCompatibility = JavaVersion.VERSION_1_8 }
    kotlinOptions { jvmTarget = "1.8" }
}
