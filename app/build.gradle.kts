plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "gr.piso.traktstick"
    compileSdk = 34
    defaultConfig { applicationId = "gr.piso.traktstick"; minSdk = 26; targetSdk = 34; versionCode = 1; versionName = "0.1-test" }
    buildTypes { release { isMinifyEnabled = false } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
