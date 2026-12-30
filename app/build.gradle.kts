plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.aftd.moink"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.aftd.moink"
        minSdk = 23
        targetSdk = 28
        versionCode = 6
        versionName = "1.3.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("org.jsoup:jsoup:1.18.3")
}
