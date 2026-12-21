plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "gr.piso.traktstick"
    compileSdk = 28
    defaultConfig {
        applicationId = "gr.piso.traktstick"
        minSdk = 23
        targetSdk = 28
        versionCode = 3
        versionName = "0.3-test"
    }
    signingConfigs {
        getByName("debug") { enableV1Signing = true; enableV2Signing = true }
    }
    buildTypes { release { isMinifyEnabled = false } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_1_8; targetCompatibility = JavaVersion.VERSION_1_8 }
    kotlinOptions { jvmTarget = "1.8" }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}
