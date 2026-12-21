plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "gr.piso.traktstick2"
    compileSdk = 34
    defaultConfig {
        applicationId = "gr.piso.traktstick2"
        minSdk = 23
        targetSdk = 34
        versionCode = 4
        versionName = "0.4-test"
    }
    signingConfigs {
        getByName("debug") { enableV1Signing = true; enableV2Signing = true }
    }
    buildTypes { debug { isDebuggable = false }; release { isMinifyEnabled = false } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_1_8; targetCompatibility = JavaVersion.VERSION_1_8 }
    kotlinOptions { jvmTarget = "1.8" }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}
