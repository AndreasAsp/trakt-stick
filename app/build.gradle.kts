import java.util.Base64
plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
val ksFile = layout.projectDirectory.file("debug.keystore").asFile
val ksB64 = layout.projectDirectory.file("debug.keystore.b64").asFile
if (ksB64.exists()) {
    try { ksFile.writeBytes(Base64.getMimeDecoder().decode(ksB64.readText())) } catch (_: Exception) {}
}
android {
    namespace = "gr.piso.traktstick"
    compileSdk = 34
    defaultConfig {
        applicationId = "gr.piso.traktstick2"
        minSdk = 23
        targetSdk = 34
        versionCode = 7
        versionName = "1.0"
    }
    signingConfigs {
        getByName("debug") {
            if (ksFile.exists()) {
                storeFile = ksFile
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
                storeType = "PKCS12"
            }
            enableV1Signing = true
            enableV2Signing = true
        }
    }
    buildTypes {
        debug { isDebuggable = false }
        release { isMinifyEnabled = false }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_1_8; targetCompatibility = JavaVersion.VERSION_1_8 }
    kotlinOptions { jvmTarget = "1.8" }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}
dependencies {
    implementation("com.google.mlkit:text-recognition:16.0.1")
}
